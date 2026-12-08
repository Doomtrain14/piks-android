<p align="center">
  <img src="./docs/banner.svg" alt="Piks Android — Private. Fast. Simple." width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/version-v0.0.28-448AFF?style=for-the-badge" alt="Version v0.0.28" />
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

- **Timeline & Viewing**
  - High-FPS Jetpack Compose photo &amp; video grid with **sticky current-date headers**, pinch-to-zoom (`2`–`5` columns), long-press drag multi-select, right-edge month scrubber, and smooth skeleton shimmer loading
  - Customizable grid layout (**Square** or **Portrait**), adjustable spacing (**None**, **Tight**, **Normal**, **Wide**), and **Rounded / Sharp** tile corners — all synced with your Piks account
  - Cinema-minimal full-screen Lightbox with pinch/double-tap zoom, swipe-down dismiss, bottom mini thumbnail filmstrip scroller (for both photos and videos), progressive low-res → full-res HD loading, native Share sheet, and instant RAM/disk HD caching
  - **Quick Tagging &amp; Bulk Tagging**: 1-tap Tag button in the Lightbox top bar and floating multi-select bar with **Recently used** tags and smart **Suggested** tag chips
  - **Custom Album Covers**: Choose or reset any album's cover photo directly inside the album view
  - **On This Day** Memories carousel and **Places** interactive map (minimalist Esri World Gray Canvas + detailed OpenStreetMap toggle, server-synced Light/Dark map style, and reverse-geocoded place names)
  - **In-App Photo Editor**: Crop, aspect presets, rotate, flip, brightness/contrast/saturation/warmth adjustments, and Save Copy to Piks / Save to Device / Share
- **Zero-Knowledge Encryption &amp; Security**
  - Full `PIKS1` chunked `AES-256-GCM` encryption &amp; decryption compatible 1:1 with Piks Web (`Argon2id` KDF via BouncyCastle, 1 MiB chunks, on-the-fly streaming Media3 ExoPlayer decryption, and automatic encrypted video thumbnail repair)
  - Optional **App Lock** (4–6 digit PIN with auto-unlock, biometrics, custom unlock chime, and opt-in Vault unlock linking via Android Keystore)
- **Reliable Background Backup &amp; Sharing**
  - `WorkManager` foreground `dataSync` upload queue with reboot/update recovery (`PiksBootReceiver`), periodic scan + watchdog, and battery optimization guidance
  - **Share-to-Piks Confirmation**: Sharing photos or videos from other apps opens a confirmation sheet with real video frame &amp; photo previews, target album picker, and a **temporary per-upload Original / Storage Saver toggle**
  - **Animated Top-Bar Upload Indicator**: Subtle looping Piks logo animation beside the search bar while uploading; tap to open a live upload progress popup
  - **Storage Saver** compression with selectable targets (Photos only, Videos only via Media3 Transformer, or Both)
  - **Free Up Space** local device cleaner for already-backed-up media with progress and summary reporting
- **Appearance &amp; Sync**
  - One Dark Pro dark theme &amp; Daylight light theme, 8 accent color presets + custom hex, and profile avatars synced across Android and Web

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
