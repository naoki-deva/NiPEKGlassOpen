#!/usr/bin/env python3
"""Compare published AAR symbols and resource names with a release candidate."""

import hashlib
import io
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

BASELINE_SHA256 = "58dd006f8c96dfc83cbf7aad4b84073a233b74f98ddee9ed3918f3a2f8e9dd02"
INTERNAL_METHODS = ("nipekGlassMaterial-", "resolveNiPEKContentColor-")
PUBLIC_TYPES = {
    "LocalNiPEKGlassState", "LocalNiPEKGlassSpec", "NiPEKGlassState",
    "NiPEKGlassDefaults", "NiPEKGlassWeight", "NiPEKGlassContrast", "NiPEKGlassSpec",
    "NiPEKGlassScope", "NiPEKGlassNavItem", "NiPEKGlassNavigationBarStyle",
    "NiPEKGlassButtonGradient", "NiPEKGlassLayout", "NiPEKGlassButtonView",
    "NiPEKGlassBackdropKt", "NiPEKGlassButtonKt", "NiPEKGlassGradientButtonKt",
    "NiPEKGlassModifierKt", "NiPEKGlassNavigationBarKt", "NiPEKGlassSurfaceKt", "NiPEKGlassTextKt",
}


def read_api(path):
    with zipfile.ZipFile(path) as aar:
        classes_jar = aar.read("classes.jar")
        # Resource identifiers are assigned by the app linker. Their names are stable.
        resources = {
            tuple(line.split()[:3]) for line in aar.read("R.txt").decode().splitlines()
        }
    with zipfile.ZipFile(io.BytesIO(classes_jar)) as classes:
        names = [
            name[:-6].replace("/", ".") for name in classes.namelist()
            if name.endswith(".class")
            and name.rsplit("/", 1)[-1][:-6].split("$")[0] in PUBLIC_TYPES
            and ("$" not in name or name.endswith("$Companion.class"))
        ]
    with tempfile.TemporaryDirectory() as directory:
        jar = Path(directory) / "classes.jar"
        jar.write_bytes(classes_jar)
        output = subprocess.check_output(
            ["javap", "-classpath", str(jar), "-protected", "-s", *names], text=True
        )
    signatures = set()
    owner = current = None
    for line in output.splitlines():
        line = line.strip()
        if line.endswith("{"):
            owner = line
            signatures.add(owner)
        elif line.endswith(";") and not line.startswith("descriptor:"):
            current = line
        elif line.startswith("descriptor:") and current and owner:
            if not any(method in current for method in INTERNAL_METHODS) and "access$" not in current and "$nipekglassopen" not in current:
                signatures.add((owner, current, line))
            current = None
    return signatures, resources


def main():
    if len(sys.argv) != 3:
        sys.exit("Usage: check-compatibility.py PUBLISHED-1.0.0.aar CANDIDATE.aar")
    baseline = Path(sys.argv[1])
    if hashlib.sha256(baseline.read_bytes()).hexdigest() != BASELINE_SHA256:
        sys.exit("The baseline AAR checksum does not match the published 1.0.0 artifact.")
    old_api, old_resources = read_api(baseline)
    new_api, new_resources = read_api(sys.argv[2])
    missing = old_api - new_api | old_resources - new_resources
    if missing:
        for item in sorted(missing, key=str):
            print("Missing:", item, file=sys.stderr)
        sys.exit(1)
    print(f"Preserved {len(old_api)} JVM declarations and {len(old_resources)} Android resource symbols.")


if __name__ == "__main__":
    main()
