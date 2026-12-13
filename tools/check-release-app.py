#!/usr/bin/env python3
"""Exercise the actual R8 APK from outside its process on an Android emulator."""

import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.example.nipekglassopen"
DUMP = "/data/local/tmp/nipek-glass-release-ui.xml"
SDK = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
ADB = str(Path(SDK) / "platform-tools/adb") if SDK else "adb"


def adb(*args):
    return subprocess.check_output([ADB, *args], text=True, timeout=45)


def find_node(attribute, value):
    last_dump_error = None
    for _ in range(8):
        try:
            adb("shell", "rm", "-f", DUMP)
            adb("shell", "uiautomator", "dump", DUMP)
            root = ET.fromstring(adb("shell", "cat", DUMP))
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError) as error:
            last_dump_error = error
        else:
            last_dump_error = None
            for node in root.iter("node"):
                if node.get("package") == PACKAGE and node.get(attribute) == value:
                    return tuple(map(int, re.findall(r"\d+", node.attrib["bounds"])))
        time.sleep(0.5)
    raise RuntimeError(f"Could not find {attribute}={value!r} in the release sample.") from last_dump_error


def main():
    if len(sys.argv) != 2:
        sys.exit("Usage: check-release-app.py PATH_TO_RELEASE_APK")
    if adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
        sys.exit("Select an emulator via ANDROID_SERIAL.")
    adb("install", "-r", sys.argv[1])
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    print(adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity").strip())
    find_node("text", "NiPEK Glass — Official Optical Spec")
    for name, content in (
        ("Components", "Versatile NiPEK Glass Components"),
        ("View XML", "Android View / XML Support"),
        ("Diagnostics", "Flost 12"),
    ):
        left, top, right, bottom = find_node("content-desc", name)
        adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
        find_node("text", content)
    print("R8 release APK opened all sample tabs.")


if __name__ == "__main__":
    main()
