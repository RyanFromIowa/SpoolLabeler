import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import time
import urllib.error
import urllib.request


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, file_pointer, code, message, headers, new_url):
        return None


def main():
    parser = argparse.ArgumentParser(description="Send each saved station picture alone to the existing local Gemma instance.")
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--output-directory", type=Path, required=True)
    arguments = parser.parse_args()
    manifest = json.loads(arguments.manifest.read_text(encoding="utf-8"))
    arguments.output_directory.mkdir(parents=True, exist_ok=False)
    opener = urllib.request.build_opener(NoRedirect)
    headers = {"Content-Type": "application/json", "anthropic-version": "2023-06-01"}
    if os.environ.get("SPOOL_LABELER_LOCAL_LLM_KEY"):
        headers["x-api-key"] = os.environ["SPOOL_LABELER_LOCAL_LLM_KEY"]
    results = {"endpoint": "http://192.168.68.40:1234/v1/messages", "model": "google/gemma-4-26b-a4b", "protocol": "One independent request per original station JPEG. Exactly one image block, no text, no system prompt, no previous messages, no labels or numeric estimates added. Original image bytes unchanged. No retries or response-dependent prompt changes.", "cases": []}
    for sample in manifest["samples"]:
        image = Path(sample["path"]).read_bytes()
        digest = hashlib.sha256(image).hexdigest()
        if digest != sample["sha256"]:
            raise ValueError("Original image changed")
        payload = {"model": results["model"], "max_tokens": 1024, "temperature": 0, "messages": [{"role": "user", "content": [{"type": "image", "source": {"type": "base64", "media_type": "image/jpeg", "data": base64.b64encode(image).decode("ascii")}}]}]}
        encoded = json.dumps(payload).encode("utf-8")
        record = {"number": sample["number"], "path": sample["path"], "image_sha256": digest, "request_sha256": hashlib.sha256(encoded).hexdigest(), "request_bytes": len(encoded), "request_without_image_data": {**payload, "messages": [{"role": "user", "content": [{"type": "image", "source": {"type": "base64", "media_type": "image/jpeg", "data": "[original bytes identified by image_sha256]"}}]}]}}
        started = time.monotonic()
        print("Sending image only", sample["number"], flush=True)
        request = urllib.request.Request(results["endpoint"], encoded, headers, method="POST")
        try:
            with opener.open(request, timeout=180) as response:
                record["http_status"] = response.status
                body = response.read(262145)
            if len(body) > 262144:
                raise ValueError("Response exceeds retained-body limit")
            record["response"] = json.loads(body)
            record["text"] = "".join(block.get("text", "") for block in record["response"].get("content", []) if block.get("type") == "text")
            print(record["text"], flush=True)
        except urllib.error.HTTPError as error:
            record.update(http_status=error.code, error_body=error.read(262144).decode("utf-8", errors="replace"))
        except (urllib.error.URLError, TimeoutError, ValueError) as error:
            record["error"] = str(error)
        record["elapsed_seconds"] = time.monotonic() - started
        results["cases"].append(record)
        (arguments.output_directory / "results.json").write_text(json.dumps(results, indent=2) + "\n", encoding="utf-8")
        if "response" not in record:
            print("Stopped after failed request; no fallback prompt or model.", flush=True)
            break


if __name__ == "__main__":
    main()
