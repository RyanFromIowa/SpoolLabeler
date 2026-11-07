import argparse
import csv
import importlib.util
import io
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageCms, ImageOps

spec = importlib.util.spec_from_file_location("paired", Path(__file__).with_name("compare-paired-swatches.py"))
paired = importlib.util.module_from_spec(spec)
spec.loader.exec_module(paired)
card = paired.card
swatches = paired.swatches


def read_jpeg(path):
    with Image.open(path) as original:
        image = ImageOps.exif_transpose(original).convert("RGB")
        profile = original.info.get("icc_profile")
        if profile:
            image = ImageCms.profileToProfile(image, ImageCms.ImageCmsProfile(io.BytesIO(profile)), ImageCms.createProfile("sRGB"), outputMode="RGB")
        image.thumbnail((1600, 1600), Image.Resampling.LANCZOS)
        return np.asarray(image) / 255.0


def patch_data(image, corners):
    readings = card.patch_samples(image, corners, image <= 1 / 255, image >= 254 / 255)
    transform = card.projection(corners)
    height, width = image.shape[:2]
    for index, reading in enumerate(readings):
        center = np.array([.127 + index % 6 * .157, [.35, .61, .84][index // 6]])
        points = np.array([center + [(column / 16 - .5) * .075, (row / 16 - .5) * .10] for row in range(17) for column in range(17)])
        locations = np.unique(card.coordinates(transform, points, width, height), axis=0)
        pixels = image[locations[:, 1], locations[:, 0]]
        reading["clipped_fraction"] = float(np.mean(np.all(pixels <= 1 / 255, axis=1) | np.all(pixels >= 254 / 255, axis=1)))
    return readings


def consistency_selection(indices, errors):
    indices = np.asarray(indices)
    errors = np.asarray(errors)
    if indices.ndim != 1 or errors.shape != indices.shape or not np.isfinite(errors).all() or np.any(errors < 0):
        raise ValueError("Expected one finite nonnegative held-out error per patch")
    threshold = max(15.0, float(np.median(errors)) * 2.5)
    keep = errors <= threshold
    if keep.sum() < 12 or np.sum(keep & (indices >= 6)) < 7:
        keep[:] = True
    return indices[keep]


def fit_candidates(sources, references, usable):
    targets = card.lab_to_linear(references)
    initial = np.flatnonzero(usable)
    if len(initial) < 12 or np.sum(initial >= 6) < 7:
        raise ValueError("Too few initially usable card patches")
    initial_errors = card.held_out(sources[initial], references[initial], .003)
    selected = consistency_selection(initial, initial_errors)
    linear = card.fit_matrix(sources, targets, .003)
    production = card.fit_matrix(sources[selected], targets[selected], .003)
    neutral = initial[initial < 6]
    if len(neutral) < 3 or np.any(sources[neutral] <= 0) or np.any(targets[neutral] <= 0):
        raise ValueError("Neutral hypotheses need at least three positive neutral patches")
    gains = np.sum(sources[neutral] * targets[neutral], axis=0) / np.sum(sources[neutral] ** 2, axis=0)
    powers = np.array([np.linalg.lstsq(np.column_stack((np.log(sources[neutral, channel]), np.ones(len(neutral)))), np.log(targets[neutral, channel]), rcond=None)[0] for channel in range(3)])
    design = np.column_stack((sources, np.ones(len(sources))))
    affine = np.linalg.solve(design.T @ design + .003 * np.eye(4), design.T @ targets + .003 * np.eye(4, 3))
    root = paired.fit_model(sources, targets, "root", .03)
    predictors = {
        "observed_jpeg": lambda colors: colors,
        "all18_linear": lambda colors: colors @ linear,
        "production_like": lambda colors: colors @ production,
        "neutral_diagonal": lambda colors: colors * gains,
        "neutral_power": lambda colors: np.exp(powers[:, 1]) * np.maximum(colors, 0) ** powers[:, 0],
        "affine": lambda colors: np.column_stack((colors, np.ones(len(colors)))) @ affine,
        "root_prior": lambda colors: paired.features(colors, "root") @ root,
    }
    diagnostics = {"initially_usable": initial.tolist(), "selected": selected.tolist(), "initial_errors": initial_errors.tolist(), "all18_matrix": linear.tolist(), "production_matrix": production.tolist(), "neutral_gains": gains.tolist(), "neutral_powers": powers.tolist()}
    return predictors, diagnostics


def target_lab(hex_color):
    encoded = np.array([[int(hex_color[offset:offset + 2], 16) / 255 for offset in (1, 3, 5)]])
    return card.linear_to_lab(card.linearize(encoded))[0]


def score(prediction, target):
    lab = card.linear_to_lab(prediction[None])[0]
    display = np.clip(prediction, 0, 1)
    encoded = np.where(display <= .0031308, display * 12.92, 1.055 * display ** (1 / 2.4) - .055)
    return {"lab": lab.tolist(), "hex": "#" + "".join(format(int(value), "02X") for value in np.floor(encoded * 255 + .5)), "target_delta_e76": float(np.linalg.norm(lab - target)), "outside_srgb": bool(np.any(prediction < 0) or np.any(prediction > 1))}


def grouped_target_predictions(sources, targets, groups):
    predictions = np.empty_like(targets)
    for group in set(groups):
        test = np.array([value == group for value in groups])
        coefficients = card.fit_matrix(sources[~test], targets[~test], .003)
        predictions[test] = sources[test] @ coefficients
    return predictions


def export_argb(path, image):
    channels = np.floor(image * 255 + .5).astype(np.uint32)
    pixels = 0xff000000 | channels[:, :, 0] << 16 | channels[:, :, 1] << 8 | channels[:, :, 2]
    header = np.array([image.shape[1], image.shape[0]], dtype=">u4").tobytes()
    path.write_bytes(header + pixels.astype(">u4").tobytes())


def run_audit(arguments):
    output = arguments.output_directory
    output.mkdir(parents=True, exist_ok=True)
    paired_manifest = json.loads(arguments.paired_manifest.read_text(encoding="utf-8"))
    fixtures = Path(__file__).with_name("fixtures")
    cases, photos, csv_rows = [], [], []
    sources_for_group, targets_for_group, groups = [], [], []
    names, references = card.read_references()
    for manifest_path, directory in [(fixtures / "bambu-swatches.json", arguments.swatch_directory), (fixtures / "bambu-paired-swatches.json", Path(paired_manifest["jpeg"]).parent)]:
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        swatches.check_catalog(manifest, arguments.catalog)
        for fixture in manifest["images"]:
            image = read_jpeg(directory / fixture["filename"])
            readings = patch_data(image, fixture["card_corners"])
            sources = card.linearize(np.array([reading["rgb"] for reading in readings]))
            usable = np.array([reading["clipped_fraction"] <= .25 and reading["spread"] <= .16 for reading in readings])
            predictors, diagnostics = fit_candidates(sources, references, usable)
            image_id = "image_" + str(len(photos))
            export_argb(output / (image_id + ".argb"), image)
            photos.append({"filename": fixture["filename"], "image_id": image_id, "card_corners": fixture["card_corners"], "diagnostics": diagnostics})
            for entry in fixture["swatches"]:
                observed, sampling = swatches.sample_region(image, entry["roi"])
                linear = card.linearize(observed)
                target = target_lab(entry["hex"])
                predictions = {name: score(predictor(linear[None])[0], target) for name, predictor in predictors.items()}
                influence = []
                for omitted in range(18):
                    keep = np.arange(18) != omitted
                    correction = card.fit_matrix(sources[keep], card.lab_to_linear(references[keep]), .003)
                    prediction = score(linear @ correction, target)
                    influence.append({"omitted_patch": names[omitted], "target_delta_e76": prediction["target_delta_e76"]})
                cases.append({"filename": fixture["filename"], "id": entry["id"], "material": entry["material"], "catalog_name": entry["catalog_name"], "target_hex": entry["hex"], "target_lab": target.tolist(), "roi": entry["roi"], "sampling": sampling, "predictions": predictions, "patch_influence": influence})
                excluded = ";".join(str(index + 1) for index in range(18) if index not in diagnostics["selected"])
                csv_rows.append([image_id, entry["id"], *np.array(fixture["card_corners"]).ravel().tolist(), *entry["roi"], *predictions["production_like"]["lab"], *predictions["observed_jpeg"]["lab"], *target.tolist(), excluded])
                sources_for_group.append(linear)
                targets_for_group.append(card.lab_to_linear(target[None])[0])
                groups.append((entry["material"], entry["id"]))
    predictions = grouped_target_predictions(np.array(sources_for_group), np.array(targets_for_group), groups)
    for entry, prediction in zip(cases, predictions):
        entry["predictions"]["swatch_profile_group_held_out"] = score(prediction, np.array(entry["target_lab"]))
    models = cases[0]["predictions"].keys()
    summaries = {name: {"mean": float(np.mean([entry["predictions"][name]["target_delta_e76"] for entry in cases])), "worst": float(max(entry["predictions"][name]["target_delta_e76"] for entry in cases))} for name in models}
    result = {"assumptions": "Card references and catalog swatches are accepted fixed targets by user instruction. Errors below are evaluated against those targets. No LLM calls. Development captures, not unseen validation. Each of nine observations has equal summary weight; repeated product identities stay together in profile cross-validation.", "photos": photos, "cases": cases, "summaries": summaries}
    (output / "fixed-target-audit.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    with (output / "android-audit.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.writer(stream)
        writer.writerow(["image", "id", *["corner_" + str(index) for index in range(8)], "left", "top", "right", "bottom", "expected_l", "expected_a", "expected_b", "observed_l", "observed_a", "observed_b", "target_l", "target_a", "target_b", "excluded"])
        writer.writerows(csv_rows)
    print(json.dumps(summaries, indent=2))
    return result


def main():
    parser = argparse.ArgumentParser(description="Audit lighting/capture/processing with card and swatch targets accepted as fixed. No app changes or LLM calls.")
    parser.add_argument("--swatch-directory", type=Path, required=True)
    parser.add_argument("--paired-manifest", type=Path, required=True)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--output-directory", type=Path, required=True)
    run_audit(parser.parse_args())


if __name__ == "__main__":
    main()

