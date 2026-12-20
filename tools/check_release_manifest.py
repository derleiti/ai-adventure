#!/usr/bin/env python3
"""Fail closed on unexpected package, version, debug flag or permissions."""
import re
import sys
from pathlib import Path
badging = Path(sys.argv[1]).read_text()
m = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
assert m and m.groups() == ('me.ailinux.adventure', '56', '0.9.10-probe1'), "Unexpected package/version"
assert not re.search(r'^application-debuggable', badging, re.M), "Debuggable release"
permissions = set(re.findall(r"^uses-permission(?:-sdk-\d+)?: name='([^']+)'", badging, re.M))
expected = {
    'android.permission.INTERNET',
    'android.permission.REQUEST_INSTALL_PACKAGES',
    'android.permission.POST_NOTIFICATIONS',
    # AndroidX WorkManager scheduling and reboot recovery
    'android.permission.ACCESS_NETWORK_STATE',
    'android.permission.WAKE_LOCK',
    'android.permission.RECEIVE_BOOT_COMPLETED',
    # AndroidX Core signature permission scoped to this app
    'me.ailinux.adventure.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION',
}
assert permissions == expected, "Unexpected permissions: " + repr(permissions)
print("Manifest PASS: package, version 0.9.10-probe1/56, non-debuggable, exact permission allowlist")
