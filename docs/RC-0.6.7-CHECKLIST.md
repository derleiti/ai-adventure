# AI Adventure 0.6.7 / 37 — unpublished candidate
2026-12-15. Previous 0.6.6/36 APK remains immutable.
Candidate: 9c03e6dd348eb85a456094e84949e7065a7dbeec.
CI: https://github.com/derleiti/ai-adventure/actions/runs/49458719903 (success).
G01: development branch sync — PASS.
G02: local regression and candidate CI — PASS.
G03: six backgrounds, 13 audio assets byte-identical; adaptive icon verified in signed APK — PASS.
G04: candidate release CI — PASS.
G05: permanent certificate, APK signature v2/v3 and zip alignment verified — PASS.
G06: exact signed APK size/hash verified before and after private desktop transfer — PASS.
G07: permanent key off-host encrypted backup previously verified, 2026-12-15 — PASS.
G08: release draft and download copy with exact APK metadata — PASS.
G09: Pixel acceptance pending.
G10: Brumo review and Markus explicit approval pending.
Provider expansion: blocked on verified public entitlement and no paid overage; no bypass.
Production leaderboard deployment remains pending; test three-calendar-month rule in isolated server before deployment.
Evidence: settings 49457680263, icon 49458011696, equipment 49458298482, journal 49458384021, all successful.
## Test protocol
Repeat RC-01..16 from RC-CHECKLIST.md; in addition test upgrade from signed build 36 to 37, icon on launcher, native leaderboard as guest, revocation failure offline, all profile previews, cancel/stale/double sale, text and trader sale confirmation, journal unread counter, filtered events, mute/music continuity, model filters and offline fallback. Test server retention separately until deployment is authorized.
## Release draft
Tag proposed v0.6.7-rc.1; title AI Adventure 0.6.7 Release Candidate 1.
Android 8+, build 37. See CHANGELOG.md. No tag or public release yet.
APK ai-adventure.apk: 3574208 bytes; SHA256 458664f2a526574a02f8a156a1c9e066598c948750ac5e7db287ce20c13f30ab. Permanent v2/v3 signature verified. update.json generated from signed APK. Private desktop handoff verified; TEST-README.txt supplied.
Website: version 0.6.7, build 37, RC label, actual publication date, size 3574208 bytes and SHA256 458664f2a526574a02f8a156a1c9e066598c948750ac5e7db287ce20c13f30ab, changelog link, backup and signature migration instructions. No active public link before approval.
Deploy: private hardware test, Brumo review, owner Go, exact source tag and prerelease, verify downloaded bytes, then separately approved server/site implementation and deployment with backup and rollback, verify health/rankings/download. Stable updater excludes prereleases.
