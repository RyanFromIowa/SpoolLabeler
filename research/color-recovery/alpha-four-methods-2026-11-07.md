# Four-method color-family experiment - November 7, 2026

## Scope correction after user clarification

This report preserves a naming/classification experiment, **not the reference-driven color-correction comparison the user intended**. The baseline and general classifiers did not derive a correction from the current photographed card/swatches; station kNN compared against older reference prototypes rather than recovering corrected filament color. These results do not establish that reference-based correction works or cannot work. Earlier card-fitting experiments were different and did derive corrections.

See the [authoritative color-recovery requirements](color-recovery-requirements.md). The first goal is a close actual color or supported narrow range preserving meaningful hue/shade distinctions, with naming downstream. The next deliverable is a focused literature review before selecting correction methods; this experiment is neither that review nor its resulting recommendation. All original inputs, outputs, descriptions, and scoring boundaries below remain unchanged.

## Scope

All four methods have outputs for the same 13 saved spool observations. This is a descriptive development comparison, not a ranked leaderboard or unseen validation. The user asked to inspect results before defining what "better" means in light of the family-naming goal. No new acceptance threshold, aggregate accuracy score, winning method, or production change is imposed here.

The old baseline's first five replies are reused unchanged. Eight additional baseline requests used the identical system prompt, model (google/gemma-4-26b-a4b), temperature 0, max_tokens 512, and single-hex user content. All eight returned HTTP 200, the intended model, and stop_reason=end_turn. Raw requests and replies are retained. Photographs, identities, expected families, and lighting notes were not sent to the naming model.

## Outputs

| Sample | Label transcription | Baseline hex | Existing baseline | Photo Color Names | Human survey | Station kNN |
| --- | --- | --- | --- | --- | --- | --- |
| 001 | PLA Grey | #66615E | gray | gray | gray | gray |
| 002 | PLA Basic Brown | #DC8050 | orange | orange | orange | orange |
| 003 | PLA+ Lavender Purple | #4F4BBD | blue | blue | blue | purple |
| 004 | PETG Basic Red | #AE0121 | red | red | red | pink |
| 005 | PLA Grey | #3C3A3A | gray | black | gray | black |
| 006 | PLA Basic Purple | #4F2294 | purple | purple | purple | purple |
| 007 | PLA Basic Light Blue | #1183C7 | blue | blue | blue | blue |
| 008 | PLA Basic Green | #06804C | green | green | green | green |
| 009 | PLA MT Lemon | #F1B53C | yellow | yellow | orange | yellow |
| 010 | ePLA Matte Peach Pink | #A67875 | red | pink | brown | pink |
| 011 | Peach Pink | #EE9775 | orange | orange | pink | pink |
| 012 | Tropical Turquoise | #0499CF | blue | blue | blue | blue |
| 013 | PLA Orange | #E97D36 | orange | orange | orange | orange |

These are returned categories, not pass/fail decorations. Lemon and Tropical Turquoise retain their original label names without silently imposing a broad-family scoring reference. The two Peach Pink entries are different spools, not duplicate observations of the same item. Grey 001 and 005 remain a repeat candidate, not independent color coverage.

Brown 002 is the user's intentional brown/orange challenge: color-sighted observers have described it as close to orange. All four methods return orange, but the original baseline's strict brown-family miss remains unchanged. Station kNN has no verified brown reference and cannot independently test that family.

## Observations for discussion

- Earlier Lavender Purple 003: existing baseline, Photo Color Names, and human survey return blue; station kNN returns purple.
- New Purple 006: all four return purple.
- Red 004: the baseline and both general models return red; station kNN returns pink.
- Grey repeat candidate 005: baseline and human survey return gray; Photo Color Names and station kNN return black.
- Matte Peach Pink 010: outputs span red, pink, and brown. The baseline description is "muted dusty rose" even though its forced family is red.
- Peach Pink 011: baseline and Photo Color Names return orange; human survey and station kNN return pink. The human survey's native top term is peach, followed by salmon; its basic-family projection returns pink.
- Lemon 009: baseline, Photo Color Names, and station kNN return yellow; human survey returns orange.
- Light Blue 007, Green 008, Tropical Turquoise 012, and Orange 013 have unanimous outputs in this test. Unanimity is not an independently verified accuracy claim.

No winner is selected. Station kNN's lavender output and its red/gray changes must be considered together, rather than promoting it based on the priority example alone. No methods, regions, class labels, or prompts were retuned after these outputs.

## Shared inputs

All four methods consume the same manually inspected winding region and retained pixel set for each observation. Processing is the existing EXIF/ICC-normalized camera JPEG in sRGB, LANCZOS maximum side 1600, a 41 by 41 coordinate grid, unique pixel coordinates, and the existing luminance 10th-to-80th-percentile trim. The baseline computes independent channel medians and sends their rounded hex; the three alternatives classify each retained pixel and average its family evidence.

The first five ROIs reproduce the original hexes exactly. New ROIs were selected for winding rather than copying coordinates blindly across changed framing. Frozen overlays and crops were inspected before inference; all selected regions lie on winding rather than cardboard, background, or the station's front swatches. ROI selection is manual, not a detector or segmentation evaluation.

Frozen input SHA-256: 732355c6338c0cfac9d25de0431db7520967f3093dc0f7e409434f727e840810.

This compares family-decision methods while retaining common preprocessing. It does not evaluate alternative lighting correction, RAW rendering, completely untrimmed sampling, or automatic Android quality gates. The first batch's reported daylight-plus-LED condition is retained; second-batch lighting is not assumed to be the same.

## Method implementations

### Existing baseline

Unchanged camera-JPEG trimmed median to one hex to local AI naming. Reuses the frozen initial five responses rather than spending requests reproducing known outputs. New calls use the same server and model, with no product hints or prompt adjustment. This is not the older experimental card-matrix correction: that correction remains separate from the current primary JPEG estimate.

### Photograph-trained Color Names

Uses the author's published 32 by 32 by 32 sRGB lookup table, with the published RGB indexing and 11-column family order. Mean per-pixel evidence determines the family. This is a Python adapter of the supplied lookup, not a newly trained approximation. The archive, readme, MATLAB implementation, and table are retained privately with hashes.

Source: https://thoth.inrialpes.fr/people/vandeweijer/color_names.html

Archive: https://thoth.inrialpes.fr/people/vandeweijer/code/ColorNaming.tar

### Human-survey C3

Uses the published C3 XKCD naming-count model at commit d3576c7615ab0d6b2d81252a362599a9fd900d63. Each retained pixel is converted to CIELAB D65 and assigned the nearest published Lab cell by Euclidean distance. The original D3 conversion's D65 matrices and transfer function were checked against the existing conversion.

For a common 11-family output, select exactly the 11 basic terms in the original counts, normalize per cell conditional on those terms, and average across pixels; grey is spelled gray in common output. This projection is our adapter, not a claim that C3 originally supplied an 11-family classifier. Extended terms are not hand-remapped. Original 153-term top-five evidence is also retained, so peach, salmon, mauve, etc. are not lost from the evidence record. No evaluated pixel landed in a cell with zero basic-term support.

Source: https://github.com/uwdata/c3

The upstream license is retained beside private assets. Neither model tables nor third-party implementation files were added to the app or repository.

### Station-reference kNN

A deliberately simple development classifier trained from older reference photographs only: nine catalog-verified swatch observations plus ten selected card-patch prototypes. Each prototype is a robust RGB median converted to CIELAB D65. For each evaluation pixel, use its three nearest prototypes and normalize inverse weights 1/(squared Lab distance + 1), then average family evidence.

There are 19 prototypes across ten families: black 1, blue 3, gray 2, green 1, orange 1, pink 3, purple 4, red 1, white 1, yellow 2. Counts are not balanced. There is no verified brown exemplar; the method explicitly reports brown as unsupported. It never trains on an evaluated spool, spool-label photo, or returned result. Training-image and evaluation-image hashes are disjoint.

Swatches use the identities and families already verified in the prior fixture manifests. Selected card indices are zero-based: 0 white, 3 gray, 5 black, 6 red, 7 yellow, 8 green, 9 cyan mapped to blue, 10 blue, 11 magenta mapped to pink, and 13 CIE TSC 02 assigned orange. These broad-family assignments are explicit experiment choices; they are not new manufacturer family labels for the CIE patches. Other potentially ambiguous skin-tone/card patches were excluded rather than invented as brown training evidence.

This is an initial station-trained variant, not a finely tuned or complete classifier. It does not yet adapt from the front swatches of each evaluated image. Those remain available for a separately identified follow-up; they are not silently used to repair this run. The older swatch captures have already informed development, so this is not a blind validation claim.

## Evidence and validation

Private root: %LOCALAPPDATA%/SpoolLabeler/analysis/family-methods-2026-11-07.

- frozen-inputs.json: source hashes, regions, sampling rules, lookup provenance, code/dependency hashes, training prototypes, and baseline configuration.
- pixels.npz: identical retained pixels supplied to all four methods.
- label-references.json: separate label transcriptions and boundary notes; not classifier inputs.
- baseline-response-006.json through baseline-response-013.json: exact eight new request/response records; earlier replies remain at their original paths.
- result-001.json through result-013.json and results.json: category, runner-up, evidence distribution, margin, native survey terms, and baseline descriptions where applicable.
- frozen-roi-review.jpg: reviewed winding rectangles and crops.
- verification.json: hash, reproducibility, and protocol checks.
- assets/: original external model data and provenance, kept outside repository and APK.

Evidence values and margins are method-specific; they are not calibrated probabilities of correctness and must not be compared numerically across methods. The baseline does not expose a comparable runner-up or probability, and none is invented.

Validation: all 45 Python tests pass, including nine new tests for sampling parity, published RGB indexing, probability pooling, C3 sparse-count parsing, nearest-cell lookup, station voting, and exact baseline protocol enforcement. Verification reproduces all 13 retained pixel sets exactly and all 39 alternative-method outputs exactly, validates all 13 baseline requests/replies, and confirms unchanged frozen dependencies and photographs.

Reproduce after placing the documented assets and private captures at their retained paths:

```powershell
python tools/compare-color-families.py run --output "$env:LOCALAPPDATA\SpoolLabeler\analysis\family-methods-2026-11-07"
python -m unittest discover -s tools -p 'test_*.py'
```

Existing response files are validated and reused; this command does not intentionally repeat completed local model requests. The freeze command refuses to overwrite an existing frozen-input file. No Android code, app installation, printing behavior, or phone data was changed.
