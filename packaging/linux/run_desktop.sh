#!/bin/bash
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
RELEASE_BIN="$PROJECT_ROOT/release-builds/linux/yieldzero/bin/yieldzero"
RELEASE_ARCHIVE="$PROJECT_ROOT/release-builds/linux/YieldZero-Linux-x86_64.tar.gz"

echo "=== Starting YieldZero Desktop Application (CachyOS Linux) ==="
echo "Project Root: $PROJECT_ROOT"
echo "Data Directory: $HOME/.yieldzero/"
echo "Desktop Window: 1100x780dp (Min: 800x600dp)"
echo "Shortcuts: Ctrl+N (Quick Add), Ctrl+1..6 (Navigation), Ctrl+, (Settings), Esc (Close Modal)"

if [ -x "$RELEASE_BIN" ]; then
    echo "[YieldZero] Launching self-contained release binary: $RELEASE_BIN"
    exec "$RELEASE_BIN" "$@"
elif [ -f "$RELEASE_ARCHIVE" ]; then
    echo "[YieldZero] Extracting self-contained release archive to $PROJECT_ROOT/release-builds/linux/..."
    tar -xzf "$RELEASE_ARCHIVE" -C "$PROJECT_ROOT/release-builds/linux"
    if [ -x "$RELEASE_BIN" ]; then
        exec "$RELEASE_BIN" "$@"
    fi
fi

echo "[YieldZero] Release binary not found; launching via Gradle..."
cd "$PROJECT_ROOT/app"
exec ./gradlew :composeApp:run --no-daemon "$@"
