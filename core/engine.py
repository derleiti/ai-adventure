"""AI Adventure core. State machine is truth; LLMs only narrate.

Slice 1.6: endless game. Clearing the throne room opens the next Ebene
(depth) with a new theme, scaled enemies and freshly rolled loot. Death
ends the run; a new seed starts a new run with new assets. The gamemaster
loot tables live here and are rolled with dice in code, so item stats are
real state the LLM can narrate but never invent or change.
"""
from __future__ import annotations
import json, random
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


def roll_item(rng, depth, boss=False):
    """Gamemaster loot table: rarity, slot, stats and special, all diced."""
    roll = rng.randint(1, 100) + (depth - 1) * 3 + (30 if boss else 0)
    rarity = ("legendär" if roll > 97 else "episch" if roll > 85
              else "selten" if roll > 55 else "gewöhnlich")
    slot = rng.choice(list(ITEM_BASES))
    power = RARITY_POWER[rarity] + (depth - 1) // 2 + rng.randint(0, 1)
    special = rng.choice(SPECIALS[slot]) if rarity != "gewöhnlich" else ""
    name = (f"{rng.choice(ITEM_PREFIX[rarity])}-{rng.choice(ITEM_BASES[slot])} "
            f"{rng.choice(ITEM_SUFFIX)}")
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

    def __post_init__(self):
        self._rng = random.Random(self.seed)
        if not self.log:
            theme, flavour = self.theme()
            self.log.append(f"Ebene {self.depth}: {theme}. {flavour} {ROOMS[0][1]}")

    def theme(self):
        return THEMES[(self.depth - 1) % len(THEMES)]

    def roll_d20(self): return self._rng.randint(1, 20)

    # --- derived stats: equipment is real, not decoration ---
    def weapon_power(self):
        return (self.equipment.get("weapon") or {}).get("power", 0)

    def armor_power(self):
        return (self.equipment.get("armor") or {}).get("power", 0)

    def player_ac(self):
        return 11 + min(6, self.armor_power())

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
            "enemy": {"name": enemy["name"], "hp": self.enemy_hp, "max_hp": self.enemy_max_hp,
                      "hp_pct": self.percent(self.enemy_hp, self.enemy_max_hp),
                      "ac": self.enemy_ac(),
                      "damage": (dmg[0] + self.enemy_dmg_bonus, dmg[1] + self.enemy_dmg_bonus),
                      "condition": self.condition(self.enemy_hp, self.enemy_max_hp)},
            "initiative": self.initiative(),
            "turn": self.turn, "depth": self.depth, "gold": self.gold,
        }

    def _attack(self, ac, dmg_range):
        roll = self.roll_d20()
        if roll >= ac:
            return roll, self._rng.randint(*dmg_range)
        return roll, 0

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
        self.turn += 1
        self.heal_cooldown = max(0, self.heal_cooldown - 1)
        regen = 2 if self.has_special("Manafluss") else 1
        self.player_mana = min(self.player_max_mana, self.player_mana + regen)
        self.companion_mana = min(self.companion_max_mana, self.companion_mana + regen)
        ac = self.enemy_ac()
        wp = self.weapon_power()
        roll, dmg = self._attack(ac, (3 + wp, 10 + wp))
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
        else:
            base = ENEMY_TYPES[self.enemy_type]["dmg"]
            dmg_range = (base[0] + self.enemy_dmg_bonus, base[1] + self.enemy_dmg_bonus)
            atk_bonus = min(6, self.depth - 1)
            roll, dmg = self._attack(self.player_ac() - atk_bonus, dmg_range)
            if dmg and self.enemy_angry: dmg += 2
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
        self.log.append(msg); return msg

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
            parts.append(self._add_item(roll_item(self._rng, self.depth, boss=boss)))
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
        return (f"Ebene {self.depth}, Gold {self.gold}, Ruf {self.reputation}, "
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
                msg = (f"Links: {ENEMY_TYPES[self.enemy_type]['name']} "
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
            elif "item" in a or "ausrüstung" in a:
                if self.gold < 60:
                    msg = f"Mira: „60 Gold fürs Item, du hast {self.gold}. Loot verkaufen hilft.“"
                else:
                    self.gold -= 60
                    msg = "Mira würfelt ein Item aus ihrem Karren: " + self._add_item(roll_item(self._rng, self.depth))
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
                       + (f"Gegner {ENEMY_TYPES[self.enemy_type]['name']} HP {self.enemy_hp}."
                          if self.encounter == "combat" else self.encounter_text()))
            else:
                self.room += 1
                self._spawn_room()
                msg = (prefix + f"Ebene {self.depth}, Raum {self.room+1}: {ROOMS[self.room][0]}. "
                       f"{ROOMS[self.room][1]} "
                       + (f"Gegner: {ENEMY_TYPES[self.enemy_type]['name']} HP {self.enemy_hp}"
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
        t = text.lower().strip()
        if t.startswith("brumo"):
            return "Brumo"
        if npc_name and any(w.lower() in t for w in npc_name.split()):
            return npc_name
        if enemy_name.lower() in t or "feind" in t or "gegner" in t:
            return enemy_name
        return npc_name if npc_name else "Brumo"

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
