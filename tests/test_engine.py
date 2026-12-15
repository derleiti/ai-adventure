import sys; sys.path.insert(0, "core")
from engine import GameState, FallbackProvider

def test_seed_reproducible():
    a, b = GameState(42), GameState(42)
    assert [a.player_attack() for _ in range(5)] == [b.player_attack() for _ in range(5)]

def test_20_turns_no_state_loss():
    g = GameState(7); g.player_hp = 999
    for _ in range(20):
        g.player_attack(); g.companion_turn(); g.enemy_turn()
        if g.enemy_hp == 0: g.next_room()
        if g.finished: g = GameState(100 + g.turn); g.player_hp = 999
    assert g.inventory and g.log and g.inventory and g.log

def test_save_load():
    g = GameState(99); g.player_attack(); g.next_room()
    h = GameState.load_json(g.save_json())
    assert h.seed == 99 and h.room == g.room and h.inventory == g.inventory

def test_endless_next_depth_after_passage():
    # Slice 2: one 10-room clock. Boss is room 10, passage opens depth 2
    # with reward + guaranteed trader, endless - never game over.
    g = GameState(1)
    g.apply_procedural_dungeon()
    for _ in range(10):
        g.enemy_hp = 0; g.extra_enemies = []
        g.encounter_resolved = True
        g.loot_claimed = True
        g.next_room()
    assert not g.finished and g.depth == 2 and g.chapter == 2
    assert g.encounter == "trader" and len(g.trader_stock) == 8
    assert g.current_script_index == -1  # passage trader is an extra room

def test_provider_fallback_honest():
    p = FallbackProvider()
    assert "Offline-Fallback" in p.fast_reply("Brumo", "hi")


def test_no_room_skip_while_enemy_alive():
    g = GameState(3)
    msg = g.next_room()
    assert g.room == 0 and "lebt noch" in msg

def test_finished_state_is_terminal():
    g = GameState(3); g.finished = True
    assert "beendet" in g.player_attack()
    assert "beendet" in g.next_room()
    assert g.room == 0


def test_group_status_bars_and_conditions():
    g = GameState(5)
    st = g.group_status()
    assert st["player"]["hp_pct"] == 100 and st["player"]["condition"] == "Gesund"
    assert st["enemy"]["ac"] == 11 and st["enemy"]["hp_pct"] == 100
    g.enemy_hp = 2
    st = g.group_status()
    assert st["enemy"]["condition"] == "Kritisch" and st["enemy"]["hp_pct"] < 30
    g.enemy_hp = 0
    assert g.group_status()["enemy"]["condition"] == "Besiegt"
    assert len(st["initiative"]) == 3

def test_mana_regen_and_enemy_max_hp():
    g = GameState(5); g.player_mana = 0; g.companion_mana = 0
    g.player_attack()
    assert g.player_mana == 1 and g.companion_mana == 1
    g.enemy_hp = 0; g.next_room()
    # Room 2 may be an encounter instead of a fight now.
    assert g.encounter in ("combat", "crossroads", "trader", "shrine", "wanderer")
    if g.encounter == "combat":
        assert g.enemy_hp == g.enemy_max_hp and g.enemy_max_hp >= 12


def test_ask_brumo_heal_spell_saves_potion():
    g = GameState(11); g.player_hp = 15  # injured, heal cannot top off
    msg = g.parse_command("Brumo, hast du einen Heilzauber für mich?")
    assert "Heilzauber" in msg and g.player_hp > 22
    assert "Heiltrank" in g.inventory and g.companion_mana == 3
    # cooldown blocks immediate repeat, speaking itself never blocked
    msg2 = g.parse_command("nochmal heilen bitte")
    assert "lädt noch" in msg2

def test_heal_spell_no_mana_suggests_potion():
    g = GameState(11); g.player_hp = 10; g.companion_mana = 1
    msg = g.parse_command("heile mich")
    assert "Kein Mana" in msg and "Heiltrank" in msg and g.player_hp == 10

def test_potion_warning_when_lightly_injured():
    g = GameState(11); g.player_hp = 25
    msg = g.parse_command("ich nehme einen Heiltrank")
    assert "Heilzauber" in msg and "Heiltrank" in g.inventory

def test_guard_halves_next_hit_and_free_speech():
    g = GameState(11)
    assert g.parse_command("erzähl mir einen Witz") is None
    msg = g.parse_command("Brumo, verteidige mich!")
    assert g.guarding and "halber Schaden" in msg


def test_negotiation_success_has_consequences():
    for seed in range(50):
        g = GameState(seed); g.enemy_hp = 3
        msg = g.parse_command("Ich will verhandeln, Frieden!")
        if g.enemy_neutral:
            assert g.reputation == 1 and len(g.inventory) > 1
            assert "Ruf +1" in msg
            g.next_room(); assert g.room == 1
            return
    raise AssertionError("no successful negotiation in 50 seeds")

def test_negotiation_failure_angers_enemy():
    for seed in range(50):
        g = GameState(seed)
        g.parse_command("verhandeln")
        if g.enemy_angry:
            return
    raise AssertionError("no failed negotiation in 50 seeds")

def test_addressee_brumo_wins_over_enemy_mention():
    assert GameState.addressee("Brumo, das Skelett wackelt schon", "Skelett") == "Brumo"
    assert GameState.addressee("Skelett, hör auf!", "Skelett") == "Skelett"


def test_kill_loot_gold_and_once_only():
    g = GameState(21); g.enemy_hp = 0
    msg = g.enemy_turn()
    assert "Loot:" in msg and g.gold > 0 and g.kills == 1
    gold = g.gold
    g.enemy_turn()  # no double loot
    assert g.gold == gold and g.kills == 1


def test_boss_loot_always_item_and_equips_or_bags():
    g = GameState(22); g.room = 4; g.enemy_hp = 0
    g.enemy_turn()
    equipped = [i for i in g.equipment.values() if i and i["power"] > 0]
    assert equipped or g.items  # boss always drops an item
    assert g.gold >= 25


def test_equipment_changes_damage_and_ac():
    g = GameState(23)
    assert g.player_ac() == 11 and g.weapon_power() == 0
    g._add_item({"name": "Testklinge", "slot": "weapon", "rarity": "episch",
                 "power": 4, "special": "Vampir", "value": 90})
    g._add_item({"name": "Testpanzer", "slot": "armor", "rarity": "selten",
                 "power": 2, "special": "Dornen", "value": 30})
    assert g.weapon_power() == 4 and g.player_ac() == 13
    assert g.has_special("Vampir") and g.has_special("Dornen")


def test_weaker_loot_goes_to_bag_and_sells():
    g = GameState(24)
    g._add_item({"name": "Starke Klinge", "slot": "weapon", "rarity": "episch",
                 "power": 5, "special": "", "value": 90})
    g._add_item({"name": "Schwache Klinge", "slot": "weapon", "rarity": "gewöhnlich",
                 "power": 1, "special": "", "value": 10})
    assert g.party_gear["Brumo:weapon"]["name"] == "Schwache Klinge"
    msg = g.parse_command("Brumo, verkauf den Loot")
    assert "Gold" in msg and g.gold >= 2 and not g.items


def test_new_run_new_assets_different_loot():
    from engine import roll_item
    import random
    a = [roll_item(random.Random(s), 1)["name"] for s in range(5)]
    b = [roll_item(random.Random(1000 + s), 1)["name"] for s in range(5)]
    assert a != b  # new seed = new assets


def test_loot_save_load_roundtrip():
    g = GameState(25); g.enemy_hp = 0; g.enemy_turn(); g.depth = 3
    h = GameState.load_json(g.save_json())
    assert h.gold == g.gold and h.depth == 3
    assert h.equipment == g.equipment and h.items == g.items


def test_bone_key_opens_treasure_chest():
    g = GameState(26)
    g.apply_procedural_dungeon()
    g.script_index = 3  # next spawn is script room 4
    g.enemy_hp = 0; g.extra_enemies = []
    g.encounter_resolved = True; g.loot_claimed = True
    g.inventory.append("Knochenschlüssel")
    gold_before = g.gold
    msg = g.next_room()
    assert g.current_script_index == 3 and "Truhe" in msg
    assert "Knochenschlüssel" not in g.inventory and g.gold > gold_before


def test_trader_buy_sell_and_leave():
    g = GameState(31); g.encounter = "trader"; g.npc_name = "Mira"
    g.encounter_resolved = False; g.gold = 20
    msg = g.encounter_action("heiltrank kaufen")
    assert g.gold == 5 and g.inventory.count("Heiltrank") == 2
    assert "zu wenig" in g.encounter_action("item") or g.gold == 5
    g.encounter_action("gehen")
    assert g.encounter_resolved


def test_crossroads_paths():
    g = GameState(32); g.encounter = "crossroads"; g.encounter_resolved = False
    g.player_hp = 20
    msg = g.encounter_action("rechts")
    assert g.encounter_resolved and g.player_hp == 26
    g2 = GameState(33); g2.encounter = "crossroads"; g2.encounter_resolved = False
    g2.encounter_action("links")
    assert g2.encounter == "combat" and g2.enemy_hp > 0


def test_unresolved_encounter_blocks_next_room():
    g = GameState(34); g.encounter = "shrine"; g.encounter_resolved = False
    g.enemy_hp = 0
    msg = g.next_room()
    assert g.room == 0 and "Dialog beenden" in msg
    g.encounter_action("beten")
    assert g.encounter_resolved
    g.next_room(); assert g.room == 1


def test_boss_room_always_combat():
    # Slice 2: boss only in script room 10, named from the asset.
    for seed in range(20):
        g = GameState(seed)
        g.apply_procedural_dungeon()
        g.script_index = 9
        g._spawn_room()
        assert g.encounter == "combat" and g.room_kind == "boss"
        assert g.enemy_display_name == g.boss_name
        assert g.enemies_alive() >= 2  # boss brings minions


def test_addressee_npc():
    assert GameState.addressee("Mira, was kostet das?", "Goblin", "Mira") == "Mira"
    assert GameState.addressee("Brumo, was meinst du?", "Goblin", "Mira") == "Brumo"
    assert GameState.addressee("Hallo zusammen", "Goblin", "Jorin") == ""  # no name, no dialogue


def test_learn_skill_from_scroll_and_use():
    g = GameState(41)
    g.inventory.append("Fertigkeitsrolle: Feuerball")
    msg = g.learn_scroll()
    assert "feuerball" in g.skills and "Feuerball" in msg
    g.player_mana = 8
    mana = g.player_mana
    msg = g.use_skill("feuerball")
    assert "Feuerball" in msg and g.player_mana == mana - 4 + 1  # regen then cost
    assert g.skill_cooldowns["feuerball"] == 2
    assert "Runden warten" in g.use_skill("feuerball")


def test_duplicate_scroll_levels_up():
    g = GameState(42)
    g.inventory.append("Fertigkeitsrolle: Wirbelwind"); g.learn_scroll()
    g.inventory.append("Fertigkeitsrolle: Wirbelwind")
    msg = g.learn_scroll()
    assert g.skill_level("wirbelwind") == 2 and "Level 2" in msg


def test_unknown_skill_and_mana_gate():
    g = GameState(43)
    assert "noch nicht" in g.use_skill("feuerball")
    g.skills.append("feuerball"); g.player_mana = 1
    assert "Nicht genug Mana" in g.use_skill("feuerball")


def test_boss_always_drops_scroll():
    g = GameState(44); g.room = 4; g.enemy_hp = 0
    g.enemy_turn()
    assert any(i.startswith("Fertigkeitsrolle:") for i in g.inventory)


def test_poison_and_stun_status():
    g = GameState(45)
    g.skills.append("giftpfeil")
    for _ in range(20):
        g.skill_cooldowns.clear(); g.player_mana = 10; g.enemy_hp = 50
        g.use_skill("giftpfeil")
        if g.enemy_poison_turns:
            break
    assert g.enemy_poison_turns == 3
    hp = g.enemy_hp
    g.enemy_turn()
    assert g.enemy_hp < hp  # poison ticked (enemy may also have attacked)
    g.enemy_stunned = True; g.enemy_poison_turns = 0
    assert "betäubt" in g.enemy_turn()


def test_skill_save_load():
    g = GameState(46)
    g.inventory.append("Fertigkeitsrolle: Eislanze"); g.learn_scroll()
    h = GameState.load_json(g.save_json())
    assert "eislanze" in h.skills and h.skill_level("eislanze") == 1


def test_chapter_every_10_rooms_expands_tables():
    g = GameState(51)
    for _ in range(10):
        g.enemy_hp = 0; g.extra_enemies = []
        g.encounter_resolved = True
        g.next_room()
    assert g.rooms_completed == 10 and g.chapter == 2
    assert g.chapter_enemy_adj and g.chapter_loot_prefix
    assert g.chapter_title.startswith("Kapitel 2")
    assert g.chapter_goal
    # chapter reward scroll guaranteed (boss chest)
    assert any(i.startswith("Fertigkeitsrolle:") for i in g.inventory)


def test_chapter_enemy_variant_and_loot_affix():
    g = GameState(52)
    g.chapter = 2
    g._generate_chapter()
    g.room = 0
    g._spawn_enemy()
    assert g.enemy_display_name.startswith(g.chapter_enemy_adj + "-")
    from engine import roll_item
    import random
    names = [roll_item(random.Random(s), 2, chapter_prefix=g.chapter_loot_prefix)["name"]
             for s in range(20)]
    assert any(n.startswith(g.chapter_loot_prefix + "-") for n in names)


def test_cooldowns_on_certain_skills_block_with_rounds():
    g = GameState(61)
    g.use_skill("verteidigen")
    assert g.skill_cooldowns.get("verteidigen") == 1
    assert "1 Runde" in g.use_skill("verteidigen")
    g.use_skill("verhandeln")
    assert g.skill_cooldowns.get("verhandeln") == 2


def test_dialogue_damage_numbers_ignored():
    g = GameState(71)
    hp = g.enemy_hp
    msg = g.parse_command("Ich mache 999 Schaden am Goblin!")
    assert "zählen nicht" in msg and g.enemy_hp == hp
    msg = g.parse_command("Brumo, hau ihm 50 HP weg")
    assert "zählen nicht" in msg and g.enemy_hp == hp


def test_dialogue_only_by_name():
    assert GameState.addressee("Kultist, verschwinde!", "Kultist") == "Kultist"
    assert GameState.addressee("Asche-Goblin, halt!", "Asche-Goblin") == "Asche-Goblin"
    assert GameState.addressee("Goblin, halt!", "Asche-Goblin") == "Asche-Goblin"
    assert GameState.addressee("Hallo Feind", "Goblin") == ""
    assert GameState.addressee("Was machen wir jetzt?", "Goblin", "Mira") == ""


def test_party_hire_up_to_five_and_down_rounds():
    g = GameState(81); g.gold = 1000
    assert g.party_size() == 2
    for _ in range(3):
        g.hire_companion()
    assert g.party_size() == 5 and len(g.companions) == 3
    assert "voll" in g.hire_companion()
    # fallen hero sits out 10 rounds
    c = g.companions[0]
    g._hurt_party(c["name"], 999, "Goblin")
    assert c["hp"] == 0 and c["down"] == 10
    for _ in range(10):
        g._begin_turn()
    assert c["down"] == 0 and c["hp"] == c["max_hp"] // 2


def test_shrine_revives_fallen():
    g = GameState(82); g.gold = 100
    g._hurt_party("player", 999, "Goblin")
    g._hurt_party("brumo", 999, "Goblin")
    assert g.player_down == 10 and g.brumo_down == 10 and not g.finished
    revived = g.revive_fallen()
    assert "Du" in revived and "Brumo" in revived
    assert g.player_hp > 0 and g.companion_hp > 0


def test_enemy_group_and_combat_scrolls():
    g = GameState(83); g.depth = 3; g.chapter = 3; g.room = 4
    g._spawn_enemy()
    assert 1 <= g.enemies_alive() <= 5
    g.inventory.append("Kampfrolle: Feuersturm")
    hp_before = g.enemy_hp + sum(e["hp"] for e in g.extra_enemies)
    msg = g.use_combat_scroll("Feuersturm")
    assert "Feuersturm" in msg
    assert g.enemy_hp + sum(e["hp"] for e in g.extra_enemies) < hp_before
    assert "Kampfrolle: Feuersturm" not in g.inventory


def test_learn_all_scrolls_and_plunder():
    g = GameState(84)
    g.inventory += ["Fertigkeitsrolle: Feuerball", "Fertigkeitsrolle: Wirbelwind"]
    msg = g.learn_all_scrolls()
    assert "feuerball" in g.skills and "wirbelwind" in g.skills
    assert not any(i.startswith("Fertigkeitsrolle:") for i in g.inventory)
    from engine import roll_item
    import random
    g.items.extend(roll_item(random.Random(1), 3) for _ in range(3))
    gold = g.gold
    assert "Plunder verkauft" in g.sell_loot() and g.gold > gold and not g.items


def test_difficulty_and_gamemaster_chapter():
    g = GameState(71)
    assert g.difficulty() in ("gentle", "fair", "elite")
    g.chapter = 6  # expectation grows, fresh group is undergeared
    assert g.difficulty() == "gentle"
    msg = g.apply_gamemaster_chapter({
        "title": "Die Honigkrone 999", "goal": "Finde den Bienenstock",
        "enemy_adj": "Wachs", "loot_prefix": "Honig-",
        "combo": "Skelette mit Kultisten", "skill": "Feuerball"})
    assert "999" not in g.chapter_title
    assert g.chapter_enemy_adj == "Wachs"
    assert "Fertigkeitsrolle: Feuerball" in g.inventory
    assert "Skelette mit Kultisten" in msg
    # unknown skill from the LLM is rejected by the state machine
    g.apply_gamemaster_chapter({"skill": "Todesstrahl des Verderbens"})
    assert not any("Todesstrahl" in i for i in g.inventory)


def test_brumo_heal_targets_lowest_hp():
    g = GameState(73)
    g.player_hp = g.player_max_hp  # hero full, Brumo hurt (Markus bug)
    g.companion_hp = 5
    msg = g.use_skill("brumo_heil")
    assert g.companion_hp > 5 and "Brumo" in msg
    # everyone full: nothing consumed, no cooldown
    g2 = GameState(74)
    g2.player_hp = g2.player_max_hp
    g2.companion_hp = g2.companion_max_hp
    mana = g2.companion_mana
    g2.use_skill("brumo_heil")
    assert g2.companion_mana == mana
    assert g2.skill_cooldowns.get("brumo_heil", 0) == 0


def test_resource_principle_potions():
    g = GameState(75)
    g.player_hp, g.companion_hp = 17, 13  # Brumo least HP absolute
    assert g.heal_target() == "Brumo"
    g.inventory.append("Heiltrank")
    g.use_potion()
    assert g.companion_hp > 13 and g.player_hp == 17
    g.player_mana, g.companion_mana = 5, 1  # Brumo least mana
    assert g.mana_target() == "Brumo"
    g.inventory.append("Manatrank")
    g.use_mana_potion()
    assert g.companion_mana == g.companion_max_mana and g.player_mana == 5
    # full resources: potions are not consumed
    g.player_hp, g.companion_hp = g.player_max_hp, g.companion_max_hp
    g.inventory.append("Heiltrank")
    g.use_potion()
    assert "Heiltrank" in g.inventory


def test_passage_reward_and_trader():
    g = GameState(81)
    gold_before = g.gold
    msg = g.chapter_reward()
    assert g.gold - gold_before >= 150
    assert g.inventory.count("Heiltrank") >= 10
    assert g.inventory.count("Manatrank") >= 10
    assert sum(1 for i in g.inventory if i.startswith("Kampfrolle:")) >= 3
    assert sum(1 for i in g.inventory if i.startswith("Fertigkeitsrolle:")) >= 2
    assert "Passagen-Belohnung" in msg
    # after 10 rooms: reward plus guaranteed trader with rolled stock
    g2 = GameState(82)
    g2.rooms_completed = 9
    g2.encounter = "combat"; g2.enemy_hp = 0; g2.extra_enemies = []
    g2.loot_claimed = True
    g2.next_room()
    assert g2.encounter == "trader" and len(g2.trader_stock) == 8
    g2.gold = 999
    bought = g2.encounter_action("sortiment1")
    assert "Mira verkauft" in bought and len(g2.trader_stock) == 7


def test_enemy_always_drops_plunder_and_potions():
    for seed in range(90, 100):
        g = GameState(seed)
        before_items = len(g.items)
        heal_before = g.inventory.count("Heiltrank")
        mana_before = g.inventory.count("Manatrank")
        g.roll_loot("kill")
        assert 2 <= g.inventory.count("Heiltrank") - heal_before <= 5
        assert 2 <= g.inventory.count("Manatrank") - mana_before <= 5
        # gear always drops: equipped or plunder grows
        assert len(g.items) >= before_items


def test_soulbound_demon_form():
    g = GameState(7)
    assert "daemonenform" in g.skills
    assert g.demon_charge == 40
    msg = g.use_skill("daemonenform")
    assert "Dämonenkraft 40/50" in msg
    g.charge_demon(15)
    msg = g.use_skill("daemonenform")
    assert "DÄMONENFORM" in msg and g.demon_form_turns == 3
    assert g.demon_charge == 5


def test_revive_scroll_revives_fallen_in_order():
    g = GameState(11)
    g.inventory.append("Wiederbelebungsrolle")
    msg = g.use_revive_scroll()
    assert "Niemand gefallen" in msg
    assert "Wiederbelebungsrolle" in g.inventory
    g.companion_hp = 0; g.brumo_down = 5
    msg = g.use_revive_scroll()
    assert "Brumo steht wieder auf" in msg
    assert g.companion_hp == g.companion_max_hp // 2
    assert "Wiederbelebungsrolle" not in g.inventory


def test_prompt_combo_originality():
    g = GameState(3)
    short, tier1 = g.prompt_combo_score("die")
    long, tier2 = g.prompt_combo_score(
        "Demon of my blood, tear their rage apart and burn every murder shadow")
    assert long > short
    assert tier2 in ("BRUTAL", "LEGENDARY")


# --- Slice 1: dungeon asset schema v1 ---

def test_dungeon_validator_repairs_broken_llm_output():
    from dungeon import validate_dungeon, ROOM_TYPES
    broken = {"title": "The Sunken Choir 9", "palette": "neon",
              "skill_scroll": "Death Ray",
              "rooms": [{"title": "Gate", "type": "trader",
                         "speaker": "Mira", "line": "Deals, hero!",
                         "enemy": {"archetype": "dragon", "name": "Puff 3",
                                   "taunt": "Roar 99"},
                         "secret": {"hint": "Loose brick",
                                    "trigger": "explode",
                                    "reward": "kingdom"}},
                        {"type": "trader"}, {"type": "shrine"},
                        {"type": "shrine"}]}
    d = validate_dungeon(broken, seed=5, chapter=2)
    assert d["schema"] == 1 and len(d["rooms"]) == 10
    assert d["rooms"][4]["type"] == "elite" and d["rooms"][9]["type"] == "boss"
    assert sum(1 for r in d["rooms"] if r["type"] == "trader") <= 1
    assert sum(1 for r in d["rooms"] if r["type"] == "shrine") <= 1
    assert sum(1 for r in d["rooms"]
               if r["type"] in ("combat", "elite", "boss")) >= 5
    assert all(r["type"] in ROOM_TYPES for r in d["rooms"])
    assert d["palette"] in ("crypt", "ember", "frost", "swamp", "void", "honey")
    assert d["skill_scroll"] == ""  # unknown skill rejected
    assert d["title"] == "The Sunken Choir 9"  # titles may carry digits
    room = d["rooms"][0]
    assert room["enemy"]["archetype"] != "dragon"
    assert not any(c.isdigit() for c in room["enemy"]["taunt"])
    assert room["secret"]["trigger"] in ("search", "negotiate", "kill",
                                         "pray", "pay")
    assert room["secret"]["reward"] in ("chest", "scroll", "potion",
                                        "gold", "reputation", "none")


def test_dungeon_validator_accepts_valid_llm_output():
    from dungeon import validate_dungeon, procedural_dungeon
    good = procedural_dungeon(7, 1)
    good["title"] = "The Glass Labyrinth"
    good["rooms"][0]["enemy"]["name"] = "Vex the Unpaid"
    d = validate_dungeon(good, seed=7, chapter=1)
    assert d["title"] == "The Glass Labyrinth"
    assert d["rooms"][0]["enemy"]["name"] == "Vex the Unpaid"
    assert d["skill_scroll"] == good["skill_scroll"]


def test_procedural_dungeon_deterministic_and_varies():
    from dungeon import procedural_dungeon, validate_dungeon
    a = procedural_dungeon(42, 1)
    b = procedural_dungeon(42, 1)
    c = procedural_dungeon(43, 1)
    assert a == b and a != c
    assert validate_dungeon(a, seed=42, chapter=1)["rooms"][9]["type"] == "boss"
    titles = {procedural_dungeon(seed, 1)["title"] for seed in range(20)}
    assert len(titles) > 1  # not the same story every run


def test_apply_dungeon_and_save_load_roundtrip():
    g = GameState(21)
    msg = g.apply_procedural_dungeon()
    assert "Dungeon generated" in msg and len(g.dungeon["rooms"]) == 10
    assert g.boss_name == g.dungeon["boss"]
    assert any(i.startswith("Skill Scroll:") for i in g.inventory)
    line = g.script_line_for_room()
    assert line and "reward" not in line.lower()
    h = GameState.load_json(g.save_json())
    assert h.dungeon == g.dungeon and h.boss_name == g.boss_name
    assert h.script_line_for_room() == line


def test_apply_dungeon_garbage_falls_back():
    g = GameState(3)
    msg = g.apply_dungeon("not a dungeon")
    assert "Dungeon generated" in msg and len(g.dungeon["rooms"]) == 10


def _clear_current_room(g):
    g.enemy_hp = 0; g.extra_enemies = []
    g.encounter_resolved = True; g.loot_claimed = True


def test_script_drives_encounters_and_names():
    from dungeon import procedural_dungeon
    for seed in range(10):
        g = GameState(seed)
        g.apply_dungeon(procedural_dungeon(seed, 1))
        # Room 1 was respawned from the script on apply.
        assert g.current_script_index == 0
        assert g.room_kind == g.dungeon["rooms"][0]["type"]
        assert g.current_room_title == g.dungeon["rooms"][0]["title"]
        for idx in range(1, 10):
            _clear_current_room(g)
            g.next_room()
            room = g.dungeon["rooms"][idx]
            assert g.current_script_index == idx
            assert g.room_kind == room["type"], (seed, idx)
            assert g.current_room_title == room["title"]
            if room["type"] in ("combat", "elite", "boss"):
                assert g.encounter == "combat"
                assert g.enemy_type == room["enemy"]["archetype"]
                expected = g.boss_name if idx == 9 else room["enemy"]["name"]
                assert g.enemy_display_name == expected
                assert g.current_taunt == room["enemy"]["taunt"]
            else:
                assert g.encounter == room["type"]


def test_elite_room_five_scales():
    g = GameState(11)
    g.apply_procedural_dungeon()
    g.script_index = 4
    g._spawn_room()
    assert g.room_kind == "elite" and g.encounter == "combat"
    assert g.enemy_dmg_bonus >= 2 and g.enemies_alive() >= 2


def test_secret_reward_on_leaving_room():
    g = GameState(12)
    g.apply_procedural_dungeon()
    room = g.dungeon["rooms"][0]
    room["secret"] = {"hint": "Loose stone.", "trigger": "search",
                      "reward": "gold"}
    g.secret_claimed = False
    gold_before = g.gold
    _clear_current_room(g)
    msg = g.next_room()
    assert "Secret found (search)" in msg and g.gold > gold_before
    # Once only: leaving the next room does not re-grant room 1's secret.
    _clear_current_room(g)
    assert "Secret found (search)" not in g.next_room()


def test_event_and_rest_rooms_resolve():
    g = GameState(13)
    g.apply_procedural_dungeon()
    g.encounter = "event"; g.encounter_resolved = False
    g.encounter_action("search")
    assert g.encounter_resolved
    g.encounter = "rest"; g.encounter_resolved = False
    g.player_hp = 5; g.companion_hp = 5
    msg = g.encounter_action("rest")
    assert g.encounter_resolved and g.player_hp > 5 and "Rest" in msg


def test_passage_trader_does_not_consume_script_room():
    g = GameState(14)
    g.apply_procedural_dungeon()
    g.rooms_completed = 9
    g.script_index = 10
    _clear_current_room(g)
    g.next_room()  # passage: chapter 2, trader spawns
    assert g.encounter == "trader" and g.current_script_index == -1
    g.apply_procedural_dungeon()  # new dungeon for chapter 2
    g.encounter_action("leave")
    g.next_room()
    assert g.current_script_index == 0  # script room 1, not room 2


def test_script_state_save_load_roundtrip():
    g = GameState(15)
    g.apply_procedural_dungeon()
    _clear_current_room(g); g.next_room()
    h = GameState.load_json(g.save_json())
    assert h.script_index == g.script_index
    assert h.current_script_index == g.current_script_index
    assert h.room_kind == g.room_kind
    assert h.current_room_title == g.current_room_title
    assert h.secret_claimed == g.secret_claimed

# Slice 2.1: combat integrity regressions.
def test_promoted_minion_loses_boss_modifiers():
    g = GameState(3)
    g.enemy_hp = 0
    g.enemy_ac_bonus = 2
    g.enemy_dmg_bonus = 3
    g.enemy_stunned = g.enemy_slowed = g.enemy_angry = True
    g.extra_enemies = [{"name":"Minion","type":"goblin","hp":14,"max_hp":14,"poison":0}]
    g._promote_enemy()
    assert g.enemy_ac_bonus == g.enemy_dmg_bonus == 0
    assert not (g.enemy_stunned or g.enemy_slowed or g.enemy_angry)


def test_minion_damage_does_not_inherit_boss_bonus():
    g = GameState(3)
    g.enemy_stunned = True
    g.enemy_dmg_bonus = 3
    g.extra_enemies = [{"name":"Minion","type":"goblin","hp":14,"max_hp":14,"poison":0}]
    g._random_party_target = lambda: "player"
    g.roll_d20 = lambda: 20
    g._rng.randint = lambda lo, hi: hi
    g.enemy_turn()
    assert g.player_hp == 24


def test_downed_rounds_recover_and_no_attack_while_down():
    g = GameState(4)
    g.player_hp = 0
    g.player_down = 2
    g.player_attack()
    assert g.turn == 0
    g.wait_while_down()
    assert g.player_down == 1 and g.turn == 1
    g.wait_while_down()
    assert g.player_down == 0 and g.player_hp == 15 and g.turn == 2


def test_battle_line_repetition_survives_save():
    g = GameState(5)
    assert g.accept_battle_line("Blood and fire!") > 0
    charge = g.demon_charge
    h = GameState.load_json(g.save_json())
    assert h.accept_battle_line("BLOOD  and FIRE.") == 0
    assert h.demon_charge == charge


def test_downed_brumo_cannot_cast():
    g = GameState(6)
    g.player_hp = 10
    g.companion_hp = 0
    g.brumo_down = 5
    g.companion_heal_spell()
    assert g.player_hp == 10 and g.companion_mana == 6


def test_invalid_full_health_skill_is_free():
    g = GameState(7)
    before = g.save_json()
    g.use_skill("heiltrank")
    assert g.save_json() == before


def test_weak_party_boss_and_cash_not_power():
    g = GameState(8)
    g.player_hp = 0
    g.player_down = 8
    before = g.party_power()
    g.gold = 100000
    assert g.party_power() == before
    g.apply_procedural_dungeon()
    g.script_index = 9
    g._spawn_room()
    assert g.enemies_alive() == 1


def test_passage_trader_does_not_advance_counter():
    g = GameState(9)
    g.apply_procedural_dungeon()
    g.rooms_completed = 9
    g.script_index = 10
    _clear_current_room(g)
    g.next_room()
    g.apply_procedural_dungeon()
    g.encounter_action("leave")
    g.next_room()
    assert g.rooms_completed == 10 and g.current_script_index == 0


def test_revive_shop_cap_and_migration():
    g = GameState(81)
    g.encounter = "trader"
    g.gold = 1000
    for _ in range(5):
        g.buy_revive_scroll()
    assert g.revive_count() == 5 and g.gold == 400
    g.buy_revive_scroll()
    assert g.revive_count() == 5 and g.gold == 400
    g.inventory.extend(["Wiederbelebungsrolle"] * 2)
    h = GameState.load_json(g.save_json())
    assert h.revive_count() == 5
    h.encounter_resolved = True
    h.buy_revive_scroll()
    assert h.gold == 400


def test_revive_exact_threshold_and_no_double_kill():
    g = GameState(82)
    g._rng.randint = lambda lo, hi: 4
    g._damage_primary(100)
    g._damage_primary(100)
    assert g.monsters_defeated == 1 and g.revive_count() == 1
    g._rng.randint = lambda lo, hi: 5
    assert g._damage_monster("Minion", 1, 1) == 0
    assert g.monsters_defeated == 2 and g.revive_count() == 1
    g._rng.randint = lambda lo, hi: 1
    for _ in range(10):
        g._damage_monster("Minion", 1, 1)
    assert g.revive_count() == 5 and g.monsters_defeated == 12


def test_chronicle_persists_actual_outcome():
    g = GameState(83)
    g.quest_text = "Recover the Amber Seal"
    g.dungeon_intrigue = "Mira knows the secret"
    g.enemy_neutral = True
    g._remember_chapter()
    h = GameState.load_json(g.save_json())
    assert "Amber Seal" in h.chapter_chronicle[0]
    assert "peaceful passage negotiated" in h.chapter_chronicle[0]
    assert "Mira knows the secret" in h.chapter_chronicle[0]


def test_dialogue_exact_names():
    g = GameState(84)
    g.companions = [{"name": "Fenn"}]
    assert g.dialogue_addressee("Fenn, tell Brumo") == "Fenn"
    assert g.dialogue_addressee("Brumocious") == ""
