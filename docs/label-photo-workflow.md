# Label photo → big label

Active direction, revised November 7, 2026 after testing 0.7.0 on the phone. Color-recovery research remains [archived](../research/color-recovery/README.md).

## Normal workflow

1. Open the app. The camera is already on (after Android camera permission is granted).
2. Tap **Take picture**. The saved AI service automatically reads the printed label and creates the print preview.
3. Tap **Print label**. That tap authorizes one physical label; there is no second confirmation, review checkbox, send dialog or separate preview button.

**Type details, no photo** (under the viewfinder) opens the edit form with blank fields, sends nothing to any AI service, and shows Print label once the color name, material and at least one example are filled in. **Back to camera** (or system Back) discards it. **Take another picture** returns to the viewfinder. Importing an existing photo also starts AI automatically. Editing and retries are optional; missing/illegible details or an error stop printing rather than inventing information. There are no automatic AI or print retries. A printer timeout or unconfirmed completion still requires checking the physical printer before another Print tap.

## Label and color uses

- Printed wording, not photographed plastic, determines color/material. Preserve named shades and subtypes. Missing fields remain blank. No calibration card, RAW, hex/Lab estimates or catalog lookup.
- The new label uses the full 696 × 271 dot printable area within the existing 62 × 29 mm stock. No QR, reserved QR column, verification footer or extra source line. Large color name, concrete color examples, material. Brand/product may still be extracted but are not required on this fixed layout.
- Title 62 dots, examples 36 dots, material 54 dots at 300 dpi. Material steps down (50, 46, 42, 38, 34, minimum 32) only when a long color name, three example lines or a long material would otherwise overflow. Wrapping uses the full width. Overflow is explicit rather than silently truncating text or shrinking readability.
- Ask for specific recognizable objects, not vague categories: purple grapes / eggplant skin rather than flowers / fairytale props; yellow → lemons; red → blood; olive green → army men.
- A small transparent downstream association list supplies concrete examples when common printed colors receive generic suggestions. It never changes the extracted color name or estimates a physical color. Unknown shades with insufficient concrete examples remain editable rather than being assigned invented certainty.
- Uses are visual associations, not claims about food contact, engineering suitability or product properties.
- The old demo labels, QR encoders and the station/measurement/alpha tools were removed from the app; they remain in git history at commit `b2f0b8e`.

## AI settings

The AI settings screen remembers independent Local / Claude / OpenAI / Custom configurations, plus Off for manual entry. Each saves URL, exact model ID, wire format, response-token limit and (for Claude Messages) API version.

- Local preset retains the existing Gemma at http://192.168.68.40:1234/v1/messages with model google/gemma-4-26b-a4b and Anthropic version 2023-06-01.
- Claude preset supplies https://api.anthropic.com/v1/messages and version 2026-10-21. OpenAI preset supplies https://api.openai.com/v1/responses. Enter a vision-capable model ID available to your account; there is no guessed current model or automatic model fallback.
- Wire formats: Claude Messages (base64 image / x-api-key), OpenAI Chat Completions (image_url / Bearer), OpenAI Responses (input_image / Bearer; store=false). Base URLs or complete matching endpoints are accepted. Changing format adjusts a recognized endpoint suffix.
- Keys are AES-GCM encrypted with an Android Keystore key, excluded from backup, bound to service + host + port, and never displayed again. Blank replacement preserves a saved key; Forget saved key removes it. Changing hosts does not forward the old key. API keys require HTTPS, including local/custom servers.
- Test connection sends only a short text request, not a photograph. It uses the displayed settings/key without saving them and may incur a provider charge. It checks text connectivity, not image capability. Save and return to camera activates the service; Cancel leaves the saved active service unchanged.
- Extraction sends one resized JPEG plus instructions, no client system prompt/history. Temperature is not forced, for compatibility with models that reject it. Response token limits are adjustable for models that need reasoning budget; the Claude and OpenAI presets default to 16000 because current cloud models reason before answering and those tokens count against the limit (Local stays at 2048). Strict schema, completion, model/dated-alias and refusal checks remain; a refusal and a cut-off reply give different messages.

## Privacy and failure behavior

Taking or choosing a picture is the send action. The camera screen names the destination; opening the camera/settings alone sends nothing. Cloud services may retain requests and incur charges under their terms. No provider account has been connected or billed by implementation tests.

Images are orientation-decoded, resized to longest side 1600 and recompressed without copying embedded metadata. Visible personal information is still visible: crop it out before import. There is no crop editor. Ordinary photos are temporary app-private cache; drafts are session-only, not an inventory. Replacement, next picture, next startup and best-effort session cleanup remove temporary photos.

The platform permits cleartext for configurable local servers; the AI transport restricts HTTP to numeric private-LAN/loopback addresses or localhost, rejects public HTTP and embedded URL credentials, and refuses redirects. HTTPS uses normal certificate verification. Do not use untrusted Wi-Fi. Keys cannot be sent over HTTP. Requests/responses are size-bounded and connect/read timeouts apply. Responses API store=false does not override a provider's other retention policies.

## Build and validation

Version 0.8.1-label-photo, versionCode 16. Build and tests cover all three request/response formats, key-header selection, text-only tests, endpoint validation, refusal/incomplete handling, key-scope separation, generic-use improvement and print layout. On-device checks exercise actual Android fonts/bitmap rendering and an isolated test Keystore/preferences namespace without modifying saved provider settings. Physical print/readability and live paid-provider extraction still need user checks; no paid API credentials were supplied.

See [0.8.0 validation](label-photo-0.8.0-validation.md) for the installed version, native rendering checks and explicit live-testing limits.

Protocol sources consulted November 7, 2026: OpenAI Images and vision guide (https://developers.openai.com/api/docs/guides/images-vision), Claude Vision (https://platform.claude.com/docs/en/build-with-claude/vision), Claude API versioning (https://platform.claude.com/docs/en/api/versioning). These establish adapter shapes, not a promise that every custom server or every model supports images.
