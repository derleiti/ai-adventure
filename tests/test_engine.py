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

def test_five_rooms_and_finish():
    g = GameState(1)
    for _ in range(5):
        g.enemy_hp = 0
        g.next_room()
    assert g.finished and g.room == 4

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
    assert g.enemy_hp == g.enemy_max_hp and g.enemy_max_hp >= 18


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
