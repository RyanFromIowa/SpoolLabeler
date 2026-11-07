# Reference-based color recovery: authoritative requirements

**Archived / paused November 7, 2026 at the user’s request.** These requirements remain authoritative if color-recovery research resumes, not for the new printed-label workflow. See [archive](color-recovery-archive.md) and [active app direction](label-photo-workflow.md). No original evidence was deleted.

Last clarified by the user: November 7, 2026. This document records task scope and the next deliverable, not proof that color recovery has been achieved. It takes precedence over conflicting color-recovery scope in older plans.

## 1. The requested task

Measure how the photographed reference card differs from its trusted reference values. Use those discrepancies to estimate the capture's color distortion. Derive and apply a correction to the filament measurements. Use separately known swatches to test whether that correction transfers. Return an estimated actual color or a supported narrow range. Naming is a later consumer of the recovered color.

The conceptual example is: red is weak, blue is strong, so compensate based on the references. Independent channel gains are one possible model, not a required restriction on the literature review. Any proposed alternative must still derive its correction from measured, trusted references rather than replace correction with color naming.

Required chain:

**Trusted reference values + photographed reference measurements -> estimate capture distortion -> derive correction -> apply to filament pixels -> estimated actual color / supported range -> optional naming.**

Environmental and equipment deficits are what we are investigating. Accept the calibration card and verified catalog swatches as the working targets; do not repeatedly reopen whether they are perfect physical standards as a reason not to proceed.

## 2. What close enough means

The user needs enough color fidelity to distinguish:

- Blue, purple, sea-green, and sky blue.
- Lime, yellow, basic green, and olive green.

Exact Pantone, catalog-hex, or spectrophotometer-level matching is not required. However, one of eleven broad family names is not enough, and a range spanning the distinctions above is not useful merely because it contains the target. Hue, chroma, and lightness may all matter to these distinctions. A single calculated hex is not evidence of accuracy by itself.

The desired output is a representative numerical/display color with a supported uncertainty description, or an explicit insufficient-evidence result. Do not invent a narrow range or calibrated confidence percentage. If a desired distinction is not covered by identified references, say it remains untested.

## 3. Every proposed methodology must answer these questions

1. What measurements does it extract from the photographed card and any identified calibration swatches?
2. How do their discrepancies from accepted target values determine a correction?
3. How is that correction applied to the filament, with the input/output color conventions and processing stages stated?
4. Which separately known references check that the correction transfers beyond its fitting data, and how is uncertainty supported?

A method that only classifies observed pixels, translates a hex into a name, or returns a nearby reference label does not fulfill this contract. Reference-based local methods may be considered in the review, but they must explain how they estimate corrected color rather than merely return a product or category.

## 4. Next deliverable: research before methodology selection

The required next deliverable was a **focused literature review and a source-backed recommendation**, not implementation of a preselected gain/matrix/root-polynomial shortlist. Preliminary searches and references in earlier replies were not a completed review. The [focused review of November 7, 2026](color-recovery-literature-review-2026-11-07.md) now records that deliverable, its source/access limits, a justified experimental shortlist and a follow-on execution plan. Recommendations are not evidence of successful recovery or approval to deploy a correction.

The [final saved-data diagnosis of November 7, 2026](color-recovery-final-diagnosis-2026-11-07.md) completes the follow-through across 29 captures and 44 capture/modes, including nested card checks, processing/physical-quality ablations and independently held-out swatch-assisted fits. No tested card-only method meets the recovery contract. Extra same-capture known plastic anchors improve some held-out results, but do not establish a deployable correction or supported uncertainty range. The literature review and this experimental pass are complete; successful actual-color recovery remains unachieved.

The review must:

- Audit the correction methods already tried, their exact inputs and assumptions, and the recorded failures. Distinguish algorithm limitations from unverified processing or illumination assumptions; do not assert a cause without evidence.
- Investigate established reference-driven approaches suitable for sparse/incomplete calibration data, including genuinely different formulations where supported. Local reference correction, illumination/surface-color separation, constrained estimation, and uncertainty handling are research directions, not already selected solutions.
- Evaluate applicability to the actual saved card/swatch arrangements, known target values, JPEGs, and DNGs. State required information we have and information we lack. Do not silently assume a new sensor, spectral data, or additional captures.
- Explain how each viable approach answers the four questions above, what it changes relative to prior work, and what a test would resolve.
- Recommend a justified implementation shortlist, or explain why the evidence does not support one. Clearly distinguish new candidates from existing controls and verified reruns. Do not promise that references alone guarantee a recoverable color.

After that review, write an execution plan based on its findings. Do not treat the old execution proposal as already approved or research-validated.

## 5. Validation and integrity boundaries

- Use fitting references and separate checking references. When swatches participate in fitting, withhold other identities for checking; repeated observations of the same identity must not leak into its own check. A good training-card fit alone does not show transfer to filament.
- Spool labels establish known names/identity where readable, not an invented exact RGB training target. No product-specific snapping, label-informed hue overrides, or prompt changes to make an example pass.
- Do not quietly redefine blue as purple, or remove a difficult observation after seeing its result. Preserve baseline/raw records and identify any later development iteration.
- Judge practical color recovery, including specific hue/shade failures and regressions, not naming plausibility or mean error alone. The user asked to inspect exploratory results before defining the final meaning of better; no numerical acceptance threshold or winner has been agreed.
- Document JPEG/RAW processing and reference conventions. Do not assume that decoding JPEG gamma reverses all phone rendering, or that a partial Bayer extraction is a complete calibrated RAW pipeline.
- Reuse saved originals. No new broad collection is required by this document. Any later capture request must name a specific unresolved hypothesis or coverage gap and explain the decision the capture enables.

## 6. Correct interpretation of existing work

The [four-method color-family experiment](alpha-four-methods-2026-11-07.md) did not deliver the requested correction comparison:

- Existing baseline: sampled camera color -> AI name, without a new reference-derived correction.
- Photograph-trained Color Names and human-survey C3: classify captured pixel colors without correcting them from the current image's references.
- Station kNN: compares pixels against older photographed reference prototypes; it does not derive and apply a current-reference color correction to recover the filament's actual color.

Those results remain valid records of what those implementations returned. They do not establish that reference-driven recovery cannot work, and they are not the current methodology recommendation.

Earlier experiments **did** fit corrections from the card, as documented in the [fixed-target audit](fixed-target-audit-2026-11-06.md). Their disappointing transfer results do not mean every prior methodology lacked card correction or that all reference-based correction is wrong. Gains, ordinary matrices, affine fits, and a root-polynomial variant have already been tried; reusing them may be a control, not a new discovery.

The current app's sampled-JPEG primary estimate is an explicitly uncorrected development baseline, not fulfillment of this color-recovery goal. Its existence does not change the required task.

## 7. Document precedence and project status

- This document is the authoritative scope for color recovery. Root `AGENTS.md`, README, the project plan, and measurement documentation point here.
- [reference-color-recovery-plan.md](reference-color-recovery-plan.md) is a superseded premature implementation proposal, retained for history only. Its algorithm shortlist is not an instruction to proceed.
- Dated experiment reports preserve actual evidence and results. Current-scope notices do not retroactively change their inputs, outputs, or scores.
- The focused review and follow-on execution plan are documented in the linked November 7 review. The user-requested [two-method benchmark](reference-recovery-benchmark-2026-11-07.md) now records the executed comparison on saved samples. Neither candidate is promoted; no successful correction, tight uncertainty range or experimentally selected winner is claimed. App measurement behavior, camera settings and phone originals remain unchanged.
