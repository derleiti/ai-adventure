# Changelog

## 0.6.10 (build 40)

- Fix: the 0.6.9 release APK shipped without the AI Adventure app key, so the curated model list and TriForce chat failed with HTTP 401. The app key was rotated and is now injected from the CI secret at release build time.
- Release builds now fail fast when the app key is missing instead of silently producing a keyless APK.
- The model picker error now shows the HTTP status or failure reason.
- Existing music and game state format retained. Pixel hardware test by Markus pending.

## 0.6.9 (build 39)

- Autopilot Gamemaster Inference Guideline Manifest v1: declarative timers, encounter hooks, world flags and loot/trader/element bias, validated by the state machine and journal-visible.
- Consumable caps: heal potions 50, mana potions 50, lockpicks 7; overflow is sold visibly for gold. Lockpicking locked chests, lockpicks buyable and dropping.
- Segmented party HP and mana bars with names and black dividers.
- Progression: max HP/mana grow at milestones (30 HP start toward ~100 HP), mana resets after victory and agreement, never after fleeing; special attacks gain companion synergy.
- Elements and gear resistances (60% cap), item stats act on dialogue and lockpicking, loot and trader tiers scale with depth.
- Existing music retained. Pixel hardware test by Markus pending.

## 0.6.8 (build 38)

- TriForce curated HTTP-200 model list only; the old guest catalogue with unverified models is gone.
- AI Adventure uses its revocable app key for the curated list and inference, with no AILinux/TriForce login.
- Model picker shows only models whose chat capability was verified by a real inference probe.
- On startup, a stored model that is no longer curated is replaced once with a verified dialogue model.
- Update dialogs stay single-instance with scrollable content and fixed actions.
- Existing music and game state format retained.

## 0.6.7 (build 37)

- Optional fantasy gamertag settings, native rankings, and calendar-month name reservation (server deployment pending).
- Original adaptive launcher icon and packaged resource checks.
- Equipment profile preview, explicit confirmation and feedback.
- Confirmed surplus sales protect all three profiles and currently equipped items.
- Journal follow mode and unread visible-event count.
- Guest model availability filter, heuristic role preferences and honest cost labels.
- Existing music retained.

OpenRouter/NVIDIA public access remains restricted pending verified provider entitlement and budget controls. Hardware acceptance pending. Candidate build 37 passed CI run 49458719903 and was signed with the permanent release certificate; private test APK SHA256: 458664f2a526574a02f8a156a1c9e066598c948750ac5e7db287ce20c13f30ab.

## 0.6.6 (build 36) — release candidate, unpublished

Changes since 0.6.5 (d0c6996):
- Persistent snapshots, save export/import and exact RNG resume.
- Party equipment profiles, five rarity tiers and revised loot distribution.
- Dynamic TriForce guest model catalogue and narrative handling.
- Six bundled offline dungeon backgrounds.
- Optional online leaderboard with name registration and retirement.
- HTTPS leaderboard deployment and query-parameter routing fix.
- GitHub updater with package, version, size, hash and signature validation.
- Release CI builds non-debuggable APKs and checks packaged assets and manifest.
- Local signing with the permanent release certificate.

Existing retro audio: six music tracks and seven effects retained.

Known limitations: previous debug APKs may require a one-time clean installation;
do not uninstall before verified save backup. Network features require connectivity.
Leaderboard stats are client-reported. Stable updater excludes prereleases.
Hardware acceptance and independent signing backup are still pending.
