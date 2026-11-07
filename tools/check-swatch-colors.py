import argparse
import hashlib
import importlib.util
import io
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageCms, ImageDraw, ImageOps

spec = importlib.util.spec_from_file_location("compare_raw_card", Path(__file__).with_name("compare-raw-card.py"))
card = importlib.util.module_from_spec(spec)
spec.loader.exec_module(card)


def sample_region(image, bounds):
    if len(bounds) != 4 or not np.isfinite(bounds).all():
        raise ValueError("Expected four finite normalized ROI bounds")
    left, top, right, bottom = bounds
    if not (0 <= left < right <= 1 and 0 <= top < bottom <= 1):
        raise ValueError("Invalid swatch ROI")
    height, width = image.shape[:2]
    points = np.array([(left + column / 40 * (right - left), top + row / 40 * (bottom - top)) for row in range(41) for column in range(41)])
    locations = np.unique(np.floor(points * [width - 1, height - 1] + 0.5).astype(int), axis=0)
    pixels = image[locations[:, 1], locations[:, 0]]
    brightness = pixels @ [0.2126, 0.7152, 0.0722]
    low, high = np.quantile(brightness, [0.1, 0.8])
    retained = pixels[(brightness >= low) & (brightness <= high)]
    return np.median(retained, axis=0), {"sampled_pixels": len(pixels), "retained_pixels": len(retained), "brightness_spread": float(np.quantile(brightness, 0.9) - low)}


def check_catalog(manifest, path):
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != manifest["catalog_sha256"]:
        raise ValueError("Catalog snapshot hash mismatch")
    entries = json.loads(data)["data"]
    for image in manifest["images"]:
        for swatch in image["swatches"]:
            matches = [entry for entry in entries if entry["fila_color_code"] == swatch["id"] and entry["fila_type"] == swatch["material"]]
            if len(matches) != 1 or matches[0]["fila_color_name"]["en"] != swatch["catalog_name"] or matches[0]["fila_color"][0][:7].upper() != swatch["hex"]:
                raise ValueError("Catalog does not verify swatch " + swatch["id"])


def measure(image, corners, swatches, card_offset=(0, 0)):
    _, references = card.read_references()
    readings = card.patch_samples(image, corners, image <= 1 / 255, image >= 254 / 255, offset=card_offset)
    sources = card.linearize(np.array([reading["rgb"] for reading in readings]))
    matrix = card.fit_matrix(sources, card.lab_to_linear(references), 0.003)
    results = []
    for swatch in swatches:
        rgb, diagnostics = sample_region(image, swatch["roi"])
        linear = card.linearize(rgb)
        corrected = linear @ matrix
        nominal = np.array([int(swatch["hex"][offset:offset + 2], 16) / 255 for offset in (1, 3, 5)])
        result = dict(swatch, sampling=diagnostics, observed_srgb=rgb.tolist(), uncorrected_lab=card.linear_to_lab(linear[None])[0].tolist(), corrected_lab=card.linear_to_lab(corrected[None])[0].tolist(), nominal_catalog_lab=card.linear_to_lab(card.linearize(nominal)[None])[0].tolist())
        result["corrected_outside_srgb"] = bool(np.any(corrected < 0) or np.any(corrected > 1))
        results.append(result)
    errors = card.held_out(sources, references, 0.003)
    return {"card_all_18_loo_mean": float(errors.mean()), "card_yellow_loo": float(errors[7]), "card_cyan_loo": float(errors[9]), "swatches": results}


def main():
    parser = argparse.ArgumentParser(description="Private, card-only swatch measurement diagnostic. Does not tune or install app code.")
    parser.add_argument("--image-directory", type=Path, required=True)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--output-directory", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, default=Path(__file__).with_name("fixtures") / "bambu-swatches.json")
    arguments = parser.parse_args()
    manifest = json.loads(arguments.manifest.read_text(encoding="utf-8"))
    check_catalog(manifest, arguments.catalog)
    arguments.output_directory.mkdir(parents=True, exist_ok=True)
    results = []
    for fixture in manifest["images"]:
        with Image.open(arguments.image_directory / fixture["filename"]) as original:
            image = ImageOps.exif_transpose(original).convert("RGB")
            profile = original.info.get("icc_profile")
            if profile:
                image = ImageCms.profileToProfile(image, ImageCms.ImageCmsProfile(io.BytesIO(profile)), ImageCms.createProfile("sRGB"), outputMode="RGB")
            image.thumbnail((1600, 1600), Image.Resampling.LANCZOS)
        pixels = np.asarray(image) / 255.0
        measurement = measure(pixels, fixture["card_corners"], fixture["swatches"])
        measurement["card_sampling_sensitivity"] = []
        for offset in [(-0.015, 0), (0.015, 0), (0, -0.015), (0, 0.015)]:
            shifted = measure(pixels, fixture["card_corners"], fixture["swatches"], offset)
            measurement["card_sampling_sensitivity"].append({"offset": offset, "swatches": [{"id": swatch["id"], "corrected_lab": swatch["corrected_lab"]} for swatch in shifted["swatches"]]})
        results.append(dict(filename=fixture["filename"], **measurement))
        draw = ImageDraw.Draw(image)
        for swatch in fixture["swatches"]:
            left, top, right, bottom = swatch["roi"]
            draw.rectangle((left * image.width, top * image.height, right * image.width, bottom * image.height), outline="white", width=3)
            draw.text((left * image.width, top * image.height - 15), swatch["id"], fill="white", stroke_width=2, stroke_fill="black")
        image.save(arguments.output_directory / (fixture["filename"] + ".roi.png"))
        card.review(pixels, fixture["card_corners"], fixture["filename"]).save(arguments.output_directory / (fixture["filename"] + ".card.png"))
    report = {"method": "All-18-card-only zero-offset ridge .003; no consistency exclusions. This is not production with exclusions, not RAW, not AI naming, and not an unseen holdout. Catalog Lab is a nominal display reference, not physical ground truth.", "manifest_sha256": hashlib.sha256(arguments.manifest.read_bytes()).hexdigest(), "images": results}
    (arguments.output_directory / "swatch-results.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
