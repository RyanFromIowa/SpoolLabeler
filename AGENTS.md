# Project instructions

## Active direction: label-photo app

The user pivoted on November 7, 2026. Read `docs/label-photo-workflow.md` for the active app contract and `research/color-recovery/README.md` for the preserved research. The primary flow photographs a spool/box label, automatically sends a captured/imported picture to the saved AI service, copies the printed color/material, suggests concrete color uses, and prints the existing big-label stock on one explicit Print label tap. Start with the camera on; do not reintroduce send dialogs, review checkboxes or duplicate print confirmation. The primary label has no QR and uses its full width. Editing is optional except for missing/invalid text. Support saved Claude/OpenAI-compatible settings and encrypted host-scoped keys; never log/export keys or send them over HTTP. Opening the camera/settings alone must not send a photo. Do not estimate physical filament color, require a card/RAW capture, invent missing fields, or resume color research unless explicitly asked.

All original photos, results and prior requirements are preserved in the verified private archive and in place. The legacy app code (station, measurement, alpha collection, demo labels, QR) was removed from the app tree on November 7, 2026 at the user's request; it remains in git commit `b2f0b8e`, and the Python tools and research notes are in `research/color-recovery/`. The phone's copy of the alpha collection (13 samples, about 352 MB) was deleted at the user's request on November 7, 2026 after checking every sample against the private archive; the archive copy is now the only one. Do not delete the archive or its originals, or publish the private archive.


## Archived color recovery: read before resuming or changing it

Read `research/color-recovery/color-recovery-requirements.md` first. It records the user clarification of November 7, 2026 and is the authoritative task scope where older project plans conflict. Then read `research/color-recovery/second-opinion-review-2026-11-08.md`: the DKC-Pro card has no purple patches, results must be judged by color name, and it lists lighting/flash guidance and first steps for any resumption.

- The first goal is recovering an estimated actual filament color or a supported narrow range, not naming the uncorrected camera observation. Preserve blue/purple/sea-green/sky-blue and lime/yellow/green/olive distinctions; eleven broad classes alone are insufficient.
- Treat the card and verified catalog swatches as trusted working targets. Measure reference discrepancies, derive a capture correction from them, apply that correction to filament pixels, and test transfer on separate known references. Naming is downstream.
- The next color-recovery deliverable is a focused literature review and source-backed methodology recommendation tailored to the saved data. Do not select an implementation shortlist before that review. Previously tried gain/matrix/root-polynomial methods may be controls; do not present them as newly researched solutions.
- `research/color-recovery/reference-color-recovery-plan.md` is a superseded, premature proposal, not an executable current plan. The four-method color-family experiment mostly compared naming/classification, not the requested current-reference-driven correction. Preserve its results but do not claim it establishes whether reference-based recovery works.
- Do not relabel blue as purple, snap to a spool/product label, tune a naming prompt to manufacture success, or invent a tight uncertainty interval. Keep fitting and independent reference checking distinct.
- Reuse saved originals first. Do not request another general photo batch; any later capture request must resolve a specific documented evidence gap.

These requirements concern color-recovery work; they do not replace unrelated build, printing, privacy, or storage contracts.
