<img src="assets/icon.svg" width="64" height="64" alt="">

# Spool Labeler

An Android tool that turns a photo of the label on a filament spool or box into a large, readable label.

## Current direction

**Camera already on → Take picture → Print label.** Read the printed color name and material instead of estimating the filament's physical color. Include familiar color uses: yellow → lemons, red → blood, olive green → army men.

Current development build: **0.8.1-label-photo** (versionCode 16). The existing fixed **62 × 29 mm** format and Brother QL-810W Wi-Fi printing are reused: big color name, use examples, and material, with no QR taking up the color-name line. Missing label details require user entry; the Print label tap directly authorizes one print. No invented hex/Lab values or measured-color claim.

- [Label-photo workflow](docs/label-photo-workflow.md): capture/import, local AI, editing, privacy and acceptance checks.
- [Color-recovery archive](research/color-recovery/README.md): verified private snapshot of all prior research, original photos, results, tools and source. Originals remain in place; research is paused.
- [Printer setup](docs/printer.md): existing printer/roll/protocol details; demo/test-label sections describe removed legacy features.
- [Development guide](docs/development.md): toolchain and historical build notes.

AI settings support the existing LAN Gemma, Claude Messages, OpenAI Chat Completions, OpenAI Responses and custom compatible endpoints. Save model/URL settings and encrypted API keys independently per service. Taking or importing a photo automatically sends it to the selected service; opening the camera does not. Cloud use may incur charges. Public endpoints and all API keys require HTTPS; keyless private-LAN HTTP requires trusted Wi-Fi. No automatic AI/print retries.

There is no inventory or spool database. Label photos/drafts are temporary; the printed label is the durable record. The legacy station, measurement, alpha-collection, demo-label and QR code was removed from the app on November 7, 2026 and remains in git history at commit `b2f0b8e` ("Add Spool Labeler app (0.8.1 label-photo) including all color-collection code"). The Python tools and research notes are kept under `research/color-recovery/`. The alpha photos that were on the phone were deleted at the user's request after verification; the copy in the private color-recovery archive is the only one.

## Build

With JDK 17 and Android SDK Platform 37.0 / Build Tools 36.0.0 installed (the build downloads them if missing and licenses are accepted):

~~~powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
~~~

APK: app/build/outputs/apk/debug/app-debug.apk. This is a development build. Local-AI extraction and physical readability require a phone/printer smoke test; no successful physical color recovery is claimed.
