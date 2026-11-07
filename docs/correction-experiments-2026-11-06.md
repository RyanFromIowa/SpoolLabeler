# Correction model experiments — November 6, 2026

## Protocol

Test-only `CorrectionModelExperimentTest` compares six zero-offset mappings on eleven private captures: five original shelf images, five lighting/angle images, and one recovered rim-shadow capture. Card regions are the existing manual fixtures, except the recovered capture uses the established detected card. Patch sampling, full-black/full-white clipping gate and unevenness gate match production. All initially usable patches participate; no consistency outliers are discarded for the comparison.

For every model and photo, fit from all but one usable patch and predict the omitted patch. Aggregate the per-photo means equally across photos. The baseline reproduces production `LinearColorCorrection.heldOutErrors` to 1e-8. This compares model/reference agreement, not independent filament color accuracy. These are development fixtures used to choose directions, not a new held-out validation corpus.

Models use the same ridge-to-identity convention. Baseline uses linearized RGB with three features and penalty 0.003. Encoded-matrix fits directly in encoded RGB. Root variants add sqrt(RG), sqrt(RB), sqrt(GB), with either linearized or encoded input/output. Root-linear-regularized raises the common penalty to 0.03. Quadratic-linear adds R², G², B², RG, RB, GB. All variants deliberately omit an additive constant.

Root-polynomial features follow Finlayson, Mackiewicz and Hurlbert (2015), DOI 10.1109/TIP.2015.2405336. Author manuscript/abstract: https://ueaeprints.uea.ac.uk/id/eprint/52673/ . The paper motivates an experimental candidate; it does not validate this phone's processed JPEGs or our implementation settings.

## Results

All values below are Delta E76 prediction mismatches under the app's assumed D65 / 2-degree reference convention. They are not guaranteed real-world color differences.

| Model | Mean over all patches | Yellow mean | Cyan mean | Neutral-row mean | Black-patch mean | Worst cyan | Photos with lower overall mean than baseline |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Linear baseline | 13.60 | 33.30 | 31.91 | 9.30 | 8.27 | 41.58 | — |
| Encoded matrix | 34.92 | 114.77 | 65.26 | 31.19 | 14.51 | 99.14 | 0/11 |
| Root linear | 17.53 | 87.36 | 48.69 | 8.51 | 7.86 | 317.93 | 3/11 |
| Root linear, regularized | 11.27 | 15.21 | 27.83 | 8.49 | 7.87 | 61.12 | 10/11 |
| Root encoded | 20.38 | 39.02 | 47.68 | 11.44 | 10.01 | 149.60 | 0/11 |
| Quadratic linear | 14.64 | 27.55 | 52.17 | 7.22 | 12.70 | 307.97 | 5/11 |

The regularized root candidate improves average results and preserves zero output for zero input. Its neutral/black reference prediction averages are slightly better than baseline. All tested full fits have nondecreasing lightness along an exposure-scaled observed-white ramp. These checks do not establish the accuracy of unmeasured dark filament.

The failure matters: in the glare-heavy `231420406` capture, the regularized root cyan held-out error rises from 32.39 to 61.12, while mean mismatch rises from 16.08 to 17.04. Yellow also worsens in `231457437` (50.34 to 52.28). Lower average error alone is insufficient to promote the model. Less regularized and quadratic candidates have much larger held-out failures. Do not choose a model on its fit to the same patches it learned from, tune per-photo parameters against omitted target colors, or switch adaptively without nested validation.

## Decision and app update

Production correction remains the existing zero-offset 3-by-3 linear mapping. The root candidate stays test-only; no new camera mode, light requirement, calibration reference, or dependency is introduced.

Version 0.4.3-dev fixes reporting without changing numerical correction or acceptance thresholds:

- Preserve each initially usable patch's initial leave-one-out error, including patches later excluded.
- Distinguish a genuinely used/agreeing patch from a high-error patch retained because removing all flagged patches would violate minimum reference coverage.
- Show explicit warnings naming poorly predicted card colors, whether excluded or retained. Do not imply a reasonable fit of remaining patches validates those colors on filament.
- Clarify that X means excluded, not automatically glare. Show initial and final held-out errors separately in diagnostics.

The method metadata changes to `jpeg-srgb-zero-offset-linear-trimmed-v2` to identify enhanced reporting; fitting coefficients and gates are unchanged. The build is not installed as part of this investigation.

## Reproduce

Set `SPOOL_LABELER_FIXTURE_DIR`, `SPOOL_LABELER_LIGHTING_FIXTURE_DIR` and `SPOOL_LABELER_RIM_SHADOW_FIXTURE` to existing private fixture paths. With JDK 17 configured, run `.\gradlew.bat testDebugUnitTest --tests '*CorrectionModelExperimentTest' --console=plain`. Optional datasets not configured are omitted; the test skips if none are available. JUnit XML output lines start with `MODEL` and contain filename, model, patch count, mean, yellow, cyan, neutral mean, black error, and white-ramp reversal count.
