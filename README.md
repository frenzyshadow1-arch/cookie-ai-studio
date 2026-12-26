# CookieAI Studio

An Android (Kotlin + Jetpack Compose + Material 3) app that lets you paste **your own session cookies** and use any web AI service's chat and video models from one clean mobile workspace.

## Honest Architecture: Why Two Modes?

Every website uses its own private API routes, request bodies, auth headers, and video job polling formats — so blind automatic REST calls to arbitrary unknown websites cannot work universally. **CookieAI Studio** solves this honestly with two real, working modes:

1. **Universal Web Session Mode** (works for *any* website):
   - Injects your domain-scoped cookies into Android's `CookieManager` and loads the site's real web UI (Chat page or Video page).
   - Includes a **Quick Prompt Composer** bar to type prompts cleanly and fill/send them into the visible composer box on the active page.
   - Includes a passive **`<video>` & MP4 Detector** so generated videos displayed on the page can be downloaded (with matching session cookies) to your local Video Library.
   - Toggle **Desktop User-Agent**, reload, or wipe WebView cookies with one tap.
2. **Native API Adapter Mode** (clean native chat & video UI):
   - Works with any cookie-authenticated or OpenAI-compatible HTTP endpoint (including Ollama / self-hosted servers).
   - **Browser cURL Importer**: right-click any request in DevTools → *Copy as cURL* → paste into **Adapters** to auto-extract URL, HTTP method, headers, cookies, and JSON body.
   - **Chat**: supports model discovery (`/v1/models` or custom JSON path), JSON replies, SSE streaming (`text/event-stream`), NDJSON, and raw response inspection.
   - **Video**: supports both direct video URL / binary `video/mp4` responses and async job polling (`submit` → `poll {{job_id}}` → `download MP4` with session cookies), with progress bar, cancel, native player, and Android share sheet.

## Supported Cookie Formats

- **JSON Array / Object** (Cookie-Editor, EditThisCookie, Chrome DevTools exports)
- **Netscape `cookies.txt`** (including `#HttpOnly_` entries)
- **`Set-Cookie:` header lines** (parses `Domain`, `Path`, `Expires`, `Max-Age`, `Secure`, `HttpOnly`, `SameSite`)
- **Raw `Cookie:` header string** (`name=value; token=xyz`)
- **cURL commands** (`-H 'Cookie: ...'` or `-b '...'`)

## Security & Responsible Use

- Stored cookies, sessions, chat messages, and video metadata are encrypted locally using **Android Keystore AES-256-GCM** (`android:allowBackup="false"`).
- Strict domain isolation: `SessionCookieJar` and WebView injection ensure cookies for `site-a.com` are never sent to `site-b.com`.
- **No bypasses**: This app does **not** solve or bypass CAPTCHAs, Cloudflare/bot challenges, 2FA, DRM, or paywalls. If a site presents a login screen or verification challenge, CookieAI Studio notifies you clearly.
- Only use session cookies from accounts you legitimately own.

## Local Verification & Testing

Run all unit and `MockWebServer` integration tests and build the APK locally:

```bash
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
```

The installable APK is generated at:
`app/build/outputs/apk/debug/app-debug.apk`
