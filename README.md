<img src="assets/icon.svg" width="64" height="64" alt="">

# Spool Labeler

An Android tool that turns a photo of the label on a filament spool or box into a large, readable label.

## Current direction

**Camera already on → Take picture → Print label.** Read the printed color name and material instead of estimating the filament's physical color. Include familiar color uses: yellow → lemons, red → blood, olive green → army men.

Current development build: **0.8.0-label-photo** (versionCode 15). The existing fixed **62 × 29 mm** format and Brother QL-810W Wi-Fi printing are reused: big color name, use examples, and material, with no QR taking up the color-name line. Missing label details require user entry; the Print label tap directly authorizes one print. No invented hex/Lab values or measured-color claim.

- [Label-photo workflow](docs/label-photo-workflow.md): capture/import, local AI, editing, privacy and acceptance checks.
- [Color-recovery archive](docs/color-recovery-archive.md): verified private snapshot of all prior research, original photos, results, tools and source. Originals remain in place; research is paused.
- [Printer setup](docs/printer.md): existing printer/roll/protocol details; its demo sections describe the legacy flow.
- [Development guide](docs/development.md): toolchain and historical build notes.

AI settings support the existing LAN Gemma, Claude Messages, OpenAI Chat Completions, OpenAI Responses and custom compatible endpoints. Save model/URL settings and encrypted API keys independently per service. Taking or importing a photo automatically sends it to the selected service; opening the camera does not. Cloud use may incur charges. Public endpoints and all API keys require HTTPS; keyless private-LAN HTTP requires trusted Wi-Fi. No automatic AI/print retries.

There is no inventory or spool database. Label photos/drafts are temporary; the printed label is the durable record. The old alpha collection, measurement and demo tools remain behind Legacy research and test tools, with their storage contracts unchanged.

## Build

With JDK 17 and Android SDK Platform 36 / Build Tools 35.0.0 installed:

~~~powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
~~~

APK: app/build/outputs/apk/debug/app-debug.apk. This is a development build. Local-AI extraction, physical readability and paper QR scanning require a phone/printer smoke test; no successful physical color recovery is claimed.
