# Spool Labeler: project plan

**Historical plan, superseded November 7, 2026.** The active scope is [label-photo to big label](../../docs/label-photo-workflow.md). Color research is [archived and paused](README.md). The older plan below is retained as research history, not the current work queue.

## Historical color-recovery scope (November 7, 2026)

Read the [authoritative color-recovery requirements](color-recovery-requirements.md) before planning or changing measurement. The first deliverable is reference-driven recovery of a close filament color or supported narrow range, not classification of the uncorrected observation. Derive a correction from measured reference discrepancies, apply it to filament pixels, and check separate known references. Naming is downstream.

The next task is a focused literature review and methodology recommendation based on the saved evidence. No new correction shortlist has been selected by a completed review. The former [execution proposal](reference-color-recovery-plan.md) is superseded; its listed methods are not the current implementation plan. This clarification overrides older coarse-family scope and historical deferrals where they conflict, without changing unrelated product/printing contracts.

Planning baseline: November 1, 2026. Based on Shannon Ryan's supplied design document. This is a proposal, not validated hardware or color-performance evidence.

Implementation update: the Android prototype has material persistence, synthetic demo labels/QR, real temporary camera capture, capability diagnostics, and direct Wi-Fi raster printing with saved printer settings. Both DK-2251 continuous black/red and DK-1209 die-cut stock use one fixed nominal 62 × 29 mm layout with black-only content. See [printer testing](../../docs/printer.md) and the [development guide](../../docs/development.md). Milestone checkboxes below remain acceptance gates, not claims that the full milestone is finished.

Measurement update (0.4.0-dev): local import/capture, shelf-guided automatic card-grid and filament-wrap selection, perspective patch sampling, zero-offset linear correction, approximate Lab, and rejection gates are implemented. The enlarged editor is the manual fallback; automatic re-detection asks before replacing existing regions. Offline tests include the five supplied photos, missing objects, ambiguity, and reframing/exposure changes. This is not completion of M2: generalization to new captures, physical validation of detection, reference convention confirmation, AI naming, and measured-label printing remain. See [measurement workflow](measurement.md).

## 1. Product outcome and scope

On an existing shelf, photograph a spool beside the DGK DKC-Pro chart under the lamp/diffuser, obtain a trustworthy plain-language description, and print a readable label. Design for a maker with red-green color vision differences, not visual swatch matching. "Station" means this convenient shelf area, not a dedicated fixture: no cradle or fixed phone mount is required. A small card base is optional if the card will not stand reliably.

The label is the record: no inventory, spool database, account system, retained photo history, or color swatches.

First release is primarily a personal tool for Shannon, using Shannon's Pixel 10 Pro as the primary development target and physical testbed, one station, and a Brother QL-810W over Wi-Fi with DK-1209 stock. Anticipate other Android phones where capability checks, parameterization, and small fallbacks keep the cost low; physical validation remains Pixel-first. Remember PLA/PETG, measure on-device, request a name and two or three uses using the user's API key, show a preview, and require an explicit Print action. Reject unreliable readings instead of printing guesses.

Optimize setup, camera behavior, and installation using this actual device without hard-coding its hardware characteristics. Do not build a broad device-support matrix or public-store release process. Record its installed Android version/build during M0; do not infer available camera controls from the model name. Revalidate capture behavior after relevant OS or camera-pipeline changes. Personal scope reduces distribution and compatibility work, not measurement, privacy, or print-reliability requirements.

Defer general object segmentation, arbitrary lighting, RAW processing, hands-free capture, batch queues, multiple printers, iOS, and wider Smart Color Match features. Automatic chart acquisition is an enhancement after guided station capture works reliably.

### Practical accuracy target: ballpark, not perfection

Shannon first needs a credible reference-corrected color estimate or supported narrow range. It must preserve blue/purple/sea-green/sky-blue and lime/yellow/basic-green/olive distinctions. Eleven broad family labels alone do not establish success. Exact catalog matching and spectrophotometer-level precision are not required; do not use that fact to discard the requested meaningful hue/shade distinctions. Naming follows measurement, as specified in the authoritative requirements above.

Use the chart and reasonably consistent shelf lighting to improve practical consistency, not to expand this into a scientific color-measurement project. Judge progress first by whether labels help Shannon choose a spool correctly. Small numeric or naming changes that do not change that practical choice are acceptable. Test the difficult family boundaries explicitly; ballpark does not mean confidently choosing an unrelated color family.

Quality gates should block genuinely unusable captures or ambiguity likely to change the basic label, not every reflection or minor lighting variation. Prefer a simple accurate-enough name over unnecessary modifiers. For a genuine boundary case, a plain description such as "yellow-green" or a short uncertainty message is better than invented precision. Add any such term to the approved vocabulary only with Shannon's feedback.

Treat precision perceptual-color export for future Smart Color Match as a separate, higher bar. Never misrepresent a rough estimate as a validated calibrated measurement in the QR; document its method and limitations, and defer precision export if needed. Coarse naming experiments must not replace the present reference-driven color-recovery task. Accept the card and verified catalog swatches as working targets, document the conventions used, and investigate capture/correction rather than repeatedly reopening those accepted targets.

## 2. Recommended decisions

- **Native Kotlin:** Jetpack Compose UI, CameraX capture with targeted Camera2 access as needed, and a Brother printing adapter. The first printing slice uses the documented raster protocol over TCP without a proprietary SDK or PC driver. Consider the Brother SDK later for richer discovery/status features after reviewing its terms and Android compatibility. MAUI remains possible but adds integration work with no current cross-platform payoff.
- **Guided shelf capture first:** use loose framing guides to expose the chart and outer filament wrap without requiring exact placement, a cradle, or a fixed phone mount. Locate/validate chart patches and filament samples for the current capture before trusting them; guides are not proof of valid sample coordinates. Reuse geometry only when alignment checks pass. Ordinary handheld framing and spool-size changes are expected, not automatic failures. Reject invalid sampling of vents, chart overlap, and background contamination, not movement alone. No routine manual crop should be required.
- **CIELAB interchange:** propose Lab because the supplied references are Lab. Include reference white and observer explicitly. DGK confirmation or trustworthy documentation is a gate for claiming validated calibrated Lab export, not for developing coarse basic-color naming. Do not guess conventions or present provisional values as calibrated. Keep conversion/correction independent of Android.
- **Processed SDR images first:** verify image color space, transfer function, orientation, and repeatability on the actual phone. Stabilize and lock exposure/white balance where supported. Do not silently treat HDR/wide-gamut data as sRGB. Investigate RAW only if processed captures prove inadequate.
- **Evidence-based quality gates:** derive tolerances from station captures, not arbitrary confidence percentages. Distinguish repeatability from absolute accuracy; training-patch fit alone does not establish accuracy.

A QR preserves a measured estimate and its context, not spectral reflectance or an exact appearance under every light. Avoid the design's promise of an exact future color match unless separately validated.

### Low-cost Android portability policy

Prefer runtime capabilities and supported ranges over manufacturer/model branches. Spend small amounts on parameterization, null handling, and local fallback flow; defer a new capture pipeline, vendor-specific tuning, or substantial compatibility framework until a real device demonstrates the need. Do not create empty implementations for speculative devices.

- Keep a small CameraCapabilities value behind the capture boundary: supported output sizes/formats, exposure and white-balance controls, focus options, and available metadata. Represent unknown values explicitly; do not substitute Pixel constants.
- Read aperture when available from camera characteristics/capture metadata. An f/1.7 versus f/1.9 camera should not be rejected or require a phone-specific branch. Treat aperture as metadata, not a hard-coded color correction or a promise that the lens is adjustable. Evaluate exposure, clipping, sharpness, and chart quality on the actual image.
- Choose supported output sizes and control values rather than assuming one resolution, sensor orientation, or exposure range. Keep coordinate mapping independent of preview size and image rotation.
- Request exposure/white-balance locks only when supported. Otherwise try a stabilized automatic capture path, still subject to the same quality gates. If acceptable measurement cannot be established, explain the limitation; fallback must not silently lower standards.
- Associate any saved geometry or calibration settings with the selected camera. Validate current-capture geometry when the phone, lens, card, or spool moves; do not reuse Pixel coordinates or correction coefficients blindly. Handle reported lens changes when available. Prefer re-registration to rejecting normal handheld movement; request a retake only when a valid sample cannot be established.
- Keep measurement, naming, QR, and printing contracts free of phone-model assumptions. Isolate any eventual proven device workaround inside the camera adapter.

Add inexpensive fake-capability tests for differing apertures, missing optional metadata, unsupported locks, alternate sizes/orientations, and unsupported required output. Passing these tests establishes graceful control flow, not calibrated color accuracy on an untested phone.

## 3. Architecture and privacy

Start with one Android application module and these package boundaries:

| Boundary | Responsibility |
| --- | --- |
| capture | Camera preview, guides, metadata, orientation, temporary images |
| measurement | Registration, patch sampling, correction, filament sampling, Lab conversion, quality gates |
| naming | Provider adapter, prompt, structured output validation, bounded retries |
| label | Physical layout, monochrome raster, QR serialization |
| printing | Brother adapter, setup, job status, error translation |
| settings | Material, optional framing preferences, printer configuration, credential access |
| ui | Capture, preview, print feedback, infrequent setup |

Core contracts: CaptureResult, ColorMeasurement, QualityResult, NamingResult, LabelPayload. Associate asynchronous results with their capture so stale responses cannot affect the next spool. Include correction-method version and diagnostics in measurement results.

State flow: Setup -> Ready -> Capturing -> Measuring -> Naming -> Preview -> Printing -> Ready.

Measurement failures request a retake. Naming failure permits retry without another photo. Print failure preserves preview. Prevent duplicate Print submissions. Uncertain printer outcomes require an explicit user decision, not automatic resubmission. Process death may require a retake in v1.

Privacy requirements:

- Only measured color and naming instructions leave the phone, not photographs or chart images.
- Protect the user's key with Android Keystore-backed encryption; no shared application secret in the APK.
- Never include keys in labels, QR codes, logs, or crash reports.
- Persist settings only; keep captures in memory or app-private temporary storage and clean up on completion/startup.
- No automatic naming-result history. Offline measurement may work, but new AI descriptions require connectivity; explain failure rather than inventing a label.

## 4. Measurement and naming contracts

Measurement pipeline:

1. Validate chart alignment and sample-region placement.
2. Sample patch interiors robustly, excluding borders/outliers; check glare, clipping, shadow, and illumination nonuniformity.
3. Decode image values into the defined working space.
4. Fit a small correction model: neutral baseline and a regularized linear/affine transform before considering complex alternatives.
5. Evaluate residuals, held-out checks where possible, and repeatability after spool removal/replacement.
6. Sample the outer wrap, excluding highlights, deep shadows, and background; reject excessive variation.
7. Convert to the agreed Lab convention and return a usable result or an actionable failure.

Dark or pale filament is not inherently invalid: reject inadequate signal or clipping, not the color itself. Initially exclude silk, metallic, translucent, glitter, gradient, and multicolor filament unless testing establishes a valid approach. The gray reverse side is a degraded neutral-balance mode, not equivalent to 18-patch correction; defer it.

Use independent references or held-out patch checks where possible. Document limits of chart values and consumer-camera capture rather than presenting numerical precision as proof of accuracy.

AI contract: measured Lab plus its white/observer convention in; a short name and two or three uses out. Choose one provider/model during the naming spike using the user's account and observed quality. Validate structure, length, duplicates, and label fit. Bound retries and expose recoverable errors.

Prompt rules: prioritize Shannon's usable vocabulary, not color-theory precision or creative names. Default to basic color words with a simple modifier only when it adds useful information: green, light green, dark green, blue, light blue, red, pink, and similar everyday descriptions. Never use invented/catalog names such as "witch green." Prefer "light green" over "mint" when appropriate to the measurement; do not assume every color marketed as mint is the same measured color.

Familiar shade terms such as "olive green" and "sky blue" are acceptable because Shannon recognizes them, not because the app should expect knowledge of a broad shade vocabulary. Keep an explicit, small set of approved shade terms and otherwise fall back to basic words. Preserve meaningful distinctions rather than forcing every green into an identical label. No color-theory terminology is required to interpret a label.

Uses provide concrete associations, not another vocabulary lesson: familiar examples with a commonly understood color, not generic objects that come in many colors. Brand examples are approximate associations, not certified brand matches. Returned text is data and cannot change measurement, settings, or printing behavior. Validate output against the approved naming vocabulary as well as structure and length; revise the vocabulary based on Shannon's feedback.

Have Shannon review actual red/pink, olive/basic green, yellow/light yellow, brown/orange, dark, pale, and low-chroma spools. Accept names based on whether Shannon understands and can use them without looking up a shade name; plausible-looking AI responses are not sufficient validation. Include naming tests that reject creative/unapproved terms and retain approved familiar shade names.

## 5. Label and QR proposal

Design in millimeters for DK-1209, then rasterize at actual printer resolution and printable margins. Verify orientation, cutting, clipping, QR quiet zone, and scanning on paper. Do not assume the full nominal 29 x 62 mm is printable.

Name largest, uses second, material smaller, QR in a reserved area. Wrap deliberately and reject overflow instead of shrinking everything into illegibility. Tune type with Shannon at normal reading distance.

Proposed compact UTF-8 JSON fields, subject to physical testing:

| Field | Meaning |
| --- | --- |
| v | Schema version, initially 1 |
| space | CIELAB |
| white, observer | Confirmed reference convention, mandatory |
| lab | Three finite numbers at useful measurement precision |
| name | Printed plain-language name |
| material | PLA or PETG |
| measuredAt | ISO 8601 capture timestamp including timezone |
| method | Correction/pipeline version |

Bound text lengths and test worst-case QR density before freezing v1. No URL or database identifier in place of the actual data. Uses need not be duplicated. Add round-trip fixtures, numeric validation, missing-field checks, and unknown-version behavior. Revise encoding or QR allocation if physical scanning is unreliable. Future Smart Color Match compatibility needs explicit schema agreement; it is not already guaranteed.

## 6. Delivery milestones

### M0: Prove hardware and prerequisites

- [x] Select Shannon's Pixel 10 Pro as the primary target and physical testbed, with low-cost portability to other Android phones.
- [ ] Record its installed Android version/build; verify capture controls and direct APK installation workflow on the device.
- [ ] Obtain DK-1209 labels and check fit on representative spool sides.
- [ ] Validate the documented Brother raster adapter: print static text plus QR over Wi-Fi.
- [ ] Verify printable area, orientation, cut behavior, legibility, and physical QR scanning.
- [ ] Ask DGK for reference illuminant/white, observer, and available tolerances or spectral data.
- [ ] Place chart and spools on the existing shelf under the lamp/diffuser and collect repeated-placement/handheld captures. Add a simple card base only if needed for stability; no station build is required.

Exit: readable, scannable physical label and viable capture path. Absolute calibration remains blocked until reference conventions are established; UI/printing work can proceed independently.

### M1: Complete a vertical slice

- [ ] Scaffold Kotlin application, settings, remembered material, capture, and preview.
- [ ] Add a small capability query/value and supported-setting selection at the camera boundary; avoid Pixel-only constants and model-name checks.
- [ ] Connect renderer/Brother adapter using a fixed development measurement/name.
- [ ] Prototype QR and naming independently, then connect validated adapters.
- [ ] Handle denied camera access, missing key, offline naming, and printer setup failure.

Exit: photo-to-physical-print flow with clearly marked placeholders, not a trustworthy measurement release.

### M2: Establish trustworthy measurement

- [ ] Add current-capture chart/sample-region validation that tolerates normal handheld framing and spool placement; any one-time framing setup is optional, not a fixture requirement.
- [ ] Implement defined color conversion, patch sampling, correction, and filament sampling.
- [ ] Add quality gates and actionable failures with automated fixtures.
- [ ] Evaluate removal/replacement repeatability and problem colors.
- [ ] Review broad-family usefulness with Shannon, especially yellow versus yellow-green and gray versus brown/green; use numerical diagnostics to investigate meaningful failures, not impose precision for its own sake.
- [ ] Document repeatability, calibration status, and unsupported finishes without requiring fine shade accuracy for the basic-label workflow.

Exit: repeated supported-spool captures give practically consistent, useful basic descriptions, and genuinely unusable captures are blocked. Fine shade separation is not required. Establish reference conventions before claiming validated calibrated Lab export; do not claim absolute accuracy from chart fit alone.

### M3: Make labels useful and dependable

- [ ] Replace placeholders with validated AI names/examples and bounded network retries.
- [ ] Freeze physically tested QR v1 and add decoder fixtures.
- [ ] Tune long-name/use typography on actual stock.
- [ ] Preserve preview on print failure; prevent duplicate submissions.
- [ ] Explain uncertain print outcomes without blindly retrying.
- [ ] Confirm no recurring calibration or manual per-spool region selection.

Exit: Shannon can interpret supported labels without a color swatch and recover from common failures without restarting.

### M4: Pilot on the existing pile

- [ ] Label a representative subset, then remaining supported spools.
- [ ] Observe retakes, interventions, naming mistakes, failures, and elapsed time without adding production analytics.
- [ ] Fix single-spool workflow blockers only.
- [ ] Document station setup, supported finishes, credentials, installation, and recovery.
- [ ] Produce an installable APK and known-limits notes.

Exit: supported pile labeled; unsupported spools explicitly identified, not silently misclassified.

### Timeboxing and dependencies

A weekend or two is an aspiration for the fixed-station prototype, not a validated promise for automatic detection plus calibration. Timebox the first session around M0 and the vertical slice. Re-estimate M2 after actual phone/chart data. Defer automatic acquisition and RAW before compromising rejection behavior or readability.

Printer integration and naming experiments can proceed independently after contract agreement. Measurement depends on phone/chart/station evidence. Freeze label layout and QR only after a physical print/scan test. The pile pilot depends on all three working together.

## 7. Acceptance and tests

| Area | Minimum release evidence |
| --- | --- |
| Workflow | Place spool, check remembered material, capture, review, print; no per-spool crop |
| Measurement | Repeated placements produce useful broad-family descriptions, especially at Shannon's difficult color boundaries; minor variation is acceptable; calibrated export requires established reference conventions |
| Quality gates | Unusable shadow/occlusion, glare, clipping, unresolvable geometry, or contaminated samples cause actionable failures; ordinary framing/placement changes do not fail solely because they moved |
| Naming | Reviewed examples distinguish target colors; invalid/overlong responses cannot print |
| Label | Readable at normal distance; no clipping; QR repeatedly scans from physical labels |
| Recovery | Disconnects preserve preview; uncertain outcomes do not silently duplicate labels |
| Privacy | Inspected requests contain no photos; key excluded from logs/QR; captures cleaned up |
| Compatibility | Physically validated on Shannon's Pixel 10 Pro with recorded Android build; inexpensive capability/fallback tests anticipate other phones without claiming measurement validation on them |

Automate reference-vector conversions, synthetic correction, quality fixtures, naming validation, QR round trips, layout overflow, and state transitions. Use adapter fakes and Android permission/lifecycle tests. Real hardware remains mandatory: mocks cannot establish print quality or color accuracy.

## 8. Decisions and design corrections

1. Primary phone decided: Shannon's Pixel 10 Pro. Record its installed Android version/build during M0; allow low-cost capability-driven portability without requiring broad hardware testing.
2. Who will obtain DGK's reference convention?
3. Confirm Kotlin despite existing C# familiarity.
4. Claude is the preferred provider, with Haiku the initial naming candidate. Verify the exact model identifier, API access, and credential setup during integration.
5. Agree on reading distance and minimum physical type size.
6. Clarify “one photo, at most one tap”: default is explicit shutter plus Print; automatic capture is deferred.
7. Shelf workflow confirmed: no dedicated station, cradle, or fixed phone mount. Optional small card base only if stability requires it; tune guides to the actual card and everyday handheld use.

Resolve two inconsistencies in the design: the processing table says Bluetooth although the chosen connection is Wi-Fi; the cradle checklist mentions the gray patch although primary correction requires the front 18-patch chart. Plan against Wi-Fi and the chart front.

## 9. Primary technical references

- Brother supported printers: https://support.brother.com/g/s/es/htmldoc/mobilesdk/about/supported_printers.html
- Brother Android driver/error surface: https://support.brother.com/g/s/es/htmldoc/mobilesdk/reference/android/printerdriver.html
- CameraX: https://developer.android.com/media/camera/camerax
- Camera2 controls/caveats: https://developer.android.com/reference/android/hardware/camera2/CaptureRequest
- Camera capability discovery and optional aperture metadata: https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics
- Per-capture metadata: https://developer.android.com/reference/android/hardware/camera2/CaptureResult
- DGK guide: https://dgkcolor.tools/wp-content/uploads/2019/09/Complete-Guide-to-the-DKC-Pro-Color-Chart_Final.pdf

References inform the proposal; SDK/device behavior still needs hands-on validation. The supplied Lab table has not been independently verified against manufacturer data. The linked Smart Color Match artifact was not reviewed; compatibility requirements beyond the supplied design remain to be confirmed.
