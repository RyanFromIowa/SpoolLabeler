# Gemma image-only check: November 7, 2026

User request: ask the existing Gemma instance using the picture alone, sending nothing else.

## Execution

- Sent all 13 saved original station JPEGs, one independent request each, to the existing local endpoint and google/gemma-4-26b-a4b model.
- Each user message contains exactly one image block. No text, system prompt, conversation history, numeric estimates, product identities or expected colors are added. Original image bytes are unchanged; any objects or text already visible in a photograph remain visible.
- Temperature 0, max_tokens 1024; no retries, follow-up instructions, alternate model or server-setting changes.
- All 13 requests returned HTTP 200, the requested model identifier and stop_reason=end_turn. Reconstructed full request hashes match the retained hashes.

## Result

The replies consistently invoke a fiction-research/manuscript-editing role. Most decline the photograph or request manuscript text. Sample 8 incidentally describes a green filament spool; sample 11 describes peach/salmon-colored filament. No consistent filament-color assessment is returned across the batch.

This establishes the behavior of this instance for image-only requests, not whether visual color naming is capable of solving the recovery problem. The fiction role is not present in the client requests. An instance-side preset is a possibility, not a verified configuration diagnosis. No attempt was made to override it because the user explicitly requested picture-only input.

## Artifacts

Private raw request metadata, image/request hashes and complete unedited response bodies: %LOCALAPPDATA%/SpoolLabeler/analysis/gemma-image-only-2026-11-07/results.json. Reproduction tool: tools/probe-image-only-gemma.py. Image bytes are not duplicated in the output; original paths and hashes identify the exact payloads.

The script compiles and the existing 54 Python tests pass. No app changes, color corrections, naming-prompt tuning, new photographs or deployment.
