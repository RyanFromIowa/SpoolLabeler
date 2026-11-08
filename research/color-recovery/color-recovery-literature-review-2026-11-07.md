# Reference-driven color recovery: focused literature review

Date: November 7, 2026. Scope: [authoritative requirements](color-recovery-requirements.md).

## Bottom line

The literature supports testing reference-based recovery, but does not establish that this phone/card/lighting combination meets the requested distinctions. Compare **a smooth nonlinear reference mapping** and **a shading-aware color homography**, retaining the previously tried corrections as controls. These test different hypotheses: a global matrix may be too restrictive, or intensity/shading differences may contaminate its color fit. Neither explanation has been established here.

Use existing originals. Fit measured card discrepancies, optionally add reliably identified current-image swatches, and check other known swatches excluded from fitting. Recover numerical color first; do not ask a naming model to repair it. This review does not claim successful correction or authorize deployment.

## 1. Audit of previous work

Reviewed: dated experiment reports, both Bambu swatch manifests, current reference constants and measurement implementation, and availability of private fixture directories. Images were not remeasured and benchmarks were not rerun. The following is existing evidence:

- [Correction experiments](correction-experiments-2026-11-06.md): eleven JPEGs; card leave-one-patch-out comparisons of linear, encoded-RGB, root-polynomial and quadratic fits. The baseline uses inverse-sRGB inputs, a zero-offset three-feature mapping and identity ridge 0.003. Root features add square roots of channel products; penalty 0.03 improved average card prediction but retained substantial failures. These are already tried methods. Inverse sRGB is not recovery of scene-linear camera measurements; a card holdout is not an independent plastic check.
- [Fixed-target audit](fixed-target-audit-2026-11-06.md): nine swatch observations, eight identities, five JPEGs. Compared actual app correction, all-18 linear fitting, neutral diagonal gains, neutral power curves, affine fitting, regularized root-polynomial fitting and a product-group-held-out swatch matrix. Android/Python parity was checked. Actual correction substantially worsened paired Purple 10700 and Lavender 40701. This establishes transfer failure, not its illumination/rendering/model cause. Neutral-power's modest average improvement did not eliminate its worst-case regression.
- [RAW check](raw-card-check-2026-11-06.md) and [shading investigation](raw-shading-and-swatches-2026-11-06.md): initial Bayer-cell extraction omitted spatial GainMaps and fractional black levels. Adding them improved station card checks: evidence of one processing omission, not a solved filament correction.
- [Paired RAW/JPEG swatches](paired-raw-swatches-2026-11-06.md): corrected sensor-space fitting moved the three purple swatches in a less purely blue direction, without establishing accurate recovery. RAW remains a limited Bayer-cell diagnostic without full demosaicing or stage-3 warp. Global white balance and an invertible global camera transform can be absorbed into a fitted linear map; missing them alone does not prove the cause. Spatial correction generally cannot. DNG ColorMatrix/ForwardMatrix metadata exists despite an earlier empty accessor result.
- [Four-method experiment](alpha-four-methods-2026-11-07.md): mostly uncorrected naming/classification or older-reference prototype matching. It did not derive correction from current-image trusted references; preserve it without treating it as a test rejecting recovery.

Accept the card and verified catalog swatches as working targets. `DkcProReference.kt` contains 18 manufacturer Lab patches and explicitly assumes D65/2 degrees. Some converted targets lie outside sRGB: fit/evaluate without clipping, and clip only a separate display preview. Record the convention without reopening target trust or changing target values.

## 2. Saved-data applicability

- The card has six neutrals and twelve chromatic patches: sparse 3D coverage. Neutrals occupy different image locations, so their brightness progression is not automatically a pure camera response curve.
- Verified Bambu fixtures cover pinks, purple, lilac/lavender, cyan, yellow and gray. Repeated Purple 10700 must remain grouped across captures. The closeup establishes identities, not another full-card calibration observation.
- Thirteen saved alpha records contain station JPEG/DNG originals and separate label photos. Later station views expose additional swatches, but several exact identities still need reliable matching. Winding labels such as Red, Purple, Light Blue and Peach Pink support qualitative checks, not invented numeric RGB targets.
- Useful blue/purple/cyan and pink development checks are available. Red/pink winding can be checked qualitatively, but the older red plastic swatch remains unverified. Independent quantitative red/pink validation needs an accepted red checking target. Lime/basic-green/olive/sea-green coverage is not established merely by Green or Tropical Turquoise labels.
- Private evidence directories exist under `%LOCALAPPDATA%/SpoolLabeler/`, including measurement, lighting, swatch, RAW and alpha fixtures. No photos were uploaded. Inspect saved originals for missing identities/ROIs before requesting a capture.

## 3. Literature findings and candidate contracts

### A. Smooth nonlinear correction: first new candidate

Menesatti et al. [S1] fit a 3D thin-plate spline between photographed and reference RGB and check separate targets. This is correction with transfer checking, not naming. Benito-Altamirano et al. [S2] modify the radial basis and add diagonal smoothing to reduce unstable TPS fits. Their benchmark uses 24-patch charts and synthetic whole-image color transformations, targeting image consistency rather than physical color truth. Failed corrections are counted separately and excluded from later quality comparisons. It does not validate our 18-patch phone/plastic case. The formulation is distinct from our existing matrix/root-polynomial fits.

**Project adaptation, requiring verification:** measure robust interior card RGB plus optional identified fitting-swatch RGB; fit a penalized smooth function to accepted target XYZ. JPEG input is ICC-managed encoded sRGB, explicitly empirical rather than scene-linear. RAW input is fractional-black/GainMap-corrected sensor RGB with a separate fit. Convert accepted Lab/catalog-sRGB targets to XYZ without clipping. RGB-to-XYZ is an adaptation, not an exact reproduction of the papers' RGB-to-RGB methods.

Apply the function to retained filament pixels, then robustly summarize corrected XYZ/Lab and a display sRGB. Check separate plastic identities, including the known purple failures. Report reference-removal sensitivity and input-space coverage; sparse interpolation does not justify unconstrained extrapolation or a tight uncertainty interval.

### B. Shading-aware color homography: second new candidate

Finlayson, Gong and Fisher [S3] estimate a global color transform with an individual scalar intensity factor per reference. This can prevent shading differences from being absorbed into one ordinary color matrix. It does not solve spatial changes in illuminant color or all specular effects.

**Test:** from corrected sensor RGB, fit `d_i * (x_i H) ~= XYZ_i` using current-image card pairs, positive intensity factors and an explicit scale convention. Apply `H` to filament pixels for chromaticity. Never apply a card patch's intensity factor to the filament or claim it determines filament lightness. Check withheld plastic chromaticity; report L* unresolved unless independently supported. This is useful for blue/purple diagnosis but cannot alone establish pink/red when lightness/chroma matter. JPEG use requires justified linearisation. Unlike our previous matrix, intensity is an explicit fitted nuisance variable.

### C. Rendering/linearisation: conditional branch

Chakrabarti et al. [S4] model consumer-camera rendering and uncertainty: rendered RGB is not generally an invertible scene measurement. Inverse sRGB gamma alone does not justify scene-linearity.

Andersen, Farup and Hardeberg [S5] estimate linearisation, spatial irradiance and nonlinear corrections through spectral additivity relationships. This is genuinely different from our neutral-only power curve, but requires the chart's spectral reflectances or a chart-specific additivity matrix derived from them. Our Lab targets do not provide that information. Do not shortlist this method for the current data or substitute another chart's spectra. Revisit only if the necessary DKC-Pro spectral data is located; another general photo batch would not supply it.

### D. Distribution-aware fitting: reserve

Dhillon et al. [S6] separate luminance/chromaticity, center correction on the white point, and optimize reference differences together with changes in within-patch spatial variation. This is not simple chart-distribution reweighting or our previous root-polynomial fit: it uses patch pixel distributions, not just medians.

For our data, retain card pixel clouds and target XYZ; fit the separate corrections and apply them to filament pixels. Check other plastic identities and reference-removal sensitivity. This is a viable reserve if the initial pair fails or amplifies within-face variation. Its 24-patch evaluation does not establish stability with our 18-patch chart; pixel count cannot substitute for independent color coverage. Added optimization and distribution estimation make it a larger first experiment. Do not remove difficult colors to improve its objective.

### E. Controls, spectral approaches and uncertainty

Root-polynomial regression [S7] preserves exposure-scaling behavior absent from ordinary polynomial features. Already tried here, it remains a control. Spectral/additivity approaches must not be presented as directly runnable when their required spectral inputs are absent [S5]. Accepted Lab or catalog RGB targets do not supply those missing spectra.

None of these sources calibrates an uncertainty interval for our photographs. Keep within-ROI spread, reference-removal sensitivity, repeat differences and independent plastic residuals separate. Model disagreement is a warning, not a probability distribution. Eight verified product identities in the older development audit cannot justify a generic calibrated 95% interval.

## 4. Recommendation

Run an **offline diagnostic comparison**, not an app replacement:

1. Smooth nonlinear reference mapping adapted from [S1-S2], testing whether the prior functional form was too restrictive.
2. Shading-aware homography on corrected sensor samples [S3], testing whether separating intensity changes the harmful chromatic shift. A chromaticity improvement alone is incomplete color recovery.
3. Frozen sampled JPEG, actual app correction, all-18 linear fit and existing regularized root-polynomial fitting as controls. New settings require distinct method identifiers.

Judge independent plastic errors, individual lightness/chroma/hue failures and regressions, not smaller card residuals or nicer names. Preserve requested hue/shade distinctions; identify missing reference coverage rather than calling it a pass. No numeric success threshold or winner is selected here.

This is a justified next test, not evidence either method works. Different illumination colors or material/surface responses between card and winding can still defeat a global map. Homography addresses scalar intensity, not that entire problem. Smooth fitting can also fail off-chart. Independent checking is the discriminator.

## 5. Execution plan based on the review

1. **Freeze evidence/coverage.** Manifest original hashes, processing, card corners and separate face/winding ROIs. Preserve purple failures. Match current-image swatch identities from saved evidence, not color appearance. Separate accepted numeric targets from qualitative labels and mark untested distinctions.
2. **Lock processing/conventions.** Keep D65/2-degree assumptions explicit and unclipped target XYZ/Lab. Reuse validated fractional-black/GainMap extraction only for supported metadata; inspect each DNG. Independently mark RAW/JPEG coordinates and preserve sensor floor/saturation diagnostics. Sensor red is not sRGB red.
3. **Predeclare independent splits.** First fit card only, withholding plastics. Separately fit card plus selected current-image swatches and check other product identities. Group repeated identities globally, and group capture-dependent tuning by capture. With insufficient groups for nested selection, fix parameters in advance and call results exploratory. Card holdouts tune the model; they do not validate filament transfer.
4. **Implement candidates/controls.** Predeclare a small smoothing grid and homography scale/optimization convention. Tune only on fitting-side data. Retain initial card residuals and predetermined physical-quality exclusions. Correct retained pixel samples before summarizing. No product snapping, label-informed correction or naming-prompt changes.
5. **Evaluate transfer/support.** Report independent Lab residuals and lightness/chroma/hue behavior, retaining Delta E76 for historical comparability. Show baseline, correction, accepted targets and every regression. Report perturbation/repeat diagnostics without inventing probabilistic coverage. Inspect pink/purple/cyan/yellow/gray cases individually; winding labels are qualitative cross-checks, not numeric training targets.
6. **Show exploratory results before acceptance.** Let the user inspect recovered colors/failures before agreeing practical acceptance criteria. Development-used captures are not untouched final validation. Request a later capture only after saved-data inspection identifies a specific unresolved identity, coverage gap or geometry hypothesis.

## 6. Primary sources and access limits

Focused search: sparse interpolation, nonlinear correction, shading/color separation, consumer rendering, chart-based linearisation, distribution-aware fitting and the existing root-polynomial control. Not a systematic/exhaustive survey; published accuracy numbers are not predictions for this project.

- **[S1]** Menesatti et al. (2012), *RGB Color Calibration for Quantitative Image Analysis: The 3D Thin-Plate Spline Warping Approach*, Sensors 12(6): 7063-7079. DOI: 10.3390/s120607063. Open full text reviewed, including separate-target checks.
- **[S2]** Benito-Altamirano et al. (2024), *Image color consistency in datasets: the Smooth-TPS3D method*, arXiv:2409.05159v1. Author HTML reviewed, especially sections 2-4; scope is image consistency under synthetic augmentations, not demonstrated physical recovery for this project.
- **[S3]** Finlayson, Gong and Fisher (2019), *Color Homography: Theory and Applications*, IEEE TPAMI 41(1): 20-33. DOI: 10.1109/TPAMI.2017.2760833. Edinburgh-hosted published full text reviewed for correction and intensity-factor formulation.
- **[S4]** Chakrabarti et al. (2014), *Modeling Radiometric Uncertainty for Vision with Tone-Mapped Color Images*, IEEE TPAMI 36(11): 2185-2198. DOI: 10.1109/TPAMI.2014.2318713; arXiv:1311.6887. Author abstract reviewed for rendering/inversion limits, not adopted as our uncertainty estimator.
- **[S5]** Andersen, Farup and Hardeberg (2023), *Additivity Constrained Linearisation of Camera Calibration Data*, IEEE Transactions on Image Processing 32: 3774-3789. DOI: 10.1109/TIP.2023.3287735. Publisher abstract and indexed manuscript excerpts reviewed for spectral requirements; direct author-hosted PDF retrieval failed.
- **[S6]** Dhillon, Joshi, Baron and Patterson (2023), *Robust Distribution-Aware Color Correction for Single-Shot Images*, Computer Graphics Forum 42(7): e14959. DOI: 10.1111/cgf.14959. Publisher full text reviewed, particularly section 4.2 on separate luminance/chromaticity, white-point centering and spatial-variation regularization.
- **[S7]** Finlayson, Mackiewicz and Hurlbert (2015), *Color Correction Using Root-Polynomial Regression*, IEEE Transactions on Image Processing 24(5): 1460-1470. DOI: 10.1109/TIP.2015.2405336. Author repository/abstract checked against the documented existing candidate; not new methodology research.

No new correction experiment, accuracy result, app build, installation, naming rerun or photo collection was produced by this review.
