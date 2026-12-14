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

ENEMY_TYPES = {
    "goblin": {"hp": 14, "ac": 11, "dmg": (1, 6), "name": "Goblin"},
    "skeleton": {"hp": 18, "ac": 12, "dmg": (1, 8), "name": "Skelett"},
    "spider": {"hp": 12, "ac": 13, "dmg": (1, 6), "name": "Höhlenspinne"},
    "orc": {"hp": 22, "ac": 12, "dmg": (2, 8), "name": "Ork"},
    "cultist": {"hp": 16, "ac": 12, "dmg": (2, 7), "name": "Kultist"},
    "golem": {"hp": 30, "ac": 14, "dmg": (3, 10), "name": "Steingolem"},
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

RARITIES = ["gewöhnlich", "selten", "episch", "legendär"]
RARITY_POWER = {"gewöhnlich": 1, "selten": 2, "episch": 4, "legendär": 6}
RARITY_VALUE = {"gewöhnlich": 8, "selten": 25, "episch": 80, "legendär": 220}
ITEM_BASES = {
    "weapon": ["Schwert", "Axt", "Dolch", "Streitkolben", "Speer", "Kriegsbeil"],
    "armor": ["Kettenhemd", "Lederrüstung", "Plattenpanzer", "Schuppenrüstung", "Umhang"],
    "amulet": ["Amulett", "Ring", "Talisman", "Anhänger", "Siegel"],
}
ITEM_PREFIX = {
    "gewöhnlich": ["Alt", "Eisen", "Grau", "Wanderer"],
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
STARTER_SKILLS = ["angriff", "verteidigen", "verhandeln", "brumo_heil",
                  "heiltrank", "manatrank"]
LEARNABLE_SKILLS = [k for k in SKILLS if k not in STARTER_SKILLS]


def roll_item(rng, depth, boss=False, chapter_prefix=""):
    """Gamemaster loot table: rarity, slot, stats and special, all diced."""
    roll = rng.randint(1, 100) + (depth - 1) * 3 + (30 if boss else 0)
    rarity = ("legendär" if roll > 97 else "episch" if roll > 85
              else "selten" if roll > 55 else "gewöhnlich")
    slot = rng.choice(list(ITEM_BASES))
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
        regen = 2 if self.has_special("Manafluss") else 1
        self.player_mana = min(self.player_max_mana, self.player_mana + regen)
        self.companion_mana = min(self.companion_max_mana, self.companion_mana + regen)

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

    def _skill_hit(self, skill_id, ac_mod, dmg_lo, dmg_hi):
        roll = self.roll_d20()
        ac = self.enemy_ac() + ac_mod
        if roll >= ac:
            dmg = self._rng.randint(dmg_lo, dmg_hi) + (self.skill_level(skill_id) - 1) * 2
            if self.flame_blade_turns > 0:
                dmg += 4
            self.enemy_hp = max(0, self.enemy_hp - dmg)
            return roll, ac, dmg
        return roll, ac, 0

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
        # Cooldowns also apply to dispatched starter skills.
        if skill_id in ("verhandeln", "brumo_heil", "heiltrank", "manatrank") and sk["cd"]:
            usable = True
            if skill_id == "heiltrank": usable = "Heiltrank" in self.inventory
            if skill_id == "manatrank": usable = "Manatrank" in self.inventory
            if skill_id == "brumo_heil":
                usable = self.companion_mana >= 3 and self.heal_cooldown == 0
            if usable:
                self.skill_cooldowns[skill_id] = sk["cd"]
        if skill_id == "angriff":
            return self.player_attack()
        if skill_id == "verhandeln":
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
            self.enemy_hp = max(0, self.enemy_hp - dmg)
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
        self._begin_turn()
        ac = self.enemy_ac()
        wp = self.weapon_power()
        roll, dmg = self._attack(ac, (3 + wp, 10 + wp))
        if dmg and self.flame_blade_turns > 0:
            dmg += 4
        self.enemy_hp = max(0, self.enemy_hp - dmg)
        msg = f"Du würfelst {roll} (gegen RK {ac})" + (
            f" und triffst für {dmg}. Gegner HP: {self.enemy_hp}" if dmg else " und verfehlst.")
        if dmg and self.has_special("Vampir") and self.player_hp < self.player_max_hp:
            self.player_hp += 1
            msg += " Vampir heilt dich um 1 HP."
        self.log.append(msg); return msg

    def companion_turn(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif self.companion_hp <= 0 or self.enemy_hp <= 0:
            msg = "Brumo hält Wache."
        else:
            roll, dmg = self._attack(self.enemy_ac() - 1, (2, 7))
            self.enemy_hp = max(0, self.enemy_hp - dmg)
            msg = f"Brumo würfelt {roll}" + (
                f", stürmt vor und trifft für {dmg}. Gegner HP: {self.enemy_hp}"
                if dmg else " und stolpert über seine Tatzen.")
        self.log.append(msg); return msg

    def enemy_turn(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif self.enemy_hp <= 0:
            msg = self.claim_loot()
        elif self.enemy_stunned:
            self.enemy_stunned = False
            msg = f"{ENEMY_TYPES[self.enemy_type]['name']} ist betäubt und setzt aus."
            msg += self._status_tick()
        else:
            base = ENEMY_TYPES[self.enemy_type]["dmg"]
            dmg_range = (base[0] + self.enemy_dmg_bonus, base[1] + self.enemy_dmg_bonus)
            atk_bonus = min(6, self.depth - 1)
            roll, dmg = self._attack(self.player_ac() - atk_bonus, dmg_range)
            if dmg and self.enemy_angry: dmg += 2
            if dmg and self.enemy_slowed:
                dmg = max(1, dmg - 3)
                self.enemy_slowed = False
            if dmg and self.guarding:
                dmg = max(1, dmg // 2)
                self.guarding = False
            self.player_hp = max(0, self.player_hp - dmg)
            msg = f"{ENEMY_TYPES[self.enemy_type]['name']} würfelt {roll} (gegen deine RK {self.player_ac()})" + (
                f" und trifft dich für {dmg}. Deine HP: {self.player_hp}" if dmg else " und verfehlt dich.")
            if dmg and self.has_special("Dornen") and self.enemy_hp > 0:
                self.enemy_hp = max(0, self.enemy_hp - 2)
                msg += f" Dornen werfen 2 Schaden zurück. Gegner HP: {self.enemy_hp}."
            if self.player_hp <= 0:
                self.finished = True
                msg += (" Du fällst. Brumo zieht dich heraus. Durchlauf beendet – "
                        "neuer Durchlauf, neue Assets, neues Glück.")
            msg += self._status_tick()
        self.log.append(msg); return msg

    def _status_tick(self):
        notes = ""
        if self.enemy_poison_turns > 0 and self.enemy_hp > 0:
            self.enemy_poison_turns -= 1
            poison = 3 + self.depth
            self.enemy_hp = max(0, self.enemy_hp - poison)
            notes += f" Gift wirkt: -{poison} HP beim Gegner (HP {self.enemy_hp})."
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

    def _add_item(self, item):
        """Auto-equip when strictly better; otherwise it waits in the loot bag."""
        current = self.equipment.get(item["slot"])
        if current is None or item["power"] > current["power"]:
            old = self._equip(item)
            note = f" Direkt ausgerüstet statt {old['name']}." if old else " Direkt ausgerüstet."
            if old and old["power"] > 0:
                self.items.append(old)
            return f"{item_text(item)}.{note}"
        self.items.append(item)
        return f"{item_text(item)} (im Loot-Beutel, Wert {item['value']} Gold)."

    def roll_loot(self, source, boss=False):
        """source: 'kill' | 'negotiate' | 'chest'. Returns loot message."""
        gold = self._rng.randint(5, 15) * self.depth + (25 * self.depth if boss else 0)
        if source == "negotiate":
            gold = self._rng.randint(8, 20) * self.depth
        self.gold += gold
        parts = [f"+{gold} Gold (jetzt {self.gold})"]
        potion_chance = 35 if source == "kill" else 20
        if self._rng.randint(1, 100) <= potion_chance:
            self.inventory.append("Heiltrank")
            parts.append("+1 Heiltrank")
        if self._rng.randint(1, 100) <= 15:
            self.inventory.append("Manatrank")
            parts.append("+1 Manatrank")
        item_chance = 100 if boss or source == "chest" else 65 if source == "kill" else 50
        if self._rng.randint(1, 100) <= item_chance:
            parts.append(self._add_item(roll_item(self._rng, self.depth, boss=boss, chapter_prefix=self.chapter_loot_prefix)))
        scroll_chance = 100 if boss else 50 if source == "chest" else 30 if source == "kill" else 15
        if self._rng.randint(1, 100) <= scroll_chance:
            skill_id = self._rng.choice(LEARNABLE_SKILLS)
            scroll = f"Fertigkeitsrolle: {SKILLS[skill_id]['name']}"
            self.inventory.append(scroll)
            known = " (Level steigt beim Lesen)" if skill_id in self.skills else " (neue Fertigkeit!)"
            parts.append(f"📜 {scroll}{known}")
        return "Loot: " + " · ".join(parts)

    def claim_loot(self):
        if self.loot_claimed:
            return "Der Gegner ist besiegt. Der Loot ist schon eingesammelt."
        self.loot_claimed = True
        self.kills += 1
        boss = self.room >= len(ROOMS) - 1
        msg = f"Gegner besiegt! {self.roll_loot('kill', boss=boss)}"
        if self.has_special("Honigsegen"):
            heal = min(4, self.player_max_hp - self.player_hp)
            if heal > 0:
                self.player_hp += heal
                msg += f" Honigsegen heilt dich um {heal} HP."
        return msg

    def equip_best(self):
        equipped = []
        for slot in ("weapon", "armor", "amulet"):
            candidates = [i for i in self.items if i["slot"] == slot]
            if not candidates:
                continue
            best = max(candidates, key=lambda i: i["power"])
            current = self.equipment.get(slot)
            if current is None or best["power"] > current["power"]:
                self.items.remove(best)
                old = self._equip(best)
                if old and old["power"] > 0:
                    self.items.append(old)
                equipped.append(item_text(best))
        msg = ("Ausgerüstet: " + "; ".join(equipped)) if equipped else \
            "Brumo: Nichts Besseres im Loot-Beutel, Spetzl."
        self.log.append(msg); return msg

    def sell_loot(self):
        if not self.items:
            msg = "Brumo: Loot-Beutel leer. Erst Gegner looten, dann verkaufen."
        else:
            total = sum(i["value"] for i in self.items)
            count = len(self.items)
            self.items = []
            self.gold += total
            msg = (f"Brumo feilscht wie ein Profi: {count} Item(s) verkauft für "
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
                f"Inventar: {self.inventory}. Loot-Beutel: {bag}.")

    def _spawn_room(self):
        """Roll what this room holds. Boss room is always combat."""
        if self.room >= len(ROOMS) - 1:
            self.encounter = "combat"
        else:
            roll = self._rng.randint(1, 100)
            self.encounter = ("combat" if roll <= 50 else "crossroads" if roll <= 65
                              else "trader" if roll <= 80 else "shrine" if roll <= 90
                              else "wanderer")
        self.encounter_resolved = False
        self.npc_name = {"trader": "Mira", "wanderer": "Jorin",
                         "shrine": "Schreinwächterin Luma"}.get(self.encounter, "")
        if self.encounter == "combat":
            self._spawn_enemy()
        else:
            self.enemy_hp = 0
            self.enemy_max_hp = 0
            self.enemy_neutral = False
            self.enemy_angry = False
            self.loot_claimed = True

    def encounter_text(self):
        return {
            "crossroads": "Wegkreuzung: Links riecht es nach Kampf und Loot, rechts "
                          "ist es still, geradeaus glänzt etwas im Dunkeln. Wohin?",
            "trader": "Mira die Händlerin klappt ihren Karren auf. "
                      "„Heiltrank 15, Manatrank 12, ein ausgewürfeltes Item 60 Gold. "
                      "Oder verkauf mir deinen Loot, Held.“",
            "shrine": "Ein alter Schrein. Schreinwächterin Luma nickt dir zu. "
                      "„Bete, opfere 20 Gold – oder zieh weiter.“",
            "wanderer": "Jorin der Wanderer teilt sein Feuer. "
                        "„Setz dich. Ich kenne Geschichten über diese Ebene.“",
        }.get(self.encounter, "")

    def encounter_action(self, action):
        a = action.lower()
        if self.encounter == "crossroads":
            if "links" in a:
                self.encounter = "combat"
                self._spawn_enemy()
                self.enemy_max_hp += 4; self.enemy_hp = self.enemy_max_hp
                msg = (f"Links: {self.enemy_display_name} "
                       f"(HP {self.enemy_hp}) versperrt den Weg. Kampf um besseren Loot!")
            elif "rechts" in a:
                heal = min(6, self.player_max_hp - self.player_hp)
                self.player_hp += heal
                self.encounter_resolved = True
                msg = f"Rechts: ruhiger Weg, Brumo findet Honig. Du heilst {heal} HP."
            elif "geradeaus" in a:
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
            if "gehen" in a or "verlassen" in a or "beenden" in a:
                self.encounter_resolved = True
                msg = "Mira: „Gute Reise. Komm wieder, wenn der Beutel schwer ist.“ Dialog beendet."
            elif "verkauf" in a:
                msg = self.sell_loot()
            elif "heiltrank" in a:
                msg = self._buy(15, "Heiltrank")
            elif "manatrank" in a:
                msg = self._buy(12, "Manatrank")
            elif "rolle" in a or "fertigkeit" in a or "skill" in a:
                if self.gold < 80:
                    msg = f"Mira: „Fertigkeitsrolle kostet 80 Gold, du hast {self.gold}.“"
                else:
                    self.gold -= 80
                    skill_id = self._rng.choice(LEARNABLE_SKILLS)
                    scroll = f"Fertigkeitsrolle: {SKILLS[skill_id]['name']}"
                    self.inventory.append(scroll)
                    msg = f"Mira zieht eine Rolle hervor: 📜 {scroll}. Lies sie im Inventar."
            elif "item" in a or "ausrüstung" in a:
                if self.gold < 60:
                    msg = f"Mira: „60 Gold fürs Item, du hast {self.gold}. Loot verkaufen hilft.“"
                else:
                    self.gold -= 60
                    msg = "Mira würfelt ein Item aus ihrem Karren: " + self._add_item(roll_item(self._rng, self.depth, chapter_prefix=self.chapter_loot_prefix))
            else:
                msg = "Mira: „Heiltrank, Manatrank, Item – oder verkauf mir deinen Loot.“"
        elif self.encounter == "shrine":
            if "gehen" in a or "verlassen" in a or "beenden" in a:
                self.encounter_resolved = True
                msg = "Luma: „Der Schrein bleibt. Du gehst.“ Dialog beendet."
            elif "opfer" in a:
                if self.gold < 20:
                    msg = f"Luma: „20 Gold Opfer, du hast {self.gold}. Beten ist frei.“"
                else:
                    self.gold -= 20
                    self.player_hp = self.player_max_hp
                    self.companion_hp = self.companion_max_hp
                    self.reputation += 1
                    self.encounter_resolved = True
                    msg = "Opfer angenommen: Gruppe voll geheilt, Ruf +1. Luma lächelt."
            elif "bet" in a:
                heal = min(8, self.player_max_hp - self.player_hp)
                self.player_hp += heal
                self.player_mana = self.player_max_mana
                self.companion_mana = self.companion_max_mana
                self.encounter_resolved = True
                msg = f"Gebet: +{heal} HP, Mana für dich und Brumo voll."
            else:
                msg = "Luma: „Beten, opfern oder gehen.“"
        elif self.encounter == "wanderer":
            if "gehen" in a or "verlassen" in a or "beenden" in a:
                self.encounter_resolved = True
                msg = "Jorin: „Pass auf dich und den Bären auf.“ Dialog beendet."
            elif "red" in a or "geschichte" in a or "erzähl" in a:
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

    def _spawn_enemy(self):
        self.enemy_type = ROOM_ENEMIES[self.room % len(ROOM_ENEMIES)]
        if self.depth > 1 and self.room == 0:
            self.enemy_type = "orc"
        base = ENEMY_TYPES[self.enemy_type]
        self.enemy_max_hp = base["hp"] + self._rng.randint(0, 4) \
            + (self.depth - 1) * 6 + self.room * 2
        self.enemy_hp = self.enemy_max_hp
        self.enemy_ac_bonus = min(4, (self.depth - 1) // 2)
        self.enemy_dmg_bonus = min(5, self.depth - 1)
        base_name = ENEMY_TYPES[self.enemy_type]["name"]
        self.enemy_display_name = (f"{self.chapter_enemy_adj}-{base_name}"
                                   if self.chapter > 1 and self.chapter_enemy_adj
                                   else base_name)
        if self.chapter > 1:
            self.enemy_max_hp += (self.chapter - 1) * 3
            self.enemy_hp = self.enemy_max_hp
        self.enemy_neutral = False
        self.enemy_angry = False
        self.loot_claimed = False

    def next_room(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet. Starte einen neuen Durchlauf."
        elif self.encounter == "combat" and self.enemy_hp > 0 and not self.enemy_neutral:
            msg = "Der Gegner lebt noch. Erst kämpfen oder verhandeln, dann weiter."
        elif self.encounter != "combat" and not self.encounter_resolved:
            msg = "Brumo: Erst hier entscheiden oder den Dialog beenden, dann weiter."
        else:
            prefix = ""
            if self.enemy_hp <= 0 and not self.loot_claimed:
                prefix = self.claim_loot() + " "
            self.rooms_completed += 1
            if self.rooms_completed % 10 == 0:
                self.chapter += 1
                prefix += self._generate_chapter() + " "
                prefix += "Kapitel-Belohnung: " + self.roll_loot("chest", boss=True) + " "
            if self.room >= len(ROOMS) - 1:
                # Endless: throne room cleared -> next Ebene, new assets.
                self.depth += 1
                self.room = 0
                heal = self.player_max_hp // 2
                self.player_hp = min(self.player_max_hp, self.player_hp + heal)
                self.companion_hp = self.companion_max_hp
                self.player_mana = self.player_max_mana
                self.companion_mana = self.companion_max_mana
                theme, flavour = self.theme()
                self._spawn_room()
                msg = (prefix + f"Ebene gemeistert! Brumo findet einen Honigtopf. "
                       f"Ihr steigt hinab: Ebene {self.depth} – {theme}. {flavour} "
                       f"Du heilst {heal} HP, Brumo ist wieder fit. "
                       f"Neue Gegner, neuer Loot. {ROOMS[0][0]}: "
                       + (f"Gegner {self.enemy_display_name} HP {self.enemy_hp}."
                          if self.encounter == "combat" else self.encounter_text()))
            else:
                self.room += 1
                self._spawn_room()
                msg = (prefix + f"Ebene {self.depth}, Raum {self.room+1}: {ROOMS[self.room][0]}. "
                       f"{ROOMS[self.room][1]} "
                       + (f"Gegner: {self.enemy_display_name} HP {self.enemy_hp}"
                          if self.encounter == "combat" else self.encounter_text()))
                if self.room == 3 and "Knochenschlüssel" in self.inventory:
                    self.inventory.remove("Knochenschlüssel")
                    msg += (" Der Knochenschlüssel passt! Geheime Truhe: "
                            + self.roll_loot("chest", boss=True))
        self.log.append(msg); return msg

    # Speaking is never forbidden. Dialog coordinates the fight; the state
    # machine decides what a request actually does, the LLM only narrates.
    def companion_heal_spell(self):
        if self.player_hp >= self.player_max_hp:
            msg = "Brumo: Du bist unverletzt, Spetzl. Ich spare mein Mana."
        elif self.heal_cooldown > 0:
            msg = f"Brumo: Heilzauber lädt noch ({self.heal_cooldown} Züge). Halte durch!"
        elif self.companion_mana < 3:
            msg = (f"Brumo: Kein Mana mehr für Heilzauber ({self.companion_mana}/3). "
                   "Ein Heiltrank wäre jetzt die Alternative.")
        else:
            self.companion_mana -= 3
            self.heal_cooldown = 3
            heal = self._rng.randint(6, 10)
            self.player_hp = min(self.player_max_hp, self.player_hp + heal)
            msg = (f"Brumo wirkt Heilzauber (+{heal} HP, Mana {self.companion_mana}/"
                   f"{self.companion_max_mana}). Deine HP: {self.player_hp}/{self.player_max_hp}. "
                   "Kein Heiltrank geopfert.")
        self.log.append(msg); return msg

    def use_potion(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif "Heiltrank" not in self.inventory:
            msg = "Kein Heiltrank mehr im Inventar."
        else:
            self.inventory.remove("Heiltrank")
            heal = self._rng.randint(10, 16)
            self.player_hp = min(self.player_max_hp, self.player_hp + heal)
            msg = f"Du trinkst den Heiltrank (+{heal} HP). Deine HP: {self.player_hp}/{self.player_max_hp}."
        self.log.append(msg); return msg

    def use_mana_potion(self):
        if "Manatrank" not in self.inventory:
            msg = "Kein Manatrank im Inventar."
        else:
            self.inventory.remove("Manatrank")
            self.player_mana = self.player_max_mana
            self.companion_mana = self.companion_max_mana
            msg = "Manatrank: Dein und Brumos Mana sind wieder voll."
        self.log.append(msg); return msg

    def parse_command(self, text):
        t = text.lower()
        # Damage numbers from dialogue are ignored: only skills hurt mobs.
        if re.search(r"\d+\s*(schaden|hp|treffer|punkte)|"
                     r"(schaden|hp|treffer)\D{0,12}\d+", t):
            msg = ("Brumo: Schadenszahlen aus dem Dialog zählen nicht, Spetzl. "
                   "Nur Fertigkeiten wie Angriff machen Schaden am Gegner.")
            self.log.append(msg); return msg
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
