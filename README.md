# CookieAI Studio

A clean, warm-dark Android app (Kotlin + Jetpack Compose + Material 3) to manage browser session cookies (including **Veo AI Free** and any custom AI site), check them live, and use AI **Chat**, **Photo**, and **Video** tools with inline results and a clean ad/popup-filtered Web Tools viewer.

## What's Inside

1. **Providers Hub (`Providers` tab)**:
   - Pre-configured **Veo AI Free** (`veoaifree.com`, required cookie hint `wordpress_logged_in`, quick tool links) + **Custom AI Site** + **OpenAI / Local API**.
   - **Screenshot-style "Add session cookie" modal**:
     - **Single | Bulk Add** toggle (`name|cookie` or one per line)
     - **How to get the session credential** step-by-step guide with direct site link
     - **Check cookie** button for real HTTP + required-cookie validation
     - Collapsible **Advanced Settings** (optional API URLs, cURL importer, Clean View toggle)
     - **Validation Model** & **Priority** (`1, 2, 3...`) for automatic account failover
2. **Unified Inline Studio (`Create` tab)**:
   - Pick **Chat**, **Photo**, or **Video**, type a prompt, and see the **chat reply, generated image, or playable video directly inline** with **Copy** / **Save & Share** buttons.
   - Automatic **Priority Failover** across enabled cookie accounts under the same provider.
3. **Clean Web Tools (`Web Tools` tab)**:
   - Domain-scoped cookie injection into the site's real web tools (with quick tool chips like *Veo Video*, *Photo to Video*, *All Tools*, *Home*).
   - **Clean View Ad & Popup Filter** (`AdFilter`): blocks well-known third-party ad/tracker/popup domains and unwanted popup windows for a clean mobile experience.
   - **Captured Media Sheet**: detects generated `<video>` clips and large `<img>` photos on the page so you can save them straight into your **Create** feed.

## Security & Honest Limits

- Session cookies, accounts, and history are encrypted locally with **Android Keystore AES-256-GCM** (`android:allowBackup="false"`).
- Strict domain isolation ensures cookies for one site are never sent to another.
- Clean View filters third-party ads and popups inside the app browser, and **does not** bypass CAPTCHAs, Cloudflare challenges, login walls, paywalls, or server-side usage limits.

## Sandbox Tests & Build

```bash
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
```
