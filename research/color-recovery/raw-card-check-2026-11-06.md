# First paired station-card check: November 6, 2026

User capture: `spool-capture-7766817641927843259` (DNG + JPEG).
Private images, sensor arrays, independently marked corner manifest, sampling
review and numerical output are outside the repository under the local
SpoolLabeler RAW fixture directory. No upload or new APK installation.

## Procedure

- Decode actual DNG sensor samples using the previously tested RAW tool.
- Rotate the Bayer-cell arrays clockwise once using the DNG orientation.
- Independently mark JPEG and RAW outer card corners. Their framing differs.
- Visually inspect rectified card previews: all 18 numbered sample boxes
  are on the intended patches.
- JPEG: EXIF orientation, ICC-to-sRGB conversion (this file declares sRGB),
  Pillow resize to longest 1600, 17x17 patch sampling with the existing
  darkest-10%/brightest-20% brightness trim and channel medians.
- RAW: black-normalized sensor-native floating-point RGB, sampled and
  trimmed in its own channel space. No camera matrix, white balance, DNG
  opcode or lens-shading processing.
- Read the 18 manufacturer Lab references directly from DkcProReference.kt.
  The existing D65/2-degree assumption is unchanged.
- For each patch, fit the other 17 and predict the omitted patch. Keep
  all 18 patches: no consistency-based or other exclusions.
- Compare the same zero-offset 3x3 least-squares mapping for JPEG and RAW.
  This is an exploratory diagnostic, not an alternate production model.
- Also run the JPEG .003 identity-ridge mapping to match production math
  before exclusions. A JVM regression confirms the offline JPEG sampling
  and ridge results match production Kotlin to 1e-7 on the same fixture.

No hyperparameters were selected from this capture. Leave-one-patch-out
errors are not independent filament ground truth or validation on another
phone, light, card or photograph.

## Results

Delta E 76 held-out errors; smaller is better.

| Mapping | All-patch mean | Yellow | Cyan | Neutral mean | Worst patch |
| --- | ---: | ---: | ---: | ---: | ---: |
| JPEG, production-like ridge | 13.31 | 34.15 | 35.24 | 8.16 | 35.24 |
| JPEG, unregularized matrix | 13.31 | 34.08 | 35.23 | 8.18 | 35.23 |
| RAW, unregularized matrix | 16.60 | 39.54 | 23.35 | 9.17 | 39.54 |

The simple RAW mapping improves cyan but worsens yellow, neutrals on
average, and the overall mean. It is not ready to replace production.

Shifting every patch center +/-0.015 along either card axis did not reverse
the comparison: JPEG means 13.22-13.40, RAW 16.51-17.09; JPEG yellow
33.88-35.44, RAW 39.78-41.53; JPEG cyan 34.40-35.42, RAW 23.35-24.82.
Using untrimmed channel medians also preserves the result (JPEG mean
13.36; RAW mean 16.69). Sampling precision/trim choice alone does not
explain this observation.

## Information versus color-space coordinates

In the sampled RAW yellow and cyan patches, none of the sampled sensor
sites is at/below its reported black level or at/above its white level.
These patches are not simply missing sensor signal through floor or
saturation in this capture. This does not establish sufficient information
for any desired accuracy, or rule out spectral/illumination limitations.

JPEG cyan has a median sRGB red component of zero; 90.7% of its sampled
pixels have red <=1/255. RAW cyan has positive sensor red, but **sensor
red is not the same coordinate as sRGB red**. Do not equate those numbers
or present the zero JPEG component as proof of a sensor fault.

Under our assumed D65 reference conversion, the published cyan Lab maps
to linear sRGB approximately (-0.1991, 0.3433, 0.6384); yellow maps to
(1.2097, 0.7700, -0.0125). Both are outside display sRGB. Gamut clipping
is therefore a plausible contributor to JPEG representational limits,
not evidence that the card readings should be thrown away. Fits and Lab
validation retain out-of-gamut values, without display clipping. The
manufacturer reference illuminant remains unspecified.

## Next boundary

RAW capture provides a useful investigation path, not a solved correction.
Keep JPEG measurements identified as such. Further work should investigate
the complete RAW rendering/calibration path and light/reference assumptions,
and evaluate any alternative against all readable patches and new captures.
Do not promote a model because it fits this one image or because exclusions
make the remaining error smaller. No manufacturer reference was changed.

Reproduction: install tools/requirements-raw.txt, inspect the DNG, and call
`python tools/compare-raw-card.py PRIVATE_MANIFEST.json`. The manifest
contains `jpeg`, `raw_sensor_npz`, `raw_rotate_quarter_turns_ccw`, independent
`jpeg_corners`/`raw_corners` (normalized canonical clockwise order), and
`output_directory`. Outputs include all per-patch readings, channel
floor/saturation fractions, held-out errors, sensitivity checks and a
sampling-review image.

Tests: nine Python RAW inspection/comparison tests plus the optional JVM
paired-JPEG regression. Set `SPOOL_LABELER_PAIRED_JPEG_FIXTURE` to the
1600-long-edge private ARGB fixture to run that regression.
