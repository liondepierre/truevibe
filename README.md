<p align="center">
  <img src="assets/icon.png" alt="TrueVibe icon" width="112" />
</p>

<h1 align="center">TrueVibe</h1>

<p align="center">
  Minimal, zero-battery-overhead, privacy-first <strong>Ring / Vibrate / Silent</strong> Quick Settings tile for Android (Pixel / Android 13–17).
</p>

<p align="center">
  <a href="https://github.com/liondepierre/truevibe/releases/latest">Download latest APK</a> ·
  <a href="#install-on-pixel">Install guide</a> ·
  <a href="#building">Build from source</a>
</p>

---

TrueVibe (`com.local.truevibe`) adds a stock-looking Quick Settings tile that toggles between **Vibrate ↔ Ring** by default — or optionally cycles **Ring → Vibrate → Silent → Ring** with matching icons — right in place without collapsing the shade. No Accessibility Service, no network access, no ongoing background services.

## Screenshots

<p align="center">
  <img src="assets/screenshot_tiles.png" alt="TrueVibe Quick Settings tile states: Ring, Vibrate, Silent" width="520" />
</p>

<p align="center">
  <img src="assets/screenshot_settings.png" alt="TrueVibe settings screen" width="320" />
</p>

## Core Principles

- **Zero ongoing battery overhead:** No persistent foreground service, no persistent notification, no polling, no timers, no manifest broadcast receivers, no `WorkManager`, and no coroutines. Tapping the tile runs an ephemeral (~30–50 ms) `specialUse` foreground service solely to satisfy Android 17's Background Audio Hardening for `AudioManager.setRingerMode()`, then stops itself immediately.
- **Strict privacy:** Zero network permissions (`INTERNET` / `ACCESS_NETWORK_STATE` absent from the merged manifest), zero analytics/telemetry/crash SDKs, `android:allowBackup="false"`, and all cloud-backup/device-transfer domains excluded.
- **Minimal footprint:** Native Kotlin + XML Views (no Jetpack Compose) with `androidx.core:core-ktx` and `com.google.android.material:material` (Material 3 Dynamic Color DayNight theme). Minified release APK is ~1.8 MB.

## Features

- **Quick Settings tile (`VibrateTileService`):**
  - **2-way mode (default):** toggles directly between `RINGER_MODE_VIBRATE` (`On`) and `RINGER_MODE_NORMAL` (`Ring`) in place without collapsing the Quick Settings shade.
  - **3-way mode (optional — *Include Silent mode*):** cycles **Ring → Vibrate → Silent → Ring** with matching stock-style 24×24dp white vector icons (bell, vibrate phone, crossed bell).
  - Delegates `setRingerMode()` to `RingerToggleService` so Android 17 (`autoPublicVolumeApiHardening`) allows the toggle immediately via `<tile onclick>` `allowWiu` privilege.
  - Refreshes in `onStartListening()` when pulling down Quick Settings so physical volume-button changes stay in sync at zero background cost.
  - Long press opens settings directly via `QS_TILE_PREFERENCES`.
- **Pixel-style settings (`SettingsActivity`):**
  - Material 3 Dynamic Color DayNight theme.
  - Pill-shaped **Vibrate / Ringer mode** toggle synced via a `RECEIVER_NOT_EXPORTED` receiver registered only while the screen is visible (`onStart` → `onStop`).
  - **Include Silent mode** (optional, default OFF): enables the 3-way cycle (`Ring → Vibrate → Silent`). Prompts for Android's one-time **"Do Not Disturb access"** solely so Android allows switching into and out of `RINGER_MODE_SILENT` — TrueVibe never turns on Do Not Disturb itself.
  - **Also mute media volume** (optional, default OFF): saves current `STREAM_MUSIC` volume when switching to Vibrate or Silent, sets media volume to `0%`, and restores your previous level when returning to Ring (unless you manually raised volume above `0` in the meantime).
  - One-tap **Add Quick Settings tile** (`StatusBarManager.requestAddTileService()`).
  - **Sound & vibration** shortcut (`Settings.ACTION_SOUND_SETTINGS`).
  - **Hide app icon from launcher** toggle controlling the `.LauncherAlias` `<activity-alias>` *(note: Android 10–17 Pixel Launcher intentionally shows an App Info placeholder shortcut when an app disables all launcher icons)*.

## Permissions

The merged release manifest declares **no** network, location, vibration, accessibility, boot, wakelock, or notification display permissions. Only:
- `android.permission.FOREGROUND_SERVICE` & `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` (used for the ~30–50 ms toggle service on tile tap under Android 17 Background Audio Hardening)
- `android.permission.ACCESS_NOTIFICATION_POLICY` (only used if you turn on **Include Silent mode**, because Android requires this permission to change `RINGER_MODE_SILENT`; TrueVibe never enables Do Not Disturb itself)
- `com.local.truevibe.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature-level internal permission added by AndroidX Core)

## Requirements

- Android 13+ (`minSdk = 33`, `compileSdk = 36`, `targetSdk = 36`)
- Tested on Pixel running Android 17 (API 37)

## Install on Pixel

1. Download **`TrueVibe-v1.1.0.apk`** from the [latest release](https://github.com/liondepierre/truevibe/releases/latest) and install it (via Files or `adb install -r TrueVibe-v1.1.0.apk`).
2. Open **TrueVibe** and tap **Add Quick Settings tile** to pin the tile.
3. *(Optional)* Enable **Include Silent mode** to cycle **Ring → Vibrate → Silent → Ring** with matching icons (grant **"Do Not Disturb access"** when prompted — required by Android for Silent mode only).
4. *(Optional)* Enable **Also mute media volume** to drop media volume to `0%` when muted and restore it on Ring.
5. *(Optional)* Enable **Hide app icon from launcher** — settings remain accessible by long-pressing the Quick Settings tile.

## Building

Requires JDK 17+ and Android SDK command-line tools (`local.properties` pointing to `sdk.dir`).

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

## Project Structure

```text
app/src/main/java/com/local/truevibe/
├── RingerController.kt          # Applies ringer mode + optional media mute/restore
├── RingerMath.kt                # Pure Kotlin 2-way/3-way & media-volume logic
├── RingerToggleService.kt       # Ephemeral (~30–50 ms) FGS for Android 17 tile toggles
├── SettingsActivity.kt          # Material 3 Pixel-style settings screen
├── TrueVibeApplication.kt       # Material 3 Dynamic Color setup
├── VibePrefs.kt                 # Device-protected SharedPreferences (optional settings)
└── VibrateTileService.kt        # Quick Settings tile (Ring / Vibrate / Silent icons)

app/src/test/java/com/local/truevibe/
└── RingerMathTest.kt            # Unit tests for 2-way/3-way & media-volume helpers

assets/
├── icon.png                     # 512x512 rounded app icon
├── icon.svg                     # Vector source matching launcher icon
├── screenshot_settings.png      # Privacy-safe settings screenshot
└── screenshot_tiles.png         # Privacy-safe Ring / Vibrate / Silent tile showcase
```
