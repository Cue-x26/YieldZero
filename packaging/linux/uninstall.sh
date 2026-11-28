#!/bin/bash
# ==============================================================================
# YieldZero — CachyOS Linux Uninstaller
# Removes desktop integration, icon, and launcher
# ==============================================================================
set -e

USER_BIN="$HOME/.local/bin"
USER_APPS="$HOME/.local/share/applications"
USER_ICONS_SVG="$HOME/.local/share/icons/hicolor/scalable/apps"
USER_ICONS_PNG="$HOME/.local/share/icons/hicolor/256x256/apps"

echo "=== Uninstalling YieldZero ==="

rm -f "$USER_BIN/yieldzero"
rm -f "$USER_APPS/yieldzero.desktop"
rm -f "$USER_ICONS_SVG/yieldzero.svg"
rm -f "$USER_ICONS_PNG/yieldzero.png"

if command -v update-desktop-database >/dev/null 2>&1; then
    update-desktop-database "$USER_APPS" >/dev/null 2>&1 || true
fi
if command -v gtk-update-icon-cache >/dev/null 2>&1; then
    gtk-update-icon-cache -f -t "$HOME/.local/share/icons/hicolor" >/dev/null 2>&1 || true
fi

echo "[✓] Desktop integration and launcher removed."
echo "NOTE: User database and backups at ~/.yieldzero/ were preserved."
echo "To completely erase local data, run: rm -rf ~/.yieldzero/"
