# AI Adventure 0.6.7 / 37 — unpublished candidate
2026-12-15. Previous 0.6.6/36 APK remains immutable.
G01: development branch sync — PASS before version commit.
G02: local regression PASS; final CI pending.
G03: icon CI passed 49458011696; final asset check pending.
G04: final release CI pending.
G05: signed APK pending.
G06: exact APK size/hash pending.
G07: permanent key off-host encrypted backup previously verified, 2026-12-15.
G08: release draft below; final APK metadata pending.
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
APK ai-adventure.apk and update.json must be signed/verified before distribution.
Website: version 0.6.7, build 37, RC label, actual publication date, size and SHA256 from verified metadata, changelog link, backup and signature migration instructions. No active public link before approval.
Deploy: private hardware test, Brumo review, owner Go, exact source tag and prerelease, verify downloaded bytes, then separately approved server/site implementation and deployment with backup and rollback, verify health/rankings/download. Stable updater excludes prereleases.
