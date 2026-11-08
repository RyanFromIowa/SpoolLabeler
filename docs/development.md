# Development and first-phone checklist

## Active build: 0.8.2-label-photo

The legacy station, measurement, alpha-collection, demo-label and QR code was removed from the app on November 7, 2026 and remains in git history at commit `b2f0b8e` ("Add Spool Labeler app (0.8.1 label-photo) including all color-collection code"). Sections below that describe demos, QR codes, station measurement, camera diagnostics or the alpha collection are historical.

VersionCode 17. 0.8.2 adds the audit fixes and toolchain update of November 8, 2026 (commit `463d976`); the 0.8.1 build that was on the phone before then was never committed exactly. Camera opens immediately; capture/import automatically calls the configured AI and prepares a full-width, QR-free label. One Print label tap sends one job, with no second confirmation. Optional edits and settings stay out of the normal path. [Workflow, APIs and privacy](label-photo-workflow.md) is the active contract. The preceding 0.7.0 prototype was installed and user-tested; its redundant gates and QR column have been removed from the primary flow.

Build with assembleDebug testDebugUnitTest lintDebug. assembleDebugAndroidTest builds the native rendering/Keystore smoke harness. It uses only synthetic label text and isolated test settings; no photo uploads or physical printing. Instrument with com.spoollabeler.test/com.spoollabeler.LabelSmokeInstrumentation after installing both APKs. The test APK can be removed afterward without removing the app or its data.

No live paid-cloud tests are possible without the user's API settings; do not request keys in chat or claim a real provider was tested using mocks. User-entered keys stay in Android Keystore-backed storage. The alpha collection was deleted from the phone on November 7, 2026; the private color-recovery archive holds the only copy.

## Historical builds

Current: **0.6.0-alpha (versionCode 13)**, built but not installed by this change. [Alpha collection](../research/color-recovery/alpha-collection.md) adds a separate label → station → save-pair workflow with durable originals, review/retake, restart-resumable drafts, saved-pair inspection, and explicit ZIP export through Android’s document picker. Alpha records live under filesDir/alpha-test/samples, not temporary camera cache. This mode does not run measurement, AI, or printing. A physical smoke test of one expendable pair is still needed before the collection batch.

This is an installable development prototype, not a calibrated spool labeler.

Version 0.5.1-dev (versionCode 12) uses a single sampled camera-JPEG sRGB estimate as its primary color. Card correction remains experimental diagnostics after the [fixed-target audit](../research/color-recovery/fixed-target-audit-2026-11-06.md) reproduced purple-to-blue shifts in the Android engine. This build is not installed by this change; the last recorded phone installation is 0.5.0-dev. The next color-recovery experiment controls card/swatch plane and orientation under unchanged light.

Working paths:

- Home screen with remembered PLA/PETG selection.
- Four synthetic label examples with basic names, uses, a monochrome raster, and a scannable demo QR.
- Physical test/demo printing with confirmation, a saved printer address/paper preset, and a non-printing connection test.
- Optional camera permission, live CameraX preview, framing guides, temporary capture, review, retake, and discard.
- Phone/camera diagnostics reporting model, Android version, apertures, optional lock support, RAW capability, and JPEG sizes without Pixel-specific constants.

Version 0.3.0-dev adds temporary photo import and approximate chart-based correction/filament measurement through a manual six-point diagnostic workflow. It was installed on the Pixel and produced a user-reported measurement; point alignment was difficult. See [measurement notes](../research/color-recovery/measurement.md) for assumptions and offline validation.

Version 0.4.0-dev adds shelf-guided automatic card-grid and filament-wrap selection, followed by local calculation. Uncertain detections retain partial points or request manual selection; the full-screen editor remains the fallback. Pixel testing found the card twice but once selected a rim shadow. Version 0.4.1-dev adjusted foreground color separation and candidate grouping; Pixel testing then found the correct area but a narrow sample. Version 0.4.2-dev expands supported winding regions and adds subregion disagreement warnings. Offline tests cover the recovered miss, black filament, expansion bounds, and mixed colors; another phone check is pending.

Not implemented: general spool segmentation, AI requests, API key storage, station calibration persistence, automatic printer discovery, measured-label printing, or production QR v1. Camera mode uses automatic controls; locks are not enabled. Version 0.5.0-dev adds capability-gated RAW + JPEG capture for comparison, not RAW-based app measurement. See [RAW capture notes](../research/color-recovery/raw-capture.md).

The app requests INTERNET permission for direct TCP printing to the configured IPv4 address on port 9100. There are no automatic cloud calls, API keys, or inventory. Ordinary measurement photos remain temporary in app-private cache and are removed on retake/discard and next startup, with best-effort session cleanup. Alpha photo pairs are intentionally persistent and are not removed by that cleanup; they leave app storage only through a user-chosen ZIP export. A document provider may be local or cloud-backed, depending on the user’s selection. Android cache is temporary, not a secure-erasure mechanism. Material, printer address, and paper preset are persisted locally. Backup and device transfer of application data remain disabled. See [printer setup and testing](printer.md).

Version 0.3.1-dev added the full-screen region editor; it was installed and Shannon reported it was much easier to use. Existing measurements are invalidated when points change. Version 0.4.0-dev was installed and tested; the 0.4.1-dev shadow-selection fix was installed and tested. Version 0.4.2-dev was installed and its larger selection worked well in user testing. Version 0.4.3-dev added retained-outlier/color-mismatch reporting without changing correction math. Those changes are included in installed 0.5.0-dev, whose paired RAW and JPEG-only paths passed technical capture and cleanup checks on the Pixel. The fixed-target comparison now demonstrates that the current correction does not reliably transfer to the known swatches; recovery remains in progress.

## Toolchain

- JDK 17.
- Gradle 9.9.0 via the checked-in wrapper, with distribution SHA-256 verification.
- Android Gradle Plugin 9.5.1 (built-in Kotlin, so no separate kotlin-android plugin) and Kotlin 2.4.21 via the Compose compiler plugin.
- Android SDK Platform 37.0, Build Tools 36.0.0, and platform-tools. AGP downloads missing SDK platforms/build tools on first build if the licenses are already accepted.
- Android 9 / API 28 minimum; compile API 37 (required by Compose BOM 2026.09), target API 36. Raising targetSdk changes runtime behavior and needs a phone check first. Pixel 10 Pro is the primary physical testbed, not a hard-coded requirement.

Dependencies were last updated November 8, 2026: Compose BOM 2026.09.00, activity-compose 1.13.0, lifecycle 2.11.0, CameraX 1.6.2, org.json 20260814 (tests), junit 4.13.2.

The dependencies are pinned for reproducibility; newer releases may be available. Upgrade deliberately with tests, not dynamically at build time.

On this workstation the SDK is installed at the standard LocalAppData/Android/Sdk location and the machine-local, ignored local.properties points to it. Android Studio is optional and was not installed by this work. The downloaded Gradle/Android tool archives are cached under LocalAppData/SpoolLabeler/tooling, outside the repository.

On another machine, install the SDK using Android Studio's SDK Manager or official Android command-line tools. Install Platform 37.0, Build Tools 36.0.0, and platform-tools, then set ANDROID_HOME or create an ignored local.properties with sdk.dir pointing to that SDK. Review/accept any SDK license prompts yourself.

## Build and tests

Run from the repository root in PowerShell:

~~~powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug --console=plain
~~~

macOS/Linux can invoke the same wrapper with sh ./gradlew after configuring the SDK.

Artifacts and reports:

- APK: app/build/outputs/apk/debug/app-debug.apk
- Unit tests: app/build/reports/tests/testDebugUnitTest/index.html
- Android lint: app/build/reports/lint-results-debug.html

The JVM tests cover demo state transitions, material retention, approved naming vocabulary, invalid inputs, capability differences (including f/1.7 versus f/1.9), absent metadata, unavailable locks, text overflow, locale-independent payloads, and QR encode/decode round trips.

A passing build is not evidence of physical camera behavior, real-stock readability, or color accuracy. The Android bitmap renderer and Compose screens still need device testing. Dependency-update and optional Kotlin-style lint suggestions are nonblocking; investigate behavioral/security warnings rather than suppressing all warnings.

## Install on the Pixel

1. Enable Developer options and USB debugging on the phone.
2. Connect it to this computer with a data-capable USB cable, unlock it, and authorize the computer when prompted.
3. Check the connection and install:

~~~powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices
& $adb install -r .\app\build\outputs\apk\debug\app-debug.apk
~~~

Open Spool Labeler from the launcher. If multiple devices are connected, add -s SERIAL to the adb commands to select the Pixel explicitly. Alternatively, open the built APK on the phone and grant the opening app permission to install unknown apps.

This is a debug-signed build, not a Play Store/release package. Keep using the same debug signing key for in-place updates; Android rejects updates signed by a different key. Uninstalling clears the remembered material.

## First device smoke test

- [ ] Launch in airplane mode; all demo features should work without a key.
- [ ] Choose PETG, close/relaunch, and confirm PETG remains selected.
- [ ] Preview every demo sample. Verify basic names, uses, QR area, and DEMO / NOT MEASURED footer are visible.
- [ ] Test connectivity without printing; confirm a status timeout is not presented as verified printer readiness.
- [ ] Print one confirmed demo label; check text, QR, orientation, margins, and cut. See the printer checklist.
- [ ] Go to the next spool; verify the material remains selected and old preview is cleared.
- [ ] Inspect a demo QR using another camera if available. It must identify version 0, demo=true, and method=synthetic-fixture. It must not contain measuredAt or imply calibration.
- [ ] Deny camera permission; verify the home/demo path still works.
- [ ] Allow permission (including via app settings), open camera, rotate the phone, capture, retake, and discard.
- [ ] Check photograph orientation and framing; mark regions, inspect patch outlines, and calculate an explicitly approximate result. Check import, retake, back/discard, and invalid selections; no measured label should be printable.
- [ ] Open camera diagnostics and record the Pixel's Android build and reported capabilities for the next iteration.
- [ ] Test Android Back from preview, camera, photo, and diagnostics; verify it returns home and discards pending work.
- [ ] Try larger system font/display settings and check controls remain readable and reachable by scrolling.

No physical device was connected during initial development, so this checklist is intentionally not marked complete.

## Demo QR is deliberately not production v1

The version-0 payload contains a demo marker, synthetic Lab coordinates with explicitly declared D65/2-degree convention, and createdAt rather than measuredAt. These are test fixtures, not card readings. The black-and-white label also says DEMO / NOT MEASURED. Do not use these labels to identify real spools. QR density, margins, printer DPI, and physical size remain provisional until DK-1209 stock can be tested on the Brother.

Production measurement should feed a separate result contract with quality/method/reference context. Keep its source replaceable so a future dedicated measurement instrument can feed the existing naming/label workflow. Pursue the best practical accuracy available, while presenting simple words and avoiding laboratory-level acceptance requirements for a personal tool.

## Shelf workflow

The intended capture area is Shannon's existing shelf with the lamp and homemade diffuser, not a dedicated station build. A cradle or fixed phone mount is not required; a small card base is optional if the card is unstable. Current boxes are visual guides only. Tune and validate future chart/sample acquisition for normal handheld framing, different spool sizes, and modest placement changes rather than assuming fixed pixel coordinates.

Initial Pixel feedback: label preview and camera looked good; guide placement needs tuning with the actual card. This is user-reported smoke-test feedback, not completion of every device-test item above.

## Next implementation slice

1. Install the 0.4.3-dev build when the Pixel is available and check automatic detection on new captures, partial/missing detections, cancellation/rotation, manual adjustment, and approximate measurement.
2. Extend the existing five-photo regression set with repeat placements, without treating apparent colors as calibrated ground truth.
3. Tune acquisition and pragmatic quality gates against the actual shelf/card setup; validate difficult basic-color boundaries before removing manual diagnostic marking.
4. Add Claude naming behind an adapter after verifying model/API access, structured output, and secure credential handling. No credential is needed for this prototype.
5. Physically validate the direct Brother raster adapter with both paper presets; tune margins/readability and verify QR scanning. Consider the Brother SDK later if discovery or richer status handling is needed.

## Official references

- Android command-line tools: https://developer.android.com/tools
- Physical-device setup: https://developer.android.com/studio/run/device
- CameraX architecture: https://developer.android.com/media/camera/camerax/architecture
- Camera capabilities: https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics
- AGP release notes and tool compatibility: https://developer.android.com/build/releases/gradle-plugin
- Compose compiler setup: https://developer.android.com/develop/ui/compose/compiler
