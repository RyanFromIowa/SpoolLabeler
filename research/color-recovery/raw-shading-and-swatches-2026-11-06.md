# RAW shading audit and independent swatch checks

Follow-up: [paired RAW/JPEG swatch investigation](paired-raw-swatches-2026-11-06.md).

Local analysis on November 6, 2026 (America/Chicago). The supplied swatch
filenames carry November 7 timestamps. No new photos, uploads, installation,
printer actions, or changes to production measurement/naming code.

## Decision

Continue the RAW investigation, but do not ship a new correction yet. The
first RAW comparison omitted real spatial corrections supplied by this
camera. Applying them improves the card result. Separately, the Bambu purple
swatch demonstrates why a better average card fit is not a sufficient
acceptance criterion. No additional swatch sorting is needed.

## What was missing from our RAW diagnostic

The station DNG contains fractional 2x2 black levels
`255.76, 255.75, 255.75, 255.74` and four stage-2 GainMap opcodes, one
per CFA position. Each map has 25x33 entries and row/column pitch 2.
The original rawpy inspection used integer black level 255 and no maps.

`tools/dng_shading.py` now reads the actual file metadata, subtracts the
fractional black levels through the existing normalization, and applies
the stage-2 bilinearly interpolated gains before averaging Bayer cells.
The interpolation uses full-image relative coordinates at pixel centers,
edge replication, and each opcode's area/pitch. Sequential maps multiply.
The station map gains range from 1.00028 to 3.47676 over the entire image;
this is not a claim about gains at a particular card patch. Original
sensor floor/saturation diagnostics remain based on pre-gain sensor values.
Overrange corrected values are preserved, not mistaken for clipped sensor
sites. This is opt-in through `--dng-shading`; baseline outputs are intact.

The experimental reader deliberately rejects cropped active areas, extra
IFDs, black deltas, linearization tables, stage-1 opcodes and unsupported
stage-2 opcodes. It is not a general DNG implementation. Stage-3 geometric
warp exists in this capture but is not applied: sampling remains on the
independently marked unwarped RAW image. White balance, camera matrices,
full demosaic and a complete color-managed DNG rendering are still absent.
A global channel scaling or invertible matrix can be absorbed by the fitted
3x3; a spatially varying channel correction cannot generally be.

Specification: Adobe DNG 1.7.1, chapter 7, GainMap (pages 115-116), and
the pixel-center conventions described for the consistent map coordinates
on page 72.

## Same capture, same all-18 held-out comparison

All 18 manufacturer references remain included, with the same independent
JPEG/RAW corners, 17x17 sampling, brightness trim and zero-offset matrix.
Each patch is predicted from the other 17. Smaller Delta E 76 is better.

| Input and mapping | Mean | Yellow | Cyan | Neutral mean | Worst |
| --- | ---: | ---: | ---: | ---: | ---: |
| JPEG, production-like ridge .003 | 13.31 | 34.15 | 35.24 | 8.16 | 35.24 |
| Initial RAW, unregularized matrix | 16.60 | 39.54 | 23.35 | 9.17 | 39.54 |
| Fractional-black + shaded RAW, same matrix | 12.83 | 27.79 | 20.73 | 5.90 | 27.79 |

The unregularized JPEG matrix gives mean 13.31, yellow 34.08 and cyan
35.23; regularization does not explain this comparison. Shifting patch
centers +/-0.015 gives corrected RAW means 12.74-13.21, yellow 28.11-29.61
and cyan 20.21-21.10. Untrimmed medians give mean 12.73, yellow 27.42,
cyan 19.76. The direction survives these sampling changes.

This is one RAW capture, not independent filament truth or cross-phone
validation. The D65/2-degree manufacturer-reference assumption remains
unverified. These results do not establish the underlying phone/light/card
cause or guarantee basic names. They do establish that our previous
unshaded RAW result was incomplete.

## Bambu swatch benchmark

`tools/fixtures/bambu-swatches.json` records six readable material/ID
combinations, manually inspected face-only ROIs, nominal catalog values,
predeclared basic-name expectations, and unverified cases. Four photos are
used. Other photos/cases are not silently scored. BambuStudio's official
`resources/profiles/BBL/filament/filaments_color_codes.json` snapshot SHA-256:

`b051786e40ecd3202c192465112c41fe23364b19d5ff2eeffcca4a2a02beef88`

The tool verifies that snapshot and all six identities before measuring.
Images and the catalog bulk stay outside the repo/APK. No swatch value or
expected name enters the fitted correction. There is no AI or numeric
basic-name classifier here yet; expected names are future acceptance cases.

| Material / ID | Catalog name | Basic-name expectation |
| --- | --- | --- |
| PLA Basic 10203 | Pink | Pink |
| PLA Matte 11201 | Sakura Pink | Light Pink or Pink |
| PLA Basic 10700 | Purple | Purple |
| PLA Tough 12102 | Gray | Gray or Dark Gray; preserve blue/gray ambiguity |
| PLA Basic 10603 | Cyan | Blue or Sky Blue |
| ABS 40400 | Yellow | Yellow |

Do not infer unknown IDs from appearance. PETG 30601/30602 were not in the
downloaded catalog; the dark-red photo's digits need better verification.
Lavender Blue 12700 is a boundary case, not a crisp correctness target.
These are development benchmarks, not an untouched holdout. No certified
physical Lab values are claimed for the plastic swatches: catalog hex is
a nominal display reference.

### Important counterexample

The exploratory all-18 JPEG ridge fit (no exclusions) changes Purple 10700
from Lab approximately `(36.3, 23.9, -47.3)` to `(51.4, -1.2, -47.5)`.
Its nominal catalog Lab is `(37.5, 40.6, -57.7)`. The shift removes the
positive a* component and moves toward blue rather than preserving purple.
Distance from the nominal catalog value increases from 19.69 to 45.17.
This is a warning sign, not a certified physical color error or a measured
AI naming failure. Changing all card sampling centers +/-0.015 preserves
the effect (corrected a* stays between -1.55 and -1.07). Visually reviewed
ROIs are inside the swatch faces, away from text/holes/edges; all 18 card
boxes were also checked.

For context, nominal catalog distances before/after correction are:
Pink 11.94/5.89; Sakura Pink 17.98/13.56; Gray 4.19/8.04;
Cyan 17.05/20.74; Yellow 20.46/25.12. Do not summarize these as an accuracy
percentage or optimize a model to these six values. This fit is not exactly
the installed production path, which performs consistency exclusions.
We have not yet tested RAW swatches: these supplied files are JPEGs.

## Next acceptance gate

1. Capture the existing swatch fan and card together once using the app
   paired RAW+JPEG mode. No new swatches, sorting, exact station or labels
   required; retain visible faces for the pink, purple and gray cases.
2. Repeat these independently marked ROIs on that pair, using the shaded
   RAW pipeline and all readable reference patches. Check purple/pink and
   neutrals as well as yellow/cyan. Preserve both original and corrected
   values and explain any underdetermined/unsupported result.
3. If it helps actual swatches without harming the basic distinctions,
   integrate a capability-gated on-device RAW measurement path. Use each
   camera's metadata, not Pixel aperture/model constants; unsupported
   devices remain explicitly approximate JPEG, not a silent RAW fallback.
   Keep this strict offline decoder out of the Android app.
4. Add provider-neutral constrained naming, with the user's plain vocabulary
   and correction/quality context. Preserve alternatives when raw/JPEG or
   correction candidates disagree. AI must not fabricate missing spectral
   information or turn a shaky purple measurement into confident blue.

## Reproduction and validation

Use the existing private local Python environment and
`tools/requirements-raw.txt`. For the new RAW variant:

```powershell
python tools/inspect-raw-capture.py PRIVATE_CAPTURE.dng --output-directory PRIVATE_NEW_DIRECTORY --dng-shading
python tools/compare-raw-card.py PRIVATE_NEW_MANIFEST.json
```

Keep the original manifest; copy it, change `raw_sensor_npz` and
`output_directory`, and set a descriptive `raw_processing` field. The
paired station experiment is saved locally under
`%LOCALAPPDATA%/SpoolLabeler/raw-fixtures/station/shading/`.

```powershell
python tools/check-swatch-colors.py --image-directory PRIVATE_IMAGES --catalog PRIVATE_CATALOG.json --output-directory PRIVATE_OUTPUT
python -m unittest discover -s tools -p "test_*.py"
```

The swatch outputs include `swatch-results.json`, annotated face-only ROIs,
rectified numbered card boxes, and four card-sampling perturbations. Private
outputs are under `%LOCALAPPDATA%/SpoolLabeler/swatch-fixtures/measurement/`.
Synthetic tests verify interpolation/edge handling/CFA pitch, malformed
opcodes, fractional black mapping, unsupported metadata, gain-independent
clipping reports, ROI bounds, vocabulary, and independence from catalog
targets. All 19 Python tests pass. All 89 Android JVM tests were rerun with
private fixtures enabled and passed with zero skips. Android lint passed.
Python compilation and tracked-file whitespace checks also passed.
