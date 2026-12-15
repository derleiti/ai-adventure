"""AI Adventure core. State machine is truth; LLMs only narrate.

Slice 1.6: endless game. Clearing the throne room opens the next Ebene
(depth) with a new theme, scaled enemies and freshly rolled loot. Death
ends the run; a new seed starts a new run with new assets. The gamemaster
loot tables live here and are rolled with dice in code, so item stats are
real state the LLM can narrate but never invent or change.
"""
from __future__ import annotations
import json, random, re
from dataclasses import dataclass, field, asdict
try:
    from dungeon import validate_dungeon, procedural_dungeon, room_line
except ImportError:  # package-style import
    from core.dungeon import validate_dungeon, procedural_dungeon, room_line

ENEMY_TYPES = {
    "goblin": {"hp": 14, "ac": 11, "dmg": (1, 6), "name": "Goblin"},
    "skeleton": {"hp": 18, "ac": 12, "dmg": (1, 8), "name": "Skelett"},
    "spider": {"hp": 12, "ac": 13, "dmg": (1, 6), "name": "Höhlenspinne"},
    "orc": {"hp": 22, "ac": 12, "dmg": (2, 8), "name": "Ork"},
    "cultist": {"hp": 16, "ac": 12, "dmg": (2, 7), "name": "Kultist"},
    "golem": {"hp": 30, "ac": 14, "dmg": (3, 10), "name": "Steingolem"},
    "beast": {"hp": 20, "ac": 12, "dmg": (2, 7), "name": "Feral Beast"},
    "wraith": {"hp": 16, "ac": 13, "dmg": (2, 8), "name": "Wraith"},
}
# Enemy per room; the throne room always holds a boss-tier enemy.
ROOM_ENEMIES = ["goblin", "spider", "skeleton", "cultist", "golem"]
ROOMS = [
    ("Eingangshalle", "Fackeln flackern. Brumo schnuppert Honig in der Luft."),
    ("Bibliothek", "Staubige Regale, ein Flüstern zwischen den Seiten."),
    ("Krypta", "Kalte Luft. Knochen klappern in der Dunkelheit."),
    ("Schatzkammer", "Gold glänzt, aber etwas bewacht es."),
    ("Thronsaal", "Der letzte Gegner dieser Ebene wartet. Brumo stellt sich neben dich."),
]
# Every Ebene re-rolls its assets: theme, room flavour, loot.
THEMES = [
    ("Vergessene Krypta", "Kalte Luft, alte Knochen, ein Hauch Honig."),
    ("Glut-Tiefen", "Hitze flimmert, Asche rieselt von der Decke."),
    ("Eisgewölbe", "Reif auf den Wänden, jeder Atemzug eine Wolke."),
    ("Wurzel-Labyrinth", "Wurzeln brechen durch Stein, es riecht nach Wald."),
    ("Schatten-Festung", "Fackeln brennen blau, Schatten bewegen sich falsch."),
]

# Every 10 completed rooms the gamemaster expands and re-rolls the tables:
# new enemy variants, new loot affixes, a new story chapter, new scenery.
CHAPTER_ENEMY_ADJ = ["Asche", "Frost", "Schatten", "Dornen", "Blut", "Nebel",
                     "Sturm", "Gift", "Knochen", "Glut", "Eis", "Wurzel"]
CHAPTER_LOOT_PREFIX = ["Aschen", "Frost", "Schatten", "Dornen", "Blut", "Nebel",
                       "Sturm", "Gift", "Knochen", "Glut", "Eis", "Wurzel"]
CHAPTER_ARTIFACTS = ["Honigkrone", "Sternensplitter", "Bärenherz", "Tiefenschlüssel",
                     "Mondkelch", "Seelenlaterne", "Weltensamen", "Glutring"]
CHAPTER_PLACES = ["vergessenen Thron", "singenden Abgrund", "stillen Garten",
                  "brennenden Bibliothek", "gefrorenen See", "Wurzelherz"]
CHAPTER_TITLES = ["Das Erwachen", "Die Prüfung", "Der Abstieg", "Das Flüstern",
                  "Die Jagd", "Das Opfer", "Die Rückkehr", "Der Sturm"]

RARITIES = ["gewöhnlich", "ungewöhnlich", "selten", "episch", "legendär"]
RARITY_POWER = dict(zip(RARITIES, (1,2,3,5,7)))
RARITY_VALUE = dict(zip(RARITIES, (8,20,45,100,220)))
ITEM_BASES = {
    "weapon": ["Schwert", "Axt", "Dolch", "Streitkolben", "Speer", "Kriegsbeil"],
    "armor": ["Kettenhemd", "Lederrüstung", "Plattenpanzer", "Schuppenrüstung", "Umhang"],
    "amulet": ["Amulett", "Ring", "Talisman", "Anhänger", "Siegel"],
}
ITEM_PREFIX = {
    "gewöhnlich": ["Alt", "Eisen", "Grau", "Wanderer"],
    "ungewöhnlich": ["Fein", "Stahl", "Wald", "Wächter"],
    "selten": ["Runen", "Silber", "Mond", "Kristall"],
    "episch": ["Drachen", "Sternen", "Sturm", "Seelen"],
    "legendär": ["Götter", "Welten", "Ewigkeits", "Mythen"],
}
ITEM_SUFFIX = ["der Krypta", "des Bären", "der Tiefe", "des Wanderers",
               "der Glut", "des Eises", "der Schatten", "des Honigs"]
# Special properties are mechanics, not flavour: each one changes state.
SPECIALS = {
    "weapon": ["Vampir", "Honigsegen", "Glück"],
    "armor": ["Dornen", "Honigsegen", "Manafluss"],
    "amulet": ["Glück", "Manafluss", "Vampir"],
}
SPECIAL_TEXT = {
    "Vampir": "heilt dich bei jedem Treffer um 1 HP",
    "Honigsegen": "heilt dich bei jedem Sieg um 4 HP",
    "Glück": "+2 auf Verhandeln",
    "Dornen": "wirft 2 Schaden auf den Angreifer zurück",
    "Manafluss": "+1 Mana pro Zug für dich und Brumo",
    "": "keine Spezial-Eigenschaft",
}

# Unified skill system: attack/defend/negotiate/potions are skills like any
# other. Learnable skills drop as Fertigkeitsrollen (skill scrolls) from
# enemies; duplicate scrolls raise the skill level instead of being wasted.
SKILLS = {
    "angriff": {"name": "Angriff", "icon": "⚔", "mana": 0, "cd": 0,
                "desc": "Waffenangriff mit deiner ausgerüsteten Waffe."},
    "verteidigen": {"name": "Verteidigen", "icon": "🛡", "mana": 0, "cd": 1,
                    "desc": "Brumo stellt sich vor dich: nächster Treffer halber Schaden."},
    "verhandeln": {"name": "Verhandeln", "icon": "🤝", "mana": 0, "cd": 2,
                   "desc": "Charisma-Wurf: Frieden, Loot und Ruf – oder Wut."},
    "brumo_heil": {"name": "Brumo: Heilzauber", "icon": "🐻", "mana": 0, "cd": 3,
                   "desc": "Brumo heilt dich für 3 von seinem Mana."},
    "daemonenform": {"name": "Dämonenform", "icon": "😈", "mana": 0, "cd": 0,
                     "desc": "Seelengebundener Dämon: ab 50 Dämonenkraft 3 Runden +6 Schaden und Lebensraub. Sprüche mit Skills laden Kraft."},
    "heiltrank": {"name": "Heiltrank", "icon": "🧪", "mana": 0, "cd": 1,
                  "desc": "Heilt 10-16 HP aus dem Inventar."},
    "manatrank": {"name": "Manatrank", "icon": "🔮", "mana": 0, "cd": 1,
                  "desc": "Füllt dein und Brumos Mana."},
    "wirbelwind": {"name": "Wirbelwind", "icon": "🌪", "mana": 3, "cd": 3,
                   "desc": "Zwei schnelle Hiebe mit Waffenschaden."},
    "feuerball": {"name": "Feuerball", "icon": "🔥", "mana": 4, "cd": 2,
                  "desc": "Magie gegen RK-2, 6-14 Schaden plus Ebene."},
    "eislanze": {"name": "Eislanze", "icon": "❄", "mana": 3, "cd": 3,
                 "desc": "Schaden und Gegner macht nächsten Zug -3 Schaden."},
    "schattenschritt": {"name": "Schattenschritt", "icon": "🌑", "mana": 3, "cd": 4,
                        "desc": "Garantierter Treffer aus dem Schatten, kritisch."},
    "blutrausch": {"name": "Blutrausch", "icon": "🩸", "mana": 0, "cd": 4,
                   "desc": "Opfere 5 HP für einen gewaltigen Hieb."},
    "donnerfaust": {"name": "Donnerfaust", "icon": "⚡", "mana": 4, "cd": 4,
                    "desc": "Schaden und Chance, den Gegner zu betäuben."},
    "giftpfeil": {"name": "Giftpfeil", "icon": "☠", "mana": 2, "cd": 3,
                  "desc": "Treffer plus Gift: Schaden über 3 Züge."},
    "honigregen": {"name": "Honigregen", "icon": "🍯", "mana": 4, "cd": 4,
                   "desc": "Heilt dich und Brumo."},
    "schildwall": {"name": "Schildwall", "icon": "🧱", "mana": 2, "cd": 4,
                   "desc": "Blocken plus kleine Heilung."},
    "steinhaut": {"name": "Steinhaut", "icon": "🪨", "mana": 3, "cd": 5,
                  "desc": "+3 RK für 3 Züge."},
    "flammenklinge": {"name": "Flammenklinge", "icon": "🗡", "mana": 3, "cd": 5,
                      "desc": "Waffe brennt: +4 Schaden für 3 Züge."},
    "baerensegen": {"name": "Bärensegen", "icon": "✨", "mana": 5, "cd": 6,
                    "desc": "Brumos Segen: Heilung, Mana und Ruf-Schutz."},
}
STARTER_SKILLS = ["angriff", "verteidigen", "verhandeln", "brumo_heil", "daemonenform",
                  "heiltrank", "manatrank"]
LEARNABLE_SKILLS = [k for k in SKILLS if k not in STARTER_SKILLS]


def rarity_index(source, roll):
    weights = {"boss": (50,200,400,270,80), "shop": (350,350,220,70,10),
               "mystery": (600,260,100,35,5)}.get(source, (550,280,120,40,10))
    for i, weight in enumerate(weights):
        if roll < weight:
            return i
        roll -= weight
    raise ValueError("Invalid loot roll")


def shop_price(item):
    return 40 + item["power"] * 15 + max(0,item["value"]-11)*2


def roll_item(rng, depth, boss=False, chapter_prefix="", source=None, fixed_slot=None):
    rarity = RARITIES[rarity_index(source or ("boss" if boss else "normal"),rng.randrange(1000))]
    slot = fixed_slot or rng.choice(list(ITEM_BASES))
    power = RARITY_POWER[rarity] + (depth - 1) // 2 + rng.randint(0, 1)
    special = rng.choice(SPECIALS[slot]) if rarity != "gewöhnlich" else ""
    prefix = chapter_prefix if chapter_prefix and rng.randint(1, 100) <= 60 \
        else rng.choice(ITEM_PREFIX[rarity])
    name = f"{prefix}-{rng.choice(ITEM_BASES[slot])} {rng.choice(ITEM_SUFFIX)}"
    return {"name": name, "slot": slot, "rarity": rarity, "power": power,
            "special": special, "value": RARITY_VALUE[rarity] + power * 3}


def item_text(item):
    if not item:
        return "—"
    stat = {"weapon": f"+{item['power']} Schaden", "armor": f"+{item['power']} RK",
            "amulet": f"+{item['power']} Max-Mana"}[item["slot"]]
    special = f", {item['special']} ({SPECIAL_TEXT[item['special']]})" if item["special"] else ""
    return f"{item['name']} [{item['rarity']}, {stat}{special}]"


# Party: start with hero + Brumo, hire companions up to 5 heroes total.
COMPANION_POOL = [
    {"name": "Fenn", "class": "Waldläufer", "hp": 22, "mana": 6, "dmg": (3, 9)},
    {"name": "Sella", "class": "Klerikerin", "hp": 20, "mana": 10, "dmg": (2, 6)},
    {"name": "Rok", "class": "Krieger", "hp": 34, "mana": 4, "dmg": (4, 11)},
    {"name": "Nyx", "class": "Schattenmagierin", "hp": 18, "mana": 12, "dmg": (3, 10)},
    {"name": "Tam", "class": "Barde", "hp": 21, "mana": 8, "dmg": (2, 7)},
]
MAX_PARTY = 5        # hero + Brumo + up to 3 hired companions
MAX_ENEMIES = 5
DOWN_ROUNDS = 10     # fallen heroes sit out 10 rounds or shrine revive
REVIVE_LIMIT = 5
REVIVE_PRICE = 120
REVIVE_DROP_PERCENT = 4

# Combat scrolls: consumables, bought or looted, buff/damage/DoT, single+multi.
COMBAT_SCROLLS = {
    "Feuersturm": "Schaden an allen Gegnern.",
    "Blitzschlag": "Schwerer Schaden an einem Gegner.",
    "Giftwolke": "Gift über mehrere Runden an allen Gegnern.",
    "Bärenmut": "Gruppe macht mehrere Runden mehr Schaden.",
    "Heiliger Segen": "Heilt die ganze Gruppe.",
}

@dataclass
class GameState:
    seed: int
    room: int = 0
    depth: int = 1               # Ebene; endless, rises after the throne room
    player_hp: int = 30
    player_max_hp: int = 30
    player_mana: int = 10
    player_max_mana: int = 10
    companion_hp: int = 24
    companion_max_hp: int = 24
    companion_mana: int = 6
    companion_max_mana: int = 6
    enemy_type: str = "goblin"
    enemy_hp: int = 14
    enemy_max_hp: int = 14
    enemy_ac_bonus: int = 0
    enemy_dmg_bonus: int = 0
    inventory: list = field(default_factory=lambda: ["Heiltrank"])
    items: list = field(default_factory=list)      # unequipped loot
    equipment: dict = field(default_factory=lambda: {
        "weapon": {"name": "Rostiges Schwert", "slot": "weapon",
                   "rarity": "gewöhnlich", "power": 0, "special": "", "value": 2},
        "armor": {"name": "Stoffrüstung", "slot": "armor",
                  "rarity": "gewöhnlich", "power": 0, "special": "", "value": 2},
        "amulet": None})
    gold: int = 0
    kills: int = 0
    monsters_defeated: int = 0
    chapter_chronicle: list = field(default_factory=list)
    loot_claimed: bool = False
    log: list = field(default_factory=list)
    turn: int = 0
    finished: bool = False
    heal_cooldown: int = 0
    guarding: bool = False
    enemy_neutral: bool = False
    enemy_angry: bool = False
    reputation: int = 0
    # Encounter variety: not every room is a fight.
    encounter: str = "combat"   # combat|crossroads|trader|shrine|wanderer
    npc_name: str = ""
    encounter_resolved: bool = False
    skills: list = field(default_factory=lambda: list(STARTER_SKILLS))
    skill_levels: dict = field(default_factory=dict)
    skill_cooldowns: dict = field(default_factory=dict)
    enemy_poison_turns: int = 0
    enemy_stunned: bool = False
    enemy_slowed: bool = False
    stone_skin_turns: int = 0
    flame_blade_turns: int = 0
    rooms_completed: int = 0
    chapter: int = 1
    chapter_title: str = "Kapitel 1: Das Erwachen"
    chapter_goal: str = "Finde: Honigkrone beim vergessenen Thron."
    chapter_enemy_adj: str = ""
    chapter_loot_prefix: str = ""
    enemy_display_name: str = "Goblin"
    party_gear: dict = field(default_factory=dict)
    equipment_profile: str = "Balanced"
    companions: list = field(default_factory=list)      # hired, beyond Brumo
    extra_enemies: list = field(default_factory=list)   # enemy group beyond primary
    player_down: int = 0
    brumo_down: int = 0
    party_buff_turns: int = 0
    last_loot: str = ""
    trader_stock: list = field(default_factory=list)
    passage_trader: bool = False  # after a cleared 10-room passage
    demon_charge: int = 40  # soulbound demon power, charged by battle lines
    demon_form_turns: int = 0
    recent_battle_lines: list = field(default_factory=list)
    # Dungeon asset schema v1 (core/dungeon.py): LLM or procedural
    # producer, validated by the state machine, persisted in save/load.
    dungeon: dict = field(default_factory=dict)
    area_name: str = "Forgotten Crypt"
    boss_name: str = "The Hollow Warden"
    quest_text: str = "Find the Honey Crown"
    party_quest: str = "Survive together"
    dungeon_intrigue: str = ""
    dungeon_palette: str = "crypt"
    image_prompt: str = "dark fantasy crypt, torchlight, bear companion"
    # Slice 2: the asset drives rooms (mirror of GameState.java).
    script_index: int = 0
    current_script_index: int = -1
    room_kind: str = "combat"
    current_room_title: str = ""
    current_taunt: str = ""
    secret_claimed: bool = True

    def __post_init__(self):
        self._rng = random.Random(self.seed)
        if not self.log:
            theme, flavour = self.theme()
            self.log.append(f"Ebene {self.depth}: {theme}. {flavour} {ROOMS[0][1]}")

    def theme(self):
        return THEMES[(self.depth - 1) % len(THEMES)]

    def roll_d20(self): return self._rng.randint(1, 20)

    def _generate_chapter(self):
        """Gamemaster expands loot/enemy/story tables every 10 rooms."""
        rng = random.Random(self.seed + self.chapter * 10007)
        self.chapter_enemy_adj = rng.choice(CHAPTER_ENEMY_ADJ)
        self.chapter_loot_prefix = rng.choice(CHAPTER_LOOT_PREFIX)
        artifact = rng.choice(CHAPTER_ARTIFACTS)
        place = rng.choice(CHAPTER_PLACES)
        self.chapter_title = f"Kapitel {self.chapter}: {rng.choice(CHAPTER_TITLES)}"
        self.chapter_goal = f"Finde: {artifact} beim {place}."
        return (f"Spielmeister: {self.chapter_title}. {self.chapter_goal} "
                f"Neue Gegner-Tabelle: {self.chapter_enemy_adj}-Kreaturen streifen umher. "
                f"Neue Loot-Tabelle: {self.chapter_loot_prefix}-Ausrüstung und "
                f"Fertigkeitsrollen. Die Umgebung verändert sich sichtbar.")

    # --- derived stats: equipment is real, not decoration ---
    def weapon_power(self):
        return (self.equipment.get("weapon") or {}).get("power", 0)

    def armor_power(self):
        return (self.equipment.get("armor") or {}).get("power", 0)

    def player_ac(self):
        return 11 + min(6, self.armor_power()) + (3 if self.stone_skin_turns > 0 else 0)

    def enemy_ac(self):
        return ENEMY_TYPES[self.enemy_type]["ac"] + self.enemy_ac_bonus

    def has_special(self, special):
        return any(item and item.get("special") == special
                   for item in self.equipment.values())

    def luck_bonus(self):
        return 2 if self.has_special("Glück") else 0

    @staticmethod
    def condition(hp, max_hp):
        if hp <= 0: return "Besiegt"
        pct = hp * 100 // max(1, max_hp)
        if pct > 60: return "Gesund"
        if pct > 30: return "Verletzt"
        return "Kritisch"

    @staticmethod
    def percent(value, maximum):
        return max(0, min(100, value * 100 // max(1, maximum)))

    def initiative(self):
        rng = random.Random(self.seed + self.depth * 1009 + self.room * 97)
        order = [("Du", rng.randint(1, 20) + 2),
                 ("Brumo", rng.randint(1, 20) + 1),
                 (ENEMY_TYPES[self.enemy_type]["name"], rng.randint(1, 20))]
        return sorted(order, key=lambda x: -x[1])

    def group_status(self):
        enemy = ENEMY_TYPES[self.enemy_type]
        dmg = enemy["dmg"]
        return {
            "player": {"hp": self.player_hp, "max_hp": self.player_max_hp,
                       "hp_pct": self.percent(self.player_hp, self.player_max_hp),
                       "mana": self.player_mana, "max_mana": self.player_max_mana,
                       "mana_pct": self.percent(self.player_mana, self.player_max_mana),
                       "condition": self.condition(self.player_hp, self.player_max_hp),
                       "ac": self.player_ac()},
            "companion": {"hp": self.companion_hp, "max_hp": self.companion_max_hp,
                          "hp_pct": self.percent(self.companion_hp, self.companion_max_hp),
                          "mana": self.companion_mana, "max_mana": self.companion_max_mana,
                          "mana_pct": self.percent(self.companion_mana, self.companion_max_mana),
                          "condition": self.condition(self.companion_hp, self.companion_max_hp)},
            "enemy": {"name": self.enemy_display_name, "hp": self.enemy_hp, "max_hp": self.enemy_max_hp,
                      "hp_pct": self.percent(self.enemy_hp, self.enemy_max_hp),
                      "ac": self.enemy_ac(),
                      "damage": (dmg[0] + self.enemy_dmg_bonus, dmg[1] + self.enemy_dmg_bonus),
                      "condition": self.condition(self.enemy_hp, self.enemy_max_hp)},
            "initiative": self.initiative(),
            "turn": self.turn, "depth": self.depth, "gold": self.gold,
            "chapter": self.chapter, "rooms_completed": self.rooms_completed,
            "chapter_title": self.chapter_title, "chapter_goal": self.chapter_goal,
        }

    def _attack(self, ac, dmg_range):
        roll = self.roll_d20()
        if roll >= ac:
            return roll, self._rng.randint(*dmg_range)
        return roll, 0

    def _begin_turn(self):
        self.turn += 1
        self.heal_cooldown = max(0, self.heal_cooldown - 1)
        for skill_id in list(self.skill_cooldowns):
            self.skill_cooldowns[skill_id] = max(0, self.skill_cooldowns[skill_id] - 1)
        if self.party_buff_turns > 0:
            self.party_buff_turns -= 1
        if self.demon_form_turns > 0:
            self.demon_form_turns -= 1
        if self.player_down > 0:
            self.player_down -= 1
            if self.player_down == 0 and self.player_hp <= 0:
                self.player_hp = self.player_max_hp // 2
        if self.brumo_down > 0:
            self.brumo_down -= 1
            if self.brumo_down == 0 and self.companion_hp <= 0:
                self.companion_hp = self.companion_max_hp // 2
        for c in self.companions:
            if c.get("down", 0) > 0:
                c["down"] -= 1
                if c["down"] == 0 and c["hp"] <= 0:
                    c["hp"] = c["max_hp"] // 2
        regen = 2 if self.has_special("Manafluss") else 1
        self.player_mana = min(self.player_max_mana, self.player_mana + regen)
        self.companion_mana = min(self.companion_max_mana, self.companion_mana + max(regen,2 if self.companion_special("Brumo","Manafluss") else 1))
        for c in self.companions:
            if c["hp"]>0 and self.companion_special(c["name"],"Manafluss"):c["mana"]=min(c["max_mana"],c["mana"]+1)

    def skill_level(self, skill_id):
        return self.skill_levels.get(skill_id, 1)

    def skills_text(self):
        parts = []
        for skill_id in self.skills:
            sk = SKILLS[skill_id]
            cd = self.skill_cooldowns.get(skill_id, 0)
            parts.append(f"{sk['icon']} {sk['name']} Lv{self.skill_level(skill_id)}"
                         f" ({sk['mana']} Mana" + (f", lädt {cd}" if cd else "") + ")")
        scrolls = [i for i in self.inventory if i.startswith("Fertigkeitsrolle:")]
        return "Fertigkeiten: " + ", ".join(parts) + (
            f". Rollen im Inventar: {scrolls} – 'Rolle lernen' zum Lernen." if scrolls else ".")

    def learn_scroll(self):
        for item in list(self.inventory):
            if item.startswith("Fertigkeitsrolle:"):
                name = item.split(":", 1)[1].strip()
                skill_id = next((k for k, v in SKILLS.items() if v["name"] == name), None)
                if skill_id is None:
                    msg = f"Brumo: Die Rolle '{name}' ist unleserlich. Weg damit."
                    self.inventory.remove(item)
                    self.log.append(msg); return msg
                self.inventory.remove(item)
                if skill_id in self.skills:
                    self.skill_levels[skill_id] = self.skill_level(skill_id) + 1
                    msg = (f"📜 Rolle gelesen: {SKILLS[skill_id]['icon']} {name} steigt auf "
                           f"Level {self.skill_levels[skill_id]}. Stärker als zuvor!")
                else:
                    self.skills.append(skill_id)
                    self.skill_levels[skill_id] = 1
                    msg = (f"📜 Neue Fertigkeit gelernt: {SKILLS[skill_id]['icon']} {name}! "
                           f"{SKILLS[skill_id]['desc']} Sie liegt jetzt in deiner Skill-Leiste.")
                self.log.append(msg); return msg
        msg = "Brumo: Keine Fertigkeitsrolle im Inventar. Gegner droppen sie, Spetzl."
        self.log.append(msg); return msg

    def learn_all_scrolls(self):
        """Consume every skill scroll in the inventory and learn them all."""
        msgs = []
        while any(i.startswith("Fertigkeitsrolle:") for i in self.inventory):
            msgs.append(self.learn_scroll())
        if not msgs:
            msg = "Brumo: Keine Fertigkeitsrollen im Inventar, Spetzl."
            self.log.append(msg); return msg
        return " ".join(msgs)

    def revive_count(self):
        return self.inventory.count("Wiederbelebungsrolle")

    def _monster_defeated(self, name):
        self.monsters_defeated += 1
        if self._rng.randint(1, 100) > REVIVE_DROP_PERCENT:
            return
        if self.revive_count() >= REVIVE_LIMIT:
            self.log.append(f"{name} dropped a Revive Scroll, but your pouch is full (5/5).")
            return
        self.inventory.append("Wiederbelebungsrolle")
        self.log.append(f"Loot: {name} dropped a Revive Scroll ({self.revive_count()}/5).")

    def _damage_monster(self, name, hp, damage):
        next_hp = max(0, hp - max(0, damage))
        if hp > 0 and next_hp == 0:
            self._monster_defeated(name)
        return next_hp

    def _damage_primary(self, damage):
        self.enemy_hp = self._damage_monster(self.enemy_display_name, self.enemy_hp, damage)

    def buy_revive_scroll(self):
        if self.finished or self.encounter != "trader" or self.encounter_resolved:
            return "Mira is not trading right now."
        if self.revive_count() >= REVIVE_LIMIT:
            return "Revive pouch full (5/5). No gold spent."
        return self._buy(REVIVE_PRICE, "Wiederbelebungsrolle")

    def _skill_hit(self, skill_id, ac_mod, dmg_lo, dmg_hi):
        roll = self.roll_d20()
        ac = self.enemy_ac() + ac_mod
        if roll >= ac:
            dmg = self._rng.randint(dmg_lo, dmg_hi) + (self.skill_level(skill_id) - 1) * 2
            if self.flame_blade_turns > 0:
                dmg += 4
            self._damage_primary(dmg)
            return roll, ac, dmg
        return roll, ac, 0

    def prompt_combo_score(self, line):
        words = [w.strip(".,!?").lower() for w in line.split() if w.strip()]
        unique = len(set(words))
        violent = sum(1 for w in words if w in (
            "kill","murder","blood","death","demon","rage","burn","tear",
            "töte","mord","blut","tod","dämon","wut","brenn","reiß"))
        score = min(35, 5 + unique * 2 + violent * 4 + (5 if len(line) > 40 else 0))
        tier = "LEGENDARY" if score >= 30 else "BRUTAL" if score >= 22 else "WILD" if score >= 15 else "WHISPER"
        return score, tier

    def accept_battle_line(self, line):
        normalized = re.sub(r"[^\w]+|_", " ", line.lower()).strip()
        if not normalized or normalized in self.recent_battle_lines:
            return 0
        self.recent_battle_lines = (self.recent_battle_lines + [normalized])[-8:]
        score, _ = self.prompt_combo_score(line)
        self.charge_demon(score)
        return score

    def charge_demon(self, amount):
        self.demon_charge = min(100, self.demon_charge + amount)
        return self.demon_charge

    def fighting(self):
        return not self.finished and self.encounter == "combat" and self.enemies_alive() > 0 and not self.enemy_neutral

    def wait_while_down(self):
        if not self.fighting() or self.player_down <= 0:
            return "No downed turn to advance."
        self._begin_turn()
        return "You rise again!" if not self.player_down else f"The party fights on. You are down for {self.player_down} more rounds."

    def use_skill(self, skill_id):
        """Unified entry: every action is a skill with mana/cooldown/level."""
        if skill_id not in SKILLS:
            return "Brumo: Diese Fertigkeit gibt es nicht."
        if skill_id not in self.skills:
            msg = (f"Brumo: {SKILLS[skill_id]['name']} kennst du noch nicht. "
                   "Finde eine Fertigkeitsrolle bei Gegnern.")
            self.log.append(msg); return msg
        if self.finished:
            return "Das Abenteuer ist beendet. Starte einen neuen Durchlauf."
        cd = self.skill_cooldowns.get(skill_id, 0)
        if cd > 0:
            msg = (f"⏳ {SKILLS[skill_id]['icon']} {SKILLS[skill_id]['name']} "
                   f"noch {cd} {'Runde' if cd == 1 else 'Runden'} warten.")
            self.log.append(msg); return msg
        sk = SKILLS[skill_id]
        if sk["mana"] > self.player_mana:
            msg = (f"Brumo: Nicht genug Mana für {sk['name']} "
                   f"({self.player_mana}/{sk['mana']}). Manatrank oder warten.")
            self.log.append(msg); return msg
        combat_only = skill_id not in ("heiltrank", "manatrank", "brumo_heil",
                                       "honigregen", "baerensegen", "verteidigen")
        if combat_only and self.encounter != "combat":
            msg = "Brumo: Kein Kampf hier, Spetzl. Die Fertigkeit wartet auf Gegner."
            self.log.append(msg); return msg
        if self.player_down > 0 or self.player_hp <= 0:
            return "You are down. Let the party fight."
        if skill_id == "heiltrank" and self.heal_target() is None:
            return "Everyone is healthy."
        if skill_id == "manatrank" and self.mana_target() is None:
            return "Mana is full."
        if skill_id == "honigregen" and self.heal_target() is None:
            return "Everyone is healthy."
        if skill_id == "baerensegen" and self.heal_target() is None and self.mana_target() is None:
            return "The party is already full."
        if skill_id not in ("heiltrank", "manatrank", "brumo_heil", "honigregen", "baerensegen") and not self.fighting():
            return "There is no active fight."
        # Cooldowns also apply to dispatched starter skills.
        if skill_id in ("verhandeln", "brumo_heil", "heiltrank", "manatrank") and sk["cd"]:
            usable = True
            if skill_id == "heiltrank": usable = "Heiltrank" in self.inventory
            if skill_id == "manatrank": usable = "Manatrank" in self.inventory
            if skill_id == "brumo_heil":
                usable = (self.companion_mana >= 3 and self.heal_cooldown == 0
                          and self.heal_target() is not None)
            if usable:
                self.skill_cooldowns[skill_id] = sk["cd"]
        if skill_id == "daemonenform":
            if self.demon_form_turns > 0:
                msg = f"😈 Dämon: Ich bin schon wach, Held. Noch {self.demon_form_turns} Runden."
                self.log.append(msg); return msg
            if self.demon_charge < 50:
                msg = (f"😈 Dämon flüstert: Sprich mit mir, wirf Sprüche mit deinen Skills. "
                       f"Dämonenkraft {self.demon_charge}/50.")
                self.log.append(msg); return msg
            self._begin_turn()
            self.demon_charge -= 50
            self.demon_form_turns = 3
            msg = "😈 DÄMONENFORM! Dein innerer Dämon übernimmt: +6 Schaden und Lebensraub für 3 Runden."
            self.log.append(msg); return msg
        if skill_id == "angriff":
            return self.player_attack()
        if skill_id == "verhandeln":
            self._begin_turn()
            self.skill_cooldowns[skill_id] = sk["cd"]
            return self.negotiate()
        if skill_id == "brumo_heil":
            return self.companion_heal_spell()
        if skill_id == "heiltrank":
            return self.use_potion()
        if skill_id == "manatrank":
            return self.use_mana_potion()
        # All remaining skills consume the turn.
        self._begin_turn()
        self.player_mana -= sk["mana"]
        if sk["cd"]:
            self.skill_cooldowns[skill_id] = sk["cd"]
        wp = self.weapon_power()
        lvl = self.skill_level(skill_id)
        if skill_id == "verteidigen":
            self.guarding = True
            msg = "🛡 Verteidigen: Brumo stellt sich vor dich. Nächster Treffer halber Schaden."
        elif skill_id == "wirbelwind":
            total = 0
            for _ in range(2):
                _, _, dmg = self._skill_hit(skill_id, 1, 2 + wp, 7 + wp)
                total += dmg
            msg = f"🌪 Wirbelwind Lv{lvl}: zwei Hiebe für insgesamt {total}. Gegner HP: {self.enemy_hp}"
        elif skill_id == "feuerball":
            roll, ac, dmg = self._skill_hit(skill_id, -2, 6 + self.depth, 14 + self.depth)
            msg = f"🔥 Feuerball Lv{lvl}: Wurf {roll} gegen RK {ac}" + (
                f", Treffer für {dmg}. Gegner HP: {self.enemy_hp}" if dmg else ", verfehlt.")
        elif skill_id == "eislanze":
            roll, ac, dmg = self._skill_hit(skill_id, 0, 4, 10)
            if dmg:
                self.enemy_slowed = True
            msg = f"❄ Eislanze Lv{lvl}: Wurf {roll} gegen RK {ac}" + (
                f", {dmg} Schaden und Gegner verlangsamt (-3 Schaden). HP: {self.enemy_hp}"
                if dmg else ", verfehlt.")
        elif skill_id == "schattenschritt":
            dmg = self._rng.randint(8, 14) + wp + (lvl - 1) * 2
            self._damage_primary(dmg)
            msg = f"🌑 Schattenschritt Lv{lvl}: garantierter kritischer Treffer für {dmg}. Gegner HP: {self.enemy_hp}"
        elif skill_id == "blutrausch":
            self.player_hp = max(1, self.player_hp - 5)
            roll, ac, dmg = self._skill_hit(skill_id, 0, 10 + wp, 18 + wp)
            msg = f"🩸 Blutrausch Lv{lvl}: -5 HP, Wurf {roll} gegen RK {ac}" + (
                f", gewaltiger Hieb für {dmg}. Gegner HP: {self.enemy_hp}" if dmg else ", verfehlt.")
        elif skill_id == "donnerfaust":
            roll, ac, dmg = self._skill_hit(skill_id, 0, 5, 11)
            stunned = bool(dmg) and self._rng.randint(1, 100) <= 60
            if stunned:
                self.enemy_stunned = True
            msg = f"⚡ Donnerfaust Lv{lvl}: Wurf {roll} gegen RK {ac}" + (
                f", {dmg} Schaden" + (" und Gegner betäubt!" if stunned else ".")
                + f" Gegner HP: {self.enemy_hp}" if dmg else ", verfehlt.")
        elif skill_id == "giftpfeil":
            roll, ac, dmg = self._skill_hit(skill_id, 0, 3, 7)
            if dmg:
                self.enemy_poison_turns = 3
            msg = f"☠ Giftpfeil Lv{lvl}: Wurf {roll} gegen RK {ac}" + (
                f", {dmg} Schaden, Gift wirkt 3 Züge. Gegner HP: {self.enemy_hp}"
                if dmg else ", verfehlt.")
        elif skill_id == "honigregen":
            heal = self._rng.randint(8, 13) + (lvl - 1) * 2
            self.player_hp = min(self.player_max_hp, self.player_hp + heal)
            self.companion_hp = min(self.companion_max_hp, self.companion_hp + heal // 2)
            msg = f"🍯 Honigregen Lv{lvl}: +{heal} HP für dich, Brumo heilt mit. Deine HP: {self.player_hp}"
        elif skill_id == "schildwall":
            self.guarding = True
            heal = min(4 + lvl, self.player_max_hp - self.player_hp)
            self.player_hp += heal
            msg = f"🧱 Schildwall Lv{lvl}: Blocken aktiv, +{heal} HP."
        elif skill_id == "steinhaut":
            self.stone_skin_turns = 3
            msg = f"🪨 Steinhaut Lv{lvl}: +3 RK für 3 Züge (jetzt RK {self.player_ac()})."
        elif skill_id == "flammenklinge":
            self.flame_blade_turns = 3
            msg = f"🗡 Flammenklinge Lv{lvl}: Waffe brennt, +4 Schaden für 3 Züge."
        elif skill_id == "baerensegen":
            heal = self._rng.randint(10, 16) + (lvl - 1) * 2
            self.player_hp = min(self.player_max_hp, self.player_hp + heal)
            self.companion_hp = min(self.companion_max_hp, self.companion_hp + heal)
            self.player_mana = self.player_max_mana
            self.companion_mana = self.companion_max_mana
            msg = f"✨ Bärensegen Lv{lvl}: Gruppe +{heal} HP, Mana voll. Brumo brummt zufrieden."
        else:
            msg = "Brumo: Fertigkeit ohne Wirkung? Das melde ich als Bug."
        self.log.append(msg); return msg

    def player_attack(self):
        if self.finished: return "Das Abenteuer ist beendet. Starte einen neuen Durchlauf."
        if self.encounter != "combat":
            msg = "Brumo: Kein Kampf hier, Spetzl. Entscheide dich oder sprich mit den Leuten."
            self.log.append(msg); return msg
        if self.enemy_neutral:
            self.enemy_neutral = False
            self.enemy_angry = True
            self.reputation -= 1
            self.log.append("Du brichst den Frieden. Der Gegner ist wütend! Ruf -1.")
        if self.enemy_hp <= 0:
            msg = "Der Gegner ist schon besiegt. Weiter geht es mit dem nächsten Raum."
            self.log.append(msg); return msg
        if self.player_down > 0 or self.player_hp <= 0:
            return "You are down. Let the party fight."
        self._begin_turn()
        ac = self.enemy_ac()
        wp = self.weapon_power()
        roll, dmg = self._attack(ac, (3 + wp, 10 + wp))
        if dmg and self.flame_blade_turns > 0:
            dmg += 4
        if dmg and self.demon_form_turns > 0:
            dmg += 6
            self.player_hp = min(self.player_max_hp, self.player_hp + 2)
        if dmg:
            self.charge_demon(8)
        self._damage_primary(dmg)
        msg = f"Du würfelst {roll} (gegen RK {ac})" + (
            f" und triffst für {dmg}. Gegner HP: {self.enemy_hp}" if dmg else " und verfehlst.")
        if dmg and self.has_special("Vampir") and self.player_hp < self.player_max_hp:
            self.player_hp += 1
            msg += " Vampir heilt dich um 1 HP."
        self.log.append(msg); return msg

    # --- party & enemy groups ---
    def party_size(self):
        return 2 + len(self.companions)  # hero + Brumo + hired

    def hire_cost(self):
        return 80 + 40 * len(self.companions)

    def hire_companion(self):
        if self.party_size() >= MAX_PARTY:
            msg = f"Brumo: Gruppe voll ({MAX_PARTY} Helden), Spetzl."
            self.log.append(msg); return msg
        cost = self.hire_cost()
        if self.gold < cost:
            msg = f"Anheuern kostet {cost} Gold, du hast {self.gold}."
            self.log.append(msg); return msg
        hired = {c["name"] for c in self.companions}
        cand = next((c for c in COMPANION_POOL if c["name"] not in hired), None)
        if cand is None:
            msg = "Brumo: Niemand mehr anzuheuern."
            self.log.append(msg); return msg
        self.gold -= cost
        self.companions.append({
            "name": cand["name"], "class": cand["class"],
            "hp": cand["hp"], "max_hp": cand["hp"],
            "mana": cand["mana"], "max_mana": cand["mana"],
            "dmg_lo": cand["dmg"][0], "dmg_hi": cand["dmg"][1], "down": 0})
        msg = (f"🎉 {cand['name']} die/der {cand['class']} schließt sich an "
               f"für {cost} Gold! Gruppe jetzt {self.party_size()}/{MAX_PARTY}.")
        self._optimize_gear(self.equipment_profile)
        self.log.append(msg); return msg

    def revive_fallen(self):
        """Prayer shrine: lost heroes come back immediately."""
        revived = []
        if self.player_hp <= 0 or self.player_down > 0:
            self.player_hp = self.player_max_hp // 2; self.player_down = 0
            revived.append("Du")
        if self.companion_hp <= 0 or self.brumo_down > 0:
            self.companion_hp = self.companion_max_hp // 2; self.brumo_down = 0
            revived.append("Brumo")
        for c in self.companions:
            if c["hp"] <= 0 or c.get("down", 0) > 0:
                c["hp"] = c["max_hp"] // 2; c["down"] = 0
                revived.append(c["name"])
        return revived

    def party_power(self):
        """Gear + party + skills: how strong the group really is."""
        living = int(self.player_hp > 0 and self.player_down == 0)
        living += int(self.companion_hp > 0 and self.brumo_down == 0)
        living += sum(c["hp"] > 0 and c.get("down", 0) == 0 for c in self.companions)
        power = living * 10
        power += sum((i or {}).get("power", 0)
                     for i in self.equipment.values())
        power += sum(min(7,i["power"]) for i in self.party_gear.values())
        power += sum(self.skill_levels.get(k, 1) for k in self.skills)
        return power

    def difficulty(self):
        """gentle / fair / elite, scaled to the chapter expectation."""
        expected = 25 + (self.chapter - 1) * 18 + (self.depth - 1) * 10
        power = self.party_power()
        if power < expected * 0.75:
            return "gentle"
        if power > expected * 1.45:
            return "elite"
        return "fair"

    def apply_gamemaster_chapter(self, data):
        """Big-LLM chapter invention, validated by the state machine.

        The gamemaster invents names/story/combo/skill-roll flavour;
        stats, difficulty and drops stay code. Unknown skills rejected.
        """
        if not isinstance(data, dict):
            return ""
        def clean(key, limit=60):
            value = str(data.get(key, "")).strip()
            value = "".join(c for c in value if not c.isdigit())
            return value[:limit]
        title, goal = clean("title"), clean("goal", 90)
        adj, loot = clean("enemy_adj", 24), clean("loot_prefix", 24)
        combo = clean("combo", 90)
        if title:
            self.chapter_title = title
        if goal:
            self.chapter_goal = goal
        if adj:
            self.chapter_enemy_adj = adj
        if loot:
            self.chapter_loot_prefix = loot
        skill = clean("skill", 30)
        note = ""
        if skill in [v["name"] for v in SKILLS.values()]:
            self.inventory.append(f"Fertigkeitsrolle: {skill}")
            note = f" Spielmeister-Rolle: {skill}."
        return (f"Spielmeister-Kapitel: {self.chapter_title}. Ziel: "
                f"{self.chapter_goal}."
                + (f" Gegner-Kombination: {combo}." if combo else "")
                + note)

    def apply_dungeon(self, data):
        """Apply a schema-v1 dungeon asset (LLM or procedural producer).

        Validation/repair lives in core/dungeon.py; stats, loot and
        outcomes stay in the state machine. A valid skill_scroll asset
        grants exactly one scroll; unknown skills were already dropped
        by the validator.
        """
        dungeon = validate_dungeon(data, seed=self.seed, chapter=self.chapter)
        self.dungeon = dungeon
        self.chapter_title = dungeon["title"]
        self.area_name = dungeon["area"]
        self.boss_name = dungeon["boss"]
        self.quest_text = dungeon["quest"]
        self.party_quest = dungeon["party_quest"]
        self.dungeon_intrigue = dungeon["intrigue"]
        self.dungeon_palette = dungeon["palette"]
        self.image_prompt = dungeon["image_prompt"]
        self.script_index = self.rooms_completed % 10
        if self.rooms_completed == 0 and self.kills == 0 \
                and self.enemy_hp >= self.enemy_max_hp:
            self._spawn_room()
        elif self.rooms_completed == 0:
            self.script_index = 1
        note = ""
        if dungeon.get("skill_scroll"):
            self.inventory.append(f"Skill Scroll: {dungeon['skill_scroll']}")
            note = f" Gamemaster scroll: {dungeon['skill_scroll']}."
        return (f"Dungeon generated: {dungeon['title']} · {dungeon['area']} "
                f"· Boss {dungeon['boss']} · Quest: {dungeon['quest']} "
                f"· Intrigue: {dungeon['intrigue']} "
                f"· Rooms scripted: {len(dungeon['rooms'])}." + note)

    def apply_procedural_dungeon(self):
        """Offline fallback: same schema, seeded local tables."""
        return self.apply_dungeon(
            procedural_dungeon(self.seed, self.chapter, self.difficulty()))

    def script_line_for_room(self):
        if not self.dungeon or self.current_script_index < 0:
            return ""
        return room_line(self.dungeon, self.current_script_index)

    def current_script_room(self):
        if not self.dungeon or self.current_script_index < 0:
            return None
        rooms = self.dungeon.get("rooms", [])
        if self.current_script_index >= len(rooms):
            return None
        return rooms[self.current_script_index]

    def enemies_alive(self):
        n = 1 if self.enemy_hp > 0 else 0
        return n + sum(1 for e in self.extra_enemies if e["hp"] > 0)

    def enemy_group_text(self):
        parts = [f"{self.enemy_display_name} HP {self.enemy_hp}/{self.enemy_max_hp}"]
        parts += [f"{e['name']} HP {e['hp']}/{e['max_hp']}"
                  for e in self.extra_enemies if e["hp"] > 0]
        return " · ".join(parts)

    def party_text(self):
        parts = [f"Du HP {self.player_hp}/{self.player_max_hp}"
                 + (f" (gefallen, noch {self.player_down} Runden)" if self.player_down else ""),
                 f"Brumo HP {self.companion_hp}/{self.companion_max_hp}"
                 + (f" (gefallen, noch {self.brumo_down} Runden)" if self.brumo_down else "")]
        for c in self.companions:
            parts.append(f"{c['name']} ({c['class']}) HP {c['hp']}/{c['max_hp']}"
                         + (f" (gefallen, noch {c['down']} Runden)" if c.get("down") else ""))
        return " · ".join(parts)

    def _promote_enemy(self):
        """Primary dead but group alive: next enemy steps forward."""
        if self.enemy_hp > 0:
            return ""
        alive = [e for e in self.extra_enemies if e["hp"] > 0]
        if not alive:
            return ""
        nxt = alive[0]
        self.extra_enemies.remove(nxt)
        self.enemy_type = nxt["type"]
        self.enemy_display_name = nxt["name"]
        self.enemy_hp = nxt["hp"]; self.enemy_max_hp = nxt["max_hp"]
        self.enemy_poison_turns = nxt.get("poison", 0)
        self.enemy_ac_bonus = min(4, (self.depth - 1) // 2)
        self.enemy_dmg_bonus = min(5, self.depth - 1)
        self.enemy_stunned = self.enemy_slowed = self.enemy_angry = False
        self.current_taunt = ""
        return f" {nxt['name']} tritt vor! Noch {self.enemies_alive()} Gegner."

    def use_combat_scroll(self, name):
        item = f"Kampfrolle: {name}"
        if (not self.fighting() or self.player_down > 0 or self.player_hp <= 0
                or name not in COMBAT_SCROLLS
                or (name == "Heiliger Segen" and self.heal_target() is None)):
            return "Combat scroll cannot be used right now."
        if item not in self.inventory:
            msg = f"Brumo: Keine Kampfrolle {name} im Inventar."
            self.log.append(msg); return msg
        self.inventory.remove(item)
        self._begin_turn()
        depth = self.depth
        if name == "Feuersturm":
            dmg = self._rng.randint(6, 12) + depth
            self._damage_primary(dmg)
            for e in self.extra_enemies:
                e["hp"] = self._damage_monster(e["name"], e["hp"], dmg)
            msg = f"📜🔥 Feuersturm: {dmg} Schaden an allen Gegnern! {self.enemy_group_text()}"
        elif name == "Blitzschlag":
            dmg = self._rng.randint(12, 22) + depth
            self._damage_primary(dmg)
            msg = f"📜⚡ Blitzschlag: {dmg} Schaden an {self.enemy_display_name} (HP {self.enemy_hp})."
        elif name == "Giftwolke":
            self.enemy_poison_turns = max(self.enemy_poison_turns, 3)
            for e in self.extra_enemies:
                e["poison"] = max(e.get("poison", 0), 3)
            msg = "📜☠ Giftwolke: alle Gegner vergiftet für 3 Runden."
        elif name == "Bärenmut":
            self.party_buff_turns = 3
            msg = "📜🐻 Bärenmut: Gruppe macht 3 Runden lang mehr Schaden."
        elif name == "Heiliger Segen":
            heal = 10 + depth * 2
            if self.player_hp > 0:
                self.player_hp = min(self.player_max_hp, self.player_hp + heal)
            if self.companion_hp > 0:
                self.companion_hp = min(self.companion_max_hp, self.companion_hp + heal)
            for c in self.companions:
                if c["hp"] > 0:
                    c["hp"] = min(c["max_hp"], c["hp"] + heal)
            msg = f"📜✨ Heiliger Segen: Gruppe heilt {heal} HP."
        else:
            msg = f"Brumo: Kampfrolle {name} ist unleserlich."
        msg += self._promote_enemy()
        self.log.append(msg); return msg

    def combat_scrolls(self):
        return [i.split(": ", 1)[1] for i in self.inventory
                if i.startswith("Kampfrolle:")]


    def companion_turn(self):
        """Automatic party turn: every companion acts individually."""
        if self.finished:
            msg = "Das Abenteuer ist beendet."
            self.log.append(msg); return msg
        if self.enemy_neutral or self.encounter != "combat" or self.enemies_alive() == 0:
            msg = "Die Gruppe hält Wache."
            self.log.append(msg); return msg
        buff = 3 if self.party_buff_turns > 0 else 0
        lines = []
        # Brumo: heal if hero critical, else attack.
        if self.companion_hp > 0 and self.brumo_down == 0:
            if self.player_hp > 0 and self.player_hp <= self.player_max_hp // 3 \
                    and self.companion_mana >= 3 and self.heal_cooldown == 0:
                lines.append(self.companion_heal_spell())
            else:
                roll, dmg = self._attack(self.enemy_ac() - 1, (2 + buff + min(7,self.gear_power("Brumo","weapon")), 7 + buff + min(7,self.gear_power("Brumo","weapon"))))
                self._damage_primary(dmg)
                if dmg and self.companion_special("Brumo","Vampir"):self.heal_living_companion("Brumo",1)
                lines.append(f"Brumo würfelt {roll}" + (
                    f", stürmt vor und trifft für {dmg}. Gegner HP: {self.enemy_hp}"
                    if dmg else " und stolpert über seine Tatzen."))
        elif self.brumo_down > 0:
            lines.append(f"Brumo ist gefallen (noch {self.brumo_down} Runden).")
        if self.enemy_hp <= 0:
            lines.append(self._promote_enemy())
        # Hired companions, each with own class behaviour.
        for c in self.companions:
            if c["hp"] <= 0 or c.get("down", 0) > 0:
                lines.append(f"{c['name']} ist gefallen (noch {c.get('down', 0)} Runden).")
                continue
            if self.enemies_alive() == 0:
                break
            if c["class"] == "Klerikerin" and c["mana"] >= 3:
                wounded = [x for x in self.companions if 0 < x["hp"] <= x["max_hp"] // 2]
                if self.player_hp > 0 and self.player_hp <= self.player_max_hp // 2:
                    c["mana"] -= 3
                    heal = self._rng.randint(6, 11)
                    self.player_hp = min(self.player_max_hp, self.player_hp + heal)
                    lines.append(f"Sella wirkt Heiliges Licht auf dich (+{heal} HP).")
                    continue
                if wounded:
                    c["mana"] -= 3
                    heal = self._rng.randint(6, 11)
                    wounded[0]["hp"] = min(wounded[0]["max_hp"], wounded[0]["hp"] + heal)
                    lines.append(f"Sella heilt {wounded[0]['name']} (+{heal} HP).")
                    continue
            if c["class"] == "Barde" and self.party_buff_turns == 0 and c["mana"] >= 2:
                c["mana"] -= 2
                self.party_buff_turns = 2
                lines.append(f"{c['name']} spielt ein Kampflied: Gruppe macht mehr Schaden!")
                continue
            ac_mod = -2 if c["class"] in ("Waldläufer", "Schattenmagierin") else 0
            roll, dmg = self._attack(self.enemy_ac() + ac_mod,
                                     (c["dmg_lo"] + buff + min(7,self.gear_power(c["name"],"weapon")) + min(3,self.gear_power(c["name"],"amulet")//2), c["dmg_hi"] + buff + min(7,self.gear_power(c["name"],"weapon")) + min(3,self.gear_power(c["name"],"amulet")//2)))
            if dmg and c["class"] == "Waldläufer" and roll >= 18:
                dmg += 4
                lines.append(f"{c['name']} landet einen gezielten Schuss für {dmg}!")
            elif dmg:
                verb = {"Krieger": "schlägt zu", "Schattenmagierin": "wirkt Schattenblitz",
                        "Waldläufer": "schießt", "Barde": "sticht zu",
                        "Klerikerin": "schlägt mit dem Streitkolben"}.get(c["class"], "greift an")
                lines.append(f"{c['name']} {verb} für {dmg}.")
            else:
                lines.append(f"{c['name']} verfehlt.")
            self._damage_primary(dmg)
            if dmg and self.companion_special(c["name"],"Vampir"):self.heal_living_companion(c["name"],1)
            lines.append(self._promote_enemy().strip()) if self.enemy_hp <= 0 else None
        lines = [l for l in lines if l]
        msg = " ".join(lines) if lines else "Die Gruppe hält Wache."
        self.log.append(msg); return msg

    def enemy_turn(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
            self.log.append(msg); return msg
        if self.enemy_neutral or self.encounter != "combat":
            return "The party keeps watch."
        if self.enemies_alive() == 0:
            msg = self.claim_loot()
            self.log.append(msg); return msg
        lines = []
        # Primary enemy (stun/slow/angry apply to it).
        attackers = []
        if self.enemy_hp > 0:
            if self.enemy_stunned:
                self.enemy_stunned = False
                lines.append(f"{self.enemy_display_name} ist betäubt und setzt aus.")
            else:
                attackers.append((self.enemy_display_name, self.enemy_type, True))
        for e in self.extra_enemies:
            if e["hp"] > 0:
                attackers.append((e["name"], e["type"], False))
        for name, etype, is_primary in attackers:
            if self._party_all_down():
                break
            base = ENEMY_TYPES[etype]["dmg"]
            bonus = self.enemy_dmg_bonus if is_primary else min(5, self.depth - 1)
            dmg_range = (base[0] + bonus, base[1] + bonus)
            atk_bonus = min(6, self.depth - 1)
            target = self._random_party_target()
            if target is None:
                break
            ac = self.player_ac() if target == "player" else 11 + min(6,self.gear_power("Brumo" if target=="brumo" else target,"armor"))
            roll, dmg = self._attack(ac - atk_bonus, dmg_range)
            if dmg and is_primary and self.enemy_angry:
                dmg += 2
            if dmg and is_primary and self.enemy_slowed:
                dmg = max(1, dmg - 3); self.enemy_slowed = False
            if dmg and target == "player" and self.guarding:
                dmg = max(1, dmg // 2); self.guarding = False
            if not dmg:
                lines.append(f"{name} würfelt {roll} und verfehlt.")
                continue
            lines.append(self._hurt_party(target, dmg, name))
            if dmg and (self.has_special("Dornen") if target=="player" else self.companion_special("Brumo" if target=="brumo" else target,"Dornen")) and is_primary \
                    and self.enemy_hp > 0:
                self._damage_primary(2)
                lines.append(f"Dornen werfen 2 Schaden zurück. Gegner HP: {self.enemy_hp}.")
        msg = " ".join(lines)
        msg += self._status_tick()
        if self._party_all_down():
            self.finished = True
            msg += (" Die ganze Gruppe ist gefallen. Durchlauf beendet – "
                    "neuer Durchlauf, neue Assets, neues Glück.")
        self.log.append(msg); return msg

    def _party_all_down(self):
        return (self.player_hp <= 0 and self.companion_hp <= 0
                and all(c["hp"] <= 0 for c in self.companions))

    def _random_party_target(self):
        targets = []
        if self.player_hp > 0: targets.append("player")
        if self.companion_hp > 0: targets.append("brumo")
        targets += [c["name"] for c in self.companions if c["hp"] > 0]
        return self._rng.choice(targets) if targets else None

    def _hurt_party(self, target, dmg, attacker):
        """Fallen heroes sit out 10 rounds; shrine revives instantly."""
        if target == "player":
            self.player_hp = max(0, self.player_hp - dmg)
            line = f"{attacker} trifft dich für {dmg}. Deine HP: {self.player_hp}."
            if self.player_hp <= 0 and self.player_down == 0:
                self.player_down = DOWN_ROUNDS
                line += (f" Du fällst! {DOWN_ROUNDS} Runden aussetzen – "
                         "oder ein Betschrein belebt dich wieder.")
            return line
        if target == "brumo":
            self.companion_hp = max(0, self.companion_hp - dmg)
            line = f"{attacker} trifft Brumo für {dmg}. Brumo HP: {self.companion_hp}."
            if self.companion_hp <= 0 and self.brumo_down == 0:
                self.brumo_down = DOWN_ROUNDS
                line += f" Brumo fällt! {DOWN_ROUNDS} Runden aussetzen oder Betschrein."
            return line
        c = next(x for x in self.companions if x["name"] == target)
        c["hp"] = max(0, c["hp"] - dmg)
        line = f"{attacker} trifft {target} für {dmg}. {target} HP: {c['hp']}."
        if c["hp"] <= 0 and c.get("down", 0) == 0:
            c["down"] = DOWN_ROUNDS
            line += f" {target} fällt! {DOWN_ROUNDS} Runden aussetzen oder Betschrein."
        return line

    def _status_tick(self):
        notes = ""
        if self.enemy_poison_turns > 0 and self.enemy_hp > 0:
            self.enemy_poison_turns -= 1
            poison = 3 + self.depth
            self._damage_primary(poison)
            notes += f" Gift wirkt: -{poison} HP beim Gegner (HP {self.enemy_hp})."
        for e in self.extra_enemies:
            if e.get("poison", 0) > 0 and e["hp"] > 0:
                e["poison"] -= 1
                poison = 3 + self.depth
                e["hp"] = self._damage_monster(e["name"], e["hp"], poison)
                notes += f" Gift wirkt bei {e['name']}: -{poison} HP (HP {e['hp']})."
        notes += self._promote_enemy()
        if self.stone_skin_turns > 0:
            self.stone_skin_turns -= 1
        if self.flame_blade_turns > 0:
            self.flame_blade_turns -= 1
        return notes

    # --- loot: the gamemaster rolls, the state machine owns the result ---
    def _equip(self, item):
        slot = item["slot"]
        old = self.equipment.get(slot)
        if slot == "amulet":
            old_power = (old or {}).get("power", 0)
            self.player_max_mana = max(1, self.player_max_mana
                                       - min(6, old_power) + min(6, item["power"]))
            self.player_mana = min(self.player_mana, self.player_max_mana)
        self.equipment[slot] = item
        return old

    def companion_special(self,name,special):
        return any(self.party_gear.get(name+":"+slot,{}).get("special")==special for slot in ("weapon","armor","amulet"))

    def heal_living_companion(self,name,amount):
        if name=="Brumo":
            if self.companion_hp>0:self.companion_hp=min(self.companion_max_hp,self.companion_hp+amount)
        else:
            for c in self.companions:
                if c["name"]==name and c["hp"]>0:c["hp"]=min(c["max_hp"],c["hp"]+amount)

    def gear_power(self, name, slot):
        return self.party_gear.get(name + ":" + slot, {}).get("power", 0)

    def gear_drop_count(self, boss):
        return (2 if boss else 1) + len(self.companions) * (2 if boss else 1)

    def _add_item(self, item):
        self.items.append(item)
        self._optimize_gear(self.equipment_profile)
        return item_text(item)

    def _optimize_gear(self, profile):
        if profile not in ("Balanced", "Offensive", "Defensive"):
            raise ValueError("Invalid equipment profile")
        self.equipment_profile = profile
        pool = self.items + [i for i in self.equipment.values() if i] + list(self.party_gear.values())
        self.party_gear = {}
        def score(item):
            special = item.get("special", "")
            extra = ({"Vampir":18,"Manafluss":12} if profile=="Offensive" else
                     {"Dornen":18,"Honigsegen":18,"Vampir":12} if profile=="Defensive" else {})
            return item["power"]*10 + extra.get(special, 6 if profile=="Balanced" and special else 0)
        for slot in ("weapon","armor","amulet"):
            candidates = sorted((i for i in pool if i["slot"]==slot),key=score,reverse=True)
            if not candidates:
                continue
            best=candidates.pop(0)
            self._equip(best)
            pool.remove(best)
            names=["Brumo"]+[c["name"] for c in self.companions]
            if profile=="Offensive" and slot=="weapon":
                names.reverse()
            candidates.sort(key=score,reverse=True)
            for name,item in zip(names,candidates):
                self.party_gear[name+":"+slot]=item
                pool.remove(item)
        self.items=pool

    def roll_loot(self, source, boss=False):
        """source: 'kill' | 'negotiate' | 'chest'. Returns loot message."""
        gold = self._rng.randint(5, 15) * self.depth + (25 * self.depth if boss else 0)
        if source == "negotiate":
            gold = self._rng.randint(8, 20) * self.depth
        self.gold += gold
        parts = [f"+{gold} Gold (jetzt {self.gold})"]
        if source == "kill":
            # Enemies always drop supplies: 2-5 heal and 2-5 mana potions.
            heal_potions = self._rng.randint(2, 5) + (3 if boss else 0)
            mana_potions = self._rng.randint(2, 5) + (3 if boss else 0)
            self.inventory += ["Heiltrank"] * heal_potions
            self.inventory += ["Manatrank"] * mana_potions
            parts.append(f"+{heal_potions} Heiltränke")
            parts.append(f"+{mana_potions} Manatränke")
        else:
            if self._rng.randint(1, 100) <= 20:
                self.inventory.append("Heiltrank")
                parts.append("+1 Heiltrank")
            if self._rng.randint(1, 100) <= 15:
                self.inventory.append("Manatrank")
                parts.append("+1 Manatrank")
        # Enemies always drop gear/plunder.
        item_chance = 100 if boss or source in ("chest", "kill") else 50
        if self._rng.randint(1, 100) <= item_chance:
            parts.append(self._add_item(roll_item(self._rng, self.depth, boss=boss, chapter_prefix=self.chapter_loot_prefix)))
            if source == "kill":
                for _ in range(self.gear_drop_count(boss)-1):
                    parts.append(self._add_item(roll_item(self._rng,self.depth,boss=boss,chapter_prefix=self.chapter_loot_prefix)))
        scroll_chance = 100 if boss else 50 if source == "chest" else 30 if source == "kill" else 15
        if self._rng.randint(1, 100) <= scroll_chance:
            skill_id = self._rng.choice(LEARNABLE_SKILLS)
            scroll = f"Fertigkeitsrolle: {SKILLS[skill_id]['name']}"
            self.inventory.append(scroll)
            known = " (Level steigt beim Lesen)" if skill_id in self.skills else " (neue Fertigkeit!)"
            parts.append(f"📜 {scroll}{known}")
        if self._rng.randint(1, 100) <= 25:
            scroll = self._rng.choice(list(COMBAT_SCROLLS))
            self.inventory.append(f"Kampfrolle: {scroll}")
            parts.append(f"📜 Kampfrolle: {scroll} ({COMBAT_SCROLLS[scroll]})")
        loot = "Loot: " + " · ".join(parts)
        self.last_loot = loot
        return loot

    def chapter_reward(self):
        """Cleared 10-room passage: rich guaranteed dungeon reward."""
        gold = self._rng.randint(150, 300) + self.chapter * 50
        self.gold += gold
        heal_potions = self._rng.randint(10, 15)
        mana_potions = self._rng.randint(10, 15)
        self.inventory += ["Heiltrank"] * heal_potions
        self.inventory += ["Manatrank"] * mana_potions
        parts = [f"+{gold} Gold (jetzt {self.gold})",
                 f"+{heal_potions} Heiltränke", f"+{mana_potions} Manatränke"]
        # Competing equipment: two weapons, armor, amulet to choose from.
        for slot in ("weapon", "weapon", "armor", "amulet"):
            item = roll_item(self._rng, self.depth, boss=True,
                             chapter_prefix=self.chapter_loot_prefix, fixed_slot=slot)
            parts.append(self._add_item(item))
        for _ in range(3):
            scroll = self._rng.choice(list(COMBAT_SCROLLS))
            self.inventory.append(f"Kampfrolle: {scroll}")
            parts.append(f"📜 Kampfrolle: {scroll}")
        for _ in range(2):
            skill_id = self._rng.choice(LEARNABLE_SKILLS)
            scroll = f"Fertigkeitsrolle: {SKILLS[skill_id]['name']}"
            self.inventory.append(scroll)
            parts.append(f"📜 {scroll}")
        loot = "Passagen-Belohnung: " + " · ".join(parts)
        self.last_loot = loot
        return loot

    def claim_loot(self):
        if self.loot_claimed:
            return "Der Gegner ist besiegt. Der Loot ist schon eingesammelt."
        self.loot_claimed = True
        self.kills += 1
        boss = self.room_kind == "boss" or (not self.dungeon and self.room >= len(ROOMS) - 1)
        msg = f"Gegnergruppe besiegt! {self.roll_loot('kill', boss=boss)}"
        self.last_loot = msg
        for name in ["Brumo"]+[c["name"] for c in self.companions]:
            if self.companion_special(name,"Honigsegen"):self.heal_living_companion(name,4)
        if self.has_special("Honigsegen"):
            heal = min(4, self.player_max_hp - self.player_hp)
            if heal > 0:
                self.player_hp += heal
                msg += f" Honigsegen heilt dich um {heal} HP."
        return msg

    def equip_best(self, profile=None):
        self._optimize_gear(profile or self.equipment_profile)
        msg="Ausgerüstet: "+self.equipment_profile
        self.log.append(msg)
        return msg

    def sell_loot(self):
        self._optimize_gear(self.equipment_profile)
        if not self.items:
            msg = "Brumo: Kein Plunder da. Erst Gegner looten, dann verkaufen."
        else:
            total = sum(i["value"] for i in self.items)
            count = len(self.items)
            self.items = []
            self.gold += total
            msg = (f"Plunder verkauft: {count} Item(s) für "
                   f"{total} Gold. Gold jetzt: {self.gold}.")
        self.log.append(msg); return msg

    def inventory_text(self):
        eq = " | ".join(f"{slot}: {item_text(self.equipment.get(slot))}"
                        for slot in ("weapon", "armor", "amulet"))
        bag = "; ".join(item_text(i) for i in self.items) or "leer"
        return (f"{self.chapter_title}. Ziel: {self.chapter_goal} "
                f"Räume abgeschlossen: {self.rooms_completed} "
                f"(nächstes Kapitel in {10 - self.rooms_completed % 10}). "
                + self.skills_text() + f" Ebene {self.depth}, Gold {self.gold}, Ruf {self.reputation}, "
                f"Siege {self.kills}. Ausrüstung: {eq}. "
                f"Gruppe: {self.party_text()}. Inventar: {self.inventory}. Plunder: {bag}.")

    def _spawn_room(self):
        """The dungeon asset drives the room; legacy roll without one.

        Passage trader is an extra room and does not consume a script
        room. Elite is room 5, boss room 10 (validator-enforced).
        """
        script = None
        if self.passage_trader:
            self.passage_trader = False
            self.encounter = "trader"
            self.room_kind = "trader"
            self.current_script_index = -1
            self.current_room_title = "Passage Trader"
            self.current_taunt = ""
            self.secret_claimed = True
        elif self.dungeon and self.dungeon.get("rooms"):
            rooms = self.dungeon["rooms"]
            self.current_script_index = self.script_index % len(rooms)
            script = rooms[self.current_script_index]
            self.script_index = self.current_script_index + 1
            self.room_kind = script["type"]
            self.current_room_title = script["title"]
            self.current_taunt = script["enemy"].get("taunt", "")
            self.secret_claimed = script["secret"].get("reward") == "none"
            self.encounter = ("combat" if script["type"] in
                              ("combat", "elite", "boss") else script["type"])
        else:
            roll = self._rng.randint(1, 100)
            self.encounter = ("combat" if roll <= 50 else "crossroads" if roll <= 65
                              else "trader" if roll <= 80 else "shrine" if roll <= 90
                              else "wanderer")
            self.room_kind = self.encounter
            self.current_script_index = -1
            self.current_room_title = ROOMS[min(self.room, len(ROOMS) - 1)][0]
            self.current_taunt = ""
            self.secret_claimed = True
        self.encounter_resolved = False
        self.npc_name = {"trader": "Mira", "wanderer": "Jorin",
                         "shrine": "Shrine Keeper Luma"}.get(self.encounter, "")
        if not self.npc_name and script and script.get("speaker") not in ("", "Gamemaster"):
            self.npc_name = script["speaker"]
        if self.encounter == "trader":
            self.trader_stock = [
                roll_item(self._rng, self.depth,
                          chapter_prefix=self.chapter_loot_prefix, source="shop")
                for _ in range(8)]
        if self.encounter == "combat":
            self._spawn_enemy(script)
        else:
            self.enemy_hp = 0
            self.enemy_max_hp = 0
            self.extra_enemies = []
            self.enemy_neutral = False
            self.enemy_angry = False
            self.loot_claimed = True

    def encounter_text(self):
        return {
            "crossroads": "Wegkreuzung: Links riecht es nach Kampf und Loot, rechts "
                          "ist es still, geradeaus glänzt etwas im Dunkeln. Wohin?",
            "trader": "Mira die Händlerin klappt ihren Karren auf. "
                      "„Heiltrank 15, Manatrank 12, Kampfrolle 50, "
                      f"Fertigkeitsrolle 80, Wiederbelebungsrolle {REVIVE_PRICE} (max {REVIVE_LIMIT}), Gefährte anheuern. Mein gewürfeltes "
                      "Sortiment: " + self.trader_stock_text() + "“",
            "shrine": "Ein alter Schrein. Schreinwächterin Luma nickt dir zu. "
                      "„Bete am Betschrein – Gefallene kommen zurück. Oder opfere 20 Gold.“",
            "wanderer": "Jorin der Wanderer teilt sein Feuer. "
                        "„Setz dich. Ich kenne Geschichten über diese Ebene.“",
            "event": "Something happened here. Brumo sniffs the air. "
                     "Search it, or move on, Spetzl?",
            "rest": "A quiet corner. Water, soft moss, no teeth. "
                    "Brumo is already sitting down.",
        }.get(self.encounter, "")

    def trader_stock_text(self):
        return "; ".join(
            f"{i + 1}. {item_text(item)} für {shop_price(item)} Gold"
            for i, item in enumerate(self.trader_stock)) or "leer"

    def buy_stock(self, index):
        if index < 0 or index >= len(self.trader_stock):
            return "Mira: „Das Stück ist weg, Held.“"
        item = self.trader_stock[index]
        price = shop_price(item)
        if self.gold < price:
            return f"Mira: „{price} Gold, du hast {self.gold}. Plunder verkaufen hilft.“"
        self.gold -= price
        self.trader_stock.pop(index)
        return f"Mira verkauft für {price} Gold: " + self._add_item(item)

    def encounter_action(self, action):
        a = action.lower()
        if self.encounter == "event":
            self.encounter_resolved = True
            if "search" in a or "such" in a:
                roll = self.roll_d20() + self.luck_bonus()
                if roll >= 10:
                    msg = f"Search (roll {roll}): Brumo digs up a cache. " \
                        + self.roll_loot("chest")
                else:
                    msg = (f"Search (roll {roll}): dust, bones, and a very "
                           "disappointed bear. Nothing here.")
            else:
                msg = "You move on. The dark keeps its secret a little longer."
            self.log.append(msg); return msg
        if self.encounter == "rest":
            self.encounter_resolved = True
            if "rest" in a or "rast" in a:
                heal = max(4, self.player_max_hp // 4)
                self.player_hp = min(self.player_max_hp, self.player_hp + heal)
                self.companion_hp = min(self.companion_max_hp,
                                        self.companion_hp + heal)
                self.player_mana = self.player_max_mana
                self.companion_mana = self.companion_max_mana
                msg = (f"Rest: the party breathes. +{heal} HP for you and "
                       "Brumo, mana full.")
            else:
                msg = "No rest. Brumo sighs like a small, furry martyr."
            self.log.append(msg); return msg
        if self.encounter == "crossroads":
            if "left" in a or "links" in a:
                self.encounter = "combat"
                self._spawn_enemy()
                self.enemy_max_hp += 4; self.enemy_hp = self.enemy_max_hp
                msg = (f"Links: {self.enemy_display_name} "
                       f"(HP {self.enemy_hp}) versperrt den Weg. Kampf um besseren Loot!")
            elif "right" in a or "rechts" in a:
                heal = min(6, self.player_max_hp - self.player_hp)
                self.player_hp += heal
                self.encounter_resolved = True
                msg = f"Rechts: ruhiger Weg, Brumo findet Honig. Du heilst {heal} HP."
            elif "straight" in a or "geradeaus" in a:
                roll = self.roll_d20()
                self.encounter_resolved = True
                if roll >= 11:
                    msg = f"Geradeaus: Geschick {roll} – du entschärfst die Falle. " + self.roll_loot("chest")
                else:
                    dmg = 5
                    self.player_hp = max(1, self.player_hp - dmg)
                    msg = f"Geradeaus: Geschick {roll} – Falle! {dmg} Schaden. Brumo zieht dich raus."
            else:
                msg = "Brumo: Links, rechts oder geradeaus, Spetzl?"
        elif self.encounter == "trader":
            if "leave" in a or "gehen" in a or "beenden" in a:
                self.encounter_resolved = True
                msg = "Mira: „Gute Reise. Komm wieder, wenn der Beutel schwer ist.“ Dialog beendet."
            elif a.strip() == "revive scroll":
                msg = self.buy_revive_scroll()
            elif "sell" in a or "verkauf" in a:
                msg = self.sell_loot()
            elif "stock" in a or "sortiment" in a:
                digits = [c for c in a if c.isdigit()]
                msg = self.buy_stock(int(digits[0]) - 1 if digits else 0)
            elif "heal" in a or "heiltrank" in a:
                msg = self._buy(15, "Heiltrank")
            elif "mana" in a:
                msg = self._buy(12, "Manatrank")
            elif "hire" in a or "anheuer" in a:
                msg = self.hire_companion()
            elif "combat scroll" in a or "kampfrolle" in a:
                if self.gold < 50:
                    msg = f"Mira: „Kampfrolle kostet 50 Gold, du hast {self.gold}.“"
                else:
                    self.gold -= 50
                    scroll = self._rng.choice(list(COMBAT_SCROLLS))
                    self.inventory.append(f"Kampfrolle: {scroll}")
                    msg = f"Mira verkauft: 📜 Kampfrolle: {scroll} ({COMBAT_SCROLLS[scroll]})"
            elif "rolle" in a or "fertigkeit" in a or "skill" in a:
                if self.gold < 80:
                    msg = f"Mira: „Fertigkeitsrolle kostet 80 Gold, du hast {self.gold}.“"
                else:
                    self.gold -= 80
                    skill_id = self._rng.choice(LEARNABLE_SKILLS)
                    scroll = f"Fertigkeitsrolle: {SKILLS[skill_id]['name']}"
                    self.inventory.append(scroll)
                    msg = f"Mira zieht eine Rolle hervor: 📜 {scroll}. Lies sie im Inventar."
            elif "item" in a:
                if self.gold < 60:
                    msg = f"Mira: „60 Gold fürs Item, du hast {self.gold}. Loot verkaufen hilft.“"
                else:
                    self.gold -= 60
                    msg = "Mira würfelt ein Item aus ihrem Karren: " + self._add_item(roll_item(self._rng, self.depth, chapter_prefix=self.chapter_loot_prefix, source="mystery"))
            else:
                msg = "Mira: „Heiltrank, Manatrank, Item – oder verkauf mir deinen Loot.“"
        elif self.encounter == "shrine":
            if "leave" in a or "gehen" in a or "beenden" in a:
                self.encounter_resolved = True
                msg = "Luma: „Der Schrein bleibt. Du gehst.“ Dialog beendet."
            elif "sacrifice" in a or "opfer" in a:
                if self.gold < 20:
                    msg = f"Luma: „20 Gold Opfer, du hast {self.gold}. Beten ist frei.“"
                else:
                    self.gold -= 20
                    revived = self.revive_fallen()
                    self.player_hp = self.player_max_hp
                    self.companion_hp = self.companion_max_hp
                    for c in self.companions:
                        c["hp"] = c["max_hp"]
                    self.reputation += 1
                    self.encounter_resolved = True
                    msg = ("Opfer angenommen: Gruppe voll geheilt, Ruf +1. Luma lächelt." + (f" Wiederbelebt: {revived}." if revived else ""))
            elif "pray" in a or "bet" in a:
                revived = self.revive_fallen()
                heal = min(8, self.player_max_hp - self.player_hp)
                self.player_hp += heal
                self.player_mana = self.player_max_mana
                self.companion_mana = self.companion_max_mana
                self.encounter_resolved = True
                msg = (f"Betschrein: +{heal} HP, Mana voll." + (f" Verlorene Helden wiederbelebt: {revived}!" if revived else ""))
            else:
                msg = "Luma: „Beten, opfern oder gehen.“"
        elif self.encounter == "wanderer":
            if "leave" in a or "gehen" in a or "beenden" in a:
                self.encounter_resolved = True
                msg = "Jorin: „Pass auf dich und den Bären auf.“ Dialog beendet."
            elif "hire" in a or "anheuer" in a:
                msg = self.hire_companion()
            elif "story" in a or "geschichte" in a:
                roll = self.roll_d20() + self.luck_bonus()
                if roll >= 12 and "Heiltrank" not in self.inventory:
                    self.inventory.append("Heiltrank")
                    msg = (f"Jorin (Charisma {roll}): „Du gefällst mir.“ Er schenkt dir "
                           "einen Heiltrank und warnt: Der Boss hasst Verhandlungen, "
                           "wenn er noch stark ist.")
                else:
                    msg = (f"Jorin (Charisma {roll}): „Tipp vom Weg: Schwäche Gegner erst, "
                           "dann verhandle. Und verkauf Loot, statt ihn zu horten.“")
            else:
                msg = "Jorin: „Frag mich nach einer Geschichte – oder zieh weiter.“"
        else:
            msg = "Brumo: Hier ist Kampf, keine Begegnung."
        self.log.append(msg); return msg

    def _buy(self, price, item):
        if self.gold < price:
            return f"Mira: „{item} kostet {price} Gold, du hast {self.gold}.“"
        self.gold -= price
        self.inventory.append(item)
        return f"Gekauft: {item} für {price} Gold. Gold jetzt: {self.gold}."

    def _spawn_enemy(self, script=None):
        """Stats are state-machine truth; script gives archetype + name."""
        if script:
            self.enemy_type = script["enemy"]["archetype"]
            self.enemy_display_name = (self.boss_name
                                       if self.room_kind == "boss"
                                       else script["enemy"]["name"])
        else:
            self.enemy_type = ROOM_ENEMIES[self.room % len(ROOM_ENEMIES)]
            if self.depth > 1 and self.room == 0:
                self.enemy_type = "orc"
            base_name = ENEMY_TYPES[self.enemy_type]["name"]
            self.enemy_display_name = (
                f"{self.chapter_enemy_adj}-{base_name}"
                if self.chapter > 1 and self.chapter_enemy_adj else base_name)
        base = ENEMY_TYPES[self.enemy_type]
        script_room = max(0, self.current_script_index)
        self.enemy_max_hp = base["hp"] + self._rng.randint(0, 4) \
            + (self.depth - 1) * 6 + script_room
        self.enemy_ac_bonus = min(4, (self.depth - 1) // 2)
        self.enemy_dmg_bonus = min(5, self.depth - 1)
        if self.chapter > 1:
            self.enemy_max_hp += (self.chapter - 1) * 3
        boss_room = self.room_kind == "boss"
        elite_room = self.room_kind == "elite"
        if elite_room:
            self.enemy_max_hp = self.enemy_max_hp * 8 // 5
            self.enemy_ac_bonus += 1
            self.enemy_dmg_bonus += 2
        if boss_room:
            self.enemy_max_hp = self.enemy_max_hp * 11 // 5
            self.enemy_ac_bonus += 2
            self.enemy_dmg_bonus += 3
        self.enemy_hp = self.enemy_max_hp
        self.enemy_stunned = self.enemy_slowed = False
        self.enemy_poison_turns = 0
        self.enemy_neutral = False
        self.enemy_angry = False
        self.loot_claimed = False
        if boss_room:
            count = min(MAX_ENEMIES, 2 + (self.chapter - 1))
            if self.difficulty() == "gentle":
                count = max(1, count - 1)
        else:
            count = 1 + self._rng.randint(0, min(2, self.depth - 1 + self.chapter - 1))
            if script_room >= 6 and self._rng.randint(1, 100) <= 35:
                count += 1
            if elite_room:
                count += 1
            diff = self.difficulty()
            if diff == "gentle":
                count = max(1, count - 1)
            elif diff == "elite" and script_room >= 4:
                count += 1
            count = min(MAX_ENEMIES, count)
        self.extra_enemies = []
        minion_types = ["goblin", "skeleton", "spider", "cultist"]
        for i in range(count - 1):
            mtype = self._rng.choice(minion_types)
            mbase = ENEMY_TYPES[mtype]
            mhp = mbase["hp"] + (self.depth - 1) * 4 + (self.chapter - 1) * 3
            mname = (f"{self.chapter_enemy_adj}-{mbase['name']}"
                     if self.chapter > 1 and self.chapter_enemy_adj else mbase["name"])
            self.extra_enemies.append({
                "type": mtype, "name": f"{mname} {i + 2}", "hp": mhp,
                "max_hp": mhp, "poison": 0})

    def _claim_secret(self):
        """Secret reward from the room asset, once, on leaving resolved."""
        script = self.current_script_room()
        if script is None or self.secret_claimed:
            return ""
        self.secret_claimed = True
        secret = script["secret"]
        if secret["trigger"] == "kill" and self.enemies_alive() > 0 \
                and not self.enemy_neutral:
            return ""
        if secret["trigger"] == "pay":
            if self.gold < 20:
                return (" Secret: a slot for 20 gold, but your purse is "
                        "too light.")
            self.gold -= 20
        reward_kind = secret["reward"]
        if reward_kind == "gold":
            amount = 40 + self.chapter * 10 + self._rng.randint(0, 20)
            self.gold += amount
            reward = f"+{amount} gold (now {self.gold})"
        elif reward_kind == "potion":
            self.inventory += ["Heal Potion", "Mana Potion"]
            reward = "a Heal Potion and a Mana Potion"
        elif reward_kind == "scroll":
            names = [v["name"] for v in SKILLS.values()
                     if v["name"] not in ("Attack", "Defend", "Negotiate")]
            scroll = f"Skill Scroll: {self._rng.choice(names)}"
            self.inventory.append(scroll)
            reward = scroll
        elif reward_kind == "reputation":
            self.reputation += 1
            reward = f"reputation +1 (now {self.reputation})"
        elif reward_kind == "chest":
            reward = self.roll_loot("chest")
        else:
            return ""
        return f" Secret found ({secret['trigger']}): {reward}."

    def _remember_chapter(self):
        result = "passage completed"
        if self.encounter == "combat":
            if self.enemy_neutral:
                result = "peaceful passage negotiated"
            elif self.enemies_alive() == 0:
                result = "enemy party defeated"
        entry = (f"Chapter {self.chapter}: {self.chapter_title[:80]} / {self.area_name[:50]}. "
                 f"Quest: {self.quest_text[:110]}. Party goal: {self.party_quest[:80]}. "
                 f"Intrigue: {self.dungeon_intrigue[:70]}. Boss: {self.boss_name[:45]}. "
                 f"Outcome: {result}. Reputation: {self.reputation}.")
        self.chapter_chronicle = (self.chapter_chronicle + [entry])[-6:]

    def next_room(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet. Starte einen neuen Durchlauf."
        elif self.encounter == "combat" and self.enemies_alive() > 0 and not self.enemy_neutral:
            msg = "Der Gegner lebt noch. Erst kämpfen oder verhandeln, dann weiter."
        elif self.encounter != "combat" and not self.encounter_resolved:
            msg = "Brumo: Erst hier entscheiden oder den Dialog beenden, dann weiter."
        else:
            prefix = ""
            if self.enemies_alive() == 0 and not self.loot_claimed and self.encounter == "combat":
                prefix = self.claim_loot() + " "
            secret = self._claim_secret().strip()
            if secret:
                prefix += secret + " "
            extra_trader = (self.encounter == "trader" and self.current_script_index == -1
                            and self.rooms_completed > 0 and self.rooms_completed % 10 == 0)
            if not extra_trader:
                self.rooms_completed += 1
            if not extra_trader and self.rooms_completed % 10 == 0:
                self._remember_chapter()
                # Passage cleared: boss down, next depth, reward, trader.
                self.chapter += 1
                self.depth += 1
                heal = self.player_max_hp // 2
                self.player_hp = min(self.player_max_hp, self.player_hp + heal)
                self.companion_hp = self.companion_max_hp
                self.player_mana = self.player_max_mana
                self.companion_mana = self.companion_max_mana
                prefix += self._generate_chapter() + " "
                prefix += self.chapter_reward() + " "
                self.passage_trader = True
                prefix += (f"Passage cleared! Brumo finds a honey pot. "
                           f"You heal {heal} HP. Depth {self.depth} waits "
                           "below - and a trader is already here. ")
            self.room = self.rooms_completed % 10
            self._spawn_room()
            title = self.current_room_title or ROOMS[min(self.room, len(ROOMS) - 1)][0]
            where = (f"room {self.current_script_index + 1}/10"
                     if self.current_script_index >= 0 else "passage")
            msg = (prefix + f"{self.area_name}, {where}: {title}. "
                   + (f"Enemy party: {self.enemy_group_text()}."
                      if self.encounter == "combat" else self.encounter_text()))
            if self.current_script_index == 3 and "Knochenschlüssel" in self.inventory:
                self.inventory.remove("Knochenschlüssel")
                msg += (" Der Knochenschlüssel passt! Geheime Truhe: "
                        + self.roll_loot("chest", boss=True))
        self.log.append(msg); return msg

    # Speaking is never forbidden. Dialog coordinates the fight; the state
    # machine decides what a request actually does, the LLM only narrates.
    def heal_target(self):
        """Lowest-HP living party member, or None when everyone is full."""
        # Resource principle: whoever has the least HP left benefits first.
        candidates = []
        if self.player_down == 0 and self.player_hp < self.player_max_hp:
            candidates.append((self.player_hp, "du"))
        if self.brumo_down == 0 and self.companion_hp < self.companion_max_hp:
            candidates.append((self.companion_hp, "Brumo"))
        for c in self.companions:
            if c["down"] == 0 and c["hp"] < c["max_hp"]:
                candidates.append((c["hp"], c["name"]))
        return min(candidates)[1] if candidates else None

    def apply_heal(self, target, heal):
        if target == "du":
            self.player_hp = min(self.player_max_hp, self.player_hp + heal)
            return f"{self.player_hp}/{self.player_max_hp}"
        if target == "Brumo":
            self.companion_hp = min(self.companion_max_hp,
                                    self.companion_hp + heal)
            return f"{self.companion_hp}/{self.companion_max_hp}"
        c = next(c for c in self.companions if c["name"] == target)
        c["hp"] = min(c["max_hp"], c["hp"] + heal)
        return f"{c['hp']}/{c['max_hp']}"

    def mana_target(self):
        """Lowest absolute mana, or None when everyone is full."""
        candidates = []
        if self.player_mana < self.player_max_mana:
            candidates.append((self.player_mana, "du"))
        if self.companion_mana < self.companion_max_mana:
            candidates.append((self.companion_mana, "Brumo"))
        for c in self.companions:
            if c["mana"] < c["max_mana"]:
                candidates.append((c["mana"], c["name"]))
        return min(candidates)[1] if candidates else None

    def companion_heal_spell(self):
        target = self.heal_target()
        if self.companion_hp <= 0 or self.brumo_down > 0:
            msg = "Brumo is down and cannot heal."
        elif target is None:
            msg = "Brumo: Alle unverletzt, Spetzl. Ich spare Mana und Zauber."
        elif self.heal_cooldown > 0:
            msg = f"Brumo: Heilzauber lädt noch ({self.heal_cooldown} Züge). Halte durch!"
        elif self.companion_mana < 3:
            msg = (f"Brumo: Kein Mana mehr für Heilzauber ({self.companion_mana}/3). "
                   "Ein Heiltrank wäre jetzt die Alternative.")
        else:
            self.companion_mana -= 3
            self.heal_cooldown = 3
            heal = self._rng.randint(6, 10) + min(3,self.gear_power("Brumo","amulet")//2)
            hp = self.apply_heal(target, heal)
            msg = (f"Brumo: Ich heile dich, {target}! "
                   f"Brumo wirkt Heilzauber auf {target} (+{heal} HP, "
                   f"Mana {self.companion_mana}/{self.companion_max_mana}). "
                   f"{target} HP: {hp}. Kein Heiltrank geopfert.")
        self.log.append(msg); return msg

    def dialogue_addressee(self, text):
        candidates = {"Brumo": "Brumo"}
        candidates.update({c["name"]: c["name"] for c in self.companions})
        if self.npc_name and self.npc_name != "Gamemaster":
            candidates[self.npc_name] = self.npc_name
            if self.npc_name == "Shrine Keeper Luma":
                candidates["Luma"] = self.npc_name
        if self.encounter == "combat" and self.enemy_hp > 0:
            candidates[self.enemy_display_name] = self.enemy_display_name
        best, position = "", len(text) + 1
        for name, role in candidates.items():
            match = re.search(r"(?<![^\W_])" + re.escape(name) + r"(?![^\W_])", text, re.IGNORECASE)
            if match and match.start() < position:
                best, position = role, match.start()
        return best

    def use_revive_scroll(self):
        if "Wiederbelebungsrolle" not in self.inventory:
            msg = "Keine Wiederbelebungsrolle im Inventar."
            self.log.append(msg); return msg
        fallen = None
        if self.player_hp <= 0 or self.player_down > 0:
            fallen = ("du", self.player_max_hp // 2)
            self.player_hp, self.player_down = fallen[1], 0
        elif self.companion_hp <= 0 or self.brumo_down > 0:
            fallen = ("Brumo", self.companion_max_hp // 2)
            self.companion_hp, self.brumo_down = fallen[1], 0
        else:
            for c in self.companions:
                if c["hp"] <= 0 or c.get("down", 0) > 0:
                    c["hp"] = c["max_hp"] // 2; c["down"] = 0
                    fallen = (c["name"], c["hp"]); break
        if fallen is None:
            msg = "Brumo: Niemand gefallen, Spetzl. Rolle bleibt im Inventar."
            self.log.append(msg); return msg
        self.inventory.remove("Wiederbelebungsrolle")
        if self.finished:
            self.finished = False
        msg = f"✨ Wiederbelebungsrolle: {fallen[0]} steht wieder auf mit {fallen[1]} HP!"
        self.log.append(msg); return msg

    def use_potion(self):
        target = self.heal_target()
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif "Heiltrank" not in self.inventory:
            msg = "Kein Heiltrank mehr im Inventar."
        elif target is None:
            msg = "Brumo: Alle unverletzt, Spetzl. Trank bleibt im Inventar."
        else:
            self.inventory.remove("Heiltrank")
            heal = self._rng.randint(10, 16)
            hp = self.apply_heal(target, heal)
            msg = (f"Heiltrank für {target} (+{heal} HP, wenigste HP zuerst). "
                   f"{target} HP: {hp}.")
        self.log.append(msg); return msg

    def use_mana_potion(self):
        target = self.mana_target()
        if "Manatrank" not in self.inventory:
            msg = "Kein Manatrank im Inventar."
        elif target is None:
            msg = "Brumo: Mana überall voll, Spetzl. Trank bleibt im Inventar."
        else:
            self.inventory.remove("Manatrank")
            if target == "du":
                self.player_mana = self.player_max_mana
                mana = f"{self.player_mana}/{self.player_max_mana}"
            elif target == "Brumo":
                self.companion_mana = self.companion_max_mana
                mana = f"{self.companion_mana}/{self.companion_max_mana}"
            else:
                c = next(c for c in self.companions if c["name"] == target)
                c["mana"] = c["max_mana"]
                mana = f"{c['mana']}/{c['max_mana']}"
            msg = (f"Manatrank für {target} (wenigstes Mana zuerst). "
                   f"{target} Mana: {mana}.")
        self.log.append(msg); return msg

    def parse_command(self, text):
        t = text.lower()
        # Damage numbers from dialogue are ignored: only skills hurt mobs.
        if re.search(r"\d+\s*(schaden|hp|treffer|punkte)|"
                     r"(schaden|hp|treffer)\D{0,12}\d+", t):
            msg = ("Brumo: Schadenszahlen aus dem Dialog zählen nicht, Spetzl. "
                   "Nur Fertigkeiten wie Angriff machen Schaden am Gegner.")
            self.log.append(msg); return msg
        if "kampfrolle" in t:
            for name in COMBAT_SCROLLS:
                if name.lower() in t:
                    return self.use_combat_scroll(name)
            scrolls = self.combat_scrolls()
            return ("Brumo: Kampfrollen im Inventar: " + str(scrolls)
                    if scrolls else "Brumo: Keine Kampfrollen. Gegner und Mira haben welche.")
        if "alle" in t and "rolle" in t:
            return self.learn_all_scrolls()
        if "rolle" in t and any(w in t for w in ("lern", "les", "öffne", "benutz")):
            return self.learn_scroll()
        if any(w in t for w in ("fertigkeiten", "skills", "fähigkeiten")):
            msg = "Brumo: " + self.skills_text()
            self.log.append(msg); return msg
        for skill_id in list(self.skills):
            if SKILLS[skill_id]["name"].lower() in t and skill_id not in (
                    "angriff", "verteidigen", "verhandeln", "heiltrank", "manatrank"):
                return self.use_skill(skill_id)
        if self.encounter != "combat" and any(w in t for w in (
                "links", "rechts", "geradeaus", "kauf", "beten", "opfern",
                "dialog beenden", "verlassen", "weitergehen")):
            return self.encounter_action(t)
        if self.encounter == "trader" and ("heiltrank" in t or "manatrank" in t) and "kauf" in t:
            return self.encounter_action(t)
        if "ausrüstung" not in t and any(w in t for w in ("ausrüst", "ausruest", "equip")):
            return self.equip_best()
        if any(w in t for w in ("verkauf", "sell")):
            return self.sell_loot()
        if any(w in t for w in ("inventar", "loot", "ausrüstung", "gold")):
            msg = "Brumo: " + self.inventory_text()
            self.log.append(msg); return msg
        if "manatrank" in t:
            return self.use_mana_potion()
        if any(w in t for w in ("heil", "heal", "kurier")):
            return self.companion_heal_spell()
        if any(w in t for w in ("verteidig", "beschütz", "schutz", "guard")):
            self.guarding = True
            msg = "Brumo stellt sich vor dich. Nächster Gegnertreffer: halber Schaden."
            self.log.append(msg); return msg
        if any(w in t for w in ("verhandel", "frieden", "verschon", "aufgeben", "gnade")):
            return self.negotiate()
        if any(w in t for w in ("greif an", "angriff", "attack", "hau drauf")):
            return self.companion_turn()
        if "trank" in t or "potion" in t:
            if "Heiltrank" in self.inventory and self.player_hp > self.player_max_hp * 0.6:
                msg = ("Brumo: Nur leicht verletzt. Frag mich lieber nach Heilzauber, "
                       "statt den Trank zu opfern.")
                self.log.append(msg); return msg
            return "Brumo: Wenn es sein muss, nimm den Trank. Ich halte Wache."
        if "status" in t or "wie geht" in t:
            st = self.group_status()
            msg = (f"Brumo: Ebene {self.depth}, du {st['player']['hp']}/{st['player']['max_hp']} HP, "
                   f"ich {st['companion']['hp']}/{st['companion']['max_hp']} HP und "
                   f"{self.companion_mana} Mana, {st['enemy']['name']} "
                   f"{st['enemy']['hp']}/{st['enemy']['max_hp']} HP ({st['enemy']['condition']}), "
                   f"Gold {self.gold}.")
            self.log.append(msg); return msg
        return None  # free speech: provider/LLM narrates, no state change

    def negotiate(self):
        if self.enemy_hp <= 0:
            msg = "Brumo: Der ist schon besiegt, Spetzl. Verhandeln ist vorbei."
        elif self.enemy_neutral:
            msg = "Der Gegner nickt friedlich. Der Weg ist frei."
        else:
            roll = self.roll_d20() + 2 + self.luck_bonus()
            dc = 13 if self.enemy_hp > self.enemy_max_hp // 2 else 10
            name = ENEMY_TYPES[self.enemy_type]["name"]
            if roll >= dc:
                self.enemy_neutral = True
                self.loot_claimed = True
                self.reputation += 1
                key = "Knochenschlüssel" if self.enemy_type in ("skeleton", "golem") else "Goblin-Goldbeutel"
                if key not in self.inventory:
                    self.inventory.append(key)
                msg = (f"Verhandlung: Du würfelst {roll} gegen SG {dc}. {name} senkt die Waffe, "
                       f"überlässt dir {key} und lässt euch ziehen. Ruf +1 (jetzt {self.reputation}). "
                       + self.roll_loot("negotiate"))
            else:
                self.enemy_angry = True
                msg = (f"Verhandlung: Du würfelst {roll} gegen SG {dc}. {name} lacht nur "
                       "und wird wütend (+2 Schaden). Reden hat Folgen, Spetzl.")
        self.log.append(msg); return msg

    @staticmethod
    def addressee(text, enemy_name, npc_name=""):
        """Dialogue only by name: Brumo, active enemy or active NPC.

        The earliest mentioned name wins ('Brumo, das Skelett ...' -> Brumo).
        No name -> no dialogue at all (empty string), never a default NPC.
        """
        t = text.lower()
        candidates = [("Brumo", t.find("brumo"))]
        if npc_name:
            candidates.append((npc_name, t.find(npc_name.split()[0].lower())))
        if enemy_name:
            # Match display name or its base part ('Asche-Goblin' -> 'goblin').
            base = enemy_name.split("-")[-1].lower()
            idx = t.find(enemy_name.lower())
            if idx < 0:
                idx = t.find(base)
            candidates.append((enemy_name, idx))
        named = [(idx, name) for name, idx in candidates if idx >= 0]
        return min(named)[1] if named else ""

    def save_json(self):
        return json.dumps(asdict(self), ensure_ascii=False)

    @classmethod
    def load_json(cls, text):
        data = json.loads(text)
        state = cls(seed=data.pop("seed"))
        for k, v in data.items():
            if hasattr(state, k):
                setattr(state, k, v)
        state.chapter_chronicle = [x[:600] for x in state.chapter_chronicle[-6:]
                                   if isinstance(x, str)] if isinstance(state.chapter_chronicle, list) else []
        overflow = max(0, state.revive_count() - REVIVE_LIMIT)
        for _ in range(overflow):
            state.inventory.remove("Wiederbelebungsrolle")
        if overflow:
            state.log.append(f"Revive pouch limit: {overflow} excess scrolls removed from an old save.")
        state._rng = random.Random(state.seed + state.turn + state.depth * 7919)
        return state


class FallbackProvider:
    """Honest fallback when no LLM provider is configured or it times out."""
    def fast_reply(self, role, prompt):
        return f"{role}: Ich bin da, Spetzl. (Offline-Fallback, kein LLM verbunden.)"
    def game_master_plan(self, summary):
        return ("Spielmeister offline: Ebene, Gegner und Loot werden aus den "
                "Tabellen der Zustandsmaschine ausgewürfelt.")
    def scene_image_prompt(self, room):
        return f"dark fantasy dungeon scene, {room}, painterly, no text"
