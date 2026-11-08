import argparse
import json
from pathlib import Path

import numpy as np

from color_recovery_models import SMOOTHING_GRID, ShadingCorrection, SmoothCorrection, lab_to_xyz, select_smoothing, xyz_to_lab
import importlib.util


specification = importlib.util.spec_from_file_location("recovery", Path(__file__).with_name("run-reference-recovery.py"))
recovery = importlib.util.module_from_spec(specification)
specification.loader.exec_module(recovery)


def select_lab_smoothing(sources, targets):
    candidates = []
    for smoothing in SMOOTHING_GRID:
        predictions = []
        for omitted in range(len(sources)):
            keep = np.arange(len(sources)) != omitted
            predictions.append(SmoothCorrection(sources[keep], targets[keep], smoothing)(sources[omitted:omitted + 1])[0])
        errors = np.linalg.norm(np.asarray(predictions) - targets, axis=1)
        candidates.append((float(errors.mean()), -smoothing, smoothing))
    selected = min(candidates)[2]
    return SmoothCorrection(sources, targets, selected)


def chromatic_errors(predictions, targets):
    valid = predictions[:, 1] > 1e-12
    errors = np.full(len(targets), np.nan)
    normalized = predictions[valid] * targets[valid, 1:2] / predictions[valid, 1:2]
    errors[valid] = np.linalg.norm(xyz_to_lab(normalized) - xyz_to_lab(targets[valid]), axis=1)
    return [float(value) if np.isfinite(value) else None for value in errors]


def metrics(predictions, targets):
    errors = np.linalg.norm(xyz_to_lab(predictions) - xyz_to_lab(targets), axis=1)
    return {"full": errors.tolist(), "chromatic": chromatic_errors(predictions, targets)}


def held_out_card(sources, targets, mode):
    linear_sources = recovery.card.linearize(sources) if mode == "jpeg" else sources
    predictions = {"smooth_nested": [], "smooth_lab_nested": [], "linear": []}
    for omitted in range(len(sources)):
        keep = np.arange(len(sources)) != omitted
        predictions["smooth_nested"].append(select_smoothing(sources[keep], targets[keep])(sources[omitted:omitted + 1])[0])
        lab_model = select_lab_smoothing(sources[keep], xyz_to_lab(targets[keep]))
        predictions["smooth_lab_nested"].append(lab_to_xyz(lab_model(sources[omitted:omitted + 1]))[0])
        matrix = np.linalg.lstsq(linear_sources[keep], targets[keep], rcond=None)[0]
        predictions["linear"].append(linear_sources[omitted] @ matrix)
    return {name: metrics(np.asarray(values), targets) for name, values in predictions.items()}


def variant_models(sources, targets, readings, mode):
    linear_sources = recovery.card.linearize(sources) if mode == "jpeg" else sources
    lab_model = select_lab_smoothing(sources, xyz_to_lab(targets))
    models = {"smooth_lab": (lambda pixels: lab_to_xyz(lab_model(pixels)), False)}
    if mode == "jpeg":
        models["smooth_linear_input"] = (select_smoothing(linear_sources, targets), True)
    keep = np.array([max(item["floor"]) <= .25 and max(item["saturation"]) <= .25 for item in readings])
    excluded = (np.flatnonzero(~keep) + 1).tolist()
    failures = {}
    for name, constructor, linear in (
        ("smooth_floor_gated", select_smoothing, False),
        ("shading_floor_gated", ShadingCorrection, True),
    ):
        if not keep[0] and name.startswith("shading"):
            failures[name] = "White anchor fails physical gate"
            continue
        try:
            inputs = linear_sources if linear else sources
            models[name] = (constructor(inputs[keep], targets[keep]), linear)
        except (ValueError, np.linalg.LinAlgError) as error:
            failures[name] = str(error)
    return models, excluded, failures


def aggregate(records):
    summary = {"card": {}, "plastic": {}, "assisted": {}}
    for record in records:
        mode = record["mode"]
        for name, values in record["card"].items():
            bucket = summary["card"].setdefault(mode + "/" + name, {"full": [], "chromatic": []})
            for metric in bucket:
                bucket[metric].extend(values[metric])
        for case in record["cases"]:
            if "target_hex" not in case:
                continue
            for name, value in case["predictions"].items():
                if "target_metrics" in value:
                    bucket = summary["plastic"].setdefault(mode + "/" + name, [])
                    bucket.append({"capture": record["id"], "case": case["id"], **value["target_metrics"]})
            for name, value in case.get("assisted", {}).items():
                if "target_metrics" in value:
                    summary["assisted"].setdefault(mode + "/" + name, []).append({"capture": record["id"], "case": case["id"], **value["target_metrics"]})
    return summary


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    output = arguments.output_directory
    original = json.loads((output / "results.json").read_text())
    frozen = json.loads((output / "frozen-benchmark.json").read_text())
    if recovery.digest(output / "frozen-benchmark.json") != original["frozen_sha256"]:
        raise ValueError("Frozen benchmark changed")
    for name, expected in frozen["implementation_hashes"].items():
        if recovery.digest(Path(__file__).with_name(name)) != expected:
            raise ValueError("Original implementation changed: " + name)
    names, references = recovery.card.read_references()
    targets = lab_to_xyz(references)
    records = []
    for saved, capture in zip(original["records"], frozen["records"]):
        if saved["id"] != capture["id"]:
            raise ValueError("Capture order changed")
        for source_key in ("jpeg", "argb", "raw"):
            if source_key + "_sha256" in capture and recovery.digest(capture[source_key]) != capture[source_key + "_sha256"]:
                raise ValueError("Original capture changed: " + capture[source_key])
        for mode, data in saved["modes"].items():
            print("Diagnosing", saved["id"], mode, flush=True)
            readings = data["card_readings"]
            sources = np.array([item["rgb"] for item in readings])
            record = {"id": saved["id"], "mode": mode, "card": held_out_card(sources, targets, mode), "cases": []}
            for method in ("smooth", "shading"):
                details = data["methods"][method]
                record["card"][method + "_original"] = {"full": details["card_fit_delta_e76"], "chromatic": details["card_loo_errors"] if method == "shading" else []}
            if mode == "jpeg":
                image = recovery.read_record(capture)
            elif "raw_sensor_npz" in capture:
                if recovery.digest(capture["raw_sensor_npz"]) != capture["raw_sensor_npz_sha256"]:
                    raise ValueError("Saved sensor data changed")
                with np.load(capture["raw_sensor_npz"]) as archive:
                    image = np.rot90(archive["rgb"], capture["raw_rotations"]).astype(float)
            else:
                image = recovery.raw_image(capture["raw"], output / "raw-cache")["rgb"]
            models, excluded, failures = variant_models(sources, targets, readings, mode)
            record.update(excluded_floor_patches=excluded, failures=failures)
            record["variant_diagnostics"] = {name: getattr(model, "diagnostics", {}) for name, (model, linear) in models.items()}
            case_pixels = {case["id"]: recovery.families.region_pixels(image, case["roi"]) for case in data["cases"] if "failure" not in case}
            for case in data["cases"]:
                if "failure" in case:
                    record["cases"].append(case)
                    continue
                pixels = case_pixels[case["id"]]
                entry = {key: case[key] for key in ("id", "label", "target_hex", "target_lab") if key in case}
                entry["predictions"] = dict(case["predictions"])
                for name, (model, linear) in models.items():
                    inputs = recovery.card.linearize(pixels) if mode == "jpeg" and linear else pixels
                    prediction = recovery.result_color(np.median(model(inputs), axis=0))
                    if "target_lab" in case:
                        prediction["target_metrics"] = recovery.target_metrics(prediction, case["target_lab"])
                    entry["predictions"][name] = prediction
                if "target_lab" in case:
                    helpers = [other for other in data["cases"] if "target_lab" in other and other["id"] != case["id"] and "failure" not in other]
                    entry["assisted_helpers"] = [other["id"] for other in helpers]
                    entry["assisted"] = {}
                    if helpers:
                        extra_sources = np.array([np.median(case_pixels[other["id"]], axis=0) for other in helpers])
                        extra_targets = lab_to_xyz(np.array([other["target_lab"] for other in helpers]))
                        assisted_sources = np.vstack((sources, extra_sources))
                        assisted_targets = np.vstack((targets, extra_targets))
                        linear_sources = recovery.card.linearize(assisted_sources) if mode == "jpeg" else assisted_sources
                        assisted_models = {"smooth": (select_smoothing(assisted_sources, assisted_targets), False), "shading": (ShadingCorrection(linear_sources, assisted_targets), True)}
                        lab_model = select_lab_smoothing(assisted_sources, xyz_to_lab(assisted_targets))
                        assisted_models["smooth_lab"] = (lambda values: lab_to_xyz(lab_model(values)), False)
                        for name, (model, linear) in assisted_models.items():
                            inputs = recovery.card.linearize(pixels) if mode == "jpeg" and linear else pixels
                            prediction = recovery.result_color(np.median(model(inputs), axis=0))
                            prediction["target_metrics"] = recovery.target_metrics(prediction, case["target_lab"])
                            prediction["diagnostics"] = getattr(model, "diagnostics", {})
                            entry["assisted"][name] = prediction
                record["cases"].append(entry)
            records.append(record)
            recovery.write_json(output / "diagnosis-progress.json", records)
            del image, case_pixels
    result = {"source_results_sha256": recovery.digest(output / "results.json"), "implementation_sha256": recovery.digest(__file__), "reference_source_sha256": recovery.digest(Path(__file__).resolve().parents[1] / "app/src/main/java/com/spoollabeler/measurement/DkcProReference.kt"), "patch_names": names, "records": records, "summary": aggregate(records), "protocol": "Diagnostic development experiments, not untouched validation. Nested card LOO reselects smoothing with the outer patch withheld. Physical gate excludes patches with over 25 percent floor or saturation in any channel. Assisted fits use only other identities in the same capture; the checked identity is absent from fitting and tuning everywhere. Card targets remain unchanged. No target-luminance normalization enters fitting or output."}
    recovery.write_json(output / "diagnosis.json", result)
    print("Completed", len(records), "capture/modes", flush=True)


if __name__ == "__main__":
    main()
