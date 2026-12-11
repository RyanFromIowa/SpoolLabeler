# Color-recovery archive — November 7, 2026

Status: paused at the user's request. The active app is now [label-photo to big label](../../docs/label-photo-workflow.md), not a color-measurement app. Do not resume color experiments as an implied next step.

## Folder layout (reorganized November 8, 2026)

Everything for this paused research lives in this folder: the notes (`*.md`, previously under `docs/`) and the analysis scripts with their fixtures (`tools/`, previously at the repository root). File contents are unchanged apart from link fixes, so the SHA-256 checks some scripts make of their own source still pass. The scripts expect the old layout, though: some resolve `Path(__file__).parents[1]` as the project root and read Kotlin sources (for example `measurement/DkcProReference.kt`) that were removed from the app. To re-run them, check out commit `b2f0b8e` into a separate folder, or extract `project/` from the private archive below.

## Verified private snapshot

Archive: C:\Users\shann\AppData\Local\SpoolLabeler\archives\color-recovery-2026-11-07.zip

Companion index: same path with .manifest.json instead of .zip.

555 files, 1,954,708,515 source bytes. Every archived file was re-read and its SHA256 matched the embedded manifest. The snapshot was taken before the label-photo implementation changes. No originals were moved or deleted. Keep this private: it contains original photographs and full local-model requests/responses. It is not a public repository artifact.

- project/: all existing reports, research/analysis tools, fixtures, Android source and tests, build configuration and prior instructions. This preserves the exact old direction, label layout and correction implementations.
- private-data/: the full analysis, alpha-fixtures, lighting-fixtures, measurement-fixtures, raw-fixtures and swatch-fixtures trees, including JPEG/DNG originals, regions, trusted targets, frozen manifests, numerical results and model responses.
- manifest.json: relative paths, exact sizes and SHA256 for every source file.
- RESTORE.txt: restore guidance. Extract to a separate directory, not over the simpler app.

Tooling installations, Python environments and generated Android build directories are excluded; dependency/build recipes remain. These existing tools/environments are also retained in place on this workstation. This is a local archive, not an off-device backup.

## Reading map

- [Authoritative historical requirements](color-recovery-requirements.md)
- [Literature review](color-recovery-literature-review-2026-11-07.md)
- [Full correction benchmark](reference-recovery-benchmark-2026-11-07.md)
- [Final diagnostics and stopping decision](color-recovery-final-diagnosis-2026-11-07.md)
- [Gemma: images plus card values](gemma-card-images-2026-11-07.md)
- [Gemma: both JPEG and RAW-derived views](gemma-paired-images-2026-11-07.md)
- [Second-opinion review, November 8](second-opinion-review-2026-11-08.md): the card has no purple patches, results judged by name, lighting and flash notes, and first steps if this is ever resumed. **Read this first.**
- [Gray-only re-score, November 9](gray-only-rescore-2026-11-09.md): the saved readings re-scored by name with gray-patch-only correction. Gray-only keeps purple purple where the full-card fits turn it blue; the card's blue-side patches disagree with plastic; the spool photos have glare on the card's gray row. Its script, `tools/rescore_gray_only.py`, runs from the current folder layout. It was written after the private snapshot above, so it is not in that archive.
- Earlier family/naming experiments, raw/shading audits and collection guides are in this folder and in the snapshot.

## Preserved conclusion

Conventional controls, smooth nonlinear correction and shading-aware correction did not reliably transfer from the trusted card to the independently known plastics. Additional same-capture plastic references helped in some cases but were absent from the spool captures. Gemma often gave plausible names; JPEG/RAW pairing did not consistently resolve the desired distinctions. This does not prove all color recovery impossible, and none of these results justifies a calibrated accuracy claim.

The new app deliberately reads the printed product color instead. That is a different source of information, not a successful physical color correction.
