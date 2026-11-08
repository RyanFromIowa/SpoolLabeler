# Paired RAW/JPEG swatch investigation

Current decision: [fixed-target audit and primary-estimate baseline](fixed-target-audit-2026-11-06.md). The accepted targets are fixed; the current correction, not target identity, is under investigation. This historical report predates the 0.5.1-dev measurement change.

Follow-up: [reproducible correction benchmark and local naming spike](local-naming-spike-2026-11-06.md).

Analysis of the November 6, 2026 capture
`spool-capture-4669908308609324612`, continuing the
[shading investigation](raw-shading-and-swatches-2026-11-06.md).
No production measurement changes, app installation, uploads, or printing.

## Decision and identity limits

The moved swatches are usable. Card corners and face-only regions were
marked independently in this JPEG and unwarped RAW image, without relying
on the earlier arrangement. RAW improves the held-out card result but does
not establish that the resulting basic names are correct. Do not ship this
correction or count this capture as a passed naming benchmark.

The initial wide capture did not support confident label reading. The
subsequent closeup `spool-capture-3201685000455342061.jpg` resolves all
three labels. It corrects, rather than confirms, the tentative ABS 40700
and PLA Tough 12700 guesses. Matching the same front faces/fan arrangement:

| Face | Verified material and ID | Catalog name | Nominal sRGB |
| --- | --- | --- | --- |
| Left | PLA Matte 11700 | Lilac Purple | #AE96D4 |
| Middle | PLA Basic 10700 | Purple | #5E43B7 |
| Right | ABS 40701 | Lavender | #7248BD |

All three match the existing official BambuStudio catalog snapshot, SHA-256
`b051786e40ecd3202c192465112c41fe23364b19d5ff2eeffcca4a2a02beef88`.
The development fixture is `tools/fixtures/bambu-paired-swatches.json`.
Its purple-family expectations were recorded after measurements existed,
so this is not an unseen or prospectively declared naming holdout. No
classifier pass/fail or AI naming score is claimed. Catalog hex is not
certified physical Lab truth. The closeup is identity evidence only; its
card is cropped and out of focus, so it is not a new all-18 calibration.
The existing wide-capture RAW/JPEG measurements remain unchanged.

## Method

Use the existing card and swatch helper functions. Fit only the same 18
manufacturer card references with the existing D65 assumption. Swatches
never enter the fit. Card errors are leave-one-patch-out predictions; all
18 patches are fitted only when measuring independent swatch faces.

JPEG uses EXIF orientation, ICC-to-sRGB conversion when present, a maximum
1600-pixel dimension, inverse transfer function, and a 3x3 matrix. Compare
the production-like .003 identity ridge with an unregularized control.
RAW uses fractional DNG black levels and stage-2 GainMaps, clockwise
rotation, linear Bayer-cell RGB and an unregularized 3x3. No full demosaic
or stage-3 warp. Inspect the card boxes and face ROIs independently.

## Held-out card results

Delta E 76; smaller is better. These are reference/model residuals, not
independently measured filament errors.

| Input | All-18 mean | Yellow | Cyan | Neutral mean |
| --- | ---: | ---: | ---: | ---: |
| JPEG, ridge .003 | 12.70 | 36.73 | 33.79 | 7.45 |
| JPEG, unregularized | 12.70 | 36.73 | 33.68 | 7.47 |
| Shading-corrected RAW | 12.13 | 29.90 | 22.54 | 6.11 |

Not every patch improves: green increases from 22.38 to 27.58. Four
card-center shifts of +/- .015 give RAW means 11.80-12.24 and
unregularized JPEG means 12.64-12.84. Untrimmed medians give means 12.19
and 12.75 respectively. Ridge choice does not explain the difference.

## Independent swatch measurements

Corrected CIELAB and hue angle in degrees, not a naming classification.

| Face | JPEG L*, a*, b* | Hue | RAW L*, a*, b* | Hue |
| --- | --- | ---: | --- | ---: |
| Left | 69.10, 4.67, -39.27 | 276.78 | 73.79, 8.10, -32.64 | 283.93 |
| Middle | 54.62, 1.82, -49.36 | 272.11 | 60.02, 5.13, -39.57 | 277.38 |
| Right | 53.45, 9.90, -45.60 | 282.25 | 59.10, 12.75, -37.58 | 288.74 |

RAW produces lighter, lower-chroma values, moving hue away from the
negative-b* axis (270 degrees) toward positive a*. This is a less purely
blue direction, not proof of accurate purple naming. No blue/purple
threshold was fitted. All three ROIs stay inside sRGB for both mappings.
All RAW face ROIs have zero pre-gain sensor-floor and saturation fractions
in every channel.

Card-center shifts change swatch Lab by at most 0.80 Delta E 76; moving
face rectangles +/- .003 of image width/height changes Lab by at most
1.20. These local perturbations are smaller than the RAW/JPEG differences,
but are not statistical uncertainty bounds or tests of lighting/reference
accuracy. The same physical faces are used, not exactly registered pixels.

## Private outputs and validation

Original photos and generated outputs stay outside the repo/APK under
`%LOCALAPPDATA%/SpoolLabeler/raw-fixtures/swatches-pair/`:

- `paired-card-manifest.json`: exact independent corners and paths.
- `paired-card/comparison.json`: held-out errors and sampling checks.
- `paired-card/sampling-review.png`: numbered card sample boxes.
- `paired-swatches-results.json`: exact per-image rectangles, Lab, hue,
  chroma, sampling diagnostics, and local perturbation results.
- `jpeg-roi-review.png`, `raw-roi-review.png`: position-labeled face ROIs.
- `jpeg_ridge-card-corrected.png`, `raw_matrix-card-corrected.png`:
  display-clipped review renderings, not ground truth.

Repeat the card comparison with `tools/compare-raw-card.py` and the private
manifest above. Swatch measurements use `sample_region`, JPEG `linearize`,
the card-only `fit_matrix`, and `linear_to_lab`; the results JSON preserves
all input rectangles and model settings.

All 19 Python diagnostic tests pass via
`python -m unittest discover -s tools -p "test_*.py"`. Android tests were
not rerun because no application code changed. The catalog verification and
JPEG diagnostic also pass with the new paired fixture. Acceptance still
requires predefined basic-name rules and additional independent evidence;
do not tune thresholds to make these now-identified examples pass.
