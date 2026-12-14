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
