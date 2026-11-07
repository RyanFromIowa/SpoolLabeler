import argparse
import base64
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import time
import urllib.error
import urllib.request

import numpy as np
from PIL import Image


specification = importlib.util.spec_from_file_location("image_recovery", Path(__file__).with_name("run-reference-recovery.py"))
recovery = importlib.util.module_from_spec(specification)
specification.loader.exec_module(recovery)
MODEL = "google/gemma-4-26b-a4b"
ENDPOINT = "http://192.168.68.40:1234/v1/messages"
TASK = """Your target is the color of the filament wound on the main large spool. Estimate that filament color using the supplied trusted card reference colors to assess the photograph. Ignore the spool plastic body, flanges, core, hanging sample tags, shelves, and calibration card when choosing the target color. The card is the reference, not the subject. Do not choose a color from printed product or color names. Do not merely describe how one could calibrate the image. Do not claim to have executed pixel measurements or a calibration algorithm if you have not.
Return only one JSON object, with these exact four keys:
{
  "color_hex": "#RRGGBB or null if insufficient evidence",
  "color_certainty": {"level": "low, medium, or high", "reason": "one short explanation of uncertainty"},
  "color_names": ["ordinary descriptive color names, including useful shade distinctions"],
  "color_uses": ["two or three familiar objects or design uses associated with this color"]
}
color_hex must be an estimated sRGB display color, not a catalog lookup. Certainty is your qualitative self-assessment, not a calibrated probability or accuracy guarantee. If evidence is insufficient use null for color_hex, low certainty, and describe plausible names without inventing numerical confidence. No Markdown, commentary, or extra keys."""


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def reference_data():
    names, values = recovery.card.read_references()
    return {"card": "DGK DKC-Pro, 18 patches", "color_convention": "Accepted working CIELAB D65 / 2-degree values, not sRGB channel values", "layout": "Canonical landscape card: row 1 is neutral white-to-black, row 2 red/yellow/green/cyan/blue/magenta, row 3 the six CIE TSC patches. The card may be rotated in the photograph. Match patches by this layout, not an assumed different chart model.", "patches": [{"row": index // 6 + 1, "column": index % 6 + 1, "name": name, "lab": lab.tolist()} for index, (name, lab) in enumerate(zip(names, values))]}


def make_payload(image, media_type, mode, references):
    description = {"jpeg": "Camera JPEG decoded with EXIF orientation and embedded ICC profile converted to sRGB, resized to longest side 1600, and stored losslessly as PNG for transmission. This remains the camera-rendered JPEG view; no card correction applied before this request.", "raw": "DNG rendered for viewing through LibRaw/rawpy: AHD demosaic, as-shot white balance, camera color transform to linear sRGB, automatic brightening off, then explicit sRGB encoding and resize to longest side 1600. This is a RAW-derived viewable image, not native DNG sensor data and not a prior card correction."}[mode]
    text = TASK + "\n\nImage processing: " + description + "\n\nTrusted reference card values:\n" + json.dumps(references, separators=(",", ":"))
    return {"model": MODEL, "max_tokens": 512, "temperature": 0, "messages": [{"role": "user", "content": [{"type": "text", "text": text}, {"type": "image", "source": {"type": "base64", "media_type": media_type, "data": base64.b64encode(image).decode("ascii")}}]}]}


def validate_reply(text):
    cleaned = text.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```(?:json)?\s*", "", cleaned)
        cleaned = re.sub(r"\s*```$", "", cleaned)
    value = json.loads(cleaned)
    if not isinstance(value, dict) or set(value) != {"color_hex", "color_certainty", "color_names", "color_uses"}:
        raise ValueError("Expected the four requested JSON keys")
    if value["color_hex"] is not None and (not isinstance(value["color_hex"], str) or not re.fullmatch(r"#[0-9a-fA-F]{6}", value["color_hex"])):
        raise ValueError("Invalid sRGB hex")
    certainty = value["color_certainty"]
    if not isinstance(certainty, dict) or set(certainty) != {"level", "reason"} or certainty["level"] not in ("low", "medium", "high") or not isinstance(certainty["reason"], str) or not certainty["reason"].strip():
        raise ValueError("Invalid qualitative certainty")
    if value["color_hex"] is None and certainty["level"] != "low":
        raise ValueError("Insufficient evidence must have low certainty")
    for key in ("color_names", "color_uses"):
        if not isinstance(value[key], list) or not value[key] or any(not isinstance(item, str) or not item.strip() for item in value[key]):
            raise ValueError("Expected nonempty string lists")
    if not 2 <= len(value["color_uses"]) <= 3:
        raise ValueError("Expected two or three color uses")
    return value


def prepare(manifest, output):
    import rawpy
    if (output / "results.json").exists():
        raise ValueError("Do not overwrite inputs after inference")
    output.mkdir(parents=True, exist_ok=True)
    references = reference_data()
    records = []
    for capture in manifest["records"][:13]:
        if not capture["id"].startswith("alpha-"):
            raise ValueError("Expected the saved alpha captures")
        for mode in ("jpeg", "raw"):
            if sha256(capture[mode]) != capture[mode + "_sha256"]:
                raise ValueError("Original bytes changed")
        jpeg_destination = output / (capture["id"] + "-jpeg-view.png")
        jpeg_pixels = recovery.audit.read_jpeg(Path(capture["jpeg"]))
        Image.fromarray(np.floor(jpeg_pixels * 255 + .5).astype("uint8")).save(jpeg_destination)
        destination = output / (capture["id"] + "-raw-render.png")
        print("Rendering", capture["id"], flush=True)
        with rawpy.imread(capture["raw"]) as raw:
            linear = raw.postprocess(demosaic_algorithm=rawpy.DemosaicAlgorithm.AHD, use_camera_wb=True, use_auto_wb=False, output_color=rawpy.ColorSpace.sRGB, output_bps=16, no_auto_bright=True, gamma=(1, 1), bright=1.0).astype(float) / 65535
            metadata = {"camera_whitebalance": list(raw.camera_whitebalance), "orientation_flip": int(raw.sizes.flip), "libraw_version": list(rawpy.libraw_version), "rawpy_version": rawpy.__version__, "rendering": "LibRaw postprocess; not the earlier fractional-black/GainMap sensor-array pipeline; full DNG opcode execution not independently verified"}
        encoded = np.where(linear <= .0031308, 12.92 * linear, 1.055 * linear ** (1 / 2.4) - .055)
        image = Image.fromarray(np.floor(np.clip(encoded, 0, 1) * 255 + .5).astype("uint8"))
        image.thumbnail((1600, 1600), Image.Resampling.LANCZOS)
        image.save(destination)
        records.append({"id": capture["id"], "jpeg": capture["jpeg"], "jpeg_sha256": capture["jpeg_sha256"], "jpeg_view": str(jpeg_destination), "jpeg_view_sha256": sha256(jpeg_destination), "raw": capture["raw"], "raw_sha256": capture["raw_sha256"], "raw_render": str(destination), "raw_render_sha256": sha256(destination), "render_size": list(image.size), "raw_processing": metadata})
    frozen = {"implementation_sha256": sha256(__file__), "reference_source_sha256": sha256(Path(__file__).resolve().parents[1] / "app/src/main/java/com/spoollabeler/measurement/DkcProReference.kt"), "references": references, "task": TASK, "endpoint": ENDPOINT, "model": MODEL, "records": records, "protocol": "Paired independent JPEG/RAW-derived requests. Current-image card target values only; no measured RGB, labels, expected colors, catalog targets, prior predictions, or previous responses. Server system prompt remains user-controlled and is not overridden. No retry or prompt repair."}
    recovery.write_json(output / "frozen-inputs.json", frozen)


def run(output):
    frozen = json.loads((output / "frozen-inputs.json").read_text())
    if frozen["implementation_sha256"] != sha256(__file__):
        raise ValueError("Implementation changed after freeze")
    results = {"frozen_sha256": sha256(output / "frozen-inputs.json"), "cases": []}
    opener = urllib.request.build_opener(NoRedirect())
    headers = {"Content-Type": "application/json", "anthropic-version": "2023-06-01"}
    if os.environ.get("SPOOL_LABELER_LOCAL_LLM_KEY"):
        headers["x-api-key"] = os.environ["SPOOL_LABELER_LOCAL_LLM_KEY"]
    for capture in frozen["records"]:
        for mode in ("jpeg", "raw"):
            path = capture["jpeg_view"] if mode == "jpeg" else capture["raw_render"]
            expected = capture["jpeg_view_sha256"] if mode == "jpeg" else capture["raw_render_sha256"]
            if sha256(path) != expected:
                raise ValueError("Frozen input image changed")
            image = Path(path).read_bytes()
            payload = make_payload(image, "image/png", mode, frozen["references"])
            encoded = json.dumps(payload).encode("utf-8")
            payload["messages"][0]["content"][1]["source"]["data"] = "[bytes identified by image_sha256]"
            case = {"id": capture["id"], "mode": mode, "image_sha256": expected, "request_sha256": hashlib.sha256(encoded).hexdigest(), "request_without_image_data": payload}
            started = time.monotonic()
            print("Requesting", capture["id"], mode, flush=True)
            try:
                request = urllib.request.Request(ENDPOINT, encoded, headers, method="POST")
                with opener.open(request, timeout=180) as response:
                    case["http_status"] = response.status
                    body = response.read(262145)
                if len(body) > 262144:
                    raise ValueError("Oversized model response")
                case["response"] = json.loads(body)
                case["text"] = "".join(block.get("text", "") for block in case["response"].get("content", []) if block.get("type") == "text")
                if case["response"].get("model") != MODEL or case["response"].get("stop_reason") != "end_turn":
                    case["validation_error"] = "Unexpected model identity or incomplete reply"
                else:
                    try:
                        case["result"] = validate_reply(case["text"])
                    except (ValueError, TypeError, KeyError) as error:
                        case["validation_error"] = str(error)
                print(json.dumps(case.get("result", {"validation_error": case.get("validation_error")})), flush=True)
            except urllib.error.HTTPError as error:
                case.update(http_status=error.code, error_body=error.read(262144).decode("utf-8", errors="replace"))
            except (urllib.error.URLError, TimeoutError, ValueError) as error:
                case["error"] = str(error)
            case["elapsed_seconds"] = time.monotonic() - started
            results["cases"].append(case)
            recovery.write_json(output / "results.json", results)
            if "response" not in case:
                print("Stopped on transport failure; no fallback prompt or model", flush=True)
                return


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, file_pointer, code, message, headers, new_url):
        return None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=("prepare", "run"))
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    if arguments.command == "prepare":
        if arguments.manifest is None:
            parser.error("prepare requires --manifest")
        prepare(json.loads(arguments.manifest.read_text()), arguments.output_directory)
    else:
        run(arguments.output_directory)


if __name__ == "__main__":
    main()
