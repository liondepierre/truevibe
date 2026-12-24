<p align="center">
  <img src="assets/icon.png" alt="TrueVibe icon" width="112" />
</p>

<h1 align="center">TrueVibe</h1>

<p align="center">
  Minimal, zero-battery-overhead, privacy-first <strong>Ring / Vibrate / Do Not Disturb</strong> Quick Settings tile for Android (Pixel / Android 13–17).
</p>

<p align="center">
  <a href="https://github.com/liondepierre/truevibe/releases/latest">Download latest APK</a> ·
  <a href="#install-on-pixel">Install guide</a> ·
  <a href="#building">Build from source</a>
</p>

---

TrueVibe (`com.local.truevibe`) adds a stock-looking Quick Settings tile that toggles between **Vibrate ↔ Ring** by default — or optionally cycles **Ring → Vibrate → Do Not Disturb → Ring** — right in place without collapsing the shade. No Accessibility Service, no network access, no ongoing background services.

> **Release note:** The latest published APK is v1.1.0, which predates the changes shown below. Its “Silent” step can enable Do Not Disturb on Pixel devices. Build the current source to try the updated interface and labels.

## Screenshots

Settings screen (cropped, with the optional DND mode enabled):

<img src="assets/screenshot_settings.png" alt="TrueVibe settings with Ring, Vibrate, and DND controls" width="320" />

Quick Settings tile in Ring mode:

<img src="assets/screenshot_tiles.png" alt="TrueVibe Quick Settings Ring tile" width="180" />

## Core Principles

- **Zero ongoing battery overhead:** No persistent foreground service, no persistent notification, no polling, no timers, no manifest broadcast receivers, no `WorkManager`, and no coroutines. Tapping the tile changes the ringer directly. Only if Android's Background Audio Hardening ignores that call does it fall back to an ephemeral `specialUse` foreground service that applies the change and stops immediately.
- **Strict privacy:** Zero network permissions (`INTERNET` / `ACCESS_NETWORK_STATE` absent from the merged manifest), zero analytics/telemetry/crash SDKs, `android:allowBackup="false"`, and all cloud-backup/device-transfer domains excluded.
- **Minimal footprint:** Native Kotlin + XML Views (no Jetpack Compose) with `androidx.core:core-ktx` and `com.google.android.material:material` (Material 3 Dynamic Color DayNight theme). Minified release APK is ~1.8 MB.

## Features

- **Quick Settings tile (`VibrateTileService`):**
  - **2-way mode (default):** toggles directly between `RINGER_MODE_VIBRATE` (`On`) and `RINGER_MODE_NORMAL` (`Ring`) in place without collapsing the Quick Settings shade.
  - **3-way mode (optional — *Include Do Not Disturb*):** cycles **Ring → Vibrate → Do Not Disturb → Ring** with matching icons. When the phone is in true Silent with DND off, the tile shows Silent with a crossed bell instead.
  - Redraws the tile instantly on tap, then calls `setRingerMode()` on a background thread and verifies it took effect; falls back to `RingerToggleService` only if Android ignored the call. Rapid taps continue from the last tapped mode.
  - Refreshes in `onStartListening()` when pulling down Quick Settings so physical volume-button changes stay in sync at zero background cost.
  - Long press opens settings directly via `QS_TILE_PREFERENCES`.
- **Pixel-style settings (`SettingsActivity`):**
  - Material 3 Dynamic Color DayNight theme.
  - **Ring | Vibrate | DND** buttons (DND only when enabled): one tap selects any mode. The selection updates instantly and the system change runs on a background thread, synced via a `RECEIVER_NOT_EXPORTED` receiver registered only while the screen is visible (`onStart` → `onStop`).
  - **Include Do Not Disturb** (optional, default OFF): adds the DND step to the tile cycle and the DND button in the app. Android's **"Do Not Disturb access"** is required. On the tested Pixel, the app's `RINGER_MODE_SILENT` request enables priority DND, not the phone's true Silent mode. DND rules can allow exceptions; switching to Ring can turn DND off, including DND enabled separately. Changing ringer mode in the default 2-way mode can also affect an existing DND state.
  - **Also mute media volume** (optional, default OFF): saves current `STREAM_MUSIC` volume when switching to Vibrate or Silent, sets media volume to `0%`, and restores your previous level when returning to Ring (unless you manually raised volume above `0` in the meantime).
  - One-tap **Add Quick Settings tile** (`StatusBarManager.requestAddTileService()`).
  - **Sound & vibration** shortcut (`Settings.ACTION_SOUND_SETTINGS`).
  - **Hide app icon from launcher** toggle controlling the `.LauncherAlias` `<activity-alias>` *(note: Android 10–17 Pixel Launcher intentionally shows an App Info placeholder shortcut when an app disables all launcher icons)*.

## Permissions

The merged release manifest declares **no** network, location, vibration, accessibility, boot, wakelock, or notification display permissions. Only:
- `android.permission.FOREGROUND_SERVICE` & `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` (used only by the fallback toggle service if Android 17 Background Audio Hardening blocks a direct tile change)
- `android.permission.ACCESS_NOTIFICATION_POLICY` (not granted on install; requested when you opt in to **Include Do Not Disturb**, so Android permits ringer changes that can affect DND)
- `com.local.truevibe.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature-level internal permission added by AndroidX Core)

## Requirements

- Android 13+ (`minSdk = 33`, `compileSdk = 36`, `targetSdk = 36`)
- Tested on Pixel running Android 17 (API 37)

## Install on Pixel

1. Download the APK from the [latest release](https://github.com/liondepierre/truevibe/releases/latest) and install it. See the release note above for differences from the current source.
2. Open **TrueVibe** and tap **Add Quick Settings tile** to pin the tile.
3. *(Optional)* Enable **Include Do Not Disturb** to cycle **Ring → Vibrate → Do Not Disturb → Ring** (grant **"Do Not Disturb access"** when prompted).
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

## License

No license has been specified. Contact the repository owner before reusing or distributing the code.

## Project Structure

```text
app/src/main/java/com/local/truevibe/
├── RingerController.kt          # Applies ringer mode + optional media mute/restore
├── RingerMath.kt                # Pure Kotlin 2-way/3-way & media-volume logic
├── RingerToggleService.kt       # Fallback FGS if a direct tile change is blocked
├── SettingsActivity.kt          # Material 3 Pixel-style settings screen
├── TrueVibeApplication.kt       # Material 3 Dynamic Color setup
├── VibePrefs.kt                 # Device-protected SharedPreferences (optional settings)
└── VibrateTileService.kt        # Quick Settings tile (Ring / Vibrate / DND / Silent icons)

app/src/test/java/com/local/truevibe/
└── RingerMathTest.kt            # Unit tests for 2-way/3-way & media-volume helpers

assets/
├── icon.png                     # 512x512 rounded app icon
├── icon.svg                     # Vector source matching launcher icon
├── screenshot_settings.png      # Privacy-safe settings screenshot
└── screenshot_tiles.png         # Quick Settings tile in Ring mode
```
