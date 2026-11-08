# Superseded proposal: reference-based color recovery execution

Date: November 7, 2026. Status: **superseded premature proposal; do not execute this plan as written.**

## Superseding user clarification

Read [color-recovery-requirements.md](color-recovery-requirements.md) instead for the authoritative task and next deliverable. A focused literature review must precede methodology selection. This proposal prematurely selected familiar correction methods before that review was completed; the text below is retained as historical planning, not an approved shortlist or current task list. No review-backed new methodology has yet been selected.

The required task is to measure deficiencies using trusted photographed references, derive a correction, apply it to filament pixels, and verify transfer on separate known references. Its output is a close actual color or supported narrow range; naming is downstream. Do not interpret the four-way naming comparison as testing that process. No calibration experiment or app change was performed by writing this proposal or its superseding notice.

## Objective and agreed assumptions

Recover a representative filament color, or a defensibly narrow range, from the saved reference pictures. It must preserve distinctions including blue/purple/sea-green/sky blue and lime/yellow/green/olive. Exact catalog matching is not required. Eleven-family naming alone does not establish success.

Accept the calibration card and verified catalog swatches as the working color targets. Investigate the capture and correction, not the legitimacy of these accepted targets. Product labels establish named spool identity, not an invented exact RGB target. Calibration precedes naming. No label-driven color snapping, hue relabeling, prompt tuning, or per-product runtime exceptions.

## 1. Inventory the usable evidence and coverage

- Reuse the saved 13 alpha pairs and earlier identified reference photographs, without requesting another general photo batch.
- Link each JPEG, DNG, card, visible swatch, and label to its original hashes and capture. Separate confirmed identities from unreadable swatch codes; never identify a reference by the hue we hope to recover.
- Record which accepted targets actually cover blue/purple, cyan/sea-green, yellow/lime, and green/olive. Missing coverage remains explicitly untested; do not claim the existing batch establishes every distinction.
- Reuse the prior identity closeup when the same physical front face can be matched reliably.

Deliverable: evidence manifest and a list of tested versus uncovered distinctions.

## 2. Establish fitting, development-check, and later-validation roles

Use two named experimental conditions:

A. Card-only calibration: fit the card; predict separately identified swatches in that capture. The swatches are withheld from fitting.

B. Card-plus-swatch calibration: fit the card and a subset of identified swatches; withhold other swatch identities. Rotate which identity is withheld, keeping every observation of that physical/product identity out of its own fit. If a frame lacks enough references, record that condition as unavailable rather than quietly borrowing another frame's calibration.

Spool measurements are predictions, never fitting targets. Keep labels separate. These already-inspected captures are development data; withholding a swatch from fitting is useful checking, not a claim that the entire project has a pristine unseen test set. Later independent confirmation occurs only after choosing and freezing a candidate.

Deliverable: frozen fit/check assignments; no numeric winner rule imposed before the requested exploratory results.

## 3. Audit measurements before fitting

- Inspect all card corners and label ordering and draw small interior regions on reference faces. Verify that regions exclude printed text, edges, glare, deep shadow, and neighboring swatches.
- Mark the same physical winding areas across methods, with spatially separated subregions for sensitivity checks. Store spatial positions, not just one median hex.
- Record clipping, brightness variation, and per-channel pixel distributions. Freeze exclusion rules based on observable capture defects, not on whether a patch agrees with a proposed correction.
- Reproduce the old JPEG measurements and known problematic corrections as controls. Flag differences before attributing changes to a new method.

Deliverable: reviewed region overlays, extracted pixels, and explicit quality flags.

## 4. Prepare two separately documented input paths

JPEG path: normalize orientation and ICC interpretation; decode sRGB to a linear working representation for fitting. Do not claim that reversing the sRGB transfer function reverses all phone rendering.

RAW path: verify and use a controlled DNG decoding/profile workflow; document black levels, lens-shading gains, white balance, camera-to-standard-color conversion, exposure, orientation, and relevant metadata/opcodes. Apply each stage once. Avoid automatic brightening or a creative look in measurement output. Existing partial Bayer-cell extraction is diagnostic input, not automatically a complete DNG renderer. If a stage cannot be verified, report it as incomplete instead of silently calling the output calibrated.

Map predictions to an explicitly declared common target convention before comparing them. Keep RAW and JPEG results separate so a decoding change cannot masquerade as a better correction algorithm. Establish one trustworthy RAW decode first rather than multiplying incomplete renderers.

Deliverable: repeatable input representations and a processing ledger for each.

## 5. Verify and implement the correction candidates

Keep uncorrected camera JPEG as the unchanged baseline, and simple neutral-derived RGB channel gains as the reference-based control.

The three substantive contenders are:

1. Neutral-preserving constrained 3 by 3 matrix. Fit known source/target color pairs while preserving a verified, unclipped neutral reference. Document the constraint, target convention, and any modest regularization. If working in camera coordinates, do not use an unjustified identity-matrix prior as if camera RGB were standard RGB.
2. Degree-two root-polynomial correction. Use the published exposure-homogeneous feature expansion and compare our feature ordering and solutions with an established implementation. Record the regularization choice. This family was tried previously; a verified rerun is not a newly discovered method.
3. Shading-aware alternating-least-squares correction. Jointly fit the color matrix and a low-complexity intensity/shading model across chart patches. Limit nuisance parameters for our small reference set, fix scale ambiguity, and verify convergence. This models intensity variation, not arbitrary position-dependent colored illumination. Do not extrapolate a chart-only shading field to the spool as if it were measured there.

The ordinary unconstrained matrix and previous root-polynomial/gain implementations remain historical/reproduction controls, not extra "new" candidates. Do not start an unrestricted sweep of higher-order polynomials, LUTs, or neural models on this small dataset.

Deliverable: source-backed model specifications, fixed parameter choices, and mathematical verification tests before fitting real captures.

## 6. Test the implementations on cases with known answers

- Synthetic neutral/channel-gain recovery and a known full color matrix.
- Neutral preservation, black behavior, and exposure scaling.
- Known smooth shading for the shading-aware model.
- Clean handling of clipped samples, missing references, degenerate fits, out-of-gamut predictions, and failed convergence.
- Cross-check root-polynomial expansion and fit against the established implementation. Validate constrained solutions numerically rather than trusting a low training residual.

A failed mathematical test blocks use of that method on the photographs. Method failure is recorded rather than replaced with a desired color.

Deliverable: tests and verification record.

## 7. Freeze the experiment, then run all candidates

Freeze source hashes, regions, fit/check memberships, processing choices, model parameters, reference weighting, target conventions, and code version before examining new outputs. Use the same eligible source measurements for comparable candidates. Record intentional model-specific differences, such as fitting neutral gains from neutrals only.

Run both calibration conditions, on each trustworthy input path, where enough identified references exist. Apply each fitted transform to the withheld swatches and to all selected filament subregions. Keep both unclipped numerical predictions and displayable swatches; clipping for display must not conceal a failed transform.

For every result retain fitted parameters, training residuals, withheld-reference errors, hue/lightness/chroma differences, clipping/gamut flags, subregion sensitivity, and changes across captures. Do not call a good training-card fit success.

Deliverable: reproducible, unranked correction results. No naming-model call is required to perform this experiment.

## 8. Estimate supported uncertainty, not cosmetic certainty

Construct an empirical error neighborhood from withheld-reference residuals, sensitivity to reasonable reference resampling, and agreement across filament subregions. Treat these as different evidence sources; highlights and shadows alone are not a calibrated uncertainty interval for true color. Resample by meaningful region/identity/capture blocks rather than treating thousands of correlated pixels as thousands of independent calibration trials.

Distinguish support within the represented reference range from extrapolation into poorly covered colors. Do not call a small-data empirical neighborhood a calibrated 95 percent interval. If lightness is poorly constrained even when hue is stable, state that separately. Agreement between algorithms is not itself proof of correctness.

Deliverable: corrected RGB/Lab estimate, empirical supported range where justified, and a specific insufficient-evidence status where not justified.

## 9. Present the evidence against the user's actual goal

Show accepted target, uncorrected observation, and corrected withheld prediction side by side. Include directed hue errors, lightness/chroma errors, overall perceptual error, worst cases, and regressions. Keep color-family and shade distinctions visible; a lower average error must not hide purple-to-blue or lime-to-yellow failures.

For spools without exact verified targets, use original label names only as a practical descriptive check, not as exact numerical truth. Keep intentional boundary cases separate without changing the frozen baseline record. Report which desired distinctions remain untested.

Discuss what "better" means with the user after these exploratory results, as requested. No automatic promotion based solely on mean error or a preferred example. All later tests that follow from inspecting results are labeled development iterations, not silently folded into the first frozen run.

Deliverable: understandable comparison, complete evidence files, and a proposed next decision rather than a predetermined winner.

## 10. Make one bounded decision before app work

If a method transfers to withheld references and preserves the priority distinctions, select and freeze it, agree on acceptance requirements, and perform independent confirmation before production adoption. Only then integrate it into the app, retaining an uncertainty/insufficient-evidence result where appropriate.

If none transfers reliably, inspect the specific source of failure: JPEG rendering versus RAW path, chart-to-swatch transfer, location/orientation effects, or insufficient reference coverage. Do not conclude from one failed matrix that the phone cannot recover the color.

Request an additional capture only if it distinguishes a named remaining hypothesis. Specify the smallest arrangement and the decision its result will enable. If the data cannot justify a narrow enough estimate, report that limitation rather than returning a confident wrong color. No further large photo collection or app changes by default.

## Research scope and sources

Before implementation, read the relevant derivations and verify assumptions, parameter counts, color conventions, and exposure behavior. Research is limited to selecting/verifying these correction candidates and a trustworthy decoding path; it is not another search for names or a promise of perfect recovery.

- Finlayson, Mohammadzadeh Darrodi, and Mackiewicz, The alternating least squares technique for nonuniform intensity color correction. Includes background on constrained/white-preserving matrix methods and incomplete training sets. https://doi.org/10.1002/col.21889
- Finlayson, Mackiewicz, and Hurlbert, Color correction using root-polynomial regression, IEEE TIP 2015. https://doi.org/10.1109/TIP.2015.2405336
- Colour Science's Finlayson2015 implementation and documentation. https://colour.readthedocs.io/en/master/generated/colour.characterisation.matrix_colour_correction_Finlayson2015.html
- DCamProf documentation for target-based camera profiling, white balance/profile interactions, and testing. https://rawtherapee.com/mirror/dcamprof/dcamprof.html

Existing local context: fixed-target-audit-2026-11-06.md, measurement.md, alpha-second-batch-2026-11-07.md, and alpha-four-methods-2026-11-07.md. The four-way naming experiment is not a test of these correction hypotheses.
