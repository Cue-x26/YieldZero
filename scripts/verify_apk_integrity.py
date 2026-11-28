#!/usr/bin/env python3
"""
YieldZero APK Packaging & Descriptor-Presence Check Tool.

Inspects APK badging metadata, performs a raw DEX descriptor-presence heuristic
for class names declared by application, activity, activity-alias
(targetActivity), service, receiver, and provider elements in AndroidManifest.xml
(which does not prove class definitions exist or that the app will start
successfully), and runs `apksigner verify`.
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

NAME_COMPONENT_ELEMENTS = {"application", "activity", "service", "receiver", "provider"}


def _resolve_manifest_class_name(raw_name, manifest_package):
    if raw_name.startswith(".") and manifest_package:
        return manifest_package + raw_name
    if "." not in raw_name and manifest_package:
        return f"{manifest_package}.{raw_name}"
    return raw_name


def extract_manifest_component_classes(xmltree_output):
    """
    Extract declared component class names from `aapt2 dump xmltree` output.

    - Checks android:name on application, activity, service, receiver, provider.
    - Checks android:targetActivity (not android:name) on activity-alias.
    - Ignores <meta-data> and other non-component elements.
    """
    declared_classes = []
    current_element = None
    manifest_package = None

    for line in xmltree_output.splitlines():
        elem_match = re.search(r'^\s*E:\s+([a-zA-Z0-9_\-]+)', line)
        if elem_match:
            current_element = elem_match.group(1)
            continue

        if not line.lstrip().startswith("A:"):
            continue

        if current_element == "manifest" and manifest_package is None:
            pkg_match = re.search(r'\bpackage="([^"]+)"', line)
            if pkg_match:
                manifest_package = pkg_match.group(1)
            continue

        raw_cls = None
        if current_element in NAME_COMPONENT_ELEMENTS:
            m = re.search(r'android:name(?:\(0x01010003\))?="([^"]+)"', line)
            if m:
                raw_cls = m.group(1)
        elif current_element == "activity-alias":
            m = re.search(r'android:targetActivity(?:\(0x01010202\))?="([^"]+)"', line)
            if m:
                raw_cls = m.group(1)

        if not raw_cls:
            continue

        cls_name = _resolve_manifest_class_name(raw_cls, manifest_package)
        if (
            "." in cls_name
            and not cls_name.startswith("android.")
            and not cls_name.startswith("androidx.profileinstaller.action")
            and "DYNAMIC_RECEIVER" not in cls_name
            and cls_name not in declared_classes
        ):
            declared_classes.append(cls_name)

    return declared_classes


def check_component_descriptors_in_dex(declared_classes, all_dex_data):
    """
    Heuristic check for JVM type descriptors (`L...;`) in raw DEX bytes.

    Does not parse DEX class_defs tables or verify startup viability.
    Returns (present_pairs, missing_pairs) of (class_name, descriptor_str).
    """
    present = []
    missing = []
    for cls in declared_classes:
        desc_str = "L" + cls.replace(".", "/") + ";"
        if desc_str.encode() in all_dex_data:
            present.append((cls, desc_str))
        else:
            missing.append((cls, desc_str))
    return present, missing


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

    # 2. Heuristic Descriptor-Presence Check for Manifest Components
    print("\n--- 2. Checking Manifest Component Descriptors in DEX Bytes (Heuristic) ---")
    xml_res = subprocess.run([aapt2_bin, "dump", "xmltree", apk_path, "--file", "AndroidManifest.xml"], capture_output=True, text=True)
    if xml_res.returncode != 0:
        print(f"FAIL: aapt2 dump xmltree returned code {xml_res.returncode}")
        return False

    declared_classes = extract_manifest_component_classes(xml_res.stdout)
    print(f"Declared Component Classes: {declared_classes}")

    with zipfile.ZipFile(apk_path, 'r') as z:
        dex_files = [n for n in z.namelist() if n.endswith('.dex')]
        print(f"Indexed {len(dex_files)} DEX files in APK.")
        all_dex_data = b''.join([z.read(n) for n in dex_files])

    present, missing = check_component_descriptors_in_dex(declared_classes, all_dex_data)
    for cls, desc_str in present:
        print(f"  [PASS] {cls} descriptor ({desc_str}) present in DEX bytes (heuristic)")
    for cls, desc_str in missing:
        print(f"  [FAIL] {cls} descriptor ({desc_str}) NOT FOUND in DEX bytes!")

    if missing:
        missing_classes = [cls for cls, _ in missing]
        print(f"\nFATAL: {len(missing_classes)} manifest-declared component descriptors missing from DEX bytes: {missing_classes}")
        return False

    # 3. Signature Verification
    print("\n--- 3. Verifying APK Signature with apksigner ---")
    sig_res = subprocess.run([apksigner_bin, "verify", "--verbose", "--print-certs", apk_path], capture_output=True, text=True)
    if sig_res.returncode != 0:
        print(f"FAIL: apksigner verify failed with code {sig_res.returncode}")
        print(sig_res.stderr)
        return False

    cert_line = next((l for l in sig_res.stdout.splitlines() if "Signer #1 certificate SHA-256 digest:" in l), None)
    v2_line = next((l for l in sig_res.stdout.splitlines() if "Verified using v2 scheme" in l), None)
    print(f"Signature Scheme: {v2_line.strip() if v2_line else 'unknown'}")
    print(f"Certificate SHA-256: {cert_line.strip() if cert_line else 'unknown'}")

    print("\n=== CHECKS PASSED (BADGING, DEX DESCRIPTOR HEURISTIC & SIGNATURE) ===")
    return True

if __name__ == "__main__":
    target = resolve_default_apk_path(sys.argv[1] if len(sys.argv) > 1 else None)
    success = verify_apk(target)
    sys.exit(0 if success else 1)
