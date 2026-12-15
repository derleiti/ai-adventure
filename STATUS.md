# AI Adventure – Status

Stand: 2026-12-14, Slice 1

## Verbunden
- Pixel 10, Helper 2.91.3, Write-Modus, Capabilities u. a. App-Ops, Input, Observe, Vision, Datei- und Code-Zugriff im freigegebenen Workspace.
- Pairing über Workspace-MCP mit einmaliger Share ID erfolgreich, Device-Info geprüft.

## Gebaut
- Python-Kern `core/engine.py`: 5 Räume, Begleiter Brumo, Goblin/Skelett, D&D-W20 gegen Rüstungsklasse, Inventar, HP/Mana, Seed-Zufall, Save/Load JSON, ehrlicher Offline-Fallback-Provider.
- Android-App `app/`: Vollbild-Interface, Angriff löst autonomen Brumo-Zug und Gegnerzug aus, Heiltrank, Weiter nur nach Sieg, Sieg/Tod als Endzustand, Save/Load über SharedPreferences + JSON, Dialog über Provider-Schnittstelle mit Fallback.
- GitHub-Workflow `.github/workflows/build-apk.yml`: baut Debug-APK als Artefakt bei Push oder manuellem Lauf.

## Geprüft
- 7 Python-Tests bestanden: Seed reproduzierbar, 20 Züge ohne Zustandsverlust, Save/Load, 5 Räume bis Sieg, Provider-Fallback ehrlich, kein Raumwechsel bei lebendem Gegner, Endzustand terminal.
- Start bis erste Szene lokal: unter 1 ms (Messkriterium < 10 s erfüllt).
- Simulierter kompletter Durchlauf mit Seed 42: Dungeon in 28 Schritten beendet, Beute im Inventar.

## Repo & CI
- Öffentliches Repo: https://github.com/derleiti/ai-adventure (main)
- Commit 0f8cc5a: Slice 1. Erster CI-Lauf rot: Gradle 9.9.3 vertrug das einzeilige buildscript nicht.
- Commit 88310ab: Build-Dateien mehrzeilig, Gradle 8.7 gepinnt. CI-Lauf 49249532206 grün: Kerntests + assembleDebug + APK-Artefakt.
- Debug-APK 0.1.0 gebaut und geprüft (13.273 Bytes, SHA256 e5e636d478b56faa0eac2d2e3eb767750f77fb231315c0287d39357abf1ad071), liegt lokal in `releases/`.

## Offen / ehrlich
- APK noch nicht auf dem Pixel installiert und hardwaregetestet.
- LLM-Anbindung (NVIDIA NIM schnell/groß), Szenenbilder, Sprache/Mikrofon und Autopilot sind Schnittstelle bzw. Konzept, noch nicht live verdrahtet.
- Kein Tag/Release ohne Markus' Go. Lizenz noch zu entscheiden.

## 2026-12-14 — Slice 0 + 1 (v0.5.0)

Review finding (verified live): the shipped app never reached the LLM.
Default endpoint was `https://api.ailinux.me/v1/client/chas` (HTTP 404)
and every model name was misspelled `misral/minisral-*` (HTTP 403);
the blind English word replacement had also corrupted code and text
(`Youngeon`, `roands`, `Cultis`, `alreadyend`, gibberish personas) and
`versionName` still said 0.1.8. The gamemaster therefore always fell
back to local tables — the same lines every run.

Slice 0 (truth): endpoint `.../client/chat`, models
`mistral/ministral-3b-latest` / `mistral/mistral-medium-latest`
(verified HTTP 200, guest tier), personas rewritten in clean English,
corruption tokens fixed, stored broken settings migrated on load,
exactly one generation call per dungeon, gamemaster errors shown in
the game log instead of swallowed, honest `versionName 0.5.0`, CI
corruption guard.

Slice 1 (asset schema v1, `docs/DUNGEON_SCHEMA.md`): one dungeon
structure, two producers — LLM gamemaster or procedural fallback.
Validator/repair in `core/dungeon.py` (Python truth, 5 new tests,
56 total) and Java mirror `Dungeon.java`; exactly 10 rooms, room 5
elite, room 10 boss, caps for trader/shrine/wanderer, at least 5
combat rooms, enum repair, digit-stripped dialogue, unknown skill
scrolls rejected. Dungeon is structured state (no flattened script
strings), secret shown as hint only, full asset persisted in
save/load. Next: Slice 2 makes the asset drive encounters/enemies.

## 2026-12-14 — Slice 2 (v0.6.0): the asset drives the rooms

Probe play of 0.5.0 on the Pixel verified the LLM dungeon live
("The Forgotten Hive", boss Queen Vexis the Honeyed, contextual
English enemy dialogue, LEGENDARY COMBO). Findings: script did not
yet steer encounters (room 2 was a table Cave Spider), German
remnants in UI/log, stale subtitle queue.

Slice 2: spawnRoom reads the dungeon asset — encounter type, room
title, speaker, enemy archetype (stat block) + display name, taunt;
elite room 5 and boss room 10 scale in the state machine (boss named
from the asset, minions), one 10-room clock (depth = passage, no
more 5-room throne cycle), passage trader is an extra room that does
not consume a script room, secret reward granted once on leaving a
resolved room (pay costs gold, kill needs the win), event/rest rooms
playable, palette drives scene colours, next dungeon prefetched from
room 8 so the passage has no waiting moment. German UI/log cleanup
(AC instead of RK, English item bases, special display names),
subtitle queue capped at the latest 3 sentences. Python mirror +
6 new tests, 62 total. Next: Slice 3 companion fates.

## 2026-12-14 — Slice 2.1 (v0.6.1): Combat Integrity

Boss/elite modifiers no longer leak into minion attacks or promoted
enemies. Weak parties get fewer boss minions; gold is not combat power.
Fixed Java companion revive field indices, downed hero wait rounds,
missing demon attack bonus, enemy status persistence and passage trader
room accounting. Invalid skill/scroll actions are guarded; recent
battle lines are persisted and normalized to suppress repeats.
Free speech no longer invokes substring commands in the Android UI;
explicit slash skill commands use the combat flow.

Server checks: 70 Python tests and Java combat regression harness
(including 100 minion damage seeds) passed. CI now runs the Java
harness with a checksum-pinned JSON dependency before Android build.
Phone sync manifest contains 22 files and checks test exit status.
Android hardware probe, CI result and phone sync are separate gates,
not asserted by these server tests. Remaining: actual secret triggers,
full English cleanup, Java/Python parity beyond these regressions,
balance playtesting, companion fates. No release or tag created.

## 2026-12-14 — v0.6.2: Lossless journal and clicker UI

Unified scrollable journal replaces the three-sentence subtitle queue and
eight-entry combat preview. All saved text remains available. Recycled rows,
All/Dialogue/Combat/Loot/Story filters, independent fullscreen filters,
Latest navigation, compact HUD and scrollable party/quest details.
Inventory actions remain above the scrollable item details; loot no longer
opens a mandatory modal after each fight. Explicit journal tags persist
without changing combat rules; legacy tags are inferred from existing text.
Server checks: 70 Python tests, Java combat regression and journal tests
(long narrative, 1000 events, filter overlap, legacy and malformed metadata).
Physical Android layout/keyboard checks remain required. Audio feedback
and persistent companion progression are still separate future slices.

## 2026-12-15 — v0.6.3: Revive economy and narrative continuity

Revive scrolls: 4% per actual monster death, maximum five, Mira sells
for 120 gold. Full pouch prevents purchase without spending gold.
Legacy saves clamp excess with a journal notice. Chapter chronicle
preserves six previous outcomes; separate bounded dialogue, story and
combat context is sent to the LLM. Dialogue requests are serialized and
stale run/room callbacks discarded. Named party members can answer battle
lines. Gamemaster is instructed to continue the campaign without inventing
mechanical outcomes. Server: 74 Python tests and Java harness passed;
384 drops in 10000 simulated kills. Android CI, hardware play and phone
sync are separate verification gates. Audio and artwork integration remain open.

## v0.6.4: Fullscreen merchant

Mira opens a dedicated fullscreen scrollable shop once per visit, including
restored saves. Fixed balance, transaction feedback and exit controls;
full-width offers, affordability and revive-cap checks, stock, hiring and
services. Bag and journal remain accessible; closing the shop for dialogue
does not end the visit. Existing economy rules unchanged. Server core tests
(74 Python and Java regression harness) passed; Android build and device
layout validation remain separate gates. Background art and audio remain open.

## 0.6.5 — Gameplay feedback and audio
Multi-select journal filters, latest-follow behavior, quick combat potions
and Brumo healing, local room numbering, six music tracks and seven effects.
Independent persistent audio volumes. 74 Python tests and Java harness pass.
All Ogg files decode successfully. Android CI and physical playback pending.
Binary audio assets are in Git; the text-only phone sync does not copy them.
Generated background art is not yet transferred or integrated.

## 0.6.6 / build 36 — integration candidate
Snapshots, RNG resume, save transfer, GitHub updater client, guest model
catalog, five rarities, party equipment profiles and scaling, companion
affixes and optional leaderboard client/server. 74 Python tests, Java
combat/journal/snapshot/equipment suites and leaderboard tests passed.
Public deployment, stable signing, background art and physical device
verification remain pending. This is a debug integration candidate,
not the final signed release.
