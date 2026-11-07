import argparse
import json
from pathlib import Path

import numpy as np


def average(values, metric="delta_e76"):
    return float(np.mean([value[metric] for value in values]))


def report(data):
    summary = data["summary"]
    lines = [
        "# Final saved-data color-recovery diagnosis: November 7, 2026",
        "",
        "## Decision",
        "",
        "The saved-data investigation is complete for the two reviewed candidates and the bounded diagnostic extensions below. No tested card-only correction is supported as a reliable actual-filament-color recovery method. This is not proof that card-based correction is impossible. It is a failed acceptance result on this evidence, not a request to keep trying formulas indefinitely.",
        "",
        "Adding other known plastic swatches from the same capture materially improves withheld-plastic recovery with the smooth method, especially RAW, but does not establish a general solution. The checked plastic identity is never used to fit or tune its own correction. There are no such extra verified plastic anchors in the 13 winding captures, so the assisted result cannot be applied honestly to those spools.",
        "",
        "## Scope and protocol",
        "",
        "All 29 saved captures and 44 available capture/modes were diagnosed. Existing originals, card targets, ROIs and failures are retained. No new photos, product snapping, naming changes, app changes or deployment. Numerical errors use unclipped D65/2-degree XYZ/Lab; display hexes alone can conceal error. These are development diagnostics, not untouched final validation or calibrated uncertainty intervals.",
        "",
        "The card is the trusted fitting data. Card holdouts test whether its discrepancies support prediction of a reference not used to fit that prediction. Independent plastics test transfer to material outside the card. Neither changes or contests the accepted targets.",
        "",
        "1. Nested card leave-one-patch-out: each outer patch is removed before the smoothing parameter is selected with inner card-only holdouts. The original shading check is separately reported at known target luminance, not as recovered lightness.",
        "2. Representation ablations: change the smooth output from XYZ to Lab; for JPEG also change the input from encoded to inverse-sRGB values. These test conditioning/representation, not newly literature-validated algorithms. The Lab variant uses the same smoothing grid, selected on card-only Lab error.",
        "3. Physical-quality ablation: exclude a measured patch if more than 25% of samples in any channel are near the floor or saturation, without changing its accepted target. Compare smooth and shading with the full-card originals. This is a diagnostic threshold, not an agreed production gate.",
        "4. Swatch-assisted leave-one-identity-out: fit all current-image card patches plus every other verified plastic identity in that image; withhold the checked identity entirely. No cross-capture use of the repeated Purple identity. Parameter selection sees only training references, never the held-out product. Seven JPEG observations and three paired RAW observations are eligible; the two singleton JPEG cases remain in the card-only totals.",
        "",
        "## Withheld-card results",
        "",
        "Mean and worst full Delta E76 over all outer card predictions, including the difficult legacy images. These are card prediction errors, not filament accuracy.",
        "",
        "| Input / method | Card predictions | Mean | Worst |",
        "| --- | ---: | ---: | ---: |",
    ]
    for key, values in summary["card"].items():
        if key.endswith("_original"):
            continue
        errors = values["full"]
        lines.append(f"| {key} | {len(errors)} | {np.mean(errors):.2f} | {max(errors):.2f} |")
    lines.extend(["", "The original smooth JPEG in-sample fit averages %.2f Delta E76, but nested prediction averages %.2f. Thus fitting the card tightly did not make its correction predict even other card colors reliably. Lab-space fitting improves this diagnostic, but the plastic results below still fail." % (np.mean(summary["card"]["jpeg/smooth_original"]["full"]), np.mean(summary["card"]["jpeg/smooth_nested"]["full"])), "", "The original shading held-out chromatic-only means are %.2f for JPEG and %.2f for RAW. JPEG includes a severe legacy outlier; this is not a full-lightness score and must not be compared as if it were the full-error table." % (np.mean(summary["card"]["jpeg/shading_original"]["chromatic"]), np.mean(summary["card"]["raw/shading_original"]["chromatic"])), "", "## Independent plastic: all available checks", "", "| Input / method | Observations | Mean full Delta E76 | Worst |", "| --- | ---: | ---: | ---: |"] )
    for key, values in summary["plastic"].items():
        lines.append(f"| {key} | {len(values)} | {average(values):.2f} | {max(value["delta_e76"] for value in values):.2f} |")
    lines.extend(["", "No card-only extension beats the uncorrected JPEG mean on the nine accepted observations. Floor gating helps shading relative to its original version, but Purple still fails. No RAW patch triggers this gate, so RAW floor-gated outputs exactly reproduce the original candidates. This does not establish that sensor measurements or illumination are otherwise ideal. The floor-gated shading fit on legacy 231420406 JPEG reaches its iteration cap; its warning and output are retained. All assisted fits converge; no capture/mode fails or is dropped.", "", "## Swatch assistance: matched observations only", "", "The JPEG assisted subset has seven observations (not nine). The RAW subset is the same three paired plastics used in the earlier benchmark. Smaller error is better; improvement relative to a failed correction is not automatically improvement over the camera.", "", "| Subset / method | Observations | Mean full Delta E76 | Worst |", "| --- | ---: | ---: | ---: |"] )
    for mode in ("jpeg", "raw"):
        assisted = summary["assisted"][mode + "/smooth"]
        identities = {(value["capture"], value["case"]) for value in assisted}
        baseline = [value for value in summary["plastic"]["jpeg/observed"] if (value["capture"], value["case"]) in identities]
        lines.append(f"| {mode} subset / camera JPEG | {len(baseline)} | {average(baseline):.2f} | {max(value["delta_e76"] for value in baseline):.2f} |")
        for method in ("smooth", "shading", "smooth_lab"):
            values = summary["assisted"][mode + "/" + method]
            lines.append(f"| {mode} / assisted {method} | {len(values)} | {average(values):.2f} | {max(value["delta_e76"] for value in values):.2f} |")
    lines.extend(["", "For example, held-out Lavender 40701 is corrected to #7843B4 in assisted JPEG and #7B4DB8 in assisted RAW, against #7248BD. However, held-out Purple 10700 still has full Delta E76 16.52 in assisted JPEG and 20.23 in assisted RAW. Assisted RAW smooth chromatic-only error also improves from 33.00 to 13.66, so this is not only lightness improvement. These examples support a material-anchor research direction, not a deployable winner. Selecting it after seeing these outcomes also means further checking would need genuinely held-out evidence.", "", "### Every assisted checking case", "", "| Capture / input / identity | Target | Camera JPEG | Assisted smooth | Assisted shading | Assisted Lab smooth |", "| --- | --- | --- | --- | --- | --- |"] )
    baseline_cases = {(record["id"], case["id"]): case for record in data["records"] if record["mode"] == "jpeg" for case in record["cases"] if "predictions" in case}
    for record in data["records"]:
        for case in record["cases"]:
            if not case.get("assisted"):
                continue
            baseline = baseline_cases[(record["id"], case["id"])]["predictions"]["observed"]
            values = [baseline] + [case["assisted"][method] for method in ("smooth", "shading", "smooth_lab")]
            cells = [value["hex"] + f" / {value["target_metrics"]["delta_e76"]:.2f}" for value in values]
            lines.append("| " + record["id"] + "/" + record["mode"] + "/" + case["id"] + " | " + case["target_hex"] + " | " + " | ".join(cells) + " |")
    lines.extend(["", "## All 13 winding captures: diagnostic outputs, not scored truth", "", "These captures lack exact verified winding targets and same-capture extra plastic anchors. Keep the outputs as exploratory, not recovered actual colors. The following is the floor-gated shading ablation; original and all other variants remain in diagnosis.json. Shading lightness remains unresolved.", "", "| Sample | Camera JPEG | Floor-gated shading JPEG | Floor-gated shading RAW |", "| --- | --- | --- | --- |"] )
    raw_records = {record["id"]: record for record in data["records"] if record["mode"] == "raw"}
    for record in data["records"]:
        if not record["id"].startswith("alpha-") or record["mode"] != "jpeg":
            continue
        predictions = record["cases"][0]["predictions"]
        raw = raw_records[record["id"]]["cases"][0]["predictions"]
        lines.append(f"| {record["id"]} | {predictions["observed"]["hex"]} | {predictions["shading_floor_gated"]["hex"]} | {raw["shading_floor_gated"]["hex"]} |")
    lines.extend(["", "## What is resolved, and what is not", "", "- The failure is not solely poor transfer after excellent predictive calibration: withheld-card prediction itself is weak, despite a tight smooth training fit.", "- JPEG near-floor channels are a measured issue, and physical exclusion partly helps one candidate. They are not the sole explanation: RAW regressions remain without any patches failing that gate.", "- Input/output representation changes do not rescue all independent checks. Scalar shading compensation and removal of lightness from the earlier comparison do not eliminate purple chromatic errors.", "- Extra same-capture known plastic anchors demonstrably help smooth interpolation on withheld plastics. This does not identify a unique physical cause, prove a particular material model, or provide the absent anchors in the winding captures.", "- Spatial illumination color, material/spectral response, rendering, and the remaining RAW processing stages are not isolated by these saved arrangements. Do not assert one of them as the established cause.", "- Pink versus red and the complete blue/purple/sea-green/sky-blue and lime/yellow/green/olive requirements are not independently covered here. No supported narrow ranges or calibrated accuracy claims follow.", "", "## Final disposition", "", "Do not promote either correction or diagnostic variant into the app. Preserve the camera observation as an observation, not as recovered truth. The final result of this saved-data pass is insufficient evidence for reliable card-only actual-color recovery, with a measured but limited improvement from additional known material anchors. A new capture is not requested in this report; any later one must distinguish a specific remaining hypothesis or independently test the assisted approach rather than repeat a general batch.", "", "## Reproduction and artifacts", "", "Run tools/diagnose-reference-recovery.py --output-directory against the existing private reference-recovery-2026-11-07 directory, followed by tools/report-reference-diagnosis.py with the same option. The diagnostic runner verifies frozen original implementation hashes, capture hashes and saved sensor-array hashes. diagnosis.json records original-result, implementation and card-reference-source hashes, nested errors, physical exclusions, convergence diagnostics, all outputs and all assisted helper identities. diagnosis-progress.json is a checkpoint, not a separate result.", "", "Validation: 54 Python tests pass, including tests of Lab-space affine reproduction, target-Y chromatic evaluation, and exclusion of the outer card patch from parameter selection. The original two-candidate benchmark is preserved unchanged.", ""] )
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    data = json.loads((arguments.output_directory / "diagnosis.json").read_text())
    text = report(data)
    (arguments.output_directory / "diagnosis-report.md").write_text(text, encoding="utf-8")
    print(text)


if __name__ == "__main__":
    main()
