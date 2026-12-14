# Dungeon Asset Schema v1

One structure, two producers: the LLM gamemaster (Mistral Medium via
TriForce client chat, guest tier, no key in the app) and the procedural
fallback generator. Both produce exactly this shape; the state machine
validates and repairs it and derives every number itself. Assets carry
names, lines and enum types — never stats, damage, loot values or prices.

Implementations (same enums, same rules):
- Python truth: `core/dungeon.py` (`validate_dungeon`,
  `procedural_dungeon`, `room_line`), tested in `tests/test_engine.py`.
- Java mirror: `Dungeon.java` (`Dungeon.validate`, `Dungeon.procedural`,
  `roomLine`), applied via `GameState.applyDungeon`.

## Shape

```json
{
  "schema": 1,
  "title": "dungeon title", "area": "area", "boss": "named boss",
  "quest": "legendary quest", "party_quest": "party fate quest",
  "intrigue": "secret intrigue",
  "palette": "crypt|ember|frost|swamp|void|honey",
  "image_prompt": "scene image prompt",
  "skill_scroll": "one of the 12 learnable skill names",
  "rooms": [{
    "title": "room title",
    "type": "combat|elite|boss|trader|shrine|wanderer|crossroads|event|rest",
    "speaker": "speaker name", "line": "spoken dialogue line",
    "enemy": {"archetype": "goblin|skeleton|spider|cultist|orc|golem|beast|wraith",
              "name": "enemy name", "taunt": "enemy taunt"},
    "secret": {"hint": "visible hint",
               "trigger": "search|negotiate|kill|pray|pay",
               "reward": "chest|scroll|potion|gold|reputation|none"},
    "loot_theme": "one word", "image_prompt": "room image prompt"
  }]
}
```

## Validation rules (state machine)

- Exactly 10 rooms: short lists are padded from the procedural dungeon
  for the same seed, long lists truncated.
- Room 5 is `elite`, room 10 is `boss` (enforced, whatever was sent).
- At most one `trader`, one `shrine`, one `wanderer`; extras become
  `event`. At least 5 combat rooms (`combat|elite|boss`); `event`,
  `crossroads` and `rest` rooms are converted first.
- Enum fields outside their set fall back to the procedural value.
- Dialogue text is digit-stripped and length-capped; unknown
  `skill_scroll` names are rejected (no scroll granted).
- Field-level repair instead of rejection: a half-broken LLM answer
  still yields a playable, varied dungeon. Non-JSON or unreachable
  gamemaster falls back to the procedural producer, with the error
  shown in the game log (never silent).
- The full dungeon asset is persisted in save/load.

## Budget

One generation call per dungeon (New Run and each 10-room passage),
output cap 2500 tokens, model chain Mistral Medium → Mistral Small →
configured dialogue model. Dialogue stays at 180 tokens on the fast
model. All guest tier; no key in app or repo.

## Next slice

Slice 2 makes the asset drive the rooms: encounter type, enemy
name/taunt, boss name, speaker subtitle and secret trigger/reward come
from the room asset; archetype stats come from the state machine.
