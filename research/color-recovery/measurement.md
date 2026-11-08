# Approximate color measurement (0.5.1-dev)

## Required goal versus current implementation

The [authoritative color-recovery requirements](color-recovery-requirements.md) govern future work: measure discrepancies from trusted card/reference values, derive a correction, apply it to filament pixels, and check transfer on separate known references. The output must be a close color or supported narrow range, specific enough for blue/purple/sea-green/sky-blue and lime/yellow/green/olive distinctions. Naming is downstream.

The sampled-JPEG primary estimate described below is the existing uncorrected development baseline, not fulfillment of that goal. The four-method naming comparison does not replace reference-derived correction. The next deliverable is a focused literature review and justified methodology recommendation; the older correction execution proposal is superseded. Historical implementation details and next-step suggestions below are not authorization to bypass that review.

## Current primary estimate

Version 0.5.1-dev reports one robust sampled camera-JPEG sRGB estimate and Lab derived from that same RGB. The [fixed-target audit](fixed-target-audit-2026-11-06.md) accepts the card and catalog swatches as working targets and reproduces the Android correction making known purples substantially worse. Sampled JPEG is the development baseline, not a completed calibration.

`ColorMeasurement.primaryEstimate` is the primary-color contract (`camera-jpeg-srgb-trimmed-v1`). Legacy `correctedRgb`, `correctedLab`, and `method` describe the experimental card correction only, shown in expanded diagnostics. Existing quality gates remain: `UNABLE` produces no primary estimate, including when card validation fails. No naming requests or measured-label printing are connected.

The correction algorithm described below remains available for diagnostics; it is no longer the reported primary color. To reproduce the optional real-engine audit, generate private pixels with `tools/audit-color-targets.py`, set `SPOOL_LABELER_SWATCH_AUDIT_DIR` to its output directory, then run `SwatchTargetAuditTest`. See the audit report for the complete command and next controlled experiment.

## Try it

1. Choose **Take a station photo** or **Choose a reference photo** on Home. Keep the DKC-Pro card upright in landscape orientation, with the spool beside it on the right.
2. The app automatically looks for the card grid and a filament-wrap area, then calculates an approximate result if both are found. Inspect the outlines; this first detector is shelf-guided, not general object recognition.
3. If only the card is found, its four points are kept. Mark the upper-left and lower-right of a small filament area below the flange. If the card is uncertain, mark all six points manually.
4. Tap **Enlarge photo / adjust points** for the full-screen editor. Numbered controls select a point; tap to reposition it or drag anywhere in **Adjust point** mode to nudge it without covering the point. In **Move photo** mode, drag to pan and pinch to zoom without changing any points. The zoom slider (1–6x), **Find point**, and **Fit photo** remain available.
5. Edits clear the previous measurement. Tap **Done adjusting**, then **Calculate approximate color**. Expand diagnostics to inspect raw/corrected values, patch exclusions, residuals, and normalized coordinates.

**Detect regions again** reruns selection; replacing existing points/results requires confirmation. **Select manually instead** cancels a running detector. Reset/undo, retake, navigation, and manual changes invalidate stale asynchronous work. Rotation/recomposition does not automatically overwrite existing points.

Manual acquisition is now the fallback, not a required six-tap workflow. The existing shelf, lamp, and diffuser remain the practical baseline; no station build is required. AI naming and measured-label printing are still not connected. Demo printing is unchanged.

## Automatic acquisition (shelf-grid-wrap-v3)

- On a raster with longest side at most 480 pixels, threshold dark connected components at several brightness levels, form convex hulls, and simplify candidate outlines to perspective quadrilaterals. Candidate bounds come from pixels, not saved fixture coordinates.
- Verify the expected ordered red/yellow/green/cyan/blue/magenta row, descending neutral row, and dark separators before accepting a card. Reject competing plausible grids. Candidate expansion accounts approximately for the outer card border; corners are estimates rather than precise metrology.
- Search beside the detected card on a raster with longest side at most 900 pixels. Window size and search height scale with the detected card, rather than a particular phone resolution or a stored spool rectangle.
- Require repeated horizontal winding texture, predominantly vertical brightness gradients, coherent color, and RGB separation from the right-edge background. Filament need not be darker than the background; no filament brightness floor is applied. Group adjacent windows with similar colors and choose an interior seed. Expand to the largest rectangular set of supported windows containing the seed: every grid position must pass texture/foreground checks and stay within a fixed RGB distance of the seed, avoiding chained drift into a different surface. Inset the expanded bounds by 10% horizontally and 20% vertically to reduce flange/edge contamination. Where support is limited, retain a small sample rather than forcing a large one. This selects a wrap sample; it does not produce a full spool silhouette or semantic segmentation mask.
- Reject missing/weak texture and competing separated candidate groups. If wrap detection fails, keep a detected card for manual completion; if card detection fails, do not invent a filament selection. Geometric overlap and the existing measurement quality gates still apply after acquisition.
- Grid/texture scores are heuristic feature scores, **not probabilities, confidence percentages, or color-accuracy estimates**. Successful auto-selection still produces an explicitly approximate measurement.

Supported starting conditions are one upright card, one spool to its right, and roughly horizontal visible windings in the supplied shelf-style framing. This first implementation has not been validated for white/very bright or transparent filament, featureless wrap surfaces, unusual spool orientations, multiple spools, arbitrary backgrounds, or large rotations. Printed stripes/other repeated textures can resemble windings; inspect the overlay and use the editor if needed. It is a practical first detector, not a claim of universal spool recognition.
## What is measured

- Android decodes the processed photo into software sRGB pixels, applies image orientation, and reduces its longest side to at most 1600 pixels. This is **not RAW sensor data**. Inputs above 80 megapixels are rejected; imported copies are limited to 25 MB.
- Four corners define a perspective homography. Card interiors are sampled on a 17-by-17 grid; the filament rectangle uses a 41-by-41 grid. Duplicate pixels are removed.
- Each region discards the darkest 10% and brightest 20% of sampled luminance ranks and takes channel medians. Ties at the trim thresholds are retained. Dark filament is not rejected simply for being dark.
- The filament rectangle also has a 3-by-3 subregion check, each sampled on a 13-by-13 grid with the same trimming. The 80th percentile of RGB distances between subregion medians and the overall robust median is a disagreement heuristic; values above 0.18 add a warning, not a rejection or accuracy claim. The overall trimmed estimate remains the reported color. Too-small subregions are omitted and the compared count is shown; a tiny manual sample may have no subregion comparison. Card sampling/correction are unchanged.
- Observed card RGB is linearized, then fitted to the published Lab reference through a regularized 3-by-3 linear transform, with no additive offset. The zero-offset model preserves black; a free offset gave poor dark/neutral results on these fixtures and is deliberately not used.
- Corrected linear RGB is converted to approximate CIELAB. Display hex is clipped to sRGB; Lab uses the unclipped correction. The domain lightness value is bounded to 0–100.
- Results carry a timestamp, method version, reference ID, warnings, raw sample statistics, patch exclusions, and fit/leave-one-out residuals. No confidence percentage or absolute accuracy guarantee is inferred from card residuals.

## Reference assumptions

The 18 Lab values are transcribed from the DGK DKC-Pro complete guide, whose URL is recorded in DkcProReference.SOURCE. The guide does not establish an illuminant/observer convention for these values. This prototype explicitly assumes D65 / 2 degrees and uses reference ID dgk-dkc-pro-18-d65-assumed-v1. **Every successful result is APPROXIMATE**, not a validated calibrated export. Resolving that convention or using a dedicated measurement tool can replace this reference/input later.

The reference layout is specific to this card, not any checker chart. It includes a deliberately lower sampling position within the neutral patches to avoid the upper reflections seen in the supplied photographs. Camera processing, mixed illumination, fluorescent/translucent/silk filament, and reflections can still bias results.

## Quality checks

Version 0.4.3-dev preserves initial per-patch leave-one-out errors and explicitly warns about high-mismatch patches retained to preserve minimum reference coverage. These are labeled **used with warning**, not silently **used**. Initial and final errors are separate diagnostics; excluded patches keep their initial error. Poorly predicted colors are named in warnings even when excluded. No correction coefficients or rejection thresholds changed.

- Reject crossed/degenerate card geometry, a card covering less than 2% of the photo, tiny sample boxes, any card/sample overlap, and insufficient unique sample pixels.
- Exclude card patches with more than 25% fully black/white-clipped pixels or large luminance spread. Require at least 12 usable patches, including at least seven colored patches.
- Use leave-one-out residuals to identify inconsistent patches, preserving the minimum usable set. Reject collapsed channel range or an unsolvable fit.
- Reject mean leave-one-out Delta E76 above 25; warn above 12. These provisional gates are for this practical prototype, not perceptual pass/fail standards.
- Reject filament selections with mostly clipped pixels or very large brightness variation. Warn on moderate variation and on out-of-display-gamut corrections. A rejected result has no corrected Lab/name and cannot become a measured label.

## Offline regression fixtures

The five supplied November 4 photos stay outside the repo and APK. The CSV in app/src/test/resources/measurement-fixtures.csv records manual normalized regions, not ground-truth filament colors.

Prepare local pixel files using Python and Pillow, then run:

~~~powershell
$env:SPOOL_LABELER_FIXTURE_DIR = "$env:LOCALAPPDATA\SpoolLabeler\measurement-fixtures"
python tools/prepare-measurement-fixtures.py "$env:SPOOL_LABELER_FIXTURE_DIR"
.\gradlew.bat testDebugUnitTest --console=plain
~~~

Put the original PXL_20261104_*.jpg files in that directory first. The script normalizes orientation and embedded color profiles and writes width/height plus ARGB pixel fixtures. The optional real-photo test skips if the environment variable is absent. It runs the Kotlin engine without Android; Pillow and Android decoding/resizing are not assumed byte-identical.

Initial fixture results: all five produce approximate measurements; mean held-out card residuals are about 11–12 Delta E76. The two red captures differ by about 3 Delta E76. This is a repeatability observation, **not absolute color accuracy**, not a calibrated target, and not proof that other placements or materials work. Automated repeat-red regression uses a deliberately broader threshold of 12. Synthetic tests cover color conversion, perspective, bias recovery, black preservation, glare trimming, and rejection behavior.

## Privacy and remaining validation

The [six-model offline comparison](correction-experiments-2026-11-06.md) found a promising but insufficiently stable regularized root-polynomial candidate. Production correction remains linear; alternatives stay test-only. `CorrectionModelExperimentTest` consumes the optional private fixture environment variables and does not bundle photos.

The [November 6 lighting investigation](lighting-check-2026-11-06.md) records five additional private JPEG fixtures, verified sampling alignment, repeated yellow/cyan prediction mismatches, and an existing high-error-but-retained reporting limitation. `LightingPhotoTest` runs with `SPOOL_LABELER_LIGHTING_FIXTURE_DIR`; no production thresholds were changed for that analysis.

An additional optional regression uses the recovered rim-shadow capture. Set `SPOOL_LABELER_RIM_SHADOW_FIXTURE` to its local ARGB pixel file (big-endian 32-bit width, height, then ARGB pixels, orientation normalized and longest side 1600). It skips when unset; neither the photo nor its pixels are bundled in the repo or APK. Synthetic light-wrap/shadow and black-wrap tests always run. The recovered image is temporary diagnostic input, not retained app history or calibrated color ground truth.

No photo upload, AI call, inventory, retained measurement history, or persisted calibration is added. Imported photos are copied to temporary app-private cache; originals are untouched. Temporary copies are removed on discard/retake, failed or abandoned import, session cleanup, and startup (best effort; not secure erasure). Only existing settings persist.

The original 0.3.0-dev workflow was installed on the Pixel and produced a measurement. The 0.3.1-dev enlarged editor was installed and the user confirmed it was much easier to use. On 0.4.0-dev, the user reported two successful card detections and one filament sample in a narrow rim shadow. The temporary capture recovered from the phone reproduces that miss. Version 0.4.1-dev was installed; Shannon reported the correct winding area but a narrow sample. Version 0.4.2-dev expands the winding sample, retains black-filament eligibility, and adds subregion agreement diagnostics. It was installed, and Shannon reported the larger selection worked well. Version 0.4.3-dev adds explicit color-mismatch/retained-outlier warnings and is built but not installed.

Offline regression finds both grid and a wrap sample in all five supplied photos, checks sample placement against broad manual-region tolerances, and exercises the full measurement pipeline. Synthetic tests cover moved grids, missing/flat/noisy objects, wrong patch ordering, competing cards, and cancellation. Additional real-photo tests mask out the card or spool and change framing/scale/exposure. These are development regressions, not held-out accuracy validation. The detector was developed using these same five photos; new captures are needed to assess how well it generalizes.

Physical checklist: import/capture, automatic placement on a new photo, partial/missing detection, cancellation during detection, retake/back, rotation while processing, confirmed retry, and editor adjustment/recalculation. The limited user-reported 0.4.0-dev check does not complete this checklist; 0.4.3-dev reporting still needs a phone check.
Next: validate automatic acquisition on new Pixel captures, retain the editor as a fallback, then add a replaceable Claude naming adapter receiving corrected numbers and quality context only. Verify the actual available model/API access before choosing an identifier. Keep basic vocabulary and explicit print confirmation; no cloud image uploads.
