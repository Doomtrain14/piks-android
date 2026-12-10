<p align="center">
  <img src="./docs/banner.svg" alt="Piks Android — Private. Fast. Simple." width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-v0.0.42-448AFF?style=for-the-badge" alt="Version v0.0.42" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-34A853?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
  <img src="https://img.shields.io/badge/Encryption-PIKS1%20AES--256--GCM-FBBC04?style=for-the-badge&logo=letsencrypt&logoColor=black" alt="PIKS1 AES-256-GCM" />
  <img src="https://img.shields.io/badge/Media-ExoPlayer%20%2B%20Coil%203-EA4335?style=for-the-badge" alt="Media3 ExoPlayer & Coil 3" />
</p>

<p align="center">
  <strong>Native Kotlin + Jetpack Compose Android client for <a href="https://git.doomtrain.org/doomtrain/piks-server">Piks Server</a></strong><br/>
  Self-hosted private photo &amp; video library with optional zero-knowledge encryption and reliable background uploads.
</p>

---

## Highlights

- **Timeline, Selection &amp; Viewing**
  - High-FPS Jetpack Compose photo &amp; video grid with **sticky current-date headers**, **one-tap Select Day** checkboxes &amp; day item-count pills, pinch-to-zoom (`2`–`5` columns), long-press drag multi-select, right-edge month scrubber, and smooth skeleton shimmer loading
  - Customizable grid layout (**Square** or **Portrait**), adjustable spacing (**None**, **Tight**, **Normal**, **Wide**), and **Rounded / Sharp** tile corners — all synced with your Piks account
  - Spacious **2-row floating multi-select dock** with a prominent danger **Delete** pill and evenly spaced labeled actions (**Favorite**, **Tag**, **Album**, **Save**, **Share**, plus **Remove** inside albums; **Restore** &amp; **Delete forever** in Trash)
  - **Bulk Download &amp; Bulk Multi-Share**: Save multiple selected items (decrypting on-device into `Downloads/Piks`) or share multiple photos/videos natively (`ACTION_SEND_MULTIPLE`) with live progress
  - Cinema-minimal full-screen Lightbox with pinch/double-tap zoom, swipe-down dismiss, bottom mini thumbnail filmstrip scroller (for both photos and videos), progressive low-res → full-res HD loading, EXIF details, and native Share sheet
  - **Quick Tagging &amp; Bulk Tagging**: 1-tap Tag button in the Lightbox top bar and floating multi-select dock with **Recently used** tags and smart **Suggested** tag chips
  - **Albums &amp; Zero-Knowledge Album Sharing**: Create &amp; manage albums, pick or reset **custom album covers** directly inside the album view, and sort with persisted **Album Sorting** (**Recently updated**, **Name A–Z**, **Most items**). Share albums with other Piks users (fine-grained **Can upload**, **Allow download**, and **Include encrypted** permissions with E2EE per-recipient album share keys, automatic/one-tap key sync &amp; rotation, and a dedicated **Shared with me** section) or generate **Public Share Links** (optional label, password, expiry, download toggle, and URL-fragment zero-knowledge key `#k=...` that never touches the server)
  - **Smart Search &amp; Interactive Suggestions**: Search-focus panel with **Quick filters** (`Photos`, `Videos`, `Favorites`, `Encrypted`), removable **Recent searches**, and **Top tags** — matching filenames, cameras, lenses, tags, albums, and resolved place names (including unlocked encrypted items client-side)
  - **On This Day** Memories carousel and **Places** interactive map (minimalist Esri World Gray Canvas + detailed OpenStreetMap toggle, server-synced Light/Dark map style, and reverse-geocoded place names)
  - **In-App Photo Editor**: Crop, aspect presets, rotate, flip, brightness/contrast/saturation/warmth adjustments, and Save Copy to Piks / Save to Device / Share
- **Trash Management &amp; Undo**
  - **5-Second Undo Countdown Toast**: Moving single or multi-selected items to Trash from the gallery or Lightbox displays a global toast with a live `Undo (5s)` button and shrinking countdown bar
  - **Trash Visibility &amp; Retention**: Drawer Trash count badge, per-tile `Xd left` retention countdown pills (highlighted when `≤ 3d`), and a Trash summary header showing item count, reclaimable storage size, and exact retention days
  - **Live Empty Trash Progress**: Real-time server purge progress (`deleted / total`, `%`, freed bytes, and current item) shown in both the Trash header and the animated top-bar Piks logo popup — automatically resuming tracking if started from another device
- **High-Speed Decryption, Caching &amp; Video Streaming**
  - **Single-Flight `MediaPrefetcher`**: Deduplicates concurrent HD photo fetches, warms `±1` neighbor photos into RAM &amp; disk cache, uses single-pass Android 9+ `ImageDecoder` EXIF-oriented decoding, and writes to disk asynchronously so flash I/O never stalls display
  - **Zero-Copy Parallel Decryption**: Multi-core `PIKS1` `AES-256-GCM` chunk decryption directly into disjoint output buffers
  - **Instant Video Startup &amp; Buffering**: Coalesced 1-RTT initial HTTP 206 Range fetch (`32B` header + chunk `0`) for encrypted videos, shared `8 MiB` in-RAM LRU across Media3 ExoPlayer seeks/re-opens, `3 MiB` parallel background read-ahead, non-blocking disk caching, and `+1` neighbor video pre-warming
- **Zero-Knowledge Encryption &amp; Security**
  - Full `PIKS1` chunked `AES-256-GCM` encryption &amp; decryption compatible 1:1 with Piks Web (`Argon2id` KDF via BouncyCastle, `1 MiB` chunks, on-the-fly streaming Media3 ExoPlayer decryption, and automatic encrypted video thumbnail repair)
  - Live **Vault Auto-Lock Countdown** (`Unlocked · Xm`) displayed directly inside the navigation drawer's Vault toggle button
  - Optional **App Lock** (4–6 digit PIN with auto-unlock, biometrics, custom unlock chime, and opt-in Vault unlock linking via Android Keystore)
- **Reliable Background Backup, Sharing &amp; Connectivity**
  - `WorkManager` foreground `dataSync` upload queue with reboot/update recovery (`PiksBootReceiver`), periodic scan + watchdog, and battery optimization guidance
  - **Share-to-Piks Confirmation**: Sharing photos or videos from other apps opens a confirmation sheet with real video frame &amp; photo previews, target album picker, and a **temporary per-upload Original / Storage Saver toggle**
  - **Animated Top-Bar Activity Indicator**: Subtle looping Piks logo animation beside the search bar (and drawer mark) during uploads, Empty Trash purges, and bulk downloads/shares; tap to open a live progress popup
  - **Storage Saver** compression (defaulting to Photos Only) with selectable targets (Photos only, Videos only via Media3 Transformer, or Both)
  - **Guided Initial Setup Wizard**: 4-step first-run wizard configuring Encryption Vault, Auto Backup, Storage Quality, and App Lock / Biometrics — synced to your server profile and re-triggerable by administrators on next app start
  - **Free Up Device Space**: Local device cleaner for already-backed-up media with scan preview, batched cleanup progress, and summary reporting
  - **Offline / Server-Unreachable Banner**: Real-time `ConnectivityManager` monitoring with a calm status banner, **Retry** button, and automatic refresh on reconnect
- **Appearance, Admin &amp; Sync**
  - **Daylight** light theme &amp; **One Dark** dark theme, 8 accent color presets + custom hex, uniform compact `42.dp` controls with centered big-dot password fields, and profile avatars synced across Android and Web
  - **Portrait-Friendly Administrator Dashboard**: 14D/30D interactive Upload Activity chart, Library Composition donut &amp; encryption/quality breakdown, Storage-by-User distribution, Runtime &amp; Storage Health metrics, System Policies, and Manage User sheet (role, quota, disable, hide from share search, Setup Wizard status &amp; toggle, password reset, and active session revocation)

---

## Requirements

- **JDK 17 or JDK 21**
- **Android SDK** (`compileSdk 35`, `targetSdk 35`, `minSdk 26` / Android 8.0+)
- A running [**Piks Server**](https://git.doomtrain.org/doomtrain/piks-server) instance

## Building

### Debug Build &amp; Unit Tests

```bash
./gradlew testDebugUnitTest assembleDebug
```

### Release Build (Recommended for Daily Use)

The AOT-compiled Release APK delivers full 60–120fps Compose scrolling performance:

```bash
./gradlew testDebugUnitTest assembleRelease
```

Output APK: `app/build/outputs/apk/release/Piks-v<version>-release.apk`

### Versioning

Versions are tracked in `version.properties` (`VERSION_MAJOR`, `VERSION_MINOR`, `VERSION_BUILD`). Ordinary builds do not mutate `version.properties`. Pass `-PbumpVersion=true` when cutting a new release:

```bash
./gradlew assembleRelease -PbumpVersion=true
```

### Release Signing (Optional)

By default, local release builds fall back to the debug keystore for convenient sideloading. For production signing, create a git-ignored `keystore.properties` file in the project root:

```properties
storeFile=path/to/release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

---

## Network Security &amp; Permissions

- **Cleartext HTTP (`network_security_config.xml`)**: Enabled so self-hosted users can connect to private LAN / VPN (Tailscale, WireGuard, NetBird) Piks instances. HTTPS is strongly recommended whenever exposing Piks over the internet.
- **Media &amp; Background Permissions**: Requests granular Android 13+ photo/video permissions (`READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `ACCESS_MEDIA_LOCATION` for GPS EXIF), notifications (`POST_NOTIFICATIONS`), and `FOREGROUND_SERVICE_DATA_SYNC` solely to run user-configured backups and media browsing.

---

## Related Repository

- **Server &amp; Web PWA**: [piks-server](https://git.doomtrain.org/doomtrain/piks-server)
