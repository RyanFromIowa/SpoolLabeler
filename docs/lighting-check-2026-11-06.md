# Card consistency investigation — November 6, 2026

## Scope and method

Five supplied JPEGs cover various LED/incandescent lights and angles. Exact bulb assignments were not supplied, so use filenames rather than guessing light types. The captures do not isolate one variable. Three images show no spool; this is card-only analysis, not a filament accuracy test.

All 18 reference values and their ordering match page 5 of the manufacturer's DKC-Pro guide, checked visually. Its Lab illuminant/observer remains unspecified; D65 / 2 degrees is still an app assumption.

JPEG orientation/profiles were normalized to sRGB with longest side 1600. Canonical card corners are manually marked in `app/src/test/resources/lighting-fixtures.csv`, including upside-down/sideways cards. Rectified previews with exact sampling boxes were inspected: all boxes fall in their intended patches. This isolates consistency from the upright automatic detector. The current Kotlin measurement pipeline uses a dummy non-card background rectangle; its color is ignored.

## Initial leave-one-out mismatch (Delta E76)

| Filename suffix | Yellow | Cyan | Exclusion threshold | Yellow/cyan action | Other exclusions |
| --- | ---: | ---: | ---: | --- | --- |
| 231401691 | 29.9 | 30.0 | 22.0 | Both excluded | None |
| 231403241 | 28.0 | 27.3 | 21.8 | Both excluded | None |
| 231420406 | 41.8 | 32.4 | 24.1 | Both retained despite high errors | Uneven/glare: 13, 14 |
| 231442952 | 37.5 | 28.5 | 27.6 | Both excluded | None |
| 231457437 | 50.3 | 41.6 | 32.1 | Both excluded | Uneven/glare: 7 |

These are current-model/reference prediction mismatches, not independently measured color accuracy. Shifting all sample centers +/-0.015 in each card axis leaves both yellow and cyan above the recomputed threshold in every photo and every shift.

Neither patch triggers the existing uneven-brightness or full-black/full-white clipping exclusions in any photo. That does not rule out uniform reflection or individual-channel clipping. Cyan's sampled median red is 0 in four photos and 1/255 in the other. The clipping statistic requires all channels near black/white, so does not flag that boundary. This is processed-JPEG evidence, not proof of sensor clipping or defective hardware.

The third photo exposes an existing reporting limitation: consistency outliers are removed only if removing the whole proposed set preserves at least 12 total and seven colored patches. Four colored outliers (7, 8, 10, 15), after two initial glare exclusions, would leave only six colored patches. Consequently no consistency outliers are removed, and yellow/cyan are labeled used despite high errors. A missing X does not prove agreement. Production behavior was not changed.

## Interpretation

The mismatch recurs across varied captures and survives modest sampling shifts. Lighting/viewing conditions affect it, but these photos cannot distinguish illumination, reflection, camera processing, reference convention, or limitations of zero-offset linear correction. Do not replace manufacturer values, declare a phone fault, or relax thresholds on this evidence. A reasonable fit of the remaining patches does not establish reliable correction of yellow/cyan filament.

Before naming integration, investigate saturated-color correction and make high-error-but-retained patches explicit. Alternative models need held-out checks and dark/neutral preservation, not simply a better in-sample fit.

## Reproduce

Keep photos/pixels outside the repo/APK. Name originals as attached and prepare using `python tools/prepare-measurement-fixtures.py <directory>`. The converter now also accepts one JPEG and `--output-directory`. Set `SPOOL_LABELER_LIGHTING_FIXTURE_DIR` to that private directory and run `.\gradlew.bat testDebugUnitTest --tests '*LightingPhotoTest' --console=plain` with JDK 17 configured. The test skips when unset. Its JUnit XML logs contain `LIGHTING_SUMMARY`, `LIGHTING_PATCH` and `LIGHTING_SHIFT` records.
