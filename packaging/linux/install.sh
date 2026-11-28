#!/bin/bash
# ==============================================================================
# YieldZero — CachyOS Linux User Installer
# Integrates YieldZero into user desktop environment (GNOME / KDE / Wayland / X11)
# ==============================================================================
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"

USER_BIN="$HOME/.local/bin"
USER_APPS="$HOME/.local/share/applications"
USER_ICONS_SVG="$HOME/.local/share/icons/hicolor/scalable/apps"
USER_ICONS_PNG="$HOME/.local/share/icons/hicolor/256x256/apps"

echo "=== Installing YieldZero for CachyOS Linux ==="
echo "Target User: $USER"
echo "Project Path: $PROJECT_ROOT"

# 1. Create target directories
mkdir -p "$USER_BIN"
mkdir -p "$USER_APPS"
mkdir -p "$USER_ICONS_SVG"
mkdir -p "$USER_ICONS_PNG"

# 2. Copy application icons
cp "$SCRIPT_DIR/yieldzero.svg" "$USER_ICONS_SVG/yieldzero.svg"
cp "$SCRIPT_DIR/yieldzero.png" "$USER_ICONS_PNG/yieldzero.png"
echo "[✓] Icons installed to ~/.local/share/icons/"

# 3. Create launcher script
cat << 'EOF' > "$USER_BIN/yieldzero"
#!/bin/bash
PROJECT_DIR="##PROJECT_DIR##"
exec "$PROJECT_DIR/packaging/linux/run_desktop.sh" "$@"
EOF

sed -i "s|##PROJECT_DIR##|$PROJECT_ROOT|g" "$USER_BIN/yieldzero"
chmod +x "$USER_BIN/yieldzero"
chmod +x "$SCRIPT_DIR/run_desktop.sh"
echo "[✓] Launcher installed to $USER_BIN/yieldzero"

# 4. Generate user desktop entry
cat << EOF > "$USER_APPS/yieldzero.desktop"
[Desktop Entry]
Name=YieldZero
GenericName=Eisenhower Matrix & Time Manager
Comment=Local-first minimal productivity instrument with Eisenhower Matrix, Timers, and Habits
Exec=$USER_BIN/yieldzero %U
Icon=yieldzero
Terminal=false
Type=Application
Categories=Utility;Office;Clock;
StartupNotify=true
StartupWMClass=com-yieldzero-prototype-gatea-MainKt
Keywords=productivity;eisenhower;matrix;pomodoro;timer;stopwatch;habits;
Actions=NewTask;Calendar;Timer;Stopwatch;Habits;

[Desktop Action NewTask]
Name=Quick Add Task (Ctrl+N)
Exec=$USER_BIN/yieldzero --action=quick-add

[Desktop Action Calendar]
Name=Calendar (Ctrl+3)
Exec=$USER_BIN/yieldzero --action=calendar

[Desktop Action Timer]
Name=Countdown & Pomodoro (Ctrl+4)
Exec=$USER_BIN/yieldzero --action=timer

[Desktop Action Stopwatch]
Name=Stopwatch (Ctrl+5)
Exec=$USER_BIN/yieldzero --action=stopwatch

[Desktop Action Habits]
Name=Habits Tracker (Ctrl+6)
Exec=$USER_BIN/yieldzero --action=habits
EOF

chmod +x "$USER_APPS/yieldzero.desktop"
echo "[✓] Desktop entry installed to $USER_APPS/yieldzero.desktop"

# 5. Update desktop and icon databases
if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$USER_APPS" >/dev/null 2>&1 || true
fi
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -f -t "$HOME/.local/share/icons/hicolor" >/dev/null 2>&1 || true
fi

echo ""
echo "=== Installation Complete ==="
echo "You can now launch YieldZero from your application menu or terminal:"
echo "  yieldzero"
echo ""
if [[ ":$PATH:" != *":$HOME/.local/bin:"* ]]; then
    echo "NOTE: Add ~/.local/bin to your PATH if not already present:"
    echo '  export PATH="$HOME/.local/bin:$PATH"'
fi
