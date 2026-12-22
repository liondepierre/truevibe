<p align="center">
  <img src="assets/icon.png" alt="TrueVibe icon" width="112" />
</p>

<h1 align="center">TrueVibe</h1>

<p align="center">
  Minimal, zero-battery-overhead, privacy-first Vibrate ↔ Ring Quick Settings tile for Android (Pixel 8 / Android 17).
</p>

<p align="center">
  <a href="https://github.com/liondepierre/truevibe/releases/latest">Download latest APK</a> ·
  <a href="#install-on-pixel-8">Install guide</a> ·
  <a href="#building">Build from source</a>
</p>

---

TrueVibe (`com.local.truevibe`) adds a stock-looking **Vibrate** Quick Settings tile that toggles cleanly between **Vibrate** and **Normal (Ring)** mode right in place without collapsing the shade — no Accessibility Service, no network access, no ongoing background services.

## Core Principles

- **Zero ongoing battery overhead:** No persistent foreground service, no persistent notification, no polling, no timers, no manifest broadcast receivers, no `WorkManager`, and no coroutines. Tapping the tile runs an ephemeral (~30–50 ms) `specialUse` foreground service solely to satisfy Android 17's Background Audio Hardening for `AudioManager.setRingerMode()`, then stops itself immediately.
- **Strict privacy:** Zero network permissions (`INTERNET` / `ACCESS_NETWORK_STATE` absent from the merged manifest), zero analytics/telemetry/crash SDKs, `android:allowBackup="false"`, and all cloud-backup/device-transfer domains excluded.
- **Minimal footprint:** Native Kotlin + XML Views (no Jetpack Compose) with `androidx.core:core-ktx` and `com.google.android.material:material` (Material 3 Dynamic Color DayNight theme). Minified release APK is ~1.8 MB.

## Features

- **Quick Settings tile (`VibrateTileService`):**
  - Tile label `Vibrate` with a stock-style solid white 24×24dp vibrating-phone vector icon.
  - Tap toggles directly between `RINGER_MODE_VIBRATE` (`On`) and `RINGER_MODE_NORMAL` (`Ring`) in place without collapsing the Quick Settings shade.
  - Delegates `setRingerMode()` to `RingerToggleService` so Android 17 (`autoPublicVolumeApiHardening`) allows the toggle immediately via `<tile onclick>` `allowWiu` privilege.
  - Refreshes in `onStartListening()` when pulling down Quick Settings so physical volume-button changes stay in sync at zero background cost.
  - Long press opens settings directly via `QS_TILE_PREFERENCES`.
- **Pixel-style settings (`SettingsActivity`):**
  - Material 3 Dynamic Color DayNight theme matching TrueDim.
  - Pill-shaped **Vibrate mode** toggle synced via a `RECEIVER_NOT_EXPORTED` receiver registered only while the screen is visible (`onStart` → `onStop`).
  - **Also mute media volume** (optional, default OFF): saves current `STREAM_MUSIC` volume when toggling to Vibrate, sets media volume to `0%`, and restores your previous level when toggling back to Ring (unless you manually raised volume above `0` in the meantime).
  - One-tap **Add Quick Settings tile** (`StatusBarManager.requestAddTileService()`).
  - **Sound & vibration** shortcut (`Settings.ACTION_SOUND_SETTINGS`).
  - **Hide app icon from launcher** toggle controlling the `.LauncherAlias` `<activity-alias>` *(note: Android 10–17 Pixel Launcher intentionally shows an App Info placeholder shortcut when an app disables all launcher icons)*.

## Permissions

The merged release manifest declares **no** network, location, vibration, DND policy, accessibility, boot, wakelock, or notification display permissions. Only:
- `android.permission.FOREGROUND_SERVICE` & `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` (used for the ~30–50 ms toggle service on tile tap under Android 17 Background Audio Hardening)
- `com.local.truevibe.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature-level internal permission added by AndroidX Core)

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
3. *(Optional)* Enable **Also mute media volume** to drop media volume to `0%` on Vibrate and restore it on Ring.
4. *(Optional)* Enable **Hide app icon from launcher** — settings remain accessible by long-pressing the **Vibrate** tile.

## Project Structure

```text
app/src/main/java/com/local/truevibe/
├── RingerController.kt          # Applies ringer mode + optional media mute/restore
├── RingerMath.kt                # Pure Kotlin ringer-mode & media-volume logic
├── RingerToggleService.kt       # Ephemeral (~30–50 ms) FGS for Android 17 tile toggles
├── SettingsActivity.kt          # Material 3 Pixel-style settings screen
├── TrueVibeApplication.kt       # Material 3 Dynamic Color setup
├── VibePrefs.kt                 # Device-protected SharedPreferences (media mute option)
└── VibrateTileService.kt        # Quick Settings tile ("Vibrate")

app/src/test/java/com/local/truevibe/
└── RingerMathTest.kt            # Unit tests for ringer-mode & media-volume helpers

assets/
├── icon.png                     # 512x512 rounded app icon (README / store art)
└── icon.svg                     # Vector source matching launcher icon
```
