# Gemma card-reference image experiment: November 7, 2026

## Protocol

The user requested card reference values, an image, and JSON containing color hex, certainty, names and uses, explicitly targeting the main spool. All 13 saved JPEG/DNG pairs were tested with one independent request for each view. The prompt targets the wound filament, excluding spool flanges/core, hanging tags and the card itself. It includes all 18 trusted CIELAB reference values and their card layout. No measured patch values, previous corrections, expected spool colors, product identities or earlier replies are supplied.

JPEG views apply EXIF orientation and embedded ICC conversion to sRGB. DNG views use LibRaw/rawpy AHD demosaic, as-shot WB and camera-to-linear-sRGB conversion, no automatic brightening, explicit sRGB encoding, and metadata orientation. Both are resized to longest side 1600 and sent as lossless PNG. Thus RAW here means a specified RAW rendering, not direct sensor-data interpretation. This is not the earlier manually GainMap-corrected sensor-array pipeline, and complete DNG opcode processing is not newly established.

The model is google/gemma-4-26b-a4b at the existing local endpoint. Its system prompt remains user-controlled and was not overridden. Each request contains the same task/reference/schema text, an accurate mode-specific processing description, and one picture. Temperature 0, max_tokens 512. No retries, prompt repair or catalog snapping. Responses and any validation failures are retained.

## Outputs

Certainty is the model self-report, not an experimentally supported confidence interval. Names and hexes do not prove the model executed a numerical card calibration. These spool windings have no exact independent numerical targets, so this experiment cannot establish which rendering is more accurate or that actual-color recovery is solved.

Expected spool labels are included below and in the exported JSON only after inference. These 13 label references contain no verified spool hex values; expected color_hex therefore remains null. Do not substitute a generic color or an independently photographed swatch catalog value as spool truth.

| Sample | Expected label / hex status | JPEG hex / names / certainty | RAW-render hex / names / certainty |
| --- | --- | --- | --- |
| alpha-001 | PLA Grey / unverified hex | #333333 / dark charcoal, deep gray, off-black / high | #707070 / dark gray, charcoal, slate gray / medium |
| alpha-002 | PLA Basic Brown / unverified hex | #CD7F32 / copper, bronze, burnt orange, metallic brown / medium | #D29B6E / copper, terracotta, muted orange, tan / medium |
| alpha-003 | PLA+ Lavender Purple / unverified hex | #5a4dbd / royal blue, indigo, deep violet-blue / medium | #7851a9 / violet, deep purple, lavender / medium |
| alpha-004 | PETG Basic Red / unverified hex | #d6001a / vibrant red, crimson, scarlet / high | #d61a2e / crimson, bright red, scarlet / high |
| alpha-005 | PLA Grey / unverified hex | #2b2b2b / charcoal, dark gray, off-black / high | #4a4a4a / charcoal, dark gray, anthracite / medium |
| alpha-006 | PLA Basic Purple / unverified hex | #6a0dad / deep violet, vibrant purple, royal purple / high | #7844a8 / vibrant purple, deep violet, royal purple / high |
| alpha-007 | PLA Basic Light Blue / unverified hex | #0074D9 / azure, vibrant blue, sky blue / high | #4a86c9 / sky blue, cornflower blue, azure / high |
| alpha-008 | PLA Basic Green / unverified hex | #00a859 / emerald green, vibrant green, kelly green / high | #00a859 / emerald green, vibrant green, kelly green / high |
| alpha-009 | PLA MT Lemon / unverified hex | #F4D03F / golden yellow, canary yellow, amber yellow / high | #f4e86d / bright yellow, canary yellow, lemon yellow / high |
| alpha-010 | ePLA Matte Peach Pink / unverified hex | #f4b6c7 / pale pink, soft rose, light carnation / medium | #f4c2d4 / pale pink, soft rose, blush / medium |
| alpha-011 | Peach Pink / unverified hex | #ffb38a / peach, light apricot, salmon pink / medium | #f4c2a6 / peach, pale apricot, light salmon / medium |
| alpha-012 | Tropical Turquoise / unverified hex | #00aedb / cyan, bright azure, sky blue, cerulean / high | #0099cc / cyan, cerulean, bright azure / high |
| alpha-013 | PLA Orange / unverified hex | #ff9d2e / vibrant orange, amber, tangerine / high | #FFC857 / amber, golden yellow, honey / high |

Validated JSON replies: 26/26. All raw requests, image/request hashes, processing metadata and responses remain in the private output directory. spool-colors.json contains the requested output fields for each pair; color-comparison.html displays the estimates without treating agreement as accuracy.

## Reproduction

Run tools/probe-gemma-card-images.py prepare with the original frozen-benchmark.json and a new --output-directory, then run with that directory. Run tools/report-gemma-card-images.py with the same directory and --label-references pointing to the saved label-references.json. This adds expected colors after inference only. Preparation refuses to overwrite inputs after inference. The model server system prompt is not captured by the client, so reproducing that configuration requires the user's server settings.

No app changes, deployment, new photographs, or numerical accuracy claim. The Python tests pass; request/schema tests check the request target, reference values, JSON schema, and insufficient-evidence handling.
