"""AI Adventure Slice 1 core. State machine is truth; LLMs only narrate."""
from __future__ import annotations
import json, random
from dataclasses import dataclass, field, asdict

ENEMY_TYPES = {
    "goblin": {"hp": 14, "ac": 11, "dmg": (1, 6), "name": "Goblin"},
    "skeleton": {"hp": 18, "ac": 12, "dmg": (1, 8), "name": "Skelett"},
}
ROOMS = [
    ("Eingangshalle", "Fackeln flackern. Brumo schnuppert Honig in der Luft."),
    ("Bibliothek", "Staubige Regale, ein Flüstern zwischen den Seiten."),
    ("Krypta", "Kalte Luft. Knochen klappern in der Dunkelheit."),
    ("Schatzkammer", "Gold glänzt, aber etwas bewacht es."),
    ("Thronsaal", "Der letzte Gegner wartet. Brumo stellt sich neben dich."),
]

@dataclass
class GameState:
    seed: int
    room: int = 0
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
    inventory: list = field(default_factory=lambda: ["Heiltrank"])
    log: list = field(default_factory=list)
    turn: int = 0
    finished: bool = False
    heal_cooldown: int = 0
    guarding: bool = False
    enemy_neutral: bool = False
    enemy_angry: bool = False
    reputation: int = 0

    def __post_init__(self):
        self._rng = random.Random(self.seed)
        if not self.log:
            self.log.append(ROOMS[0][1])

    def roll_d20(self): return self._rng.randint(1, 20)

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
        # Deterministic per seed+room so the display never lies about order.
        rng = random.Random(self.seed + self.room * 97)
        order = [("Du", rng.randint(1, 20) + 2),
                 ("Brumo", rng.randint(1, 20) + 1),
                 (ENEMY_TYPES[self.enemy_type]["name"], rng.randint(1, 20))]
        return sorted(order, key=lambda x: -x[1])

    def group_status(self):
        enemy = ENEMY_TYPES[self.enemy_type]
        return {
            "player": {"hp": self.player_hp, "max_hp": self.player_max_hp,
                       "hp_pct": self.percent(self.player_hp, self.player_max_hp),
                       "mana": self.player_mana, "max_mana": self.player_max_mana,
                       "mana_pct": self.percent(self.player_mana, self.player_max_mana),
                       "condition": self.condition(self.player_hp, self.player_max_hp)},
            "companion": {"hp": self.companion_hp, "max_hp": self.companion_max_hp,
                          "hp_pct": self.percent(self.companion_hp, self.companion_max_hp),
                          "mana": self.companion_mana, "max_mana": self.companion_max_mana,
                          "mana_pct": self.percent(self.companion_mana, self.companion_max_mana),
                          "condition": self.condition(self.companion_hp, self.companion_max_hp)},
            "enemy": {"name": enemy["name"], "hp": self.enemy_hp, "max_hp": self.enemy_max_hp,
                      "hp_pct": self.percent(self.enemy_hp, self.enemy_max_hp),
                      "ac": enemy["ac"], "damage": enemy["dmg"],
                      "condition": self.condition(self.enemy_hp, self.enemy_max_hp)},
            "initiative": self.initiative(),
            "turn": self.turn,
        }

    def _attack(self, actor, ac, dmg_range):
        roll = self.roll_d20()
        if roll >= ac:
            dmg = self._rng.randint(*dmg_range)
            return roll, dmg
        return roll, 0

    def player_attack(self):
        if self.finished: return "Das Abenteuer ist beendet."
        if self.enemy_neutral:
            self.enemy_neutral = False
            self.enemy_angry = True
            self.reputation -= 1
            self.log.append("Du brichst den Frieden. Der Gegner ist wütend! Ruf -1.")
        self.turn += 1
        self.heal_cooldown = max(0, self.heal_cooldown - 1)
        self.player_mana = min(self.player_max_mana, self.player_mana + 1)
        self.companion_mana = min(self.companion_max_mana, self.companion_mana + 1)
        ac = ENEMY_TYPES[self.enemy_type]["ac"]
        roll, dmg = self._attack("player", ac, (3, 10))
        self.enemy_hp = max(0, self.enemy_hp - dmg)
        msg = f"Du würfelst {roll} (gegen RK {ac})" + (f" und triffst für {dmg}. Gegner HP: {self.enemy_hp}" if dmg else " und verfehlst.")
        self.log.append(msg); return msg

    def companion_turn(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif self.companion_hp <= 0 or self.enemy_hp <= 0:
            msg = "Brumo hält Wache."
        else:
            ac = ENEMY_TYPES[self.enemy_type]["ac"]
            roll, dmg = self._attack("companion", ac - 1, (2, 7))
            self.enemy_hp = max(0, self.enemy_hp - dmg)
            msg = f"Brumo würfelt {roll}" + (f", stürmt vor und trifft für {dmg}. Gegner HP: {self.enemy_hp}" if dmg else " und stolpert über seine Tatzen.")
        self.log.append(msg); return msg

    def enemy_turn(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif self.enemy_hp <= 0:
            msg = "Der Gegner ist besiegt. Beute glänzt im Dunkeln."
            if "Goldmünzen" not in self.inventory: self.inventory.append("Goldmünzen")
        else:
            roll, dmg = self._attack("enemy", 11, ENEMY_TYPES[self.enemy_type]["dmg"])
            if dmg and self.enemy_angry: dmg += 2
            if dmg and self.guarding:
                dmg = max(1, dmg // 2)
                self.guarding = False
            self.player_hp = max(0, self.player_hp - dmg)
            msg = f"{ENEMY_TYPES[self.enemy_type]['name']} würfelt {roll}" + (f" und trifft dich für {dmg}. Deine HP: {self.player_hp}" if dmg else " und verfehlt dich.")
            if self.player_hp <= 0: self.finished = True
        self.log.append(msg); return msg

    def next_room(self):
        if self.finished:
            msg = "Das Abenteuer ist beendet."
        elif self.enemy_hp > 0 and not self.enemy_neutral:
            msg = "Der Gegner lebt noch. Erst kämpfen oder verhandeln, dann weiter."
        elif self.room >= len(ROOMS) - 1:
            self.finished = True
            msg = "Du hast den Dungeon gemeistert. Brumo findet einen Honigtopf. Sieg!"
        else:
            self.room += 1
            self.enemy_neutral = False
            self.enemy_angry = False
            self.enemy_type = "skeleton" if self.room % 2 else "goblin"
            self.enemy_max_hp = ENEMY_TYPES[self.enemy_type]["hp"] + self._rng.randint(0, 4)
            self.enemy_hp = self.enemy_max_hp
            msg = f"Raum {self.room+1}: {ROOMS[self.room][0]}. {ROOMS[self.room][1]} Gegner: {ENEMY_TYPES[self.enemy_type]['name']} HP {self.enemy_hp}"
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

    def parse_command(self, text):
        t = text.lower()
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
            msg = (f"Brumo: Du {st['player']['hp']}/{st['player']['max_hp']} HP, "
                   f"ich {st['companion']['hp']}/{st['companion']['max_hp']} HP und "
                   f"{st['companion']['mana']} Mana, {st['enemy']['name']} "
                   f"{st['enemy']['hp']}/{st['enemy']['max_hp']} HP ({st['enemy']['condition']}).")
            self.log.append(msg); return msg
        return None  # free speech: provider/LLM narrates, no state change

    def negotiate(self):
        # Talking has consequences: a real Charisma roll in the state machine.
        if self.enemy_hp <= 0:
            msg = "Brumo: Der ist schon besiegt, Spetzl. Verhandeln ist vorbei."
        elif self.enemy_neutral:
            msg = "Der Gegner nickt friedlich. Der Weg ist frei."
        else:
            roll = self.roll_d20() + 2
            dc = 13 if self.enemy_hp > self.enemy_max_hp // 2 else 10
            name = ENEMY_TYPES[self.enemy_type]["name"]
            if roll >= dc:
                self.enemy_neutral = True
                self.reputation += 1
                loot = "Knochenschlüssel" if self.enemy_type == "skeleton" else "Goblin-Goldbeutel"
                if loot not in self.inventory: self.inventory.append(loot)
                msg = (f"Verhandlung: Du würfelst {roll} gegen SG {dc}. {name} senkt die Waffe, "
                       f"überlässt dir {loot} und lässt euch ziehen. Ruf +1 (jetzt {self.reputation}).")
            else:
                self.enemy_angry = True
                msg = (f"Verhandlung: Du würfelst {roll} gegen SG {dc}. {name} lacht nur "
                       "und wird wütend (+2 Schaden). Reden hat Folgen, Spetzl.")
        self.log.append(msg); return msg

    @staticmethod
    def addressee(text, enemy_name):
        t = text.lower().strip()
        if t.startswith("brumo"):
            return "Brumo"
        if enemy_name.lower() in t or "feind" in t or "gegner" in t:
            return enemy_name
        return "Brumo"

    def save_json(self):
        data = asdict(self); return json.dumps(data, ensure_ascii=False)

    @classmethod
    def load_json(cls, text):
        data = json.loads(text)
        state = cls(seed=data.pop("seed"))
        for k, v in data.items(): setattr(state, k, v)
        # RNG state is not persisted in Slice 1; reseeding keeps load deterministic per seed+turn.
        state._rng = random.Random(state.seed + state.turn)
        return state

class FallbackProvider:
    """Honest fallback when no LLM provider is configured or it times out."""
    def fast_reply(self, role, prompt):
        return f"{role}: Ich bin da, Spetzl. (Offline-Fallback, kein LLM verbunden.)"
    def game_master_plan(self, summary):
        return "Spielmeister offline: nächster Raum wird aus der Zustandsmaschine erzeugt."
    def scene_image_prompt(self, room):
        return f"dark fantasy dungeon scene, {room}, painterly, no text"
