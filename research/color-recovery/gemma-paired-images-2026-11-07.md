# Gemma with JPEG and RAW-derived views together

November 7, 2026. All 13 saved spool captures tested using two images in one fresh request per spool. Same 18 trusted card CIELAB references, wound-filament target, four-field JSON, model, temperature 0 and max_tokens 512 as the single-view experiment. JPEG first, RAW-derived PNG second; these are two processing views of one capture, not independent photographs. Neither image was card-corrected beforehand. No expected spool labels, target hexes, prior predictions or client system prompt supplied. Server system prompt remains user-controlled and is not captured by the client. No retry or prompt repair.

Expected references below are the saved spool labels, not verified numerical targets. All expected hex values remain null. Model certainty is self-reported, not measured accuracy. Color uses, complete names, reasons, requests and raw replies are retained privately.

| Sample | Expected spool | JPEG alone | RAW-derived alone | Both together |
| --- | --- | --- | --- | --- |
| alpha-001 | PLA Grey | #333333 / dark charcoal, deep gray, off-black / high | #707070 / dark gray, charcoal, slate gray / medium | #333333 / dark gray, charcoal, anthracite / high |
| alpha-002 | PLA Basic Brown | #CD7F32 / copper, bronze, burnt orange, metallic brown / medium | #D29B6E / copper, terracotta, muted orange, tan / medium | #b87333 / copper, burnt orange, bronze / high |
| alpha-003 | PLA+ Lavender Purple | #5a4dbd / royal blue, indigo, deep violet-blue / medium | #7851a9 / violet, deep purple, lavender / medium | #6a5acd / slate blue, medium purple, violet / medium |
| alpha-004 | PETG Basic Red | #d6001a / vibrant red, crimson, scarlet / high | #d61a2e / crimson, bright red, scarlet / high | #d5001a / vibrant red, crimson, scarlet / high |
| alpha-005 | PLA Grey | #2b2b2b / charcoal, dark gray, off-black / high | #4a4a4a / charcoal, dark gray, anthracite / medium | #2b2b2b / dark charcoal, off-black, deep graphite / high |
| alpha-006 | PLA Basic Purple | #6a0dad / deep violet, vibrant purple, royal purple / high | #7844a8 / vibrant purple, deep violet, royal purple / high | #6a0dad / vibrant purple, deep violet, royal purple / high |
| alpha-007 | PLA Basic Light Blue | #0074D9 / azure, vibrant blue, sky blue / high | #4a86c9 / sky blue, cornflower blue, azure / high | #0072ce / azure, cerulean blue, vibrant sky blue / high |
| alpha-008 | PLA Basic Green | #00a859 / emerald green, vibrant green, kelly green / high | #00a859 / emerald green, vibrant green, kelly green / high | #00a859 / emerald green, vibrant green, kelly green / high |
| alpha-009 | PLA MT Lemon | #F4D03F / golden yellow, canary yellow, amber yellow / high | #f4e86d / bright yellow, canary yellow, lemon yellow / high | #F5E65D / bright yellow, canary yellow, lemon yellow / high |
| alpha-010 | ePLA Matte Peach Pink | #f4b6c7 / pale pink, soft rose, light carnation / medium | #f4c2d4 / pale pink, soft rose, blush / medium | #f4c2d7 / pale pink, light carnation pink, soft pastel pink / high |
| alpha-011 | Peach Pink | #ffb38a / peach, light apricot, salmon pink / medium | #f4c2a6 / peach, pale apricot, light salmon / medium | #ffb38a / peach, salmon, light coral, apricot / medium |
| alpha-012 | Tropical Turquoise | #00aedb / cyan, bright azure, sky blue, cerulean / high | #0099cc / cyan, cerulean, bright azure / high | #0099cc / cyan, cerulean, bright azure, sky blue / high |
| alpha-013 | PLA Orange | #ff9d2e / vibrant orange, amber, tangerine / high | #FFC857 / amber, golden yellow, honey / high | #ffae33 / vibrant orange, golden yellow, amber / high |

13/13 replies validated, HTTP 200, expected model and end_turn. A single deterministic run with fixed image order does not establish robustness or numerical recovery accuracy. No app changes, deployment or new photos.

## Reproduction

Run tools/probe-gemma-paired-images.py --source-directory <previous-single-view-directory> --output-directory <new-private-directory>, then tools/report-gemma-paired-images.py with the same arguments. Probe refuses to overwrite an existing run. Keep the server model/system settings unchanged for a controlled comparison; exact previous server system settings are not available to this client.

## Interpretation

Both-image input is not uniformly better. Lavender Purple changes from JPEG royal blue / RAW violet to slate blue, medium purple, violet: the desired blue/purple distinction remains ambiguous. Orange changes from RAW amber to a paired primary name of vibrant orange, agreeing better with its saved label. Light Blue still has azure as its primary name, while RAW alone used sky blue. Brown remains copper and Tropical Turquoise remains cyan. These are qualitative label comparisons, not measured numerical accuracy. Higher model certainty on some paired replies is not independent evidence of improvement.
