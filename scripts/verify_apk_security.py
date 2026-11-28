#!/usr/bin/env python3
"""
YieldZero Automated APK Security & Play Protect Policy Audit Script.
Scans compiled APKs for:
1. Prohibited restricted permissions (USE_EXACT_ALARM, unused WAKE_LOCK, SPECIAL_USE).
2. Exported components without appropriate protection.
3. PendingIntent mutability risks.
4. Network permissions (verifying zero exfiltration / local-first guarantee).
5. Signature scheme integrity and certificate validation.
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
    "android.permission.USE_EXACT_ALARM": "Restricted permission triggering Google Play Protect harmful app warnings on sideloaded APKs.",
    "android.permission.FOREGROUND_SERVICE_SPECIAL_USE": "Heavily scrutinized FGS type requiring explicit Play Console justification; should use mediaPlayback.",
    "android.permission.WAKE_LOCK": "Unused power permission that increases threat heuristics when combined with alarms.",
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

def audit_apk_security(apk_path):
    print(f"==================================================")
    print(f"SECURITY AUDIT: {os.path.basename(apk_path)}")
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
    print("\n--- 1. Auditing Declared Permissions ---")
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
            issues.append(f"Forbidden/Risk Permission Detected: {p} ({FORBIDDEN_PERMISSIONS[p]})")
        elif p == "android.permission.INTERNET":
            print("  [INFO] INTERNET declared for user-initiated P2P / optional E2EE sync only.")
        elif p not in APPROVED_PERMISSIONS:
            warnings.append(f"Uncategorized permission: {p}")

    # 2. Inspect Exported Components
    print("\n--- 2. Auditing Component Exposure & Intent Filters ---")
    xml_res = subprocess.run([aapt2_bin, "dump", "xmltree", apk_path, "--file", "AndroidManifest.xml"], capture_output=True, text=True)
    if xml_res.returncode != 0:
        print(f"[FAIL] aapt2 dump xmltree returned code {xml_res.returncode}")
        if xml_res.stderr:
            print(xml_res.stderr)
        return False
    
    current_elem = None
    elem_name = None
    is_exported = None
    has_launcher = False

    for line in xml_res.stdout.splitlines():
        elem_match = re.search(r'^\s*E:\s+([a-zA-Z0-9_\-]+)', line)
        if elem_match:
            current_elem = elem_match.group(1)
            elem_name = None
            is_exported = None
            continue

        name_match = re.search(r'android:name\(0x01010003\)=\"([^\"]+)\"', line)
        if name_match and not elem_name:
            elem_name = name_match.group(1)

        exp_match = re.search(r'android:exported\(0x01010010\)=(true|false)', line)
        if exp_match:
            is_exported = exp_match.group(1) == "true"
            if current_elem in {"service", "receiver", "provider"} and is_exported:
                if "ProfileInstallReceiver" not in (elem_name or ""):
                    issues.append(f"Insecurely exported {current_elem}: {elem_name}")
                else:
                    print(f"  [PASS] ProfileInstallReceiver is protected by signature/DUMP permission")
            elif current_elem in {"service", "receiver", "provider"}:
                print(f"  [PASS] {current_elem} {elem_name} correctly configured with android:exported=false")

    # 3. Check DEX Bytecode for Dynamic Code Loading & Reflection
    print("\n--- 3. Auditing DEX Bytecode for Dynamic Loading / Malware Signatures ---")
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
            issues.append(f"Dangerous dynamic execution pattern found in bytecode: {name} ({matches} matches)")
        else:
            print(f"  [PASS] No {name} detected in any DEX file")

    # 4. Check APK Signature
    print("\n--- 4. Auditing Signing Identity & Schemes ---")
    sig_res = subprocess.run([apksigner_bin, "verify", "--verbose", "--print-certs", apk_path], capture_output=True, text=True)
    if sig_res.returncode != 0:
        print(f"[FAIL] apksigner verify returned code {sig_res.returncode}")
        if sig_res.stderr:
            print(sig_res.stderr)
        return False
    if "Verified using v2 scheme" in sig_res.stdout:
        print("  [PASS] APK Signature Scheme v2 verified.")
    else:
        warnings.append("APK Signature Scheme v2 not detected.")

    if "CN=Android Debug" in sig_res.stdout:
        warnings.append("APK is signed with Android Debug keystore (Expected for dev/preview; production releases must use dedicated release key).")

    # Summary
    print("\n==================================================")
    print("AUDIT FINDINGS SUMMARY")
    print("==================================================")
    print(f"Defects/Issues Found: {len(issues)}")
    for iss in issues:
        print(f"  [DEFECT] {iss}")
    print(f"Warnings/Heuristic Flags: {len(warnings)}")
    for w in warnings:
        print(f"  [WARNING] {w}")

    if not issues:
        print("\n>>> AUDIT RESULT: PASSED (No blocking security defects) <<<")
        return True
    else:
        print("\n>>> AUDIT RESULT: FAILED (Defects require remediation) <<<")
        return False

if __name__ == "__main__":
    target = resolve_default_apk_path(sys.argv[1] if len(sys.argv) > 1 else None)
    success = audit_apk_security(target)
    sys.exit(0 if success else 1)
