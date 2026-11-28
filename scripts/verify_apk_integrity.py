#!/usr/bin/env python3
"""
YieldZero APK Integrity & Startup Verification Tool.
Audits APK manifests against compiled DEX bytecode to prevent ClassNotFoundException and packaging regressions.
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


def verify_apk(apk_path):
    print(f"=== VERIFYING APK: {apk_path} ===")
    if not os.path.isfile(apk_path):
        print(f"ERROR: File not found: {apk_path}")
        return False

    size = os.path.getsize(apk_path)
    print(f"File size: {size} bytes ({size / (1024*1024):.2f} MB)")

    # 1. Inspect Badging
    try:
        tools = resolve_android_build_tools(("aapt", "aapt2", "apksigner"))
    except MissingAndroidBuildToolsError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return False

    aapt_bin = tools["aapt"]
    aapt2_bin = tools["aapt2"]
    apksigner_bin = tools["apksigner"]

    print("\n--- 1. Checking AAPT Badging & Resources ---")
    badging_res = subprocess.run([aapt_bin, "dump", "badging", apk_path], capture_output=True, text=True)
    if badging_res.returncode != 0:
        print(f"FAIL: aapt dump badging returned code {badging_res.returncode}")
        print(badging_res.stderr)
        return False
    
    package_line = next((l for l in badging_res.stdout.splitlines() if l.startswith("package:")), None)
    app_line = next((l for l in badging_res.stdout.splitlines() if l.startswith("application:")), None)
    launchable_line = next((l for l in badging_res.stdout.splitlines() if l.startswith("launchable-activity:")), None)
    
    print(f"Package: {package_line}")
    print(f"Application: {app_line}")
    print(f"Launchable Activity: {launchable_line}")

    # 2. Extract Declared Components from Manifest
    print("\n--- 2. Checking Manifest Component Classes in DEX ---")
    xml_res = subprocess.run([aapt2_bin, "dump", "xmltree", apk_path, "--file", "AndroidManifest.xml"], capture_output=True, text=True)
    if xml_res.returncode != 0:
        print(f"FAIL: aapt2 dump xmltree returned code {xml_res.returncode}")
        return False

    declared_classes = []
    current_element = None
    COMPONENT_ELEMENTS = {"activity", "activity-alias", "service", "receiver", "provider", "application"}

    for line in xml_res.stdout.splitlines():
        # Element match: E: tag_name (line=...)
        elem_match = re.search(r'^\s*E:\s+([a-zA-Z0-9_\-]+)', line)
        if elem_match:
            current_element = elem_match.group(1)
            continue

        if current_element in COMPONENT_ELEMENTS or current_element == "meta-data":
            m = re.search(r'android:name\(0x01010003\)=\"([^\"]+)\"', line)
            if m:
                name = m.group(1)
                # Filter standard actions/permissions/system components
                if '.' in name and not name.startswith('android.') and not name.startswith('androidx.profileinstaller.action') and "DYNAMIC_RECEIVER" not in name:
                    declared_classes.append(name)

    print(f"Declared Component Classes: {declared_classes}")

    with zipfile.ZipFile(apk_path, 'r') as z:
        dex_files = [n for n in z.namelist() if n.endswith('.dex')]
        print(f"Indexed {len(dex_files)} DEX files in APK.")
        all_dex_data = b''.join([z.read(n) for n in dex_files])

    missing_classes = []
    for cls in declared_classes:
        desc = ('L' + cls.replace('.', '/') + ';').encode()
        if desc in all_dex_data:
            print(f"  [PASS] {cls} found in DEX")
        else:
            print(f"  [FAIL] {cls} NOT FOUND in DEX!")
            missing_classes.append(cls)

    if missing_classes:
        print(f"\nFATAL: {len(missing_classes)} classes declared in AndroidManifest.xml are missing from DEX: {missing_classes}")
        return False

    # 3. Signature Verification
    print("\n--- 3. Verifying APK Signing Identity ---")
    sig_res = subprocess.run([apksigner_bin, "verify", "--verbose", "--print-certs", apk_path], capture_output=True, text=True)
    if sig_res.returncode != 0:
        print(f"FAIL: apksigner verify failed with code {sig_res.returncode}")
        print(sig_res.stderr)
        return False

    cert_line = next((l for l in sig_res.stdout.splitlines() if "Signer #1 certificate SHA-256 digest:" in l), None)
    v2_line = next((l for l in sig_res.stdout.splitlines() if "Verified using v2 scheme" in l), None)
    print(f"Signature Scheme: {v2_line.strip() if v2_line else 'unknown'}")
    print(f"Certificate SHA-256: {cert_line.strip() if cert_line else 'unknown'}")

    print("\n=== ALL INTEGRITY CHECKS PASSED SUCCESSFULLY ===")
    return True

if __name__ == "__main__":
    target = resolve_default_apk_path(sys.argv[1] if len(sys.argv) > 1 else None)
    success = verify_apk(target)
    sys.exit(0 if success else 1)
