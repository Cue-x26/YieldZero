#!/usr/bin/env python3
"""
YieldZero APK Manifest, Heuristic DEX & Signature Check Script.

Performs a limited set of static checks on a compiled APK:
1. Declared permissions against YieldZero's disallowed/approved permission lists
   (does not inspect network traffic or prove the absence of data exfiltration).
2. Explicit android:exported attributes on service, receiver, and provider elements
   (missing attributes are reported as unverified warnings; exported activities,
   intent filters, and PendingIntent mutability are not checked; only exact
   androidx.profileinstaller.ProfileInstallReceiver with android:permission="android.permission.DUMP"
   is allowlisted when exported=true).
3. Heuristic byte-pattern scan across DEX files for selected dynamic-loading/exec names.
4. apksigner verification, v2 signature scheme presence, and release signing
   policy warning for the Android Debug identity (does not validate against a
   pinned trusted fingerprint).

This script is not a comprehensive security audit and does not verify Play Protect compliance.
"""

import sys
import os
import subprocess
import zipfile
import re

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from android_sdk_tools import (
    MissingAndroidBuildToolsError,
    resolve_android_build_tools,
    resolve_default_apk_path,
)

FORBIDDEN_PERMISSIONS = {
    "android.permission.USE_EXACT_ALARM": "Disallowed exact-alarm permission in YieldZero.",
    "android.permission.FOREGROUND_SERVICE_SPECIAL_USE": "Disallowed foreground-service type in YieldZero; mediaPlayback is expected.",
    "android.permission.WAKE_LOCK": "Disallowed unused wake-lock permission in YieldZero.",
}

APPROVED_PERMISSIONS = {
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.POST_PROMOTED_NOTIFICATIONS",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
    "android.permission.SCHEDULE_EXACT_ALARM",
    "android.permission.CAMERA",
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.ACCESS_WIFI_STATE",
    "android.permission.CHANGE_WIFI_MULTICAST_STATE",
    "com.yieldzero.design.preview.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}

MONITORED_COMPONENT_ELEMENTS = {"service", "receiver", "provider"}
PROFILE_INSTALL_RECEIVER_CLASS = "androidx.profileinstaller.ProfileInstallReceiver"
PROFILE_INSTALL_RECEIVER_PERMISSION = "android.permission.DUMP"


def inspect_manifest_components(xmltree_output):
    """
    Inspect service, receiver, and provider elements from `aapt2 dump xmltree`.

    Returns (issues, warnings, logs) without modifying global state.
    """
    issues = []
    warnings = []
    logs = []
    stack = []

    def finalize_component(comp):
        tag = comp["tag"]
        display_name = comp["name"] or "<unnamed>"
        if comp["exported_unparsed"]:
            warnings.append(
                f"UNVERIFIED: {tag} {display_name} has an unparsed android:exported attribute ({comp['exported_unparsed']})."
            )
            return

        if comp["exported"] is None:
            warnings.append(
                f"UNVERIFIED: {tag} {display_name} omits explicit android:exported (effective exposure depends on intent filters and targetSdk)."
            )
            return

        if comp["exported"] is False:
            logs.append(f"  [PASS] {tag} {display_name} has android:exported=false")
            return

        if tag == "receiver" and comp["name"] == PROFILE_INSTALL_RECEIVER_CLASS:
            if comp["permission_unparsed"]:
                warnings.append(
                    f"UNVERIFIED: receiver {display_name} has android:exported=true and an unparsed android:permission attribute ({comp['permission_unparsed']}); protection could not be verified."
                )
            elif comp["permission"] == PROFILE_INSTALL_RECEIVER_PERMISSION:
                logs.append(
                    f'  [PASS] {display_name} has android:exported=true with verified android:permission="{PROFILE_INSTALL_RECEIVER_PERMISSION}"'
                )
            elif comp["permission"] is None:
                issues.append(
                    f'Exported receiver {display_name} has android:exported=true without required android:permission="{PROFILE_INSTALL_RECEIVER_PERMISSION}"'
                )
            else:
                issues.append(
                    f'Exported receiver {display_name} has android:exported=true with unexpected android:permission="{comp["permission"]}" (expected "{PROFILE_INSTALL_RECEIVER_PERMISSION}")'
                )
        else:
            issues.append(f"Exported {tag} with android:exported=true: {display_name}")

    for line in xmltree_output.splitlines():
        elem_match = re.match(r'^(\s*)E:\s+([a-zA-Z0-9_\-]+)', line)
        if elem_match:
            indent = len(elem_match.group(1))
            tag = elem_match.group(2)
            while stack and stack[-1]["indent"] >= indent:
                closed = stack.pop()
                if closed["comp"] is not None:
                    finalize_component(closed["comp"])

            comp = None
            if tag in MONITORED_COMPONENT_ELEMENTS:
                comp = {
                    "tag": tag,
                    "name": None,
                    "exported": None,
                    "exported_unparsed": None,
                    "permission": None,
                    "permission_unparsed": None,
                }
            stack.append({"indent": indent, "comp": comp})
            continue

        if not stack or stack[-1]["comp"] is None:
            continue

        stripped = line.lstrip()
        if not stripped.startswith("A:"):
            continue

        comp = stack[-1]["comp"]
        name_match = re.search(r'android:name(?:\(0x01010003\))?="([^"]+)"', line)
        if name_match and comp["name"] is None:
            comp["name"] = name_match.group(1)

        if re.search(r'android:exported(?:\(0x01010010\))?=', line):
            exp_match = re.search(r'android:exported(?:\(0x01010010\))?=(true|false)\b', line)
            if exp_match:
                comp["exported"] = exp_match.group(1) == "true"
            else:
                comp["exported_unparsed"] = stripped

        if re.search(r'android:permission(?:\(0x01010006\))?=', line):
            perm_match = re.search(r'android:permission(?:\(0x01010006\))?="([^"]+)"', line)
            if perm_match:
                comp["permission"] = perm_match.group(1)
            else:
                comp["permission_unparsed"] = stripped

    while stack:
        closed = stack.pop()
        if closed["comp"] is not None:
            finalize_component(closed["comp"])

    return issues, warnings, logs


def audit_apk_security(apk_path):
    print(f"==================================================")
    print(f"APK STATIC CHECKS: {os.path.basename(apk_path)}")
    print(f"Path: {apk_path}")
    print(f"==================================================")

    if not os.path.isfile(apk_path):
        print(f"[FAIL] Target APK does not exist: {apk_path}")
        return False

    try:
        tools = resolve_android_build_tools(("aapt", "aapt2", "apksigner"))
    except MissingAndroidBuildToolsError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return False

    aapt_bin = tools["aapt"]
    aapt2_bin = tools["aapt2"]
    apksigner_bin = tools["apksigner"]

    issues = []
    warnings = []

    # 1. Inspect Permissions
    print("\n--- 1. Checking Declared Permissions ---")
    perm_res = subprocess.run([aapt_bin, "dump", "permissions", apk_path], capture_output=True, text=True)
    if perm_res.returncode != 0:
        print(f"[FAIL] aapt dump permissions returned code {perm_res.returncode}")
        if perm_res.stderr:
            print(perm_res.stderr)
        return False
    declared_perms = [
        line.split("'")[1] for line in perm_res.stdout.splitlines() if "uses-permission: name=" in line
    ]
    print(f"Declared Permissions ({len(declared_perms)}):")
    for p in declared_perms:
        print(f"  - {p}")
        if p in FORBIDDEN_PERMISSIONS:
            issues.append(f"Disallowed permission declared: {p} ({FORBIDDEN_PERMISSIONS[p]})")
        elif p == "android.permission.INTERNET":
            print("  [INFO] android.permission.INTERNET declared (network traffic is not verified by this script).")
        elif p not in APPROVED_PERMISSIONS:
            warnings.append(f"Uncategorized permission: {p}")

    # 2. Inspect Exported Services, Receivers & Providers (activities/intent filters/PendingIntents not checked)
    print("\n--- 2. Checking Exported Services, Receivers & Providers ---")
    xml_res = subprocess.run([aapt2_bin, "dump", "xmltree", apk_path, "--file", "AndroidManifest.xml"], capture_output=True, text=True)
    if xml_res.returncode != 0:
        print(f"[FAIL] aapt2 dump xmltree returned code {xml_res.returncode}")
        if xml_res.stderr:
            print(xml_res.stderr)
        return False

    comp_issues, comp_warnings, comp_logs = inspect_manifest_components(xml_res.stdout)
    for log_line in comp_logs:
        print(log_line)
    for warn_line in comp_warnings:
        print(f"  [WARNING] {warn_line}")
        warnings.append(warn_line)
    for iss_line in comp_issues:
        print(f"  [FAIL] {iss_line}")
        issues.append(iss_line)

    # 3. Heuristic DEX Byte Scan for Selected Class/Process Names
    print("\n--- 3. Scanning DEX Bytes for Heuristic Class/Process Patterns ---")
    with zipfile.ZipFile(apk_path, "r") as z:
        dex_files = [n for n in z.namelist() if n.endswith(".dex")]
        print(f"Found {len(dex_files)} DEX files.")
        all_dex = b"".join([z.read(d) for d in dex_files])

    suspicious_patterns = {
        "DexClassLoader": rb"DexClassLoader",
        "PathClassLoader": rb"PathClassLoader",
        "InMemoryDexClassLoader": rb"InMemoryDexClassLoader",
        "Runtime.exec": rb"getRuntime.*exec",
        "ProcessBuilder": rb"ProcessBuilder",
    }
    for name, pat in suspicious_patterns.items():
        matches = len(re.findall(pat, all_dex))
        if matches > 0:
            issues.append(f"Heuristic DEX byte pattern matched: {name} ({matches} matches)")
        else:
            print(f"  [PASS] Pattern {name} not matched in DEX bytes")

    # 4. Check APK Signature Verification & Debug Certificate Flag (no pinned key check)
    print("\n--- 4. Checking APK Signature Validity & Schemes ---")
    sig_res = subprocess.run([apksigner_bin, "verify", "--verbose", "--print-certs", apk_path], capture_output=True, text=True)
    if sig_res.returncode != 0:
        print(f"[FAIL] apksigner verify returned code {sig_res.returncode}")
        if sig_res.stderr:
            print(sig_res.stderr)
        return False
    if "Verified using v2 scheme" in sig_res.stdout:
        print("  [PASS] APK Signature Scheme v2 verified (signer fingerprint not pinned by this script).")
    else:
        warnings.append("APK Signature Scheme v2 not detected.")

    if "CN=Android Debug" in sig_res.stdout:
        dn_line = next(
            (l.strip() for l in sig_res.stdout.splitlines() if "certificate DN:" in l),
            "CN=Android Debug",
        )
        warnings.append(
            f"Release signing policy warning: APK signature is valid, but it is signed with the Android Debug identity ({dn_line}) rather than a dedicated release keystore."
        )

    # Summary
    print("\n==================================================")
    print("CHECK FINDINGS SUMMARY")
    print("==================================================")
    print(f"Issues Found: {len(issues)}")
    for iss in issues:
        print(f"  [FAIL] {iss}")
    print(f"Warnings/Notes: {len(warnings)}")
    for w in warnings:
        print(f"  [WARNING] {w}")

    if not issues:
        print("\n>>> RESULT: PASSED (Configured static checks passed; not a full security audit) <<<")
        return True
    else:
        print("\n>>> RESULT: FAILED (One or more configured static checks failed) <<<")
        return False

if __name__ == "__main__":
    target = resolve_default_apk_path(sys.argv[1] if len(sys.argv) > 1 else None)
    success = audit_apk_security(target)
    sys.exit(0 if success else 1)
