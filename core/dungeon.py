"""Dungeon asset schema v1: one structure, two producers.

The LLM gamemaster and the procedural fallback generator both produce
exactly this shape. The state machine validates and repairs it here and
derives every number itself; assets carry names, lines and enum types,
never stats. Java mirror: Dungeon.java (same enums, same rules).
"""
from __future__ import annotations

import random

SCHEMA = 1
ROOM_TYPES = ("combat", "elite", "boss", "trader", "shrine", "wanderer",
              "crossroads", "event", "rest")
COMBAT_TYPES = ("combat", "elite", "boss")
ARCHETYPES = ("goblin", "skeleton", "spider", "cultist", "orc", "golem",
              "beast", "wraith")
PALETTES = ("crypt", "ember", "frost", "swamp", "void", "honey")
SECRET_TRIGGERS = ("search", "negotiate", "kill", "pray", "pay")
SECRET_REWARDS = ("chest", "scroll", "potion", "gold", "reputation", "none")
SKILL_SCROLL_NAMES = ("Whirlwind", "Fireball", "Ice Lance", "Shadow Step",
                      "Blood Rage", "Thunder Fist", "Poison Arrow",
                      "Honey Rain", "Shield Wall", "Stone Skin",
                      "Flame Blade", "Bear Blessing")

_ARCHETYPE_NAMES = {"goblin": "Goblin", "skeleton": "Skeleton",
                    "spider": "Cave Spider", "cultist": "Cultist",
                    "orc": "Orc", "golem": "Stone Golem",
                    "beast": "Feral Beast", "wraith": "Wraith"}
_DEFAULT_TAUNTS = {
    "goblin": "Something shiny in your pocket? Hand it over!",
    "skeleton": "Your bones will join mine soon.",
    "spider": "Hiss... fresh food in my web.",
    "cultist": "The abyss has already seen you.",
    "orc": "Small hero. Big mistake.",
    "golem": "STONE. STAYS. STONE.",
    "beast": "It circles, hungry and patient.",
    "wraith": "Your warmth... give it to me.",
}


def clean_text(value, limit=140, strip_digits=True):
    text = str(value or "").strip()
    if strip_digits:
        text = "".join(c for c in text if not c.isdigit())
    text = " ".join(text.split())
    return text[:limit].strip()


def _clean_room(raw, index, fallback_room):
    room = raw if isinstance(raw, dict) else {}
    fb = fallback_room or {}
    rtype = str(room.get("type", "")).strip().lower()
    if rtype not in ROOM_TYPES:
        rtype = fb.get("type", "combat")
    enemy_raw = room.get("enemy") if isinstance(room.get("enemy"), dict) else {}
    fb_enemy = fb.get("enemy") or {}
    archetype = str(enemy_raw.get("archetype", "")).strip().lower()
    if archetype not in ARCHETYPES:
        archetype = fb_enemy.get("archetype") or ARCHETYPES[index % len(ARCHETYPES)]
    enemy = {
        "archetype": archetype,
        "name": clean_text(enemy_raw.get("name"), 48)
                or fb_enemy.get("name") or _ARCHETYPE_NAMES[archetype],
        "taunt": clean_text(enemy_raw.get("taunt"), 140)
                 or fb_enemy.get("taunt") or _DEFAULT_TAUNTS[archetype],
    }
    secret_raw = room.get("secret") if isinstance(room.get("secret"), dict) else {}
    fb_secret = fb.get("secret") or {}
    trigger = str(secret_raw.get("trigger", "")).strip().lower()
    reward = str(secret_raw.get("reward", "")).strip().lower()
    secret = {
        "hint": clean_text(secret_raw.get("hint"), 140) or fb_secret.get("hint", ""),
        "trigger": trigger if trigger in SECRET_TRIGGERS
                   else fb_secret.get("trigger", "search"),
        "reward": reward if reward in SECRET_REWARDS
                  else fb_secret.get("reward", "none"),
    }
    return {
        "title": clean_text(room.get("title"), 64) or fb.get("title", "Dark Room"),
        "type": rtype,
        "speaker": clean_text(room.get("speaker"), 48) or fb.get("speaker", "Gamemaster"),
        "line": clean_text(room.get("line"), 200) or fb.get("line", ""),
        "enemy": enemy,
        "secret": secret,
        "loot_theme": clean_text(room.get("loot_theme"), 48) or fb.get("loot_theme", ""),
        "image_prompt": clean_text(room.get("image_prompt"), 200, strip_digits=False)
                        or fb.get("image_prompt", ""),
    }


def validate_dungeon(data, seed=0, chapter=1):
    """Normalize any producer output into a valid schema-v1 dungeon.

    Field-level repair instead of rejection: missing/invalid fields fall
    back to the procedural dungeon for the same seed, so a half-broken
    LLM answer still yields a playable, varied dungeon. Structural rules
    are enforced: exactly 10 rooms, room 5 elite, room 10 boss, at most
    one trader/shrine/wanderer, at least 5 combat rooms.
    """
    fallback = procedural_dungeon(seed, chapter)
    if not isinstance(data, dict):
        return fallback
    raw_rooms = data.get("rooms") if isinstance(data.get("rooms"), list) else []
    rooms = []
    for i in range(10):
        raw = raw_rooms[i] if i < len(raw_rooms) else None
        rooms.append(_clean_room(raw, i, fallback["rooms"][i]))
    rooms[4]["type"] = "elite"
    rooms[9]["type"] = "boss"
    for capped in ("trader", "shrine", "wanderer"):
        seen = False
        for room in rooms:
            if room["type"] == capped:
                if seen:
                    room["type"] = "event"
                seen = True
    combat = sum(1 for r in rooms if r["type"] in COMBAT_TYPES)
    for room in rooms:
        if combat >= 5:
            break
        if room["type"] in ("event", "crossroads", "rest"):
            room["type"] = "combat"
            combat += 1
    palette = str(data.get("palette", "")).strip().lower()
    skill = clean_text(data.get("skill_scroll"), 40)
    return {
        "schema": SCHEMA,
        "title": clean_text(data.get("title"), 80, strip_digits=False) or fallback["title"],
        "area": clean_text(data.get("area"), 64) or fallback["area"],
        "boss": clean_text(data.get("boss"), 64) or fallback["boss"],
        "quest": clean_text(data.get("quest"), 160) or fallback["quest"],
        "party_quest": clean_text(data.get("party_quest"), 160)
                       or fallback["party_quest"],
        "intrigue": clean_text(data.get("intrigue"), 200) or fallback["intrigue"],
        "palette": palette if palette in PALETTES else fallback["palette"],
        "image_prompt": clean_text(data.get("image_prompt"), 240,
                                   strip_digits=False) or fallback["image_prompt"],
        "skill_scroll": skill if skill in SKILL_SCROLL_NAMES else "",
        "rooms": rooms,
    }


_THEMES = [
    ("crypt", "The Forgotten Crypt", "The Hollow Warden",
     "Recover the Honey Crown from the warden's vault.",
     "Someone in the party owes the dead a name."),
    ("ember", "The Ember Depths", "Ashmother Vex",
     "Steal the Ember Heart before it hatches.",
     "The cult is not hunting you. It is herding you."),
    ("frost", "The Frost Vault", "King of the Ninth Winter",
     "Melt the frozen oath that binds the party.",
     "A companion's revenge sleeps under the ice."),
    ("swamp", "The Drowned Roots", "Mother of Leeches",
     "Cut the root that drinks the village dry.",
     "The trader's map was drawn by the swamp itself."),
    ("void", "The Starless Shaft", "The Listener Below",
     "Silence the bell that calls things upward.",
     "Every secret here was spoken by a future corpse."),
    ("honey", "The Honeydark Hive", "Queen of the Bitter Comb",
     "Take the royal comb and outrun the swarm.",
     "Brumo knows this place. He will not say why."),
]
_ROOM_TITLES = ["Broken Stair", "Torchlit Hall", "Flooded Cellar",
                "Whispering Gallery", "Old Shrine", "Collapsed Bridge",
                "Bone Pantry", "Mirror Room", "Guard Post", "Deep Door",
                "Ash Kitchen", "Silent Chapel", "Trap Corridor",
                "Sunken Library", "Iron Gate"]
_SPEAKERS = ["Brumo", "A voice in the dark", "The walls", "An old carving",
             "Brumo", "Something unseen"]
_LINES = ["Honey in the air. And trouble. Both close.",
          "This place remembers being robbed. It is ready this time.",
          "Stay behind me, Spetzl. Quality control goes first.",
          "The dark here has teeth and a schedule.",
          "Something scratched a warning here. Then scratched it out.",
          "I smell gold, fear, and old soup."]
_SECRET_HINTS = ["A loose stone breathes cold air.",
                 "Scratches point behind the altar.",
                 "One torch burns against the draft.",
                 "The floor sounds hollow near the wall.",
                 "A carved eye watches one corner only.", ""]
_TYPE_PATTERNS = [
    ["combat", "crossroads", "combat", "wanderer", "elite",
     "combat", "shrine", "combat", "event", "boss"],
    ["combat", "combat", "trader", "combat", "elite",
     "crossroads", "combat", "event", "combat", "boss"],
    ["event", "combat", "combat", "shrine", "elite",
     "combat", "wanderer", "combat", "rest", "boss"],
    ["combat", "wanderer", "combat", "crossroads", "elite",
     "combat", "combat", "trader", "event", "boss"],
]
_NAME_PARTS = ["Ash", "Bone", "Gloom", "Thorn", "Rust", "Night", "Grave",
               "Ember", "Frost", "Mire"]


def procedural_dungeon(seed, chapter=1, difficulty="fair"):
    """Offline fallback producer: same schema, seeded, always valid."""
    rng = random.Random(seed * 1000003 + chapter * 10007)
    palette, area, boss, quest, intrigue = _THEMES[rng.randrange(len(_THEMES))]
    pattern = list(_TYPE_PATTERNS[rng.randrange(len(_TYPE_PATTERNS))])
    titles = rng.sample(_ROOM_TITLES, 10)
    rooms = []
    for i, rtype in enumerate(pattern):
        archetype = rng.choice(ARCHETYPES)
        name = (f"{rng.choice(_NAME_PARTS)}-{_ARCHETYPE_NAMES[archetype]}"
                if rtype in COMBAT_TYPES else _ARCHETYPE_NAMES[archetype])
        if rtype == "boss":
            name = boss
            archetype = rng.choice(("golem", "wraith", "cultist", "orc"))
        rooms.append({
            "title": titles[i],
            "type": rtype,
            "speaker": rng.choice(_SPEAKERS),
            "line": rng.choice(_LINES),
            "enemy": {"archetype": archetype, "name": name,
                      "taunt": _DEFAULT_TAUNTS[archetype]},
            "secret": {"hint": rng.choice(_SECRET_HINTS),
                       "trigger": rng.choice(SECRET_TRIGGERS),
                       "reward": rng.choice(SECRET_REWARDS)},
            "loot_theme": rng.choice(_NAME_PARTS).lower(),
            "image_prompt": f"dark fantasy {area.lower()}, {titles[i].lower()}, "
                            f"{palette} palette, painterly, no text",
        })
    return {
        "schema": SCHEMA,
        "title": f"Chapter {chapter}: {area}",
        "area": area,
        "boss": boss,
        "quest": quest,
        "party_quest": "Survive together. Settle old debts on the way.",
        "intrigue": intrigue,
        "palette": palette,
        "image_prompt": f"dark fantasy dungeon, {area.lower()}, {palette} "
                        f"palette, bear companion, painterly, no text",
        "skill_scroll": rng.choice(SKILL_SCROLL_NAMES),
        "rooms": rooms,
    }


def room_line(dungeon, rooms_completed):
    """Subtitle line for the current room. Hint only, never the reward."""
    if not dungeon or not dungeon.get("rooms"):
        return ""
    rooms = dungeon["rooms"]
    room = rooms[min(len(rooms) - 1, rooms_completed % 10)]
    parts = [room["title"]]
    if room.get("line"):
        parts.append(f"{room.get('speaker', 'Gamemaster')}: {room['line']}")
    if room.get("type") in COMBAT_TYPES and room.get("enemy", {}).get("name"):
        enemy = room["enemy"]
        parts.append(f"Enemy: {enemy['name']} - {enemy.get('taunt', '')}".strip())
    hint = (room.get("secret") or {}).get("hint", "")
    if hint:
        parts.append(f"Secret hint: {hint}")
    return " · ".join(p for p in parts if p)
