# AI Adventure 0.6.6 / 36 RC1 gates

Evidence recorded 2026-12-15. No tag or release until owner approval.
Candidate source: [55581ea](https://github.com/derleiti/ai-adventure/commit/55581ea).
Candidate CI: [49449350510](https://github.com/derleiti/ai-adventure/actions/runs/49449350510).
The signed candidate is held on the development host and privately copied to the owner desktop with verified SHA256 and TEST-README.txt. It is not publicly released.
Manifest follow-up CI: [49449748158](https://github.com/derleiti/ai-adventure/actions/runs/49449748158).

| Gate | Status | Date | Evidence |
|---|---|---|---|
| G01 Source and Git sync | PASS | 2026-12-15 | [source](https://github.com/derleiti/ai-adventure/commit/55581ea) |
| G02 Automated regression | PASS | 2026-12-15 | [CI](https://github.com/derleiti/ai-adventure/actions/runs/49449350510) |
| G03 Asset validation | PASS | 2026-12-15 | [CI](https://github.com/derleiti/ai-adventure/actions/runs/49449350510) |
| G04 Release CI | PASS for candidate and manifest follow-up | 2026-12-15 | [CI](https://github.com/derleiti/ai-adventure/actions/runs/49449350510) |
| G05 Signed non-debuggable APK | PASS | 2026-12-15 | Local apksigner v2/v3 and zipalign verification, candidate CI above |
| G06 Size and SHA256 | PASS | 2026-12-15 | 3479272 bytes; SHA256 below |
| G07 Independent signing backup | PASS | 2026-12-15 | ServDiscount off-host Age-encrypted archive; existence, readability, ciphertext integrity and streamed recovery verified; recovery identity separate on owner desktop |
| G08 Release draft | PASS | 2026-12-15 | [Changelog](../CHANGELOG.md); proposed tag v0.6.6-rc.1 |
| G09 Pixel acceptance | OPEN | 2026-12-15 | Hardware protocol below |
| G10 Owner approval | OPEN | 2026-12-15 | Explicit owner approval required |

APK: ai-adventure.apk
SHA256: 73d70de1c561b696a140fa5b4404ec0c684890b23a8823511cae83dcc870b7c8

## Hardware acceptance
- RC-01: Verify recoverable save backup before changing installation.
- RC-02: Attempt in-place install; stop on signature conflict, never uninstall without verified backup.
- RC-03: Verify version 0.6.6 / build 36.
- RC-04: Cold launch without crash.
- RC-05: Start a new run (only after backup).
- RC-06: Combat, healing and loot.
- RC-07: Music and sound effects.
- RC-08: Environment-specific backgrounds.
- RC-09: Fullscreen merchant and purchase.
- RC-10: Equipment profile and item persistence.
- RC-11: Combined journal filters and Latest.
- RC-12: Force-stop/relaunch and resume.
- RC-13: Opt-in leaderboard registration, submission, display.
- RC-14: Offline gameplay and graceful endpoint errors.
- RC-15: Export/import save.
- RC-16: Update check, no unintended install; real in-place update requires later higher-build signed APK.

NO-GO until open gates and acceptance are resolved.
