# Card-driven correction benchmark - November 7, 2026

## Outcome

Both proposed correction approaches were run, fitted only from the current photograph's 18 trusted card references. Neither is ready to replace the current baseline: independent plastic errors worsen overall, and the known purple failures remain. This is evidence about these implementations on these saved captures, not proof that reference-based recovery is impossible.

## Coverage and procedure

- 29 captures, 44 JPEG/RAW processing cases: all 13 alpha spool JPEG/DNG pairs, the five photographs containing nine verified Bambu swatch observations, ten older measurement/lighting captures, and one station JPEG/DNG pair.
- All 13 alpha card layouts and winding ROIs were visually inspected independently in JPEG and RAW before fitting. Historical JPEG winding samples reproduce the frozen baseline hexes exactly. RAW measures the same winding surfaces, not registered identical pixels.
- Five legacy winding rectangles also produce numerical outputs, but have no accepted numerical targets; five legacy lighting views and the station pair contribute card diagnostics only. The optional recovered-rim-shadow fixture was not found in the available local fixture inventory. The identity closeup is not a full-card measurement capture.
- Both new methods fit all 18 card patches. No swatch target, spool label, naming model, product snapping or outcome-based patch rejection participates. Separate known plastics are checking data, not replacement calibration data.
- JPEG: EXIF orientation, ICC-to-sRGB, maximum dimension 1600; robust 17x17 patch sampling. Smooth correction uses encoded sRGB empirically; shading and existing controls use inverse-sRGB values, without claiming scene-linearity.
- RAW: fractional black levels and stage-2 GainMaps from each supported DNG, Bayer-cell RGB, explicit orientation, independently marked card/face regions; no full demosaic or stage-3 warp. This is the existing restricted sensor pipeline, not a complete generic RAW renderer.
- Targets retain the accepted D65/2-degree convention and unclipped XYZ/Lab. Correct each retained winding/face pixel before taking the XYZ channel medians. Only display hex is gamut-clipped. Baseline preserves historical channel-median camera sRGB. Pixelwise pooling differs slightly from the earlier median-then-correct audit.

## Exact implementations

- Smooth: 3D polyharmonic kernel -r, affine tail, scalar distance normalization, positive diagonal smoothing. Select from 0.001, 0.01, 0.1 and 1 by card-only leave-one-patch-out mean Delta E76; ties prefer stronger smoothing. This is the review's proposed smooth mapping adaptation, not an exact reproduction of the published Smooth-TPS3D kernel/sign implementation. Its selected-parameter card LOO is a tuning diagnostic, not unbiased validation.
- Shading-aware: alternate a global sensor/linearized-JPEG-to-XYZ matrix and positive per-patch scalar intensity factors, with two predeclared starts and a 1000-iteration cap. Choose the lower fitting objective; normalize output to the photographed reference-white luminance. That display anchor does not recover the filament's own shading/lightness. JPEG homography remains exploratory because inverse sRGB does not undo phone rendering.
- Controls: frozen sampled camera JPEG, all-18 zero-offset linear mapping, existing regularized root-polynomial mapping, and Python reproduction of historical app patch gates/exclusions/ridge math. This does not newly run the Android engine.

## Independent numerical checks

All nine JPEG plastic observations have accepted catalog targets. Each observation receives equal weight, including the two observations of Purple 10700; this is not nine independent product identities. Smaller error means closer to those accepted targets. Full shading error assesses its provisional white-anchored display, not established recovered lightness. The chromatic metric rescales the output to the checking target's known Y only during evaluation; it is never used to alter the reported correction.

| JPEG method | Mean Delta E76 | Worst | Mean chromatic Delta E76 at target Y |
| --- | ---: | ---: | ---: |
| observed | 13.96 | 22.90 | 12.35 |
| smooth | 27.94 | 48.67 | 29.51 |
| shading | 24.40 | 46.14 | 23.03 |
| linear_control | 24.34 | 45.13 | 24.12 |
| root_control | 23.26 | 44.63 | 23.38 |
| production_control | 19.05 | 42.25 | 18.52 |

### Every verified plastic observation

| Target | Target hex | Camera JPEG / error | Smooth JPEG / error | Shading JPEG / error |
| --- | --- | --- | --- | --- |
| 10203 Pink | #F55A74 | #D53C51 / 11.94 | #EF8280 / 20.49 | #FF5C73 / 7.16 |
| 11201 Sakura Pink | #E8AFCF | #BF8595 / 17.98 | #E8BFC2 / 16.23 | #EEB4BF / 11.17 |
| 10700 Purple | #5E43B7 | #484CA2 / 19.69 | #5A83C1 / 45.60 | #0089DA / 46.14 |
| 12102 Gray | #515A6C | #4A5063 / 4.19 | #4C6274 / 5.37 | #587081 / 9.45 |
| 10603 Cyan | #0086D6 | #005DAB / 17.05 | #0087BA / 48.67 | #0091D6 / 16.88 |
| 40400 Yellow | #FCE900 | #DDBD05 / 20.46 | #FFE300 / 15.75 | #FFE000 / 20.48 |
| 11700 Lilac Purple | #AE96D4 | #9277D8 / 22.90 | #B5B8E2 / 17.71 | #87BBFF / 25.19 |
| 10700 Purple | #5E43B7 | #6754C4 / 7.19 | #7B8CCC / 43.98 | #2E98F5 / 44.90 |
| 40701 Lavender | #7248BD | #764CBA / 4.23 | #8A83C5 / 37.70 | #598EE9 / 38.19 |

### Paired three-plastic subset only

Only three plastics have previously verified independent RAW face ROIs. Compare this same subset, not its RAW average against the nine-case JPEG average.

| Input/method | Mean Delta E76 | Worst | Mean chromatic Delta E76 at target Y |
| --- | ---: | ---: | ---: |
| jpeg/observed | 11.44 | 22.90 | 14.62 |
| jpeg/smooth | 33.13 | 43.98 | 35.22 |
| jpeg/shading | 36.09 | 44.90 | 34.61 |
| raw/smooth | 32.12 | 43.79 | 33.00 |
| raw/shading | 35.16 | 46.29 | 34.31 |
| raw/linear_control | 33.76 | 45.45 | 34.86 |
| raw/root_control | 58.83 | 71.24 | 56.75 |

## All 13 alpha winding samples

Labels below are the pre-existing label transcriptions, not model-generated names or numerical training targets. There is no exact winding target, so these colors are exploratory outputs, not scored successes. Shading columns have unresolved per-surface lightness.

| Sample / label | Camera JPEG | Smooth JPEG | Shading JPEG | Smooth RAW | Shading RAW |
| --- | --- | --- | --- | --- | --- |
| alpha-001 PLA Grey | #66615E | #4B452F | #737973 | #5C5850 | #656A67 |
| alpha-002 PLA Basic Brown | #DC8050 | #DC9761 | #F3995E | #D0854C | #E18D5A |
| alpha-003 PLA+ Lavender Purple | #4F4BBD | #001B9F* | #0068E0* | #005EB8* | #4975C8 |
| alpha-004 PETG Basic Red | #AE0121 | #B60000* | #BF1C30 | #B0001F* | #B60032* |
| alpha-005 PLA Grey | #3C3A3A | #4C3600* | #4F4E46 | #544338 | #635F58 |
| alpha-006 PLA Basic Purple | #4F2294 | #180086* | #0B46AC | #403388 | #55509E |
| alpha-007 PLA Basic Light Blue | #1183C7 | #0092BD* | #00AAEB* | #0087B5* | #00A2D5* |
| alpha-008 PLA Basic Green | #06804C | #008A34* | #5C9A4E | #41883E | #34944C |
| alpha-009 PLA MT Lemon | #F1B53C | #FFD24E* | #FFDB34* | #FFD74A* | #FFDC30* |
| alpha-010 ePLA Matte Peach Pink | #A67875 | #B58178 | #D09A8B | #B48075 | #C8958D |
| alpha-011 Peach Pink | #EE9775 | #FABB8E | #FFC38A* | #FFC38C* | #FFC98E* |
| alpha-012 Tropical Turquoise | #0499CF | #00A4C0* | #00C4EE* | #00A0BD* | #00B2D7* |
| alpha-013 PLA Orange | #E97D36 | #F8A72F | #FF9D3E* | #FFA828* | #FFAE30* |

* Display clipped to sRGB; numerical evaluation retains the unclipped result.

## Failures, sensitivity and interpretation

- Full-capture failures: 0. All full-data homography fits converged. Reference-removal runs on the glare-heavy legacy 231420406 JPEG hit the iteration cap when omitting patch 9 or 10; those warnings remain recorded rather than excluding the capture.
- The paired Purple 10700 and Lavender 40701 regress badly under both methods in JPEG and RAW. This persists in the chromatic metric, so unresolved homography lightness alone does not explain it.
- Alpha 003 Lavender Purple remains a blue-shifted failure concern across the displayed corrections. Alpha 006 Purple produces different outcomes between the methods and inputs; without an exact accepted winding target, do not declare a winner by name.
- Smooth JPEG also visibly shifts the gray winding samples toward yellow/brown. Some pink/yellow checks improve, but improvements do not cancel purple/cyan/gray regressions.
- Removing one fitting patch can change alpha-008 smooth-JPEG output by 140.9 Delta E76; alpha-003 by 66.7. RAW smooth maximum reference-removal changes also reach 39.4 on alpha-008. These are sensitivity diagnostics, not calibrated error bars, and do not support a tight recovered-color range.
- Neither these failures nor improved chart fitting isolates a unique cause. This run does not establish the global influence of rendering, spatial illumination color, material response or the remaining RAW processing stages.
- No success threshold or classifier was introduced. Red/pink winding remains qualitative; lime/olive/sea-green distinctions lack verified checking coverage. Do not treat all 13 as numerically validated color recoveries.

## Reproduction and artifacts

Use the existing private raw-tools-venv and run tools/run-reference-recovery.py prepare, review, then run with --output-directory pointing to a private analysis directory. Run tools/report-reference-recovery.py with that directory. The report generator checks implementation hashes against the frozen benchmark. Python dependencies are unchanged.

Private artifacts: %LOCALAPPDATA%/SpoolLabeler/analysis/reference-recovery-2026-11-07/. Includes prepared/frozen input manifests with hashes, per-capture result JSON, results.json, results.csv, summary.json, review images and comparison.html. Raw originals and cached sensor arrays remain outside the repository/APK.

Validation: all 51 Python tests pass, including six new model tests for affine/nonlinear reproduction, unclipped Lab conversion, deterministic card-only smoothing selection, shading chromaticity recovery, and invalid-reference rejection. No app code changed, APK build/installation, naming request or new photo capture occurred.
