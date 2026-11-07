# Initial alpha color-family test — November 7, 2026

## Outcome

The simple station-JPEG → one sampled sRGB hex → local AI path does **not yet meet the color-family goal**. Three of five observations match the recorded label family. The gray repeat contributes two of those observations; this is four distinct label families, not five independent colors. Brown returns orange, and the critical Lavender Purple sample returns blue. Do not count “deep violet blue” as a purple pass.

| Sample | Label evidence | Sampled hex | AI family | AI description | Family match |
| --- | --- | --- | --- | --- | --- |
| 001 | PLA Grey | #66615E | gray | dark brownish gray | Yes |
| 002 | PLA Basic Brown | #DC8050 | orange | muted terracotta orange | No |
| 003 | PLA+ Lavender Purple | #4F4BBD | blue | deep violet blue | No |
| 004 | PETG Basic Red | #AE0121 | red | deep crimson red | Yes |
| 005 | PLA Grey, repeat candidate | #3C3A3A | gray | dark charcoal gray | Yes |

Both gray observations stay in the gray family despite different sampled brightness. This is a useful coarse-family repeat, not proof of shade repeatability. No yellow spool is in this batch; yellow remains untested here.

## Capture conditions and inputs

The user reports morning natural daylight in addition to the station LEDs. Record this as mixed daylight/LED capture, not a controlled LED-only test. The photos were evaluated as captured; no lighting-specific adjustment or new photo was requested. This batch alone cannot attribute a failure specifically to daylight.

Five completed pairs were copied from the phone's private alpha storage on November 7. Ten JPEG originals and five DNG originals decode; all 20 files including metadata match phone SHA-256 hashes. Labels are readable and station views show the reference card and usable winding areas. The user reports the app ZIP export succeeded; the chat harness rejects ZIP attachments. Analysis uses the direct USB backup, not a newly requested export or recapture.

Private root: LocalAppData/SpoolLabeler/alpha-fixtures/2026-11-07-initial. Photographs remain outside the repo and APK.

## Frozen measurement

- Method: existing camera-jpeg-srgb-trimmed-v1 sampling core. Apply EXIF orientation and ICC-to-sRGB conversion, then LANCZOS resize to longest side 1600.
- Use the **same manually selected normalized winding rectangle [0.72, 0.56, 0.86, 0.59] in all five station photos**. Inspect the overlay only to confirm that it lies on winding, not to optimize target colors. This tests a representative manually selected sample, not automatic segmentation.
- Sample a 41 × 41 grid; trim brightness below percentile 10 and above percentile 80; take independent channel medians. Round to an 8-bit sRGB hex using floor(channel × 255 + 0.5).
- No card correction, RAW rendering, catalog lookup, manufacturer-color snapping, or label-image input.
- Save all sample values and the prompt **before inference**. Frozen input SHA-256: 85cb1d039d17f7ea69ca1176bf6b6c0c21977b544fb04d78f6e38bc642710f66.

This reuses the sampling math already cross-checked against the Android engine on earlier fixtures. It does not execute the complete Android card quality gates or camera UI for these five observations, and Python/Android decoder parity is not newly asserted.

## Naming protocol

Local endpoint: http://192.168.68.40:1234, Anthropic-compatible /v1/messages. Model: google/gemma-4-26b-a4b; temperature 0; max_tokens 512.

Each request is independent. The **only user content is the single sampled hex**. A shared generic system prompt asks for the best broad family from black, white, gray, red, orange, yellow, green, blue, purple, pink, brown, plus a short description. Neither label identity nor label photo, expected family, capture number, lighting, station photo, or card result is sent to the model.

All five requests completed with stop_reason=end_turn, with no retries and no prompt or ROI changes after responses. The model wrapped all responses in Markdown JSON fences despite the formatting instruction; those wrappers were removed for parsing, with the raw outputs retained. This is a formatting issue, not a reason to alter the family score. Exact family equality is scored against the separately stored label references only after inference.

The full system prompt, request bodies, raw response bodies, model identifiers, and elapsed times are preserved under the private family-test directory.

## Evidence files

Under the private root's family-test directory:

- frozen-inputs.json: selected station files/hashes, normalized ROI, sampling statistics, lighting note, prompt, and model configuration.
- label-reference.json: separate label-family scoring references.
- response-1.json through response-5.json: unedited local request/response records.
- family-results.json: validated responses and explicit scores.
- frozen-roi-review.jpg: selected areas overlaid on review crops; not model input.

The original archive, extracted files, integrity report, and verified hashes remain in the parent private backup directory.

## Decision

Do not declare the color-family problem solved or promote this baseline as dependable naming. In particular, the real purple spool still fails even without card correction; the earlier flat-swatch result was not sufficient to establish wrap performance.

The next investigation should isolate the two misses using these saved originals, keeping this first result fixed as the baseline. Separate sample-selection/illumination/rendering effects from the model's interpretation of the resulting hex; this single run does not establish which stage is responsible. No prompt tweaking, label hints, per-product exceptions, or retrospective ROI replacement should be counted as a clean pass on this batch.

No new app build, installation, printing, or photo collection was needed for this test.

