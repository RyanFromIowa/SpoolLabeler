# Alpha photo collection — 0.6.0-alpha

November 7 follow-up: [initial five-pair color-family test](alpha-family-test-2026-11-07.md). The alpha was installed on the Pixel, the collected originals were verified and backed up, and the user reports successful ZIP export. The simple color-family baseline still fails brown/orange and purple/blue; the first result is preserved without retuning. Historical build-only validation notes below predate this collection.

## Collection workflow

Open **Alpha test: collect photo pairs** from Home.

1. Tap **Start next spool**. The app creates a numbered unfinished sample.
2. Take the existing spool label photo. Fill the view with the label so the printed color and product identity are readable. Review it, use **Enlarge / check sharpness** if needed, then tap **Keep label photo**.
3. Take the same spool's station photo. Use the normal station with the reference card and a clear area of filament winding visible. Review, enlarge if needed, then **Keep station photo**.
4. Tap **Save pair and finish spool**. The saved count increases; repeat for the next spool.
5. After collecting 5–10 different colors, use **Export all photos and index (ZIP)** and choose a backup destination. The batch can be larger; there is no hard limit.

Include the troublesome purple and a yellow among the colors. For a repeatability check, collect the first spool again at the end as a separate pair; photograph its label again so its identity is recorded without typing. No color-name transcription or acceptance judgments are required during collection.

This mode collects evidence only. It does not run card detection, calibration, color naming, LLM requests, or printing. No color-quality gate blocks saving a pair. Manufacturer labels are comparison evidence, not exact color specifications. Later evaluation must use station images as measurement input, keeping label photos as separate comparison evidence.

## Review, retention, and interruption

- Each captured original is copied to private persistent app storage before its review screen is shown. A draft can survive a restart even before a photo is approved. **Resume Sample ...** returns to the unfinished pair.
- Label capture uses JPEG. Station capture keeps paired JPEG/DNG when supported; **Use JPEG only instead** is the explicit fallback if RAW capture is unreliable. The alpha asks CameraX for its highest available resolution; the actual camera/session determines the output. Original JPEG/DNG bytes are copied without resizing, re-encoding, EXIF stripping, or color correction. Only previews are resized.
- Captures preserve the original EXIF/DNG metadata and record the selected Camera2 ID, front/back choice, actual capture format, phone/Android description, app version, and UTC capture/save times. In-app timestamps reflect capture adoption; embedded capture metadata remains authoritative for exposure details.
- Label and station files have distinct role prefixes inside an immutable UUID sample folder. Numbered display titles are for convenience; the UUID is the export join key.
- Retakes replace only the chosen draft photo after the replacement is durably written. A failed copy/metadata commit leaves previously stored photos intact. Retaking the label also requires rechecking the station photo before the pair can be finished.
- A completed pair is read-only. Inspect it from the collection list; start another pair if an additional capture is needed. Only unfinished pairs can be discarded, with confirmation.
- If storage fails after capture, the UI explicitly identifies the temporary unsaved capture and offers **Retry saving original photo**. Save it before closing the app, or explicitly discard it. Storage failure cannot guarantee retention of an uncommitted temporary capture.
- Home, Back, ordinary cache cleanup, and process restarts do not remove saved alpha pairs. The temporary measurement/camera flow remains separate. App backup/device transfer remain disabled. Uninstalling or clearing app data removes the private collection, so export first.

## Export contract

The Android document picker creates one ZIP at the destination the user chooses. This is an explicit user export, not an automatic network upload. During export, capture/edit actions and navigation are blocked; original app files are not removed. Failed exports are reported and may leave an incomplete destination file; retry to a new document. Export success does not mark samples deleted or alter their approval status.

The ZIP contains:

- **index.csv**: one row per sample and photo role, including draft/missing-photo rows. Columns: sample UUID, display number, saved/draft status, creation/save timestamps, device, app version, role, review approval, capture adoption timestamp, camera details, and relative JPEG/DNG paths. Text fields use CSV quoting.
- **samples/<UUID>/sample.properties**: versioned record (schema_version=1), with original-file references and approval/timestamp metadata.
- Referenced original **label-<capture UUID>.jpg**, **station-<capture UUID>.jpg**, and any matching **.dng** files, copied byte-for-byte. Superseded retakes are not part of the record or export.
- **README.txt**: compact export explanation.

Exports include unfinished pairs with explicit draft/unapproved status so partial work is not silently omitted. ZIPs can be used for offline analysis independently of the app; an in-app ZIP import/restore flow is not included in this alpha.

Internal storage is filesDir/alpha-test/samples, separate from cacheDir/spool-capture-* files. Capture staging uses the existing temporary camera path; stored originals are synced before metadata is replaced using an atomic move where supported. This protects normal operation/restart and failed-retake behavior; it is not a promise against device/storage failure. Keep a separate export.

## Validation and installation status

VersionCode 13, versionName 0.6.0-alpha. The debug APK is app/build/outputs/apk/debug/app-debug.apk. It updates the same com.spoollabeler app; do not uninstall an existing alpha to update it.

Thirteen new JVM storage tests pass. They cover draft restart/resume, cache isolation, exact JPEG/DNG preservation, review ordering, saved-pair immutability, retake invalidation, empty captures, failed metadata commits, ZIP contents/CSV escaping, failed destinations, draft deletion, and path confinement.

The full JVM run with the available private fixtures reports 104 tests: 102 passed, one failed, one skipped. The failure is the previously recorded RimShadowPhotoTest detector-boundary assertion, before MeasurementEngine is called; alpha collection does not use that detector. The optional PairedRawCardTest fixture was not enabled. The alpha tests all pass. assembleDebug and lintDebug complete; lint reports 14 warnings and no errors.

A physical phone smoke test of the new alpha UI, camera sequencing, process restart, and Android document picker has not yet been performed. The APK has not been installed by this implementation. Before the actual batch, validate one expendable pair through capture, zoom/review, save, reopen/restart, and ZIP export, then inspect both original JPEGs and the index on a computer. This is a readiness check, not a calibration experiment.
