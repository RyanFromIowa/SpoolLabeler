import argparse
import importlib.util
import json
import os
from pathlib import Path
import urllib.error
import urllib.parse
import urllib.request

import numpy as np

spec = importlib.util.spec_from_file_location("paired", Path(__file__).with_name("compare-paired-swatches.py"))
paired = importlib.util.module_from_spec(spec)
spec.loader.exec_module(paired)

BASE_NAMES = {"black", "white", "gray", "red", "orange", "yellow", "green", "blue", "purple", "pink", "brown"}
NAMES = BASE_NAMES | {modifier + " " + name for modifier in ("light", "dark") for name in BASE_NAMES - {"black", "white"}} | {"olive green", "sky blue"}
SYSTEM = """Describe filament colors using ordinary familiar words, not creative or catalog names.
Input contains numeric-only color estimates, not photographs or product identities.
CIELAB uses the stated reference convention; hex is a clipped sRGB display approximation.
Processed JPEG and card-corrected estimates can disagree. No estimate is certified truth.
Do not assume the corrected estimate is always right or invent spectral information.
If plausible estimates imply different basic families, return uncertain with alternatives.
Return exactly one JSON object, without Markdown or extra keys:
{"status":"named" or "uncertain","name":approved name or null,"alternatives":[],"uses":[]}.
For named: name is approved, alternatives is empty, uses has 2 or 3 short familiar color associations.
For uncertain: name is null, alternatives has 2 or 3 distinct approved names, uses is empty.
Approved names: """ + ", ".join(sorted(NAMES))


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, file_pointer, code, message, headers, new_url):
        return None


def validate_response(body):
    if not isinstance(body, dict) or body.get("stop_reason") != "end_turn":
        raise ValueError("Incomplete model response")
    blocks = body.get("content")
    if not isinstance(blocks, list) or not blocks or any(not isinstance(block, dict) or block.get("type") != "text" or not isinstance(block.get("text"), str) for block in blocks):
        raise ValueError("Expected text-only content")
    result = json.loads("".join(block["text"] for block in blocks))
    if not isinstance(result, dict) or set(result) != {"status", "name", "alternatives", "uses"}:
        raise ValueError("Unexpected response fields")
    name, alternatives, uses = result["name"], result["alternatives"], result["uses"]
    if not isinstance(alternatives, list) or any(not isinstance(value, str) or value not in NAMES for value in alternatives) or len(set(alternatives)) != len(alternatives):
        raise ValueError("Invalid alternatives")
    if not isinstance(uses, list) or any(not isinstance(value, str) or not value.strip() or len(value) > 80 or any(ord(character) < 32 for character in value) for value in uses) or len(set(uses)) != len(uses):
        raise ValueError("Invalid associations")
    if result["status"] == "named":
        if not isinstance(name, str) or name not in NAMES or alternatives or not 2 <= len(uses) <= 3:
            raise ValueError("Invalid named result")
    elif result["status"] == "uncertain":
        if name is not None or uses or not 2 <= len(alternatives) <= 3:
            raise ValueError("Invalid uncertain result")
    else:
        raise ValueError("Unknown naming status")
    return result


def estimate(label, lab):
    values = np.asarray(lab, dtype=float)
    if values.shape != (3,) or not np.isfinite(values).all() or not 0 <= values[0] <= 100:
        raise ValueError("Expected finite CIELAB with bounded lightness")
    rgb = paired.card.lab_to_linear(values[None])[0]
    display = np.clip(rgb, 0, 1)
    encoded = np.where(display <= .0031308, display * 12.92, 1.055 * display ** (1 / 2.4) - .055)
    hex_color = "#" + "".join(format(int(channel), "02X") for channel in np.round(encoded * 255))
    return {"method": label, "lab": np.round(values, 3).tolist(), "display_hex": hex_color, "display_clipped": bool(np.any(rgb < -.00001) or np.any(rgb > 1.00001))}


def name_color(endpoint, model, estimates, quality, attempts=2):
    parsed = urllib.parse.urlsplit(endpoint)
    if parsed.scheme not in ("http", "https") or not parsed.hostname or parsed.username or parsed.password or parsed.query or parsed.fragment or parsed.path not in ("", "/"):
        raise ValueError("Expected a server origin without credentials or path")
    if not isinstance(model, str) or not model or not 1 <= attempts <= 2 or not estimates:
        raise ValueError("Model and one or two attempts required")
    clean = [estimate(entry["method"], entry["lab"]) for entry in estimates]
    data = {"reference": "CIELAB D65 / 2 degree; convention assumed for measured card, not verified", "estimates": clean, "quality": quality}
    content = SYSTEM + "\nInput data:\n" + json.dumps(data)
    messages = [{"role": "user", "content": content}]
    headers = {"Content-Type": "application/json", "anthropic-version": "2023-06-01"}
    key = os.environ.get("SPOOL_LABELER_LOCAL_LLM_KEY")
    if key:
        headers["x-api-key"] = key
    opener = urllib.request.build_opener(NoRedirect)
    failures = []
    for attempt in range(attempts):
        payload = {"model": model, "max_tokens": 768, "temperature": 0, "system": SYSTEM, "messages": messages}
        request = urllib.request.Request(endpoint.rstrip("/") + "/v1/messages", json.dumps(payload).encode("utf-8"), headers, method="POST")
        with opener.open(request, timeout=90) as response:
            encoded = response.read(65537)
        if len(encoded) > 65536:
            raise ValueError("Oversized response")
        body = json.loads(encoded)
        try:
            validated = validate_response(body)
            return {"result": validated, "attempts": attempt + 1, "validation_failures": failures}
        except (ValueError, TypeError, KeyError) as error:
            failures.append(type(error).__name__ + ": " + str(error))
            messages.append({"role": "user", "content": "The last response failed validation. Return only the exact required JSON structure and approved names. Do not include Markdown."})
    return {"result": None, "attempts": attempts, "validation_failures": failures}


def main():
    parser = argparse.ArgumentParser(description="Local numeric-only naming spike. No app integration, images, catalog identities, or automatic printing.")
    parser.add_argument("--endpoint", required=True)
    parser.add_argument("--model", required=True)
    parser.add_argument("--benchmark", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    arguments = parser.parse_args()
    benchmark = json.loads(arguments.benchmark.read_text(encoding="utf-8"))
    models = benchmark["models"]
    baseline = models["jpeg_linear"]["swatches"]
    cases = []
    for index, entry in enumerate(baseline):
        estimates = [estimate("processed_jpeg_uncorrected", entry["uncorrected_lab"])]
        for model in ("jpeg_linear", "jpeg_root_prior", "raw_linear"):
            candidate = models[model]["swatches"][index]
            if candidate["id"] != entry["id"] or candidate["material"] != entry["material"]:
                raise ValueError("Benchmark swatch correspondence mismatch")
            estimates.append(estimate(model, candidate["corrected_lab"]))
        cases.append(("sample_" + str(index + 1), estimates, "Approximate. Card correction is imperfect. Candidates are development estimates, not calibrated truth."))
    for label, rgb in [("control_red", [1, 0, 0]), ("control_gray", [.5, .5, .5])]:
        lab = paired.card.linear_to_lab(paired.card.linearize(np.array([rgb])))[0]
        cases.append((label, [estimate("synthetic_srgb_control", lab)], "Synthetic control with exact sRGB, not a camera measurement."))
    result = {"endpoint": arguments.endpoint, "model": arguments.model, "caution": "Blind to product identity; results are development diagnostics, not independent accuracy validation. No output changes measurements or prints labels.", "cases": []}
    for label, estimates, quality in cases:
        response = name_color(arguments.endpoint, arguments.model, estimates, quality)
        result["cases"].append({"case": label, "input": estimates, **response})
        print(label, json.dumps(response), flush=True)
    arguments.output.parent.mkdir(parents=True, exist_ok=True)
    arguments.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
