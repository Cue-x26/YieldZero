# YieldZero — CachyOS Linux Desktop Guide

**Platform:** CachyOS Linux `x86_64` (Arch Linux rolling distribution)  
**Display Server:** Wayland / X11  
**Runtime:** Bundled trimmed JVM in `YieldZero-Linux-x86_64.tar.gz` (or OpenJDK 17+ when running from source)  
**Audio Architecture:** PipeWire / PulseAudio (`libpulse`)

---

## 1. Standalone Release Launch

Extract `release-builds/linux/YieldZero-Linux-x86_64.tar.gz` anywhere and run the bundled binary directly without an IDE or system JDK:

```bash
tar -xzf release-builds/linux/YieldZero-Linux-x86_64.tar.gz
./yieldzero/bin/yieldzero
```

Or run the repository helper launcher:

```bash
./packaging/linux/run_desktop.sh
```

YieldZero launches in a responsive desktop window (`1100x780 dp` default, minimum `800x600 dp`) with keyboard shortcuts, mouse hover/focus states, and AMOLED pure black (`#000000`) theming.

---

## 2. Desktop Integration (User Launcher)

To integrate YieldZero into your CachyOS application launcher, GNOME Shell, KDE Plasma, or Wayland app menu:

```bash
cd packaging/linux
./install.sh
```

### What this sets up:
- **Application Launcher:** `~/.local/bin/yieldzero`
- **Desktop Entry:** `~/.local/share/applications/yieldzero.desktop`
- **Icons:**
  - Vector SVG: `~/.local/share/icons/hicolor/scalable/apps/yieldzero.svg`
  - 256×256 PNG: `~/.local/share/icons/hicolor/256x256/apps/yieldzero.png`

---

## 3. Native Arch / CachyOS Package (`PKGBUILD`)

From `packaging/linux/` (after building `release-builds/linux/YieldZero-Linux-x86_64.tar.gz`):

```bash
cd packaging/linux
makepkg -si
```

---

## 4. Keyboard Shortcuts

| Shortcut | Action | Scope |
|---|---|---|
| `Ctrl + N` | Open Quick Add Task sheet | Global Desktop |
| `Ctrl + 1` | Switch to 2×2 Eisenhower Matrix | Navigation |
| `Ctrl + 2` | Switch to Tools Hub | Navigation |
| `Ctrl + 3` | Switch to Monthly Calendar | Navigation |
| `Ctrl + 4` | Switch to Timer & Pomodoro | Navigation |
| `Ctrl + 5` | Switch to Stopwatch | Navigation |
| `Ctrl + 6` | Switch to Habits Tracker | Navigation |
| `Ctrl + ,` | Open Settings, Sync & Backup | Global Desktop |
| `Esc` | Close active dialog / modal sheet | Modal |

---

## 5. Local Data Storage

YieldZero operates local-first:
- **Active SQLite Database:** `~/.yieldzero/yieldzero.db`
- **Local ZIP Backups:** `~/.yieldzero/backups/`
- **Safety Pre-Restore Snapshots:** `~/.yieldzero/backups/safety_backups/`
- **Task Image Attachments:** `~/.yieldzero/attachments/`

---

## 6. Uninstallation

```bash
cd packaging/linux
./uninstall.sh
```

*Local tasks, habits, and backups in `~/.yieldzero/` are preserved during uninstallation.*
