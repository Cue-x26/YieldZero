# YieldZero

Local-first, AMOLED dark-mode productivity application for **Android** and **Linux (`x86_64`)** built with **Kotlin Multiplatform**, **Compose Multiplatform**, and **SQLDelight**.

> **Signing notice:** Release APKs built from the default configuration use the local Android debug keystore (`~/.android/debug.keystore`) so test builds install/upgrade consistently across development devices. Configure a dedicated release keystore externally before public distribution (never commit keystores or signing secrets).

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

Verified from [libs.versions.toml](file:///home/flame26/Documents/projects/YieldZero/app/gradle/libs.versions.toml) and [build.gradle.kts](file:///home/flame26/Documents/projects/YieldZero/app/composeApp/build.gradle.kts):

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

```text
YieldZero/
├── .agents/skills/                  # Project-local development skills (kmp-performance)
├── app/                             # Active KMP Android + Linux Desktop application
│   ├── composeApp/
│   │   ├── build.gradle.kts
│   │   ├── proguard-rules.pro
│   │   ├── compose-desktop-proguard.pro
│   │   └── src/
│   │       ├── commonMain/          # Shared UI, design system, domain, SQLDelight, sync, audio
│   │       ├── androidMain/         # Android MainActivity, notifications, photo picker, Camera2, SQLite
│   │       ├── androidUnitTest/     # Android JVM unit tests
│   │       ├── desktopMain/         # Linux Desktop entrypoint, bundled audio assets, D-Bus, V4L2/Swing
│   │       └── desktopTest/         # Desktop JVM/Skia UI, DB, timing, audio, notification & sync tests
│   ├── gradle/                      # Gradle wrapper and libs.versions.toml version catalog
│   ├── build.gradle.kts
│   ├── gradle.properties
│   ├── gradlew
│   ├── local.properties
│   └── settings.gradle.kts
├── packaging/linux/                 # Arch / CachyOS desktop integration scripts, .desktop entry, PKGBUILD, icons
├── release-builds/
│   ├── android/                     # Current Android release deliverables (.apk / .aab)
│   └── linux/                       # Current Linux release archive (YieldZero-Linux-x86_64.tar.gz)
├── scripts/                         # APK integrity & security verification utilities
├── .gitignore
└── AGENTS.md
```

---

## Prerequisites

- **JDK 17** (e.g., OpenJDK 17 on Arch / CachyOS Linux).
- **Android SDK** with Platform `android-36` and Build-Tools `36.0.0`, configured via `app/local.properties` (`sdk.dir=...`).
- **Linux runtime audio / notifications (optional):** PipeWire / PulseAudio (`libpulse`) and `gdbus` / `notify-send` (`libnotify`).

---

## Building, Testing & Packaging

Run Gradle commands from `app/`:

### Run Automated Tests
```bash
cd app

# Android unit tests
./gradlew :composeApp:testDebugUnitTest --no-daemon

# Desktop functional, UI, DB, timing, audio, notification & sync tests
./gradlew :composeApp:desktopTest --no-daemon
```

### Build Android Release Artifacts
```bash
cd app
./gradlew :composeApp:assembleRelease :composeApp:bundleRelease --no-daemon
```
Copy/verify deliverables in `release-builds/android/`:
- `release-builds/android/YieldZero-Android-Release.apk`
- `release-builds/android/YieldZero-Android-Release.aab`

Verify APK manifest/DEX integrity and security properties:
```bash
python3 scripts/verify_apk_integrity.py release-builds/android/YieldZero-Android-Release.apk
python3 scripts/verify_apk_security.py release-builds/android/YieldZero-Android-Release.apk
```

### Build Linux x86_64 Release Distribution
```bash
cd app
./gradlew :composeApp:createReleaseDistributable --no-daemon
```
Packaged into `release-builds/linux/YieldZero-Linux-x86_64.tar.gz` as a self-contained portable application image (trimmed JVM runtime + ProGuard-optimized JARs + classpath audio resources). Extract and run directly:
```bash
tar -xzf release-builds/linux/YieldZero-Linux-x86_64.tar.gz
./yieldzero/bin/yieldzero
```
For Arch / CachyOS menu integration and `PKGBUILD`, see [packaging/linux/README_CACHYOS.md](file:///home/flame26/Documents/projects/YieldZero/packaging/linux/README_CACHYOS.md).

---

## Local Data Storage

- **Linux Desktop:** `~/.yieldzero/` (`yieldzero.db`, `backups/`, `attachments/`, identity keys).
- **Android:** Application private storage (`filesDir`, SQLite database, SharedPreferences timer snapshot store, Android Keystore identity keys).
