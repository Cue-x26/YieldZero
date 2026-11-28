#!/usr/bin/env bash
# ==============================================================================
# YieldZero — Release Artifact Packaging Script
# Locates Gradle-generated Android (APK/AAB) and Linux x86_64 distributables,
# validates them, stages them safely, and publishes them into local ignored
# release-builds/ directories without deleting prior deliverables on failure.
# ==============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

ANDROID_APK_DIR="$REPO_ROOT/app/composeApp/build/outputs/apk/release"
ANDROID_AAB_DIR="$REPO_ROOT/app/composeApp/build/outputs/bundle/release"
LINUX_DIST_DIR="$REPO_ROOT/app/composeApp/build/compose/binaries/main-release/app/yieldzero"

DEST_ANDROID_DIR="$REPO_ROOT/release-builds/android"
DEST_LINUX_DIR="$REPO_ROOT/release-builds/linux"

DEST_APK="$DEST_ANDROID_DIR/YieldZero-Android-Release.apk"
DEST_AAB="$DEST_ANDROID_DIR/YieldZero-Android-Release.aab"
DEST_LINUX_TAR="$DEST_LINUX_DIR/YieldZero-Linux-x86_64.tar.gz"

fail() {
    echo "ERROR: $*" >&2
    exit 1
}

find_single_artifact() {
    local search_dir="$1"
    local preferred_name="$2"
    local pattern="$3"
    local exclude_pattern="${4:-}"
    local label="$5"
    local build_hint="$6"

    if [ ! -d "$search_dir" ]; then
        fail "$label output directory does not exist: $search_dir
Build it first from app/:
  $build_hint"
    fi

    if [ -f "$search_dir/$preferred_name" ]; then
        if [ ! -s "$search_dir/$preferred_name" ]; then
            fail "$label artifact is empty: $search_dir/$preferred_name"
        fi
        printf '%s\n' "$search_dir/$preferred_name"
        return 0
    fi

    local -a matches=()
    if [ -n "$exclude_pattern" ]; then
        mapfile -t matches < <(find "$search_dir" -maxdepth 1 -type f -name "$pattern" ! -name "$exclude_pattern" | sort)
    else
        mapfile -t matches < <(find "$search_dir" -maxdepth 1 -type f -name "$pattern" | sort)
    fi

    if [ "${#matches[@]}" -eq 0 ]; then
        fail "No non-empty $label artifact ($pattern) found in: $search_dir
Build it first from app/:
  $build_hint"
    elif [ "${#matches[@]}" -gt 1 ]; then
        fail "Multiple $label artifacts found in $search_dir; expected a single output: ${matches[*]}"
    fi

    local chosen="${matches[0]}"
    if [ ! -s "$chosen" ]; then
        fail "$label artifact is empty: $chosen"
    fi
    printf '%s\n' "$chosen"
}

echo "=== YieldZero Release Artifact Packaging ==="
echo "Repository root: $REPO_ROOT"

# 1. Locate and validate all source artifacts before touching release-builds/
APK_SRC="$(find_single_artifact \
    "$ANDROID_APK_DIR" \
    "composeApp-release.apk" \
    "*.apk" \
    "*-unsigned.apk" \
    "Android release APK" \
    "./gradlew :composeApp:assembleRelease --no-daemon")"

AAB_SRC="$(find_single_artifact \
    "$ANDROID_AAB_DIR" \
    "composeApp-release.aab" \
    "*.aab" \
    "" \
    "Android release AAB" \
    "./gradlew :composeApp:bundleRelease --no-daemon")"

if [ ! -d "$LINUX_DIST_DIR" ]; then
    fail "Linux distributable directory does not exist: $LINUX_DIST_DIR
Build it first from app/:
  ./gradlew :composeApp:createReleaseDistributable --no-daemon"
fi

if [ ! -x "$LINUX_DIST_DIR/bin/yieldzero" ] || [ ! -s "$LINUX_DIST_DIR/bin/yieldzero" ]; then
    fail "Linux distributable launcher binary is missing or empty: $LINUX_DIST_DIR/bin/yieldzero
Rebuild it from app/:
  ./gradlew :composeApp:createReleaseDistributable --no-daemon"
fi

if [ ! -d "$LINUX_DIST_DIR/lib" ] || [ -z "$(ls -A "$LINUX_DIST_DIR/lib")" ]; then
    fail "Linux distributable runtime/library directory is missing or empty: $LINUX_DIST_DIR/lib"
fi

echo "Found source APK:   $APK_SRC"
echo "Found source AAB:   $AAB_SRC"
echo "Found Linux image:  $LINUX_DIST_DIR"

# 2. Prepare destination directories and temporary staging files
mkdir -p "$DEST_ANDROID_DIR" "$DEST_LINUX_DIR"

TMP_APK="$(mktemp "$DEST_ANDROID_DIR/.YieldZero-Android-Release.apk.tmp.XXXXXX")"
TMP_AAB="$(mktemp "$DEST_ANDROID_DIR/.YieldZero-Android-Release.aab.tmp.XXXXXX")"
TMP_LINUX_TAR="$(mktemp "$DEST_LINUX_DIR/.YieldZero-Linux-x86_64.tar.gz.tmp.XXXXXX")"

cleanup_temps() {
    rm -f "$TMP_APK" "$TMP_AAB" "$TMP_LINUX_TAR"
}
trap cleanup_temps EXIT

# 3. Copy and archive into staged temporary files first (never clobbering prior artifacts early)
cp "$APK_SRC" "$TMP_APK"
cp "$AAB_SRC" "$TMP_AAB"
tar -czf "$TMP_LINUX_TAR" -C "$(dirname "$LINUX_DIST_DIR")" "$(basename "$LINUX_DIST_DIR")"

# 4. Validate all staged outputs are nonempty and archive is readable before replacement
[ -s "$TMP_APK" ] || fail "Staged APK copy is empty: $TMP_APK"
[ -s "$TMP_AAB" ] || fail "Staged AAB copy is empty: $TMP_AAB"
[ -s "$TMP_LINUX_TAR" ] || fail "Staged Linux archive is empty: $TMP_LINUX_TAR"
tar -tzf "$TMP_LINUX_TAR" | grep -qx "yieldzero/bin/yieldzero" || fail "Staged Linux archive failed integrity check (missing yieldzero/bin/yieldzero)"

# 5. Atomically move staged files into final expected filenames
mv -f "$TMP_APK" "$DEST_APK"
mv -f "$TMP_AAB" "$DEST_AAB"
mv -f "$TMP_LINUX_TAR" "$DEST_LINUX_TAR"

echo ""
echo "=== Packaged Release Deliverables ==="
ls -lh "$DEST_APK" "$DEST_AAB" "$DEST_LINUX_TAR"
