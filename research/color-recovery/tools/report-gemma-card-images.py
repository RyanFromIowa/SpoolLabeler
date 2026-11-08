import argparse
import hashlib
from html import escape
import json
from pathlib import Path


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def expected_reference(label):
    return {"color_name": label, "color_hex": None, "source": "saved_spool_label", "hex_status": "No independently verified numerical target for this spool"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output-directory", type=Path, required=True)
    parser.add_argument("--label-references", type=Path, required=True)
    arguments = parser.parse_args()
    output = arguments.output_directory
    frozen = json.loads((output / "frozen-inputs.json").read_text())
    results = json.loads((output / "results.json").read_text())
    labels = json.loads(arguments.label_references.read_text())
    expected = {f"alpha-{label['number']:03d}": expected_reference(label["label"]) for label in labels}
    if len(expected) != 13 or len(labels) != 13 or set(expected) != {capture["id"] for capture in frozen["records"]}:
        raise ValueError("Expected one saved label reference per spool")
    if sha256(output / "frozen-inputs.json") != results["frozen_sha256"]:
        raise ValueError("Frozen inputs changed")
    if sha256(Path(__file__).with_name("probe-gemma-card-images.py")) != frozen["implementation_sha256"]:
        raise ValueError("Probe implementation changed")
    cases = {(case["id"], case["mode"]): case for case in results["cases"]}
    if len(cases) != 26 or len(results["cases"]) != 26:
        raise ValueError("Expected all 13 paired cases without duplicates")
    clean = {"model": frozen["model"], "target": "The filament wound on the main spool, not its plastic body or other objects", "certainty_note": "Qualitative model self-assessment, not a calibrated probability or measured color accuracy", "raw_note": "RAW-derived sRGB PNG render, not native DNG input. See frozen-inputs.json for exact processing.", "samples": []}
    rows = []
    clean["expected_reference_sha256"] = sha256(arguments.label_references)
    clean["expected_reference_note"] = "Expected labels added only to this comparison after inference; not sent to Gemma. Unknown target hexes remain null. Separate swatch catalog hexes are not assumed to identify these spools."
    markdown = ["# Gemma card-reference image experiment: November 7, 2026", "", "## Protocol", "", "The user requested card reference values, an image, and JSON containing color hex, certainty, names and uses, explicitly targeting the main spool. All 13 saved JPEG/DNG pairs were tested with one independent request for each view. The prompt targets the wound filament, excluding spool flanges/core, hanging tags and the card itself. It includes all 18 trusted CIELAB reference values and their card layout. No measured patch values, previous corrections, expected spool colors, product identities or earlier replies are supplied.", "", "JPEG views apply EXIF orientation and embedded ICC conversion to sRGB. DNG views use LibRaw/rawpy AHD demosaic, as-shot WB and camera-to-linear-sRGB conversion, no automatic brightening, explicit sRGB encoding, and metadata orientation. Both are resized to longest side 1600 and sent as lossless PNG. Thus RAW here means a specified RAW rendering, not direct sensor-data interpretation. This is not the earlier manually GainMap-corrected sensor-array pipeline, and complete DNG opcode processing is not newly established.", "", "The model is google/gemma-4-26b-a4b at the existing local endpoint. Its system prompt remains user-controlled and was not overridden. Each request contains the same task/reference/schema text, an accurate mode-specific processing description, and one picture. Temperature 0, max_tokens 512. No retries, prompt repair or catalog snapping. Responses and any validation failures are retained.", "", "## Outputs", "", "Certainty is the model self-report, not an experimentally supported confidence interval. Names and hexes do not prove the model executed a numerical card calibration. These spool windings have no exact independent numerical targets, so this experiment cannot establish which rendering is more accurate or that actual-color recovery is solved.", "", "Expected spool labels are included below and in the exported JSON only after inference. These 13 label references contain no verified spool hex values; expected color_hex therefore remains null. Do not substitute a generic color or an independently photographed swatch catalog value as spool truth.", "", "| Sample | Expected label / hex status | JPEG hex / names / certainty | RAW-render hex / names / certainty |", "| --- | --- | --- | --- |"]
    for capture in frozen["records"]:
        entry = {"sample": capture["id"], "expected": expected[capture["id"]]}
        cells = []
        chart_cells = []
        for mode in ("jpeg", "raw"):
            case = cases[(capture["id"], mode)]
            key = "jpeg" if mode == "jpeg" else "raw_render"
            if "result" not in case:
                entry[key] = {"error": case.get("validation_error", case.get("error", "No validated JSON reply")), "raw_text": case.get("text", "")}
                cells.append("INVALID: " + entry[key]["error"])
                chart_cells.append("<div>Invalid JSON; see retained reply</div>")
                continue
            result = case["result"]
            entry[key] = result
            cells.append(str(result["color_hex"]) + " / " + ", ".join(result["color_names"]) + " / " + result["color_certainty"]["level"])
            color = result["color_hex"]
            if color is not None and (len(color) != 7 or any(character not in "0123456789abcdefABCDEF" for character in color[1:]) or not color.startswith("#")):
                raise ValueError("Unsafe color value")
            detail = escape(result["color_certainty"]["reason"] + " Uses: " + "; ".join(result["color_uses"]))
            swatch = '<span class="swatch" style="background:' + (color or "var(--secondary)") + '" aria-hidden="true"></span>'
            chart_cells.append('<div class="estimate">' + swatch + '<div><div class="hex">' + escape(color or "Insufficient evidence") + "</div><div>" + escape(", ".join(result["color_names"])) + "</div><details><summary>" + escape(result["color_certainty"]["level"]) + " certainty</summary><div>" + detail + "</div></details></div></div>")
        clean["samples"].append(entry)
        markdown.append("| " + capture["id"] + " | " + entry["expected"]["color_name"] + " / unverified hex | " + " | ".join(cells) + " |")
        rows.append('<div class="sample"><div class="identifier">' + escape(capture["id"].replace("alpha-", "")) + '</div><div class="expected">' + escape(entry["expected"]["color_name"]) + "</div>" + "".join(chart_cells) + "</div>")
    valid = sum("result" in case for case in results["cases"])
    markdown.extend(["", f"Validated JSON replies: {valid}/26. All raw requests, image/request hashes, processing metadata and responses remain in the private output directory. spool-colors.json contains the requested output fields for each pair; color-comparison.html displays the estimates without treating agreement as accuracy.", "", "## Reproduction", "", "Run tools/probe-gemma-card-images.py prepare with the original frozen-benchmark.json and a new --output-directory, then run with that directory. Run tools/report-gemma-card-images.py with the same directory and --label-references pointing to the saved label-references.json. This adds expected colors after inference only. Preparation refuses to overwrite inputs after inference. The model server system prompt is not captured by the client, so reproducing that configuration requires the user's server settings.", "", "No app changes, deployment, new photographs, or numerical accuracy claim. The Python tests pass; request/schema tests check the request target, reference values, JSON schema, and insufficient-evidence handling.", ""])
    (output / "spool-colors.json").write_text(json.dumps(clean, indent=2) + "\n", encoding="utf-8")
    (output / "report.md").write_text("\n".join(markdown), encoding="utf-8")
    html = """<!doctype html><html><head><meta charset="utf-8"><style>
:root{font-family:var(--font-sans)}body{margin:0;color:var(--foreground)}.columns,.sample{display:grid;grid-template-columns:36px minmax(100px,.8fr) minmax(0,1fr) minmax(0,1fr);gap:16px}.columns{font-weight:500;padding-bottom:12px}.sample{padding:12px 0;border-top:1px solid var(--border)}.estimate{display:flex;gap:12px;min-width:0}.estimate>div{min-width:0;overflow-wrap:anywhere}.swatch{display:block;flex:0 0 40px;height:54px}.hex{font-family:var(--font-mono)}summary{color:var(--muted-foreground)}details>div{margin-top:6px}footer{margin-top:12px;color:var(--muted-foreground)}@media(max-width:480px){.columns,.sample{gap:8px;grid-template-columns:30px minmax(0,1fr)}.expected{grid-column:2}.estimate{display:block}.swatch{height:32px;width:100%;margin-bottom:6px}}
</style></head><body><main id="gemma-paired-colors" aria-label="Gemma estimates of wound filament color for 13 JPEG and RAW-render pairs"><div class="columns"><div>ID</div><div>Expected label</div><div>JPEG view</div><div>RAW-derived view</div></div>""" + "".join(rows) + "<footer>Expected names are saved spool labels; target hexes are unverified. Model-estimated colors. Certainty is self-reported, not calibrated accuracy. RAW means a viewable DNG rendering.</footer></main></body></html>"
    (output / "color-comparison.html").write_text(html, encoding="utf-8")
    print("Reported", valid, "validated replies out of 26")


if __name__ == "__main__":
    main()
