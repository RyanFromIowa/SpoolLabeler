# Printer settings and first physical test

**0.8.0 primary label:** full-width color name, concrete examples and material, with no QR or source footer. One Print label tap is the print authorization; there is no second modal. The QR/demo/confirmation descriptions below apply to legacy demos and printer test labels. Paper geometry, status checks, raster protocol and no-retry behavior are unchanged. See [active workflow](label-photo-workflow.md).

## Current setup

- Brother QL-810W on home Wi-Fi, initially at reserved IPv4 address `192.168.68.56`.
- Android Printer Settings saves an editable IPv4 address and paper preset automatically.
- Initial stock: DK-2251, 62 mm continuous black/red on white. Intended stock: DK-1209, 62 × 29 mm die-cut.
- Both presets use one fixed landscape layout with black-only content. No label designer, inventory, or cloud printing.
- Continuous roll uses two-color transfer mode with an empty red plane, auto-cut, and 35-dot feed margins. Its 271 image rows plus margins produce a nominal 29 mm cut at 300 dpi (approximately 28.9 mm). Die-cut uses monochrome transfer and zero extra feed margin.
- Shared printable area is 696 × 271 dots, centered in the nominal label preview. Each 720-pin head row has 12 blank pins at each side. Content stays within the DK-1209 printable area even on continuous stock.
- Readability revision: the color name is 62-dot bold text, uses are 36-dot medium-weight text, and material is 32-dot bold text at 300 dpi. The development-only notice remains secondary at 19 dots. Baselines and overflow checks use actual font metrics; text is never silently shrunk to fit. QR size and quiet zone are unchanged.

First physical print was confirmed by the user on November 4, 2026. The supplied photo showed readable output but undersized text; version 0.2.1 enlarges typography for the next print. On-device Android rendering checks passed for all four demos with both materials and every allowed color name with representative short uses. All eight rendered demo QR codes decoded, and the GREEN preview was visually inspected. The temporary verification package was removed afterward. These checks do not establish physical QR decoding or exact cut length, which are not yet confirmed.

## Android workflow

1. Connect the Pixel to the same home LAN as the printer, not its DIRECT network. Guest/client isolation can prevent access.
2. Open **Spool Labeler → Printer settings** and check the address and physically loaded roll. Default paper is DK-2251.
3. Tap **Test connection (no printing)**. This sends only a status request over TCP 9100, not raster or cutting commands.
4. If the port responds without returning printer status, the result explicitly says model, paper, and readiness are unverified. A TCP connection alone is not proof of a ready QL-810W.
5. Tap **Print one test label**, check the confirmation, and approve one physical label. Test content is GREEN / PLA or the remembered material, familiar uses, a demo QR, and DEMO / NOT MEASURED.
6. Check the physical label before sending another. The app never automatically retries a print, including after timeouts or uncertain completion.
7. When DK-1209 arrives, load it and change the paper preset. Address and layout remain unchanged.

Demo previews also have a physical-print button and confirmation. Existing camera images still cannot be printed as measured labels: measurement/naming are not implemented.

## Status and failure behavior

The adapter uses the QL-810W raster command reference rather than installing Brother software. It checks a returned status header/model, errors, and media dimensions/type before writing a job when status is available. These status fields do not distinguish all same-size continuous rolls, so the black/red stock must still be checked visually. An invalid or partial response fails rather than being treated as success.

On this LAN the printer accepted TCP connections but did not return status to initial queries. Therefore a status timeout is allowed only with explicit uncertainty and print confirmation. If status remains unavailable after submission, the app reports an unconfirmed outcome, never a guaranteed physical print. Version 0.2.2 increases the TCP connection timeout from 4 to 15 seconds, the initial status timeout from 2 to 5 seconds, and the completion wait from 15 to 30 seconds. A 60-second socket deadline after connection bounds each operation, including stalled writes. The total worst-case wait includes the separate 15-second connection timeout. Connection timeout/refusal errors now explain that no label was sent. A longer timeout cannot fix an immediate connection refusal; check printer power, availability and the network if it persists. UI operations are serialized, settings are disabled while a job is active, and the preview is retained on error. No job history is persisted; after interruption or process death check the printer before retrying.

The network payload is local, unencrypted printer-protocol traffic on the configured LAN. Do not expose port 9100 to the internet. INTERNET permission is for this adapter; photos are not sent.

## Physical acceptance checklist

- [ ] Connection test feeds/cuts no paper and clearly distinguishes port reachability from printer readiness.
- [ ] Exactly one test label is printed/cut after confirmation.
- [ ] DK-2251 output is black, not red; cut length is approximately 29 mm.
- [ ] Text and QR are right-reading, not mirrored; no clipping or excessive blank tail.
- [ ] QR scans from the physical label and decodes as demo version 0, not calibrated data.
- [ ] Address/paper survive closing and relaunching the app.
- [ ] Offline address fails clearly, controls re-enable, preview stays available.
- [ ] DK-1209 uses the same layout and fits its printable area when stock arrives.

Unit tests cover profile/address validation, raster planes/margins/orientation, status parsing, and a loopback fake printer (including no-print connection probes, media mismatch, completion, and uncertain disconnects). They do not establish physical output quality.

## Protocol source

Brother QL-800 / QL-810W / QL-820NWB Raster Command Reference, version 1.01, particularly printable-area tables and command/status definitions:
https://download.brother.com/welcome/docp100278/cv_ql800_eng_raster_101.pdf
