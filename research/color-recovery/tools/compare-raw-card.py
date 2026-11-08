import argparse
import io
import json
import re
from pathlib import Path

import numpy as np
from PIL import Image, ImageCms, ImageDraw, ImageOps


RGB_TO_XYZ = np.array([[0.4124564, 0.3575761, 0.1804375], [0.2126729, 0.7151522, 0.0721750], [0.0193339, 0.1191920, 0.9503041]])
XYZ_TO_RGB = np.array([[3.2404542, -1.5371385, -0.4985314], [-0.9692660, 1.8760108, 0.0415560], [0.0556434, -0.2040259, 1.0572252]])
WHITE = np.array([0.95047, 1, 1.08883])


def linearize(rgb):
    return np.where(rgb <= 0.04045, rgb / 12.92, np.maximum((rgb + 0.055) / 1.055, 0) ** 2.4)


def lab_to_linear(lab):
    curve_y = (lab[:, 0] + 16) / 116
    curves = np.column_stack((curve_y + lab[:, 1] / 500, curve_y, curve_y - lab[:, 2] / 200))
    xyz = np.where(curves > 6 / 29, curves ** 3, 3 * (6 / 29) ** 2 * (curves - 4 / 29)) * WHITE
    return xyz @ XYZ_TO_RGB.T


def linear_to_lab(rgb):
    relative = (rgb @ RGB_TO_XYZ.T) / WHITE
    curves = np.where(relative > (6 / 29) ** 3, np.cbrt(relative), relative / (3 * (6 / 29) ** 2) + 4 / 29)
    return np.column_stack((np.clip(116 * curves[:, 1] - 16, 0, 100), 500 * (curves[:, 0] - curves[:, 1]), 200 * (curves[:, 1] - curves[:, 2])))


def fit_matrix(sources, targets, ridge=0):
    if ridge:
        return np.linalg.solve(sources.T @ sources + ridge * np.eye(3), sources.T @ targets + ridge * np.eye(3))
    coefficients, _, rank, _ = np.linalg.lstsq(sources, targets, rcond=None)
    if rank < 3:
        raise ValueError("Card samples do not span three independent sensor channels")
    return coefficients


def held_out(sources, references, ridge=0):
    targets = lab_to_linear(references)
    predictions = []
    for omitted in range(len(sources)):
        training = np.arange(len(sources)) != omitted
        predictions.append(sources[omitted] @ fit_matrix(sources[training], targets[training], ridge))
    return np.linalg.norm(linear_to_lab(np.array(predictions)) - references, axis=1)


def projection(corners):
    matrix, targets = [], []
    for (horizontal, vertical), (target_x, target_y) in zip(((0, 0), (1, 0), (1, 1), (0, 1)), corners):
        matrix.extend(([horizontal, vertical, 1, 0, 0, 0, -target_x * horizontal, -target_x * vertical], [0, 0, 0, horizontal, vertical, 1, -target_y * horizontal, -target_y * vertical]))
        targets.extend((target_x, target_y))
    return np.append(np.linalg.solve(matrix, targets), 1).reshape(3, 3)


def coordinates(transform, points, width, height):
    projected = np.column_stack((points, np.ones(len(points)))) @ transform.T
    projected = projected[:, :2] / projected[:, 2:]
    if not np.isfinite(projected).all() or np.any(projected < 0) or np.any(projected > 1):
        raise ValueError("A card sample falls outside the image")
    return np.floor(projected * [width - 1, height - 1] + 0.5).astype(int)


def patch_samples(image, corners, floor, saturation, offset=(0, 0), trim=True):
    transform = projection(corners)
    height, width = image.shape[:2]
    readings = []
    for index in range(18):
        center = np.array([0.127 + index % 6 * 0.157, [0.35, 0.61, 0.84][index // 6]]) + offset
        points = np.array([center + [(column / 16 - 0.5) * 0.075, (row / 16 - 0.5) * 0.10] for row in range(17) for column in range(17)])
        locations = np.unique(coordinates(transform, points, width, height), axis=0)
        horizontal, vertical = locations.T
        colors = image[vertical, horizontal]
        brightness = colors @ [0.2126, 0.7152, 0.0722]
        low, high = np.quantile(brightness, [0.10, 0.80])
        retained = colors[(brightness >= low) & (brightness <= high)] if trim else colors
        readings.append({"rgb": np.median(retained, axis=0).tolist(), "floor": floor[vertical, horizontal].mean(axis=0).tolist(), "saturation": saturation[vertical, horizontal].mean(axis=0).tolist(), "spread": float(np.quantile(brightness, 0.90) - low), "pixels": len(colors)})
    return readings


def review(image, corners, label):
    transform = projection(corners)
    height, width = image.shape[:2]
    grid_width, grid_height = 720, 500
    points = np.array([(horizontal / (grid_width - 1), vertical / (grid_height - 1)) for vertical in range(grid_height) for horizontal in range(grid_width)])
    horizontal, vertical = coordinates(transform, points, width, height).T
    pixels = np.clip(image[vertical, horizontal].reshape(grid_height, grid_width, 3), 0, 1)
    card = Image.fromarray(np.round(pixels * 255).astype(np.uint8))
    draw = ImageDraw.Draw(card)
    draw.text((10, 10), label, fill="white", stroke_width=2, stroke_fill="black")
    for index in range(18):
        center_x = (0.127 + index % 6 * 0.157) * grid_width
        center_y = [0.35, 0.61, 0.84][index // 6] * grid_height
        draw.rectangle((center_x - 0.0375 * grid_width, center_y - 0.05 * grid_height, center_x + 0.0375 * grid_width, center_y + 0.05 * grid_height), outline="white", width=2)
        draw.text((center_x - 7, center_y - 7), str(index + 1), fill="white", stroke_width=1, stroke_fill="black")
    return card


def read_references():
    source = Path(__file__).resolve().parents[1] / "app/src/main/java/com/spoollabeler/measurement/DkcProReference.kt"
    matches = re.findall(r'"([^"]+)" to LabColor\(([-\d.]+), ([-\d.]+), ([-\d.]+)\)', source.read_text(encoding="utf-8"))
    if len(matches) != 18:
        raise ValueError("Expected exactly 18 manufacturer references in DkcProReference.kt")
    return [entry[0] for entry in matches], np.array([[float(value) for value in entry[1:]] for entry in matches])


def main():
    parser = argparse.ArgumentParser(description="Offline paired-card comparison; does not modify the app or select a production correction.")
    parser.add_argument("manifest", type=Path)
    arguments = parser.parse_args()
    manifest = json.loads(arguments.manifest.read_text(encoding="utf-8"))
    with Image.open(manifest["jpeg"]) as original:
        jpeg_image = ImageOps.exif_transpose(original).convert("RGB")
        profile = original.info.get("icc_profile")
        if profile:
            jpeg_image = ImageCms.profileToProfile(jpeg_image, ImageCms.ImageCmsProfile(io.BytesIO(profile)), ImageCms.createProfile("sRGB"), outputMode="RGB")
        jpeg_image.thumbnail((1600, 1600), Image.Resampling.LANCZOS)
        jpeg = np.asarray(jpeg_image) / 255.0
    raw_archive = np.load(manifest["raw_sensor_npz"])
    turns = manifest["raw_rotate_quarter_turns_ccw"]
    raw = np.rot90(raw_archive["rgb"], turns)
    raw_floor = np.rot90(raw_archive["floor"], turns)
    raw_saturation = np.rot90(raw_archive["saturation"], turns)
    jpeg_readings = patch_samples(jpeg, manifest["jpeg_corners"], jpeg <= 1 / 255, jpeg >= 254 / 255)
    raw_readings = patch_samples(raw, manifest["raw_corners"], raw_floor, raw_saturation)
    names, references = read_references()
    jpeg_sources = linearize(np.array([patch["rgb"] for patch in jpeg_readings]))
    raw_sources = np.array([patch["rgb"] for patch in raw_readings])
    series = {"jpeg_production_like_ridge": held_out(jpeg_sources, references, 0.003), "jpeg_matrix": held_out(jpeg_sources, references), "raw_matrix": held_out(raw_sources, references)}
    result = {"note": "Exploratory one-photo leave-one-patch-out validation. All 18 patches included; no consistency exclusions. Manufacturer D65 assumption unchanged. JPEG decoding is Pillow, not Android ImageDecoder. RAW has no lens-shading/opcode compensation. Sensor and JPEG trimming use their own channel brightness.", "patches": [{"index": index + 1, "name": names[index], "jpeg": jpeg_readings[index], "raw": raw_readings[index]} for index in range(18)], "models": {name: {"errors": errors.tolist(), "mean": float(errors.mean()), "worst": float(errors.max()), "neutral_mean": float(errors[:6].mean()), "yellow": float(errors[7]), "cyan": float(errors[9])} for name, errors in series.items()}}
    sensitivity = []
    for offset in [(-0.015, 0), (0.015, 0), (0, -0.015), (0, 0.015)]:
        jpeg_shift = patch_samples(jpeg, manifest["jpeg_corners"], jpeg <= 1 / 255, jpeg >= 254 / 255, offset)
        raw_shift = patch_samples(raw, manifest["raw_corners"], raw_floor, raw_saturation, offset)
        jpeg_error = held_out(linearize(np.array([patch["rgb"] for patch in jpeg_shift])), references)
        raw_error = held_out(np.array([patch["rgb"] for patch in raw_shift]), references)
        sensitivity.append({"offset": offset, "jpeg_yellow": float(jpeg_error[7]), "raw_yellow": float(raw_error[7]), "jpeg_cyan": float(jpeg_error[9]), "raw_cyan": float(raw_error[9]), "jpeg_mean": float(jpeg_error.mean()), "raw_mean": float(raw_error.mean())})
    result["sampling_sensitivity"] = sensitivity
    result["raw_processing"] = manifest.get("raw_processing", "Black-normalized Bayer cells; no lens-shading/opcode compensation")
    result["note"] = result["note"].replace("RAW has no lens-shading/opcode compensation.", "RAW processing is described separately in raw_processing.")
    reference_rgb = lab_to_linear(references)
    result["reference_linear_srgb"] = {name: values.tolist() for name, values in zip(names, reference_rgb)}
    result["color_space_caution"] = "RAW sensor channels and JPEG sRGB channels are different coordinates. A zero JPEG component is not proof of sensor information loss. Several reference Lab colors are outside sRGB under the app D65 assumption; predictions are not clipped to sRGB before Lab validation."
    for name, image, corners in [("jpeg", jpeg, manifest["jpeg_corners"]), ("raw", raw, manifest["raw_corners"])]:
        medians = patch_samples(image, corners, np.zeros_like(image), np.zeros_like(image), trim=False)
        values = np.array([patch["rgb"] for patch in medians])
        errors = held_out(linearize(values) if name == "jpeg" else values, references)
        result[name + "_untrimmed_matrix"] = {"mean": float(errors.mean()), "yellow": float(errors[7]), "cyan": float(errors[9])}
    output = Path(manifest["output_directory"])
    output.mkdir(parents=True, exist_ok=True)
    (output / "comparison.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    display = np.clip(raw, 0, 1)
    display = np.where(display <= 0.0031308, 12.92 * display, 1.055 * display ** (1 / 2.4) - 0.055)
    sheet = Image.new("RGB", (720, 1000))
    sheet.paste(review(jpeg, manifest["jpeg_corners"], "JPEG: sampled patch boxes"), (0, 0))
    sheet.paste(review(display, manifest["raw_corners"], "RAW sensor preview: NOT calibrated color"), (0, 500))
    sheet.save(output / "sampling-review.png")
    print(json.dumps({"models": result["models"], "sensitivity": sensitivity, "untrimmed_jpeg": result["jpeg_untrimmed_matrix"], "untrimmed_raw": result["raw_untrimmed_matrix"]}, indent=2))


if __name__ == "__main__":
    main()
