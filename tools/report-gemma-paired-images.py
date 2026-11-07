import argparse
from html import escape
import json
from pathlib import Path


def report(source, output):
    baseline = json.loads((source / "spool-colors.json").read_text())
    results = json.loads((output / "results.json").read_text())
    cases = {case["id"]: case for case in results["cases"]}
    identifiers = {sample["sample"] for sample in baseline["samples"]}
    if len(cases) != len(results["cases"]) or set(cases) != identifiers:
        raise ValueError("Expected exactly one paired reply per baseline sample")
    clean = {"model": baseline["model"], "target": baseline["target"], "certainty_note": baseline["certainty_note"], "raw_note": baseline["raw_note"], "protocol": "Both saved views in one request, JPEG first. Expected labels and single-image predictions added after inference only.", "samples": []}
    markdown = ["# Gemma with JPEG and RAW-derived views together", "", "November 7, 2026. All 13 saved spool captures tested using two images in one fresh request per spool. Same 18 trusted card CIELAB references, wound-filament target, four-field JSON, model, temperature 0 and max_tokens 512 as the single-view experiment. JPEG first, RAW-derived PNG second; these are two processing views of one capture, not independent photographs. Neither image was card-corrected beforehand. No expected spool labels, target hexes, prior predictions or client system prompt supplied. Server system prompt remains user-controlled and is not captured by the client. No retry or prompt repair.", "", "Expected references below are the saved spool labels, not verified numerical targets. All expected hex values remain null. Model certainty is self-reported, not measured accuracy. Color uses, complete names, reasons, requests and raw replies are retained privately.", "", "| Sample | Expected spool | JPEG alone | RAW-derived alone | Both together |", "| --- | --- | --- | --- | --- |"]
    rows = []
    for sample in baseline["samples"]:
        case = cases[sample["sample"]]
        if case.get("http_status") != 200 or "result" not in case:
            raise ValueError("Missing valid paired response: " + sample["sample"])
        entry = {**sample, "paired": case["result"]}
        clean["samples"].append(entry)
        cells = []
        visual = []
        for key in ("jpeg", "raw_render", "paired"):
            result = entry[key]
            cells.append(str(result["color_hex"]) + " / " + ", ".join(result["color_names"]) + " / " + result["color_certainty"]["level"])
            color = result["color_hex"]
            visual.append('<td><span class="chip" style="background:' + (color or "var(--secondary)") + '"></span><code>' + escape(color or "null") + '</code><div>' + escape(result["color_names"][0]) + '</div><small>' + escape(result["color_certainty"]["level"]) + '</small></td>')
        markdown.append("| " + entry["sample"] + " | " + entry["expected"]["color_name"] + " | " + " | ".join(cells) + " |")
        rows.append('<tr><td><small>' + escape(entry["sample"]) + '</small><div>' + escape(entry["expected"]["color_name"]) + '</div></td>' + "".join(visual) + '</tr>')
    markdown.extend(["", "13/13 replies validated, HTTP 200, expected model and end_turn. A single deterministic run with fixed image order does not establish robustness or numerical recovery accuracy. No app changes, deployment or new photos.", "", "## Reproduction", "", "Run tools/probe-gemma-paired-images.py --source-directory <previous-single-view-directory> --output-directory <new-private-directory>, then tools/report-gemma-paired-images.py with the same arguments. Probe refuses to overwrite an existing run. Keep the server model/system settings unchanged for a controlled comparison; exact previous server system settings are not available to this client.", ""])
    (output / "spool-colors.json").write_text(json.dumps(clean, indent=2) + "\n", encoding="utf-8")
    (output / "report.md").write_text("\n".join(markdown), encoding="utf-8")
    html = '<!doctype html><html><head><meta charset="utf-8"><style>body{margin:0;font-family:var(--font-sans);color:var(--foreground)}table{width:100%;table-layout:fixed;border-collapse:collapse}td,th{text-align:left;vertical-align:top;padding:8px 4px;border-bottom:1px solid var(--border);overflow-wrap:anywhere}th{font-weight:500}.chip{display:block;height:25px;width:100%;margin-bottom:4px;border-radius:3px}small,footer{color:var(--muted-foreground)}small{display:block}footer{margin-top:12px}code{font-family:var(--font-mono)}</style></head><body><main id="gemma-both-views"><table aria-label="Expected spool labels compared with single and combined image estimates"><thead><tr><th>Expected spool</th><th>JPEG alone</th><th>RAW alone</th><th>Both together</th></tr></thead><tbody>' + "".join(rows) + '</tbody></table><footer>Expected hexes unverified. Certainty is model self-rating. RAW is a rendered DNG.</footer></main></body></html>'
    (output / "color-comparison.html").write_text(html, encoding="utf-8")
    print("Reported", len(clean["samples"]), "paired replies")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-directory", type=Path, required=True)
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    report(arguments.source_directory, arguments.output_directory)


if __name__ == "__main__":
    main()
