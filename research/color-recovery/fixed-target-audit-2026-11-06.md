# Fixed-target color audit — November 6, 2026

## Working assumptions

The DKC-Pro card references and verified Bambu catalog colors are accepted as accurate working targets. We are investigating lighting, capture, and processing, not questioning those targets. The task is to recover a single color; LLM naming is out of scope.

Nine observations cover eight product identities across five processed JPEGs. Both observations of PLA Basic 10700 remain together in product-group cross-validation. Each observation has equal weight in the summaries. The closeup establishes the paired swatches as PLA Matte 11700, PLA Basic 10700, and ABS 40701; it is not an additional measurement observation.

Catalog snapshot SHA-256: `b051786e40ecd3202c192465112c41fe23364b19d5ff2eeffcca4a2a02beef88`.

## Finding: the correction introduces the purple shift

The audit reproduces Android's per-patch clipping/unevenness gates and consistency exclusions, rather than assuming all 18 patches are used. The real Kotlin MeasurementEngine agrees with the exported pixel audit to within 1e-6 for sampled RGB, corrected Lab, and selected patch indices. This localizes the observed failure to the current correction's transfer from card to swatch, not to Python alone. It does not yet distinguish illumination geometry from camera processing or modeling assumptions.

| Accepted target | Sampled JPEG | JPEG error | Experimental card correction | Corrected error |
| --- | --- | ---: | --- | ---: |
| PLA Basic 10203 Pink #F55A74 | #D53C51 | 11.94 | #FF6376 | 6.74 |
| PLA Matte 11201 Sakura Pink #E8AFCF | #BF8595 | 17.98 | #EFB0BB | 11.31 |
| PLA Basic 10700 Purple #5E43B7, earlier | #484CA2 | 19.69 | #236FD4 | 27.94 |
| PLA Tough 12102 Gray #515A6C | #4A5063 | 4.19 | #5D697D | 6.25 |
| PLA Basic 10603 Cyan #0086D6 | #005DAB | 17.05 | #007CCB | 5.66 |
| ABS 40400 Yellow #FCE900 | #DDBD05 | 20.46 | #FFE746 | 17.89 |
| PLA Matte 11700 Lilac Purple #AE96D4, paired | #9277D8 | 22.90 | #A9B8FF | 16.73 |
| PLA Basic 10700 Purple #5E43B7, paired | #6754C4 | 7.19 | #7899EA | 42.26 |
| ABS 40701 Lavender #7248BD, paired | #764CBA | 4.23 | #8690DF | 37.53 |

Errors are Delta E76 against the accepted catalog targets, not held-out card residuals. Display hex clips corrected RGB to sRGB; corrected Lab error uses the unclipped result. The two purple paired observations show why a good card fit is not the acceptance gate we need.

## Candidate comparison

| Method | Mean target error | Worst target error |
| --- | ---: | ---: |
| Sampled camera JPEG | 13.96 | 22.90 |
| Current app correction with exclusions | 19.15 | 42.26 |
| Linear correction, all 18 patches | 24.33 | 45.17 |
| Neutral-only diagonal exposure / white balance | 14.81 | 25.66 |
| Neutral-only power curve | 13.22 | 31.94 |
| Affine correction | 24.91 | 45.65 |
| Existing regularized root-polynomial candidate, 0.03 | 23.38 | 44.65 |
| Swatch-trained global matrix, product-group held out | 22.76 | 75.20 |

The fitted card-only candidates never train on the swatch targets. The last row is a separate exploratory profile trained on other product groups, not a runtime lookup or a promoted model. These captures were used for model comparison, so this is development evidence, not unseen validation. The slightly better average for neutral-power does not justify its larger worst-case failure.

## Development decision: 0.5.1-dev

Use the robust sampled camera JPEG sRGB as the one primary estimate, method `camera-jpeg-srgb-trimmed-v1`. Derive its Lab from that same RGB. Retain the existing card correction, patch residuals, and method as explicitly experimental diagnostics. Do not send the experimental correction to a future naming stage by accident: consumers should use `primaryEstimate`, not legacy `correctedRgb` or `correctedLab`.

No correction fitting, quality thresholds, or detector logic changed. Existing UNABLE results still suppress the primary estimate, including card-validation failures. The primary estimate is therefore not yet a card-independent measurement mode. No per-product runtime exceptions, catalog snapping, or LLM calls were added. This establishes a less damaging baseline; it does not finish color recovery.

## Next discriminating experiment

1. Put the card and identified swatch faces in the same plane and orientation, under unchanged light. Preserve identities and mark independent face-only ROIs.
2. Capture paired JPEG/DNG without moving the arrangement; repeat before changing lighting. Keep the existing arrangement as the comparison, rather than silently replacing it.
3. Evaluate accepted-target errors for sampled JPEG and the unchanged card correction. Compare neutral exposure, chromatic errors, clipping, and within-face variation separately.
4. If alignment materially restores transfer, investigate illumination geometry. If it does not, isolate rendering / color-transform stages with the paired data. A DNG contains valid ColorMatrix and ForwardMatrix metadata even though rawpy's rgb_xyz_matrix accessor returned zeros; do not treat that accessor as proof of missing metadata.
5. Promote a correction only after it improves the fixed-target benchmark without reintroducing the purple failure, then validate on captures not used to choose it. Choose a numeric acceptance threshold before that validation.

No new capture or device installation was performed for this audit.

## Validation

- Python: 36 tests passed, including six audit tests.
- Android JVM suite with private measurement, lighting, rim-shadow, and swatch-audit fixtures: 91 tests, 89 passed, one failed, one skipped. The new primary-estimate and actual-engine swatch-audit tests pass. The paired-JPEG optional test skips because its fixture variable was not set.
- The failure is `RimShadowPhotoTest.lightFilamentSampleComesFromBroadWrapInsteadOfRimShadow`: detected sample bottom 0.60067 exceeds the asserted 0.59 boundary for the supplied station fixture. It fails before calling MeasurementEngine; detector code and boundary assertions were not changed. This remains a separate detector/fixture issue, not a passing full suite.
- `assembleDebug` succeeds. `lintDebug` completes with 14 warnings and no errors. VersionCode 12 / 0.5.1-dev is built, not installed.

## Reproduction

Private inputs stay under LocalAppData/SpoolLabeler and are not bundled with the APK. Fixture identities and separate JPEG/RAW regions are in tools/fixtures/bambu-swatches.json and tools/fixtures/bambu-paired-swatches.json.

~~~powershell
& "$env:LOCALAPPDATA\SpoolLabeler\raw-tools-venv\Scripts\python.exe" tools/audit-color-targets.py `
  --swatch-directory "$env:LOCALAPPDATA\SpoolLabeler\swatch-fixtures" `
  --paired-manifest "$env:LOCALAPPDATA\SpoolLabeler\raw-fixtures\swatches-pair\paired-card-manifest.json" `
  --catalog "$env:LOCALAPPDATA\SpoolLabeler\swatch-fixtures\bambu-official-catalog.json" `
  --output-directory "$env:LOCALAPPDATA\SpoolLabeler\analysis\fixed-target-audit"
$env:SPOOL_LABELER_SWATCH_AUDIT_DIR = "$env:LOCALAPPDATA\SpoolLabeler\analysis\fixed-target-audit"
.\gradlew.bat testDebugUnitTest --tests '*SwatchTargetAuditTest' --console=plain
~~~

The generated fixed-target-audit.json is the detailed result; android-audit.csv and five big-endian ARGB files reproduce actual Kotlin behavior. The optional audit test skips without the environment variable.
