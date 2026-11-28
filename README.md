# YieldZero

Local-first, AMOLED dark-mode productivity application for **Android** and **Linux (`x86_64`)** built with **Kotlin Multiplatform**, **Compose Multiplatform**, and **SQLDelight**.

> **Signing notice:** Release Android builds currently use the machine-local Android debug keystore (`~/.android/debug.keystore`). An APK can update an existing installation only when signed with a compatible signing identity — debug keystores generated on different machines are **not** interchangeable, and moving later to a dedicated release keystore will require backing up data, uninstalling the debug-signed build, installing the release-signed APK, and restoring. Never commit keystores or signing secrets.

---

## Downloads & Releases

- **Release status:** The latest published GitHub release remains `v1.0.0`, while the current `main` branch contains unreleased `1.0.1` version metadata.
- Prebuilt release binaries (`YieldZero-Android-Release.apk`, `YieldZero-Android-Release.aab`, `YieldZero-Linux-x86_64.tar.gz`) are published as attachments on **GitHub Releases**.
- `release-builds/` is a local, `.gitignore`-ignored output directory created only when packaging local builds on your machine; generated binaries are not tracked in Git.

---

## Features

- **Eisenhower 2×2 Matrix:** Four-quadrant task management (`Q1`–`Q4`) with drag-and-drop reassignment, subtasks with selective completion snapshot restoration, recurrence rules, local photo attachments with framed preview, deadlines, and multi-deletion undo.
- **Calendar:** Monthly calendar navigation respecting configurable first day of week (`Mon`–`Sun`), holiday markers, daily mood entries, and deadline scheduling.
- **Timers & Audio:**
  - **Countdown:** Circular snap-wheel hour/minute/second picker, presets, `Ends at` indicator, and negative overtime tracking after `00:00`.
  - **Pomodoro:** Focus, Short Break, and Long Break phases with explicit confirmation gates and synthesized/bundled ambient audio and completion chimes.
  - **Stopwatch:** Monotonic elapsed timer (`MM:SS.cc`) with radial dial and lap split recording.
  - **Android Notifications:** `DecoratedCustomViewStyle` (`RemoteViews` + `Chronometer`) on Android `< 16`, and native `ProgressStyle` / Live Updates (`POST_PROMOTED_NOTIFICATIONS`) on Android `16+` (`API 36+`) with independent timer channels.
  - **Linux Desktop Notifications:** Freedesktop D-Bus (`org.freedesktop.Notifications`) integration.
- **Habits Tracker:** Scheduled habits with streak calculation, 7-day backfill, and 52-week contribution heatmap aligned to configurable week start.
- **Global Preferences:** Persistent 12-hour / 24-hour time format and first-day-of-week settings applied across Matrix, Calendar, Deadlines, Recurrence, Timer, and Habits.
- **Local-First Storage, Backup & E2EE Sync:**
  - SQLite via `SQLDelight` (`WAL` mode with `synchronous=FULL` durability).
  - Unencrypted ZIP backup and atomic replace-never-merge restore with sync epoch tracking.
  - Device-to-device E2EE pairing via live QR scanning (`Camera2` on Android, V4L2/OpenCV-free capture on Linux) or manual pairing code (`X25519` + `Ed25519` + `ChaCha20-Poly1305`), Hybrid Logical Clock (`HLC`) field-level merge, LAN TCP/UDP, Android hotspot reverse-TCP traversal, and embedded optional memory-only relay (`YieldZeroRelayServer`).

---

## Technology Stack

Verified from [app/gradle/libs.versions.toml](app/gradle/libs.versions.toml) and [app/composeApp/build.gradle.kts](app/composeApp/build.gradle.kts):

| Component | Technology / Version |
|---|---|
| Language & Multiplatform | Kotlin `2.0.21` (JVM target `17`) |
| UI Framework | Compose Multiplatform `1.7.3` |
| Android Gradle Plugin | AGP `8.9.1` |
| Android SDK | `compileSdk 36`, `targetSdk 36`, `minSdk 26` (`buildToolsVersion 36.0.0`) |
| Android Core | `androidx.core:core-ktx:1.17.0`, `androidx.activity:activity-compose:1.9.3` |
| Database | SQLDelight `2.0.2` (Android SQLite & Desktop `sqlite-jdbc`) |
| Concurrency | `kotlinx-coroutines` `1.9.0` |
| Cryptography & QR | BouncyCastle `1.79` (`bcprov-jdk18on`), ZXing `3.5.3` (`core`) |
| Desktop Runtime | OpenJDK `17+` (bundled via `jlink` in release distributable) |

---

## Project Structure

Tracked repository layout:

```text
YieldZero/
├── .github/
│   └── ISSUE_TEMPLATE/
│       └── bug_report.yml           # GitHub bug report form
├── app/                             # KMP Android + Linux Desktop Gradle project
│   ├── composeApp/
│   │   ├── build.gradle.kts
│   │   ├── compose-desktop-proguard.pro
│   │   ├── proguard-rules.pro
│   │   └── src/
│   │       ├── androidMain/         # Android MainActivity, notifications, photo picker, Camera2, SQLite
│   │       ├── androidUnitTest/     # Android JVM unit tests
│   │       ├── commonMain/          # Shared UI, design system, domain, SQLDelight, sync, audio
│   │       ├── desktopMain/         # Linux Desktop entrypoint, bundled audio assets, D-Bus, V4L2/Swing
│   │       └── desktopTest/         # Desktop JVM/Skia UI, DB, timing, audio, notification & sync tests
│   ├── gradle/                      # Gradle wrapper and libs.versions.toml version catalog
│   ├── build.gradle.kts
│   ├── gradle.properties
│   ├── gradlew
│   ├── gradlew.bat
│   └── settings.gradle.kts
├── packaging/linux/                 # Arch / CachyOS desktop integration scripts, .desktop entry, PKGBUILD, icons
├── scripts/
│   ├── android_sdk_tools.py         # Portable Android Build-Tools discovery helper
│   ├── package_release_artifacts.sh # Validates and copies Gradle release outputs into release-builds/
│   ├── verify_apk_integrity.py      # APK badging, DEX descriptor-heuristic & signature checker
│   └── verify_apk_security.py       # APK manifest, heuristic DEX & signature checks
├── .gitignore
├── LICENSE                          # MIT License
└── README.md
```

**Local ignored files and directories (not tracked in Git):**
- `app/local.properties` — Local machine-specific Android SDK configuration (`sdk.dir=/path/to/Android/Sdk`), ignored via `.gitignore`.
- `release-builds/` — Local output directory populated by [scripts/package_release_artifacts.sh](scripts/package_release_artifacts.sh), ignored via `.gitignore`.

---

## Prerequisites & Fresh-Clone Setup (Linux / CachyOS)

1. **JDK 17** (e.g., `jdk17-openjdk` on Arch / CachyOS Linux).
2. **Android SDK** with Platform `android-36` and Build-Tools `36.0.0`.
   From a fresh clone, configure the SDK path using either environment variables (`ANDROID_SDK_ROOT` or `ANDROID_HOME`) or a local `app/local.properties` file.
   Run from the **repository root** (Option A) or in your shell (Option B):
   ```bash
   # Option A (Run from the repository root — Bash, zsh, or Fish):
   # Create local ignored app/local.properties (adjust path if your SDK is elsewhere)
   printf 'sdk.dir=%s\n' "$HOME/Android/Sdk" > app/local.properties

   # Option B (Run from any directory — Bash / zsh): export ANDROID_SDK_ROOT
   export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
   ```
   ```fish
   # Option B (Run from any directory — Fish shell, e.g. CachyOS default):
   set -gx ANDROID_SDK_ROOT "$HOME/Android/Sdk"
   ```
3. **Python 3** (for the APK verification scripts under `scripts/`).
4. **Linux desktop dependencies (Arch / CachyOS vs. standalone archive):**
   - **Arch / CachyOS package ([packaging/linux/PKGBUILD](packaging/linux/PKGBUILD)):**
     - Required (`depends`): `pipewire`, `pipewire-pulse`, `libpulse`.
     - Optional (`optdepends`): `libnotify` (Desktop D-Bus notification integration), `gnome-shell-extension-appindicator` (status notifier support).
   - **Manually extracted distribution (`YieldZero-Linux-x86_64.tar.gz`):** Bundles a trimmed JVM runtime, Skiko, and SQLite JNI, so no system JDK is needed; however, `pacman` does not manage host libraries for a manual extraction, so ensure a working PipeWire/PulseAudio stack (`pipewire`, `pipewire-pulse`, `libpulse`) is installed on the host (and optionally `libnotify` / `gdbus` for notifications).

---

## Building, Testing & Packaging

All Gradle commands use the wrapper inside `app/`. Each command block below explicitly notes which directory to run from.

### 1. Run Automated Tests

Run from **`app/`**:
```bash
# Run from app/
# Android JVM unit tests
./gradlew :composeApp:testDebugUnitTest --no-daemon

# Desktop functional, UI, DB, timing, audio, notification & sync tests
./gradlew :composeApp:desktopTest --no-daemon
```

### 2. Build Android Release Artifacts (APK & AAB)

Run from **`app/`**:
```bash
# Run from app/
./gradlew :composeApp:assembleRelease :composeApp:bundleRelease --no-daemon
```

Gradle writes the raw outputs to:
- APK: `app/composeApp/build/outputs/apk/release/composeApp-release.apk`
- AAB: `app/composeApp/build/outputs/bundle/release/composeApp-release.aab`

### 3. Build Linux `x86_64` Release Distributable

Run from **`app/`**:
```bash
# Run from app/
./gradlew :composeApp:createReleaseDistributable --no-daemon
```

Gradle writes the self-contained application image (bundled `jlink` runtime, ProGuard-optimized JARs, Skiko Linux `x64`, SQLite JNI, and bundled audio assets) to:
- `app/composeApp/build/compose/binaries/main-release/app/yieldzero/`

### 4. Package Build Outputs into `release-builds/`

After running the Android and Linux release Gradle tasks above, run [scripts/package_release_artifacts.sh](scripts/package_release_artifacts.sh) from the **repository root** to verify the generated Gradle outputs, create the compressed Linux archive, and copy all deliverables into the local ignored `release-builds/` directory without removing previous deliverables if any source artifact is missing or invalid:

```bash
# Run from the repository root
./scripts/package_release_artifacts.sh
```

This populates:
- `release-builds/android/YieldZero-Android-Release.apk`
- `release-builds/android/YieldZero-Android-Release.aab`
- `release-builds/linux/YieldZero-Linux-x86_64.tar.gz`

### 5. Verify the Release APK

The APK verification scripts live in `scripts/` at the repository root and automatically locate a complete Build-Tools set (`aapt`, `aapt2`, `apksigner`) from a single Build-Tools version directory via `ANDROID_SDK_ROOT`, `ANDROID_HOME`, `app/local.properties`, or `~/Android/Sdk`, falling back to `PATH` only if all three tools are available there.

Run from the **repository root**:
```bash
# Run from the repository root
python3 scripts/verify_apk_integrity.py release-builds/android/YieldZero-Android-Release.apk
python3 scripts/verify_apk_security.py release-builds/android/YieldZero-Android-Release.apk
```

### 6. Run or Install the Linux Desktop Release

Run the packaged (or source fallback) desktop app from the **repository root** using [packaging/linux/run_desktop.sh](packaging/linux/run_desktop.sh):
```bash
# Run from the repository root
./packaging/linux/run_desktop.sh
```

Or extract and run the packaged archive from the **repository root**:
```bash
# Run from the repository root
tar -xzf release-builds/linux/YieldZero-Linux-x86_64.tar.gz
./yieldzero/bin/yieldzero
```

For CachyOS / Arch Linux desktop menu integration (`install.sh` / `uninstall.sh`) and native packaging via [packaging/linux/PKGBUILD](packaging/linux/PKGBUILD) (which declares `pipewire`, `pipewire-pulse`, and `libpulse` as `depends`, and `libnotify` and `gnome-shell-extension-appindicator` as `optdepends`, unlike the unmanaged standalone tarball), see [packaging/linux/README_CACHYOS.md](packaging/linux/README_CACHYOS.md).

---

## Local Data Storage

- **Linux Desktop:** `~/.yieldzero/` (`yieldzero.db`, `backups/`, `attachments/`, identity keys).
- **Android:** Application private storage (`filesDir`, SQLite database, SharedPreferences timer snapshot store, Android Keystore identity keys).

---

## Contributing & License

- Found a bug? Open an issue via [GitHub Bug Report](https://github.com/Cue-x26/YieldZero/issues/new?template=bug_report.yml).
- YieldZero is licensed under the MIT License — see [LICENSE](LICENSE).
