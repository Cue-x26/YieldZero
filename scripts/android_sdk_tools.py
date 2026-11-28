#!/usr/bin/env python3
"""
Portable Android SDK Build-Tools discovery for YieldZero verification scripts.

Search order for SDK roots:
1. ANDROID_SDK_ROOT
2. ANDROID_HOME
3. app/local.properties (sdk.dir)
4. ~/Android/Sdk
5. Executables available on PATH (only when all required tools are present)

Partial matches are never combined across different SDK installations or
Build-Tools versions.
"""

import os
import re
import shutil


PREFERRED_BUILD_TOOLS_VERSION = "36.0.0"
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class MissingAndroidBuildToolsError(RuntimeError):
    """Raised when no complete Android Build-Tools set can be found."""


def _version_sort_key(version_name):
    match = re.match(r"^(\d+(?:\.\d+)*)(.*)$", version_name)
    if match:
        numeric_parts = tuple(int(p) for p in match.group(1).split("."))
        suffix = match.group(2)
        is_stable = 1 if not suffix else 0
    else:
        numeric_parts = ()
        suffix = version_name
        is_stable = 0
    is_preferred = 1 if version_name == PREFERRED_BUILD_TOOLS_VERSION else 0
    return (is_preferred, is_stable, numeric_parts, suffix)


def _is_executable(path):
    return bool(path) and os.path.isfile(path) and os.access(path, os.X_OK)


def _unescape_properties_value(raw_value):
    result = []
    i = 0
    while i < len(raw_value):
        ch = raw_value[i]
        if ch == "\\" and i + 1 < len(raw_value):
            nxt = raw_value[i + 1]
            if nxt in ("\\", ":", "=", " "):
                result.append(nxt)
                i += 2
                continue
        result.append(ch)
        i += 1
    return "".join(result)


def read_sdk_dir_from_local_properties(local_properties_path=None):
    """Read and normalize sdk.dir from app/local.properties if present."""
    path = local_properties_path or os.path.join(REPO_ROOT, "app", "local.properties")
    if not os.path.isfile(path):
        return None

    with open(path, "r", encoding="utf-8") as f:
        for raw_line in f:
            line = raw_line.strip()
            if not line or line.startswith("#") or line.startswith("!"):
                continue
            match = re.match(r"^sdk\.dir\s*[=:]\s*(.+)$", line)
            if match:
                val = _unescape_properties_value(match.group(1).strip())
                val = os.path.expanduser(os.path.expandvars(val))
                return val or None
    return None


def _candidate_sdk_roots():
    candidates = []
    for env_var in ("ANDROID_SDK_ROOT", "ANDROID_HOME"):
        val = os.environ.get(env_var, "").strip()
        if val:
            candidates.append((env_var, os.path.expanduser(os.path.expandvars(val))))

    local_props_path = os.path.join(REPO_ROOT, "app", "local.properties")
    local_sdk = read_sdk_dir_from_local_properties(local_props_path)
    if local_sdk:
        candidates.append(("app/local.properties (sdk.dir)", local_sdk))

    candidates.append(("~/Android/Sdk", os.path.expanduser("~/Android/Sdk")))

    seen = set()
    unique = []
    for source, path in candidates:
        norm = os.path.normpath(path)
        if norm not in seen:
            seen.add(norm)
            unique.append((source, norm))
    return unique


def resolve_android_build_tools(required_tools=("aapt", "aapt2", "apksigner")):
    """
    Resolve all required Android Build-Tools executables from one complete source.

    First searches candidate SDK roots for a single Build-Tools version
    directory containing every requested executable (preferring 36.0.0, then the
    highest suitable version). Only if no complete Build-Tools directory exists
    does it fall back to PATH, and only if every requested executable is
    available on PATH. Partial matches are never combined.
    """
    tools_tuple = tuple(dict.fromkeys(required_tools))
    checked_locations = []
    incomplete_details = []

    for source, sdk_root in _candidate_sdk_roots():
        build_tools_root = os.path.join(sdk_root, "build-tools")
        checked_locations.append(f"{source}: {sdk_root}")
        if not os.path.isdir(build_tools_root):
            continue

        version_dirs = [
            d for d in os.listdir(build_tools_root)
            if os.path.isdir(os.path.join(build_tools_root, d))
        ]
        version_dirs.sort(key=_version_sort_key, reverse=True)

        for ver in version_dirs:
            ver_dir = os.path.join(build_tools_root, ver)
            found_in_ver = {}
            missing_in_ver = []
            for tool in tools_tuple:
                candidate = os.path.join(ver_dir, tool)
                if _is_executable(candidate):
                    found_in_ver[tool] = candidate
                else:
                    missing_in_ver.append(tool)

            if not missing_in_ver:
                return found_in_ver

            if found_in_ver:
                incomplete_details.append(
                    f"{ver_dir} (missing: {', '.join(missing_in_ver)})"
                )

    checked_locations.append("PATH")
    path_tools = {}
    path_missing = []
    for tool in tools_tuple:
        found = shutil.which(tool)
        if found and _is_executable(found):
            path_tools[tool] = found
        else:
            path_missing.append(tool)

    if not path_missing:
        return path_tools

    if path_tools:
        incomplete_details.append(
            f"PATH (missing: {', '.join(path_missing)})"
        )

    checked_str = "\n  - ".join(checked_locations)
    incomplete_section = ""
    if incomplete_details:
        incomplete_section = (
            "\nIncomplete locations ignored (partial tool sets are not combined):\n  - "
            + "\n  - ".join(incomplete_details)
        )

    raise MissingAndroidBuildToolsError(
        "Unable to find a complete Android Build-Tools installation containing: "
        + ", ".join(tools_tuple)
        + "\nChecked:\n  - "
        + checked_str
        + incomplete_section
        + "\n\nTo configure the Android SDK, do one of the following:\n"
        + "  1. Set ANDROID_SDK_ROOT (or ANDROID_HOME) to your Android SDK directory.\n"
        + "     Bash/zsh: export ANDROID_SDK_ROOT=\"$HOME/Android/Sdk\"\n"
        + "     Fish:     set -gx ANDROID_SDK_ROOT \"$HOME/Android/Sdk\"\n"
        + "  2. Create app/local.properties with: sdk.dir=/path/to/Android/Sdk\n"
        + "  3. Install a complete Android SDK Build-Tools package (e.g. 36.0.0)\n"
        + "     or ensure aapt, aapt2, and apksigner are all available on PATH."
    )


def resolve_default_apk_path(cli_arg=None, relative_default="release-builds/android/YieldZero-Android-Release.apk"):
    """Resolve APK path from CLI argument or default repo location."""
    if cli_arg:
        return cli_arg
    if os.path.exists(relative_default):
        return relative_default
    return os.path.join(REPO_ROOT, relative_default)
