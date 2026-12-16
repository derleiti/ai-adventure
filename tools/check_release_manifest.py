#!/usr/bin/env python3
"""Fail closed on unexpected package, version, debug flag or permissions."""
import re
import sys
from pathlib import Path
badging = Path(sys.argv[1]).read_text()
m = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
assert m and m.groups() == ('me.ailinux.adventure', '40', '0.6.10'), "Unexpected package/version"
assert not re.search(r'^application-debuggable', badging, re.M), "Debuggable release"
permissions = set(re.findall(r"^uses-permission(?:-sdk-\d+)?: name='([^']+)'", badging, re.M))
assert permissions == {'android.permission.INTERNET', 'android.permission.REQUEST_INSTALL_PACKAGES'}, "Unexpected permissions: " + repr(permissions)
print("Manifest PASS: package, version 0.6.10/40, non-debuggable, exact permission allowlist")
