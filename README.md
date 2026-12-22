<p align="center">
  <img src="assets/icon.png" alt="TrueVibe icon" width="112" />
</p>

<h1 align="center">TrueVibe</h1>

<p align="center">
  Minimal, zero-battery-overhead, privacy-first Vibrate ↔ Ring Quick Settings tile for Android (Pixel 8).
</p>

<p align="center">
  <a href="#install-on-pixel-8">Install guide</a> ·
  <a href="#building">Build from source</a>
</p>

---

TrueVibe (`com.local.truevibe`) adds a stock-looking **Vibrate** Quick Settings tile that toggles cleanly between **Vibrate** and **Normal (Ring)** mode — no Accessibility Service, no special permissions, no background work.

## Core Principles

- **Zero battery overhead:** No foreground service, no persistent notification, no polling, no timers, no manifest broadcast receivers, no `WorkManager`, no coroutines, and no `SharedPreferences` — `AudioManager.ringerMode` is the sole source of truth.
- **Zero special permissions:** No `INTERNET`, `ACCESS_NETWORK_STATE`, `VIBRATE`, `ACCESS_NOTIFICATION_POLICY`, `AccessibilityService`, or `RECEIVE_BOOT_COMPLETED`. Installs cleanly without Play Protect Accessibility blocks or Restricted Settings prompts.
- **Strict privacy:** Zero analytics, telemetry, or crash SDKs. `android:allowBackup="false"` with all cloud-backup and device-transfer domains excluded.
- **Minimal footprint:** Native Kotlin + XML Views (no Jetpack Compose) with `androidx.core:core-ktx` and `com.google.android.material:material` (Material 3 Dynamic Color DayNight theme). Minified release APK is ~1.8 MB.

## Features

- **Quick Settings tile (`VibrateTileService`):**
  - Tile label `Vibrate` with a stock-style solid white 24×24dp vibrating-phone vector icon.
  - Tap toggles directly between `RINGER_MODE_VIBRATE` (`On`) and `RINGER_MODE_NORMAL` (`Ring`) in place without collapsing the shade.
  - Refreshes in `onStartListening()` when pulling down Quick Settings so physical volume-button changes stay in sync at zero background cost.
  - Handles `SecurityException` safely if the device is locked in Do Not Disturb / Silent mode (shows `Silent`, never crashes).
  - Long press opens settings directly via `QS_TILE_PREFERENCES`.
- **Pixel-style settings (`SettingsActivity`):**
  - Material 3 Dynamic Color DayNight theme matching TrueDim.
  - Pill-shaped **Vibrate mode** toggle synced via a `RECEIVER_NOT_EXPORTED` receiver registered only while the screen is visible (`onStart` → `onStop`).
  - One-tap **Add Quick Settings tile** (`StatusBarManager.requestAddTileService()`).
  - **Sound & vibration** shortcut (`Settings.ACTION_SOUND_SETTINGS`).
  - **Hide app icon from launcher** toggle controlling the `.LauncherAlias` `<activity-alias>`.

## Permissions

The merged release manifest declares **no** network, location, vibration, DND policy, accessibility, foreground service, boot, wakelock, or notification permissions. The only permission present is AndroidX Core's internal signature-level `com.local.truevibe.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

## Requirements

- Android 13+ (`minSdk = 33`, `compileSdk = 36`, `targetSdk = 36`)
- JDK 17+
- Android SDK command-line tools (`local.properties` pointing to `sdk.dir`)

## Building

### Debug build & unit tests

```sh
./gradlew test assembleDebug
```

### Signed release build

Release signing reads `keystore.properties` from the project root (both `keystore.properties` and `keystore/` are gitignored).

1. Generate a local release keystore:

   ```sh
   mkdir -p keystore
   keytool -genkeypair -v \
     -keystore keystore/truevibe-release.jks \
     -alias truevibe \
     -keyalg RSA -keysize 2048 -validity 10000
   ```

2. Create `keystore.properties` in the repository root:

   ```properties
   storeFile=keystore/truevibe-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=truevibe
   keyPassword=YOUR_KEY_PASSWORD
   ```

3. Build the minified, signed APK:

   ```sh
   ./gradlew test assembleRelease
   ```

   Output: `app/build/outputs/apk/release/app-release.apk`

## Install on Pixel 8

1. Install via ADB (or open the APK from Files):

   ```sh
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

2. Open **TrueVibe** and tap **Add Quick Settings tile** to pin **Vibrate**.
3. *(Optional)* Enable **Hide app icon from launcher** — settings remain accessible by long-pressing the **Vibrate** tile.

## Project Structure

```text
app/src/main/java/com/local/truevibe/
├── RingerMath.kt                # Pure Kotlin ringer-mode toggle logic
├── SettingsActivity.kt          # Material 3 Pixel-style settings screen
├── TrueVibeApplication.kt       # Material 3 Dynamic Color setup
└── VibrateTileService.kt        # Quick Settings tile ("Vibrate")

app/src/test/java/com/local/truevibe/
└── RingerMathTest.kt            # Unit tests for ringer-mode toggling

assets/
├── icon.png                     # 512x512 rounded app icon (README / store art)
└── icon.svg                     # Vector source matching launcher icon
```
