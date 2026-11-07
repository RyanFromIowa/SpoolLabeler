# Final saved-data color-recovery diagnosis: November 7, 2026

## Decision

The saved-data investigation is complete for the two reviewed candidates and the bounded diagnostic extensions below. No tested card-only correction is supported as a reliable actual-filament-color recovery method. This is not proof that card-based correction is impossible. It is a failed acceptance result on this evidence, not a request to keep trying formulas indefinitely.

Adding other known plastic swatches from the same capture materially improves withheld-plastic recovery with the smooth method, especially RAW, but does not establish a general solution. The checked plastic identity is never used to fit or tune its own correction. There are no such extra verified plastic anchors in the 13 winding captures, so the assisted result cannot be applied honestly to those spools.

## Scope and protocol

All 29 saved captures and 44 available capture/modes were diagnosed. Existing originals, card targets, ROIs and failures are retained. No new photos, product snapping, naming changes, app changes or deployment. Numerical errors use unclipped D65/2-degree XYZ/Lab; display hexes alone can conceal error. These are development diagnostics, not untouched final validation or calibrated uncertainty intervals.

The card is the trusted fitting data. Card holdouts test whether its discrepancies support prediction of a reference not used to fit that prediction. Independent plastics test transfer to material outside the card. Neither changes or contests the accepted targets.

1. Nested card leave-one-patch-out: each outer patch is removed before the smoothing parameter is selected with inner card-only holdouts. The original shading check is separately reported at known target luminance, not as recovered lightness.
2. Representation ablations: change the smooth output from XYZ to Lab; for JPEG also change the input from encoded to inverse-sRGB values. These test conditioning/representation, not newly literature-validated algorithms. The Lab variant uses the same smoothing grid, selected on card-only Lab error.
3. Physical-quality ablation: exclude a measured patch if more than 25% of samples in any channel are near the floor or saturation, without changing its accepted target. Compare smooth and shading with the full-card originals. This is a diagnostic threshold, not an agreed production gate.
4. Swatch-assisted leave-one-identity-out: fit all current-image card patches plus every other verified plastic identity in that image; withhold the checked identity entirely. No cross-capture use of the repeated Purple identity. Parameter selection sees only training references, never the held-out product. Seven JPEG observations and three paired RAW observations are eligible; the two singleton JPEG cases remain in the card-only totals.

## Withheld-card results

Mean and worst full Delta E76 over all outer card predictions, including the difficult legacy images. These are card prediction errors, not filament accuracy.

| Input / method | Card predictions | Mean | Worst |
| --- | ---: | ---: | ---: |
| jpeg/smooth_nested | 522 | 24.79 | 438.82 |
| jpeg/smooth_lab_nested | 522 | 14.13 | 78.42 |
| jpeg/linear | 522 | 15.15 | 180.38 |
| raw/smooth_nested | 270 | 15.30 | 44.33 |
| raw/smooth_lab_nested | 270 | 23.29 | 61.68 |
| raw/linear | 270 | 14.77 | 44.29 |

The original smooth JPEG in-sample fit averages 0.22 Delta E76, but nested prediction averages 24.79. Thus fitting the card tightly did not make its correction predict even other card colors reliably. Lab-space fitting improves this diagnostic, but the plastic results below still fail.

The original shading held-out chromatic-only means are 17.39 for JPEG and 15.14 for RAW. JPEG includes a severe legacy outlier; this is not a full-lightness score and must not be compared as if it were the full-error table.

## Independent plastic: all available checks

| Input / method | Observations | Mean full Delta E76 | Worst |
| --- | ---: | ---: | ---: |
| jpeg/observed | 9 | 13.96 | 22.90 |
| jpeg/smooth | 9 | 27.94 | 48.67 |
| jpeg/shading | 9 | 24.40 | 46.14 |
| jpeg/linear_control | 9 | 24.34 | 45.13 |
| jpeg/root_control | 9 | 23.26 | 44.63 |
| jpeg/production_control | 9 | 19.05 | 42.25 |
| jpeg/smooth_lab | 9 | 23.75 | 45.61 |
| jpeg/smooth_linear_input | 9 | 25.22 | 50.38 |
| jpeg/smooth_floor_gated | 9 | 29.51 | 60.67 |
| jpeg/shading_floor_gated | 9 | 18.12 | 37.44 |
| raw/smooth | 3 | 32.12 | 43.79 |
| raw/shading | 3 | 35.16 | 46.29 |
| raw/linear_control | 3 | 33.76 | 45.45 |
| raw/root_control | 3 | 58.83 | 71.24 |
| raw/smooth_lab | 3 | 38.80 | 42.50 |
| raw/smooth_floor_gated | 3 | 32.12 | 43.79 |
| raw/shading_floor_gated | 3 | 35.16 | 46.29 |

No card-only extension beats the uncorrected JPEG mean on the nine accepted observations. Floor gating helps shading relative to its original version, but Purple still fails. No RAW patch triggers this gate, so RAW floor-gated outputs exactly reproduce the original candidates. This does not establish that sensor measurements or illumination are otherwise ideal. The floor-gated shading fit on legacy 231420406 JPEG reaches its iteration cap; its warning and output are retained. All assisted fits converge; no capture/mode fails or is dropped.

## Swatch assistance: matched observations only

The JPEG assisted subset has seven observations (not nine). The RAW subset is the same three paired plastics used in the earlier benchmark. Smaller error is better; improvement relative to a failed correction is not automatically improvement over the camera.

| Subset / method | Observations | Mean full Delta E76 | Worst |
| --- | ---: | ---: | ---: |
| jpeg subset / camera JPEG | 7 | 14.54 | 22.90 |
| jpeg / assisted smooth | 7 | 17.56 | 47.00 |
| jpeg / assisted shading | 7 | 19.40 | 37.62 |
| jpeg / assisted smooth_lab | 7 | 15.56 | 36.18 |
| raw subset / camera JPEG | 3 | 11.44 | 22.90 |
| raw / assisted smooth | 3 | 12.48 | 20.23 |
| raw / assisted shading | 3 | 30.55 | 39.55 |
| raw / assisted smooth_lab | 3 | 20.11 | 42.36 |

For example, held-out Lavender 40701 is corrected to #7843B4 in assisted JPEG and #7B4DB8 in assisted RAW, against #7248BD. However, held-out Purple 10700 still has full Delta E76 16.52 in assisted JPEG and 20.23 in assisted RAW. Assisted RAW smooth chromatic-only error also improves from 33.00 to 13.66, so this is not only lightness improvement. These examples support a material-anchor research direction, not a deployable winner. Selecting it after seeing these outcomes also means further checking would need genuinely held-out evidence.

### Every assisted checking case

| Capture / input / identity | Target | Camera JPEG | Assisted smooth | Assisted shading | Assisted Lab smooth |
| --- | --- | --- | --- | --- | --- |
| swatches-1/jpeg/10203 | #F55A74 | #D53C51 / 11.94 | #EF7C85 / 17.15 | #FA5473 / 3.86 | #FE6A78 / 6.79 |
| swatches-1/jpeg/11201 | #E8AFCF | #BF8595 / 17.98 | #E8BBC1 / 14.37 | #EEB5C0 / 10.90 | #F1B1C0 / 9.68 |
| swatches-4/jpeg/10603 | #0086D6 | #005DAB / 17.05 | #0086BA / 47.00 | #008BD6 / 9.09 | #0082B3 / 36.18 |
| swatches-4/jpeg/40400 | #FCE900 | #DDBD05 / 20.46 | #FFE300 / 15.72 | #FFE100 / 19.20 | #FFE400 / 18.62 |
| swatches-5/jpeg/11700 | #AE96D4 | #9277D8 / 22.90 | #ACA4DC / 7.65 | #92AFFF / 23.34 | #A08BE8 / 17.91 |
| swatches-5/jpeg/10700 | #5E43B7 | #6754C4 / 7.19 | #6561C3 / 16.52 | #7396F5 / 37.62 | #645FC5 / 14.83 |
| swatches-5/jpeg/40701 | #7248BD | #764CBA / 4.23 | #7843B4 / 4.48 | #898EEA / 31.78 | #7348B4 / 4.88 |
| swatches-5/raw/11700 | #AE96D4 | #9277D8 / 22.90 | #A8A9F2 / 11.13 | #A2B0FF / 18.15 | #7398FF / 42.36 |
| swatches-5/raw/10700 | #5E43B7 | #6754C4 / 7.19 | #5E66C5 / 20.23 | #7E96EB / 39.55 | #5C62CA / 15.82 |
| swatches-5/raw/40701 | #7248BD | #764CBA / 4.23 | #7B4DB8 / 6.09 | #948FE4 / 33.96 | #744BBC / 2.14 |

## All 13 winding captures: diagnostic outputs, not scored truth

These captures lack exact verified winding targets and same-capture extra plastic anchors. Keep the outputs as exploratory, not recovered actual colors. The following is the floor-gated shading ablation; original and all other variants remain in diagnosis.json. Shading lightness remains unresolved.

| Sample | Camera JPEG | Floor-gated shading JPEG | Floor-gated shading RAW |
| --- | --- | --- | --- |
| alpha-001 | #66615E | #757874 | #656A67 |
| alpha-002 | #DC8050 | #ED995C | #E18D5A |
| alpha-003 | #4F4BBD | #4F60E3 | #4975C8 |
| alpha-004 | #AE0121 | #B81C2E | #B60032 |
| alpha-005 | #3C3A3A | #504E47 | #635F58 |
| alpha-006 | #4F2294 | #413FAD | #55509E |
| alpha-007 | #1183C7 | #15A6ED | #00A2D5 |
| alpha-008 | #06804C | #5B9C50 | #34944C |
| alpha-009 | #F1B53C | #FFDB30 | #FFDC30 |
| alpha-010 | #A67875 | #CF988B | #C8958D |
| alpha-011 | #EE9775 | #FFC189 | #FFC98E |
| alpha-012 | #0499CF | #4AC2F0 | #00B2D7 |
| alpha-013 | #E97D36 | #FF9B3B | #FFAE30 |

## What is resolved, and what is not

- The failure is not solely poor transfer after excellent predictive calibration: withheld-card prediction itself is weak, despite a tight smooth training fit.
- JPEG near-floor channels are a measured issue, and physical exclusion partly helps one candidate. They are not the sole explanation: RAW regressions remain without any patches failing that gate.
- Input/output representation changes do not rescue all independent checks. Scalar shading compensation and removal of lightness from the earlier comparison do not eliminate purple chromatic errors.
- Extra same-capture known plastic anchors demonstrably help smooth interpolation on withheld plastics. This does not identify a unique physical cause, prove a particular material model, or provide the absent anchors in the winding captures.
- Spatial illumination color, material/spectral response, rendering, and the remaining RAW processing stages are not isolated by these saved arrangements. Do not assert one of them as the established cause.
- Pink versus red and the complete blue/purple/sea-green/sky-blue and lime/yellow/green/olive requirements are not independently covered here. No supported narrow ranges or calibrated accuracy claims follow.

## Final disposition

Do not promote either correction or diagnostic variant into the app. Preserve the camera observation as an observation, not as recovered truth. The final result of this saved-data pass is insufficient evidence for reliable card-only actual-color recovery, with a measured but limited improvement from additional known material anchors. A new capture is not requested in this report; any later one must distinguish a specific remaining hypothesis or independently test the assisted approach rather than repeat a general batch.

## Reproduction and artifacts

Run tools/diagnose-reference-recovery.py --output-directory against the existing private reference-recovery-2026-11-07 directory, followed by tools/report-reference-diagnosis.py with the same option. The diagnostic runner verifies frozen original implementation hashes, capture hashes and saved sensor-array hashes. diagnosis.json records original-result, implementation and card-reference-source hashes, nested errors, physical exclusions, convergence diagnostics, all outputs and all assisted helper identities. diagnosis-progress.json is a checkpoint, not a separate result.

Validation: 54 Python tests pass, including tests of Lab-space affine reproduction, target-Y chromatic evaluation, and exclusion of the outer card patch from parameter selection. The original two-candidate benchmark is preserved unchanged.
