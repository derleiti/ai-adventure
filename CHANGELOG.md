# Changelog

## Unreleased
- Camp research overhaul (#15): research always available, open campfire is a bonus (cheaper, 8 instead of 10 rooms) instead of a gate; camp shows 10 generated projects (3 skill, 3 scroll, 2 item, 1 camp, 1 wild card) with real effect, rarity, cost and duration; camp policy (forge/element) biases the board and forged gear, saved in the save.
- Truth-in-UI (#16): skill-tree nodes show name + real effect, the four dead nodes (loot_sense, boss_hunter, alliance_voice, demon_pact) now act; party-skills button counts filled slots; amulet text says mana focus (hero +max mana) instead of promising companion max mana.

## 0.9.9

- Hotfix (PR #30): Game settings is scrollable within a bounded dialog, so Save/Cancel stay visible after the automatic update-check option was added. The automatic check remains off by default; nothing is downloaded or installed automatically.

Update from 0.9.8 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.8

- Optional automatic update check (PR #29): off by default, enable in Game settings; checks at most once per 24 hours on open/resume and only shows a notice. Nothing is downloaded or installed automatically; updates still use the verified manual path with Android confirmation.

Update from 0.9.7 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.7

- Effect DSL: skills/scrolls as data with target, rarity, scaling and side effects; cap validation (power budget per tier, no free overpowered effects, cost/cooldown ratio) in forge and save load.
- Save recovery: over-cap or damaged generated records are clamped/re-derived individually instead of rejecting the whole save; journal note confirms progress is intact.
- Compact registry records keep large saves far below the read limit.

Update from 0.9.6 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.6

- Research cards tell the truth: card values (kind, element, rarity, power) are saved with the project and delivered exactly on completion for skill, scroll and item projects.
- Boss Hunter damage is shown correctly in combat messages, including the +3 note.

Update from 0.9.5 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.5

- Camp research overhaul (issue #15): research always available, campfire is a bonus instead of a gate; 10 generated projects to choose from (skill/scroll/item/camp/wild card) with real effects, numbers, rarity, cost and duration; camp forge policy and element doctrine bias the board.
- Truth-in-UI (issue #16): skill tree shows names and real effects, previously dead nodes now work (loot gold, boss damage, visitor reward, demon charge), honest slot counting and amulet text.

Update from 0.9.4 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.4

- Autopilot boss hard stop: every unresolved boss room stops the autopilot before fight/negotiate/pay/continue, journal-visible with boss name and room, persisted, with burst guard (PR #19).
- Smart Attack reserves Demon Form for boss rooms or party HP at/below 35%; manual use unchanged.
- Model honesty: dialogue test reports an unlisted preference and names the active model; dialogue token budget 512 (1024 for reasoning models).
- Camp no longer shows an empty World row (PR #21).

Update from 0.9.3 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.3

- Restores AI dialogue and dungeon generation with TriForce verified free models (PR #13 inference fix on top of 0.9.2).
- Main now contains the full 0.9.0-0.9.2 camp/generative stack plus updated README and asset licensing.
- No gameplay balance change beyond the inference fix; camp research overhaul and truth-in-UI fixes are tracked as issues #15 and #16.

Update from 0.9.2 in Game settings -> Check for updates. Keep your existing installation to retain your saves.

## 0.9.2

- Jorin tells one of four rotating stories per visit. Gain one Camp XP up to the cap. A Charisma result of 12 or higher earns a healing potion even if you have some already. At capacity, the normal overflow sale applies.
- You can still chat, hire a companion or end the dialogue after the story. Reloading preserves the result. Older saves allow one story on the current visit.
- A peaceful resolution with the boss opens camp. AI fallback stays within the verified free chat catalog. Model task descriptions help rank candidates when the server supplies them.

Update from 0.9.1 in Options → Check for updates. Keep your existing installation to retain your saves.

## 0.9.1

- Attack, Defense and Heal now lead the swipe bar. Swipe for manual skills and scrolls.
- Manage the party in Camp. Assign two attack, two defense and two healing skills across the group. Other learned skills stay in reserve.
- Research takes ten completed rooms. One project can run at a time.
- Helping a visitor starts a quest in the current adventure. Win a fight or negotiate successfully to complete it. Existing rescue dungeons can still be finished.

Update directly from 0.9.0 without uninstalling. Export your adventure first if you want a backup.

## 0.9.0

Research new skills around the campfire, find gear with party set bonuses and take visitors on two-room rescue missions. Generated techniques appear in the manual skill bar and smart actions. The game engine determines costs, rolls and effects.

- Saves now include generated designs, world triggers and companion retirements.
- Model selection uses TriForce's verified free catalog. Offline generation remains available.
- Optional autopilot can continue after the app process exits. Android schedules background actions at intervals of 15 minutes or longer. The party can die. Notifications are optional.

Update in place from 0.8.1. Export your adventure first if you want to keep a backup for the older version. Older builds cannot read generated skills.

## 0.8.1
- Smart Attack/Defense/Heal replace the old Heal/Mana/Brumo-Heal buttons under the scrollable skill bar; no extra button row.

## 0.8.0
- Smart buttons Attack / Defense / Heal pick the most useful available skill or scroll by situation and cooldown (random among the top choices); manual skill selection stays below them.
- Heal and mana potions restore 35-45% of the target's maximum; Smart Heal goes most-wounded first and uses a potion when critical.
- Campfire visitors arrive with loot to help out (potions, combat or skill scrolls); smart-button use drives skill research (camp XP).

## 0.7.2 (build 43)

- Segment names now appear once, on the HP bar; the MP bar below shows values only (party and enemies).
- Fix: Brumo HP segment showed the mana maximum (e.g. HP 85/6); now shows the real HP maximum.
- Top bar buttons compacted so the settings gear is no longer cut off.
- Layout uses the full screen: tighter status zone, lower buttons, journal stage with guaranteed minimum height instead of being squeezed away.

## 0.7.1 (build 42)

- Segmented bars rebuilt: fixed allocation of exactly 5 equal slots for party and enemy group, black dividers, name plus HP/MP values inside each clearly separated segment; benched companions no longer occupy a combat slot, empty slots stay visible.
- Enemies have real mana/energy with their own segmented mana bar; enemy special attacks cost energy and become weaker attacks when energy runs out.
- Mana is energy: fast regeneration every turn for party and enemies. Skills with partial energy cast weaker instead of being rejected; with almost no energy a spell fizzles into a desperate different strike.
- Irritation: taking hits and fizzled spells build irritation; low energy plus irritation grants noticeable HP toughness and boils over into healing.

## 0.7.0 (build 41)

- Campfire world: after every defeated arch-enemy a feast and rolling camp open; people who heard of the heroic deed seek the campfire and ask for help (real rewards, reputation, alliances).
- Group manager: roster vs active party (max 5), bench/activate companions at camp; benched companions rest and recover. Non-combat allies (cook, smith, scout, healer, merchant, scholar, driver) travel with the camp and give real bonuses.
- Internal Game-MCP: the gamemaster proposes allowlisted tool calls (strangers, allies, variables, triggers, focus, camp events, experience); the engine validates caps, saves the run and enforces triggers.
- Style setting at new game: Dark Fantasy, Cyberpunk, Knight Age, A-Team or custom prompt; mechanics and highscore stay identical. Prompt focus can be re-set anytime (hunt, loot, boss, wealth, cohesion, dialogue).
- Attack is a party spell volley weighted by gear; set-item bonuses and a campfire skill tree grown from experience/discussions.
- Autopilot: reduced-time play with policy (cautious/balanced/reckless), action budget, notifications and hard stops at boss/camp; hardcore death remains possible.
- Default model is now mistral/mistral-small-latest (changeable in options); gamemaster stays Mistral Medium with Small fallback.
- New procedurally generated CC0 sound samples (campfire, coin, scroll, feast); existing retro music retained. Pixel hardware test by Markus pending.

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
