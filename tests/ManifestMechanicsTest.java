package me.ailinux.adventure;

import java.util.*;
import org.json.JSONObject;

public class ManifestMechanicsTest {
    static void check(boolean b, String m) {
        if (!b) throw new AssertionError(m);
    }

    public static void main(String[] args) throws Exception {
        // Slice 1: caps, overflow sold visibly, lockpicks.
        GameState g = new GameState(42);
        g.addConsumable("Heal Potion", 60);
        check(g.countInventory("Heal Potion") == 50, "heal cap");
        check(g.gold > 0, "overflow sold for gold");
        g.addConsumable("Mana Potion", 55);
        check(g.countInventory("Mana Potion") == 50, "mana cap");
        g.addConsumable("Lockpick", 10);
        check(g.countInventory("Lockpick") == 7, "lockpick cap");
        g.encounter = "trader";
        int gold = g.gold;
        String refused = g.encounterAction("lockpick");
        check(refused.contains("full") && g.gold == gold,
            "buy over cap refused without gold loss");
        g.inventory.remove("Lockpick");
        g.gold = 100;
        check(g.encounterAction("lockpick").contains("Bought")
            && g.countInventory("Lockpick") == 7, "lockpick buy");

        // Lockpicking: success keeps pick, failure consumes one.
        boolean sawSuccess = false, sawFailure = false;
        for (long seed = 0; seed < 200 && !(sawSuccess && sawFailure);
                seed++) {
            GameState t = new GameState(seed);
            t.encounter = "event";
            t.lockedChest = true;
            t.addConsumable("Lockpick", 3);
            int before = t.countInventory("Lockpick");
            String out = t.lockpick();
            if (out.contains("click")) {
                sawSuccess = true;
                check(!t.lockedChest
                    && t.countInventory("Lockpick") == before,
                    "lockpick success keeps pick");
            } else {
                sawFailure = true;
                check(t.lockedChest
                    && t.countInventory("Lockpick") == before - 1,
                    "lockpick failure consumes pick");
            }
        }
        check(sawSuccess && sawFailure, "lockpick both outcomes");

        // Slice 2: segmented party bar model, 1-5 members, fallen.
        GameState party = new GameState(7);
        party.gold = 10000;
        for (int i = 0; i < 3; i++) party.hireCompanion();
        List<Mechanics.Segment> hp = party.partySegments(false);
        List<Mechanics.Segment> mana = party.partySegments(true);
        check(hp.size() == 5 && mana.size() == 5, "five segments");
        check(hp.get(0).name.equals("You")
            && hp.get(1).name.equals("Brumo"), "segment names");
        party.playerHp = 0; party.playerDown = 9;
        hp = party.partySegments(false);
        check(hp.get(0).percent() == 0 && hp.get(0).downRounds == 9,
            "fallen segment");
        check(hp.get(0).weight() == party.playerMaxHp, "segment weight");

        // Slice 2b: progression corridor and mana reset rules.
        GameState prog = new GameState(11);
        check(prog.playerMaxHp == 30, "start hp");
        for (int dungeon = 0; dungeon < 4; dungeon++) {
            prog.depth = dungeon + 1;
            prog.growthThisDungeon = 0;
            for (int i = 0; i < 5; i++) prog.grow("victory", "victory");
            prog.grow("boss", "boss defeated");
            prog.grow("dungeon", "dungeon cleared");
        }
        check(prog.playerMaxHp >= 90 && prog.playerMaxHp <= 110,
            "30 to ~100 hp corridor, got " + prog.playerMaxHp);
        check(prog.playerMaxMana > 10, "mana grew");
        prog.playerMana = 1;
        prog.resetManaAfterBattle("victory");
        check(prog.playerMana == prog.playerMaxMana, "mana full victory");
        prog.playerMana = 1;
        prog.resetManaAfterBattle("agreement");
        check(prog.playerMana == prog.playerMaxMana, "mana full agreement");
        prog.playerMana = 1;
        prog.resetManaAfterBattle("flee");
        check(prog.playerMana == 1, "no mana refill fleeing");
        int hpBefore = prog.playerHp;
        prog.growthThisDungeon = 0;
        prog.grow("boss", "boss defeated");
        check(prog.playerHp <= hpBefore + 8, "growth does not full-heal");

        // Fleeing in combat keeps mana as spent.
        GameState flee = new GameState(3);
        flee.playerMana = 2;
        boolean fled = false;
        for (long seed = 0; seed < 100 && !fled; seed++) {
            flee = new GameState(seed);
            flee.playerMana = 2;
            String out = flee.flee();
            if (out.contains("You flee")) {
                fled = true;
                check(flee.playerMana < flee.playerMaxMana, "flee earns no mana refill");
                check(!"combat".equals(flee.encounter), "flee leaves combat");
            }
        }
        check(fled, "flee succeeds sometimes");

        // Slice 3: elements and resistances with cap.
        check(Mechanics.applyResistance(100, 60) == 40, "resist math");
        check(Mechanics.applyResistance(100, 500) == 40, "resist cap");
        check(Mechanics.applyResistance(1, 60) == 1, "min damage");
        List<String> specials = Arrays.asList(
            "ResistFire", "ResistFire", "ResistFire", "ResistFire");
        List<Integer> powers = Arrays.asList(7, 7, 7, 7);
        check(Mechanics.resistPercent("fire", specials, powers) == 60,
            "stacked resist capped");
        check(Mechanics.enemyElement("Cave Spider").equals("poison"),
            "enemy element");
        check(Mechanics.skillElement("feuerball").equals("fire"),
            "skill element");

        // Slice 4: item stats on dialogue/lockpick, loot scaling.
        check(Mechanics.charismaBonus(8,
            Arrays.asList("Charisma")) >= 5, "charisma bonus");
        check(Mechanics.lockpickBonus(9,
            Arrays.asList("Lockpick")) >= 6, "lockpick bonus");
        check(Mechanics.lootPowerBonus(6, 6, false)
            > Mechanics.lootPowerBonus(1, 1, false), "loot scaling");
        check(Mechanics.lootPowerBonus(6, 6, true)
            >= Mechanics.lootPowerBonus(6, 6, false), "trader tiers");
        GameState loot1 = new GameState(5);
        GameState loot6 = new GameState(5);
        loot6.depth = 6; loot6.chapter = 6;
        int p1 = 0, p6 = 0;
        for (int i = 0; i < 200; i++) {
            p1 += GameState.itemPower(loot1.rollItem("normal", -1));
            p6 += GameState.itemPower(loot6.rollItem("normal", -1));
        }
        check(p6 > p1, "deeper loot stronger");

        // Slice 5: manifest validator, timers, hooks, fallback.
        Manifest.State state = new Manifest.State();
        JSONObject proposal = new JSONObject(
            "{\"manifest_version\":1,"
            + "\"timers\":[{\"label\":\"Rival approaches 999 damage\","
            + "\"rooms\":2,\"hook\":\"wanderer\"}],"
            + "\"encounter_hooks\":[{\"type\":\"trader\",\"in_rooms\":1,"
            + "\"person\":\"Mira\",\"goal\":\"shared treasure\"},"
            + "{\"type\":\"drop_table\",\"in_rooms\":0}],"
            + "\"world_flags\":[\"rival_near\",\"god_mode\"],"
            + "\"loot_bias\":\"lockpick\",\"element_bias\":\"fire\","
            + "\"damage\":9999,\"secret_key\":\"nope\"}");
        List<String> journal = Manifest.apply(state, proposal);
        check(state.timers.size() == 1, "timer accepted");
        check(!state.timers.get(0).label.contains("999"),
            "mechanic numbers stripped");
        check(state.hooks.size() == 1, "unknown hook dropped");
        check(state.flags.size() == 1
            && state.hasFlag("rival_near"), "unknown flag dropped");
        check("lockpick".equals(state.lootBias)
            && "fire".equals(state.elementBias), "bias accepted");
        check(journal.size() >= 4, "journal visible");
        check(Manifest.apply(state, new JSONObject(
            "{\"manifest_version\":99}")).isEmpty(),
            "wrong version rejected");
        check(Manifest.apply(state, null).isEmpty(), "null fallback");
        Manifest.tick(state);
        check(Manifest.dueEncounter(state).equals("trader"),
            "hook due after tick");
        Manifest.tick(state);
        check(Manifest.dueEncounter(state).equals("wanderer"),
            "timer hook fires exactly");

        // Manifest survives save/load; old saves migrate caps.
        GameState saved = new GameState(9);
        Manifest.apply(saved.manifest, proposal);
        saved.lockedChest = true;
        GameState restored = GameState.fromJson(saved.toJson());
        check(restored.manifest.timers.size() == 1
            && restored.lockedChest, "manifest save roundtrip");
        JSONObject old = new JSONObject(saved.toJson());
        org.json.JSONArray inv = new org.json.JSONArray();
        for (int i = 0; i < 80; i++) inv.put("Heal Potion");
        old.put("inventory", inv);
        old.remove("manifest");
        GameState migrated = GameState.fromJson(old.toString());
        check(migrated.countInventory("Heal Potion") == 50,
            "old save cap migration");
        check(migrated.manifest != null, "old save manifest default");

        // Snapshot carries no secrets and guideline names the rules.
        JSONObject snap = Manifest.snapshot(saved);
        check(snap.has("party") && !snap.toString().contains("api_key"),
            "snapshot clean");
        check(Manifest.guideline().contains("state machine"),
            "guideline rules");

        System.out.println("ManifestMechanics PASS: caps, lockpick, "
            + "segments, progression, mana rules, elements, loot "
            + "scaling, manifest validator/timers/hooks, save migration");
    }
}
