#!/usr/bin/env python3
"""Verify the bundled offline art/audio against the exact checked-out sources."""
import sys
import re
import subprocess
import os
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
main = root / "app/src/main"
expected = {"crypt", "ember", "frost", "swamp", "void", "honey"}
art = list((main / "assets/backgrounds").glob("*.webp"))
assert {p.stem for p in art} == expected, "Missing or unexpected background"
audio = list((main / "res/raw").glob("*.ogg"))
assert len(audio) == 17, "Missing audio asset"
with zipfile.ZipFile(sys.argv[1]) as apk:
    assert apk.testzip() is None, "Damaged APK"
    aapt2 = os.environ.get("AAPT2", "aapt2")
    resources = subprocess.check_output([aapt2, "dump", "resources", sys.argv[1]], text=True)
    paths = {}
    current = None
    for line in resources.splitlines():
        m = re.search(r"resource 0x[0-9a-f]+ raw/(\w+)", line)
        if m:
            current = m.group(1)
        elif re.search(r"resource 0x", line):
            current = None
        elif current and "(file)" in line:
            path = line.split("(file)", 1)[1].strip()
            assert current not in paths, "Duplicate raw resource " + current
            paths[current] = path
    for p in art + audio:
        path = p.relative_to(main).as_posix()
        if p in audio:
            path = paths[p.stem]
        assert apk.read(path) == p.read_bytes(), "Mismatched " + path
print("6 backgrounds and 17 audio assets verified byte for byte")
