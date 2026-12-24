# Still (`com.still.theme`)

A minimalist, tactile Android theming studio (Android 12+ / API 31+) that procedurally generates cohesive **Wallpapers (Static & Live)**, **Ringtones**, **Notification Sounds**, **Gentle Alarms**, and **Custom Vibration Patterns** — completely on-device, with native Android assignment and remote auto-updates via GitHub Releases.

## Features
- **8 OpenGL ES 3.0 Generative Wallpaper Styles**: Mesh Aurora, Topo Contours, Silk Waves, Acoustic Ripples, Swiss Geometry, Horizon Mist, Frosted Orbs, and Dot Matrix. Works identically in studio preview, high-res static export (Home/Lock/Both), and `StillLiveWallpaperService` (subtle drift, tilt parallax, battery saver pause, Material You `WallpaperColors`).
- **14 Curated Minimalist Palettes** + Accent Tweak + live Material You 4-swatch preview + optional Daily / Time-of-Day refresh (`WorkManager`).
- **Procedural Acoustic DSP Sound Engine**: 5 minimalist acoustic timbres (Felt Piano, Marimba, Glass Chime, Soft Drop, Tactile Click), 4 consonant scales, 3 modes (Notification, Ringtone, Gentle Alarm), instant `AudioTrack` preview, and native `MediaStore` + `RingtoneManager` assignment.
- **Dual Native Haptics**: Tactile pattern composer, **Tap-to-Compose** pad, **Auto-Match Sound** onset sync, `ANDROID_HAPTIC=1` audio-coupled OGG muxing (with WAV fallback), and opt-in privacy-minimal `StillNotificationListenerService` (package name only) with per-app rules.
- **Cohesive Theme Packs & Seed/QR Sharing**: Generate unified packs in one tap, save locally in Room, and share zero-cloud `STILL1-...` seed codes or monochrome QR cards.
- **Remote Auto-Updater**: Checks GitHub Releases (`releases/latest`), downloads signed APK, verifies SHA-256 against `checksums.txt`, and performs an in-place upgrade via Android `PackageInstaller`.

## Local Build & Tests
```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```
Output APK: `app\build\outputs\apk\debug\app-debug.apk`

## Setting Up Remote Auto-Updates
1. Set `STILL_GITHUB_OWNER` and `STILL_GITHUB_REPO` in `gradle.properties` (or override directly inside the app's **Settings** sheet).
2. Create a persistent release keystore so in-place Android upgrades always succeed:
   ```powershell
   keytool -genkeypair -v -keystore still-release.jks -alias still -keyalg RSA -keysize 2048 -validity 10000
   ```
3. Store secrets for **GitHub Actions** (`.github/workflows/release.yml`):
   - `KEYSTORE_BASE64` (base64 of `still-release.jks`)
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
4. Or create a local `keystore.properties` (git-ignored) and run:
   ```powershell
   .\scripts\release.ps1 -VersionTag v0.2.0 -Notes "Added refinements"
   ```
