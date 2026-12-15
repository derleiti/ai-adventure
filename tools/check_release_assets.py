#!/usr/bin/env python3
"""Verify the bundled offline art/audio against the exact checked-out sources."""
import sys
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
main = root / "app/src/main"
expected = {"crypt", "ember", "frost", "swamp", "void", "honey"}
art = list((main / "assets/backgrounds").glob("*.webp"))
assert {p.stem for p in art} == expected, "Missing or unexpected background"
audio = list((main / "res/raw").glob("*.ogg"))
assert len(audio) == 13, "Missing audio asset"
with zipfile.ZipFile(sys.argv[1]) as apk:
    assert apk.testzip() is None, "Damaged APK"
    for p in art + audio:
        path = p.relative_to(main).as_posix()
        assert apk.read(path) == p.read_bytes(), "Mismatched " + path
print("6 backgrounds and 13 audio assets verified byte for byte")
