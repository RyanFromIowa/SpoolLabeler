import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import time
import urllib.error
import urllib.request


specification = importlib.util.spec_from_file_location("gemma_card", Path(__file__).with_name("probe-gemma-card-images.py"))
gemma = importlib.util.module_from_spec(specification)
specification.loader.exec_module(gemma)


def make_payload(jpeg, raw, references):
    payload = gemma.make_payload(jpeg, "image/png", "jpeg", references)
    raw_payload = gemma.make_payload(raw, "image/png", "raw", references)
    content = payload["messages"][0]["content"]
    content[0]["text"] += "\n\nTwo views of the SAME spool and capture are supplied. Image 1 is the camera JPEG view described above. Image 2 is the RAW-derived view described below. Consider both together and return ONE estimate of the wound filament color, not separate estimates or an automatic average. Differences between the views are evidence of processing uncertainty, not independent photographs.\n" + raw_payload["messages"][0]["content"][0]["text"].split("Image processing: ", 1)[1].split("\n\nTrusted reference card values:", 1)[0]
    content.extend([{"type": "text", "text": "Image 2: RAW-derived view of the same capture."}, raw_payload["messages"][0]["content"][1]])
    return payload


def run(source, output):
    output.mkdir(parents=True, exist_ok=True)
    if (output / "results.json").exists():
        raise ValueError("Refusing to overwrite a completed or partial run")
    frozen = json.loads((source / "frozen-inputs.json").read_text())
    if frozen["implementation_sha256"] != gemma.sha256(gemma.__file__):
        raise ValueError("Original single-image implementation changed")
    manifest = {"source_frozen_sha256": gemma.sha256(source / "frozen-inputs.json"), "paired_implementation_sha256": gemma.sha256(__file__), "references": frozen["references"], "image_order": ["jpeg", "raw_render"], "model": gemma.MODEL, "endpoint": gemma.ENDPOINT, "protocol": "One request with both views per capture. No expected spool labels, numerical targets, or prior predictions. No system override, retries, or prompt repair.", "records": frozen["records"]}
    gemma.recovery.write_json(output / "frozen-inputs.json", manifest)
    results = {"frozen_sha256": gemma.sha256(output / "frozen-inputs.json"), "cases": []}
    opener = urllib.request.build_opener(gemma.NoRedirect())
    headers = {"Content-Type": "application/json", "anthropic-version": "2023-06-01"}
    if os.environ.get("SPOOL_LABELER_LOCAL_LLM_KEY"):
        headers["x-api-key"] = os.environ["SPOOL_LABELER_LOCAL_LLM_KEY"]
    for capture in frozen["records"]:
        images = []
        for key in ("jpeg_view", "raw_render"):
            if gemma.sha256(capture[key]) != capture[key + "_sha256"]:
                raise ValueError("Frozen image changed")
            images.append(Path(capture[key]).read_bytes())
        payload = make_payload(*images, frozen["references"])
        encoded = json.dumps(payload).encode("utf-8")
        for block in payload["messages"][0]["content"]:
            if block["type"] == "image":
                block["source"]["data"] = "[bytes identified by ordered image_sha256]"
        case = {"id": capture["id"], "mode": "paired", "image_sha256": [capture["jpeg_view_sha256"], capture["raw_render_sha256"]], "request_sha256": hashlib.sha256(encoded).hexdigest(), "request_without_image_data": payload}
        started = time.monotonic()
        print("Requesting", capture["id"], "both views", flush=True)
        try:
            request = urllib.request.Request(gemma.ENDPOINT, encoded, headers, method="POST")
            with opener.open(request, timeout=240) as response:
                case["http_status"] = response.status
                body = response.read(262145)
            if len(body) > 262144:
                raise ValueError("Oversized response")
            case["response"] = json.loads(body)
            case["text"] = "".join(block.get("text", "") for block in case["response"].get("content", []) if block.get("type") == "text")
            if case["response"].get("model") != gemma.MODEL or case["response"].get("stop_reason") != "end_turn":
                case["validation_error"] = "Unexpected model identity or incomplete reply"
            else:
                try:
                    case["result"] = gemma.validate_reply(case["text"])
                except (ValueError, TypeError, KeyError) as error:
                    case["validation_error"] = str(error)
            print(json.dumps(case.get("result", {"validation_error": case.get("validation_error")})), flush=True)
        except urllib.error.HTTPError as error:
            case.update(http_status=error.code, error_body=error.read(262144).decode("utf-8", errors="replace"))
        except (urllib.error.URLError, TimeoutError, ValueError) as error:
            case["error"] = str(error)
        case["elapsed_seconds"] = time.monotonic() - started
        results["cases"].append(case)
        gemma.recovery.write_json(output / "results.json", results)
        if "response" not in case:
            print("Stopped on transport failure; no fallback", flush=True)
            break


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-directory", type=Path, required=True)
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    run(arguments.source_directory, arguments.output_directory)


if __name__ == "__main__":
    main()
