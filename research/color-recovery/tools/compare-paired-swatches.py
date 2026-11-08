import argparse
import importlib.util
import io
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageCms, ImageOps

spec = importlib.util.spec_from_file_location("swatches", Path(__file__).with_name("check-swatch-colors.py"))
swatches = importlib.util.module_from_spec(spec)
spec.loader.exec_module(swatches)
card = swatches.card


def features(colors, expansion):
    if expansion == "linear":
        return colors
    if expansion != "root":
        raise ValueError("Unknown feature expansion")
    products = colors[:, [0, 0, 1]] * colors[:, [1, 2, 2]]
    return np.column_stack((colors, np.sqrt(np.maximum(products, 0))))


def fit_model(sources, targets, expansion="linear", ridge=0):
    if expansion == "linear":
        return card.fit_matrix(sources, targets, ridge)
    design = features(sources, expansion)
    prior = np.eye(design.shape[1], 3)
    return np.linalg.solve(design.T @ design + ridge * np.eye(design.shape[1]), design.T @ targets + ridge * prior)


def evaluate(image, corners, entries, sensor=False, expansion="linear", ridge=0):
    if image.ndim != 3 or image.shape[2] != 3 or not np.isfinite(image).all():
        raise ValueError("Expected finite three-channel image data")
    _, references = card.read_references()
    readings = card.patch_samples(image, corners, np.zeros_like(image), np.zeros_like(image))
    sources = np.array([reading["rgb"] for reading in readings])
    if not sensor:
        sources = card.linearize(sources)
    targets = card.lab_to_linear(references)
    coefficients = fit_model(sources, targets, expansion, ridge)
    predictions = []
    for omitted in range(len(sources)):
        training = np.arange(len(sources)) != omitted
        held_out_fit = fit_model(sources[training], targets[training], expansion, ridge)
        predictions.append(features(sources[omitted:omitted + 1], expansion)[0] @ held_out_fit)
    errors = np.linalg.norm(card.linear_to_lab(np.array(predictions)) - references, axis=1)
    results = []
    for entry in entries:
        observed, diagnostics = swatches.sample_region(image, entry["raw_roi" if sensor else "roi"])
        linear = observed if sensor else card.linearize(observed)
        corrected = features(linear[None], expansion)[0] @ coefficients
        corrected_lab = card.linear_to_lab(corrected[None])[0]
        nominal_rgb = np.array([int(entry["hex"][offset:offset + 2], 16) / 255 for offset in (1, 3, 5)])
        nominal_lab = card.linear_to_lab(card.linearize(nominal_rgb)[None])[0]
        result = {"position": entry["position"], "id": entry["id"], "material": entry["material"], "catalog_name": entry["catalog_name"], "sampling": diagnostics, "corrected_lab": corrected_lab.tolist(), "nominal_catalog_lab": nominal_lab.tolist(), "nominal_delta_e76": float(np.linalg.norm(corrected_lab - nominal_lab)), "outside_srgb": bool(np.any(corrected < 0) or np.any(corrected > 1))}
        if not sensor:
            uncorrected = card.linear_to_lab(linear[None])[0]
            result["uncorrected_lab"] = uncorrected.tolist()
            result["uncorrected_nominal_delta_e76"] = float(np.linalg.norm(uncorrected - nominal_lab))
        results.append(result)
    return {"card_errors": errors.tolist(), "card_loo_mean": float(errors.mean()), "card_yellow": float(errors[7]), "card_cyan": float(errors[9]), "swatches": results}


def read_pair(manifest, metadata):
    jpeg_path = Path(manifest["jpeg"])
    if metadata["source"] != jpeg_path.stem + ".dng" or metadata["method"] != "dng-black-gainmap-bayer-cell-rgb-v1":
        raise ValueError("Expected shaded RAW metadata for the same JPEG capture")
    with Image.open(jpeg_path) as original:
        image = ImageOps.exif_transpose(original).convert("RGB")
        profile = original.info.get("icc_profile")
        if profile:
            image = ImageCms.profileToProfile(image, ImageCms.ImageCmsProfile(io.BytesIO(profile)), ImageCms.createProfile("sRGB"), outputMode="RGB")
        image.thumbnail((1600, 1600), Image.Resampling.LANCZOS)
        jpeg = np.asarray(image) / 255.0
    archive_path = Path(manifest["raw_sensor_npz"])
    if archive_path.name != jpeg_path.stem + ".sensor.npz":
        raise ValueError("RAW archive filename does not match the paired capture")
    with np.load(archive_path, allow_pickle=False) as archive:
        sensor = archive["rgb"]
        if sensor.shape != (metadata["height"], metadata["width"], 3):
            raise ValueError("RAW dimensions do not match decoder metadata")
        turns = manifest["raw_rotate_quarter_turns_ccw"]
        if isinstance(turns, bool) or not isinstance(turns, int) or not -3 <= turns <= 3:
            raise ValueError("Expected an integer quarter-turn rotation")
        raw = np.rot90(sensor, turns).copy()
    return jpeg, raw


def main():
    parser = argparse.ArgumentParser(description="Development-only paired swatch benchmark. No classifier, model selection, or app changes.")
    parser.add_argument("--paired-manifest", type=Path, required=True)
    parser.add_argument("--raw-metadata", type=Path, required=True)
    parser.add_argument("--swatch-manifest", type=Path, required=True)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    paired = json.loads(arguments.paired_manifest.read_text(encoding="utf-8"))
    fixture = json.loads(arguments.swatch_manifest.read_text(encoding="utf-8"))
    metadata = json.loads(arguments.raw_metadata.read_text(encoding="utf-8"))
    swatches.check_catalog(fixture, arguments.catalog)
    matches = [image for image in fixture["images"] if image["filename"] == Path(paired["jpeg"]).name]
    if len(matches) != 1 or matches[0]["card_corners"] != paired["jpeg_corners"]:
        raise ValueError("Swatch fixture must identify exactly this JPEG and its card geometry")
    jpeg, raw = read_pair(paired, metadata)
    entries = matches[0]["swatches"]
    result = {"caution": "Development examples, not unseen holdout. Nominal catalog distances are display-reference discrepancies, not physical color errors or naming pass/fail. No swatch target enters any fit. Root .03 is the previously documented candidate, not tuned here. JPEG baseline is all-18 ridge .003, not Android production patch exclusions.", "raw_processing": metadata, "models": {}}
    for name, image, sensor, expansion, ridge in [("jpeg_linear", jpeg, False, "linear", .003), ("jpeg_root_prior", jpeg, False, "root", .03), ("raw_linear", raw, True, "linear", 0)]:
        result["models"][name] = evaluate(image, paired["raw_corners" if sensor else "jpeg_corners"], entries, sensor, expansion, ridge)
    arguments.output_directory.mkdir(parents=True, exist_ok=True)
    output = arguments.output_directory / "paired-benchmark.json"
    output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    for name, model in result["models"].items():
        print(name, "card LOO mean", round(model["card_loo_mean"], 2), "nominal swatch distances", [round(entry["nominal_delta_e76"], 2) for entry in model["swatches"]])
    print(output)


if __name__ == "__main__":
    main()

