# 0.8.0 label-photo validation — November 7, 2026

## Verified

- assembleDebug, assembleDebugAndroidTest, all 124 JVM tests and lintDebug pass. Lint has 19 advisory warnings: pinned-dependency updates, KTX suggestions and the intentionally broad platform cleartext allowance needed for configurable LAN hosts. Runtime AI URL validation blocks public HTTP, embedded credentials and redirects; credentials require HTTPS.
- Installed 0.8.0-label-photo (versionCode 15) as an in-place update on the connected Pixel, preserving app data and the durable alpha collection.
- Native on-phone instrumentation rendered 37 full-width QR-free labels using real Android fonts, including Lavender Purple, Tropical Turquoise, Peach Pink, Light Blue, Lemon Yellow, Translucent Purple and the historical naming vocabulary. No label overflowed for these fixtures. A synthetic preview sheet was inspected locally; names/examples/material were readable and no QR/source footer reserved space.
- Native AES-GCM/Android Keystore test verified encrypted rather than plaintext preference storage, settings persistence, host isolation and forgetting a key. It used a fake key in a separate test preference/Keystore namespace; saved user settings/keys were not read or changed. The test-only package was removed afterward.
- Adapter unit/loopback tests cover Claude Messages, OpenAI Chat Completions and Responses request/response shapes, proper auth header choice, completed/refused/truncated responses, model snapshot aliases, no-image connection tests, redirects, size bounds and safe endpoint/key scopes.
- Common-color generic associations are replaced downstream with concrete objects; this is not a physical-color correction or source-name rewrite.

## Not claimed

No physical print, paid-cloud request or real label-photo upload was made by these implementation checks. Live Claude/OpenAI behavior still depends on the user's model, account, key and quota. The connection test is available in AI settings. The phone was locked when checking the app's foreground camera/settings UI, so that screen-level smoke test remains for the user after unlocking; native rendering and encryption checks did run successfully.

Synthetic artifacts are under LocalAppData/SpoolLabeler/analysis/label-photo-0.8.0-smoke. The private color-recovery archive and its original evidence remain unchanged. No research was restarted.
