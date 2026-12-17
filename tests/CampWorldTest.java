package me.ailinux.adventure;

import org.json.JSONArray;
import org.json.JSONObject;

public class CampWorldTest {
    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) throws Exception {
        CampWorld w = new CampWorld();
        w.setStyle("A-Team", "");
        check(w.stylePrompt().contains("rolling camp"), "a-team style prompt");
        w.setStyle("Cyberpunk", "Neon rain, rogue AI gangs");
        check(w.stylePrompt().contains("Cyberpunk"), "cyberpunk style");
        check(!w.setFocus("nonsense") && w.setFocus("cohesion"), "focus allowlist");
        check(!w.setVariable("gold", 999) && w.setVariable("danger", 999)
            && w.variable("danger") == 10, "variable caps");

        // Game-MCP: allowlisted tools only, unknown dropped.
        JSONArray calls = new JSONArray()
            .put(new JSONObject().put("tool", "create_ally")
                .put("name", "Pell").put("role", "Cook"))
            .put(new JSONObject().put("tool", "create_stranger")
                .put("name", "Runa").put("role", "Scout")
                .put("combatant", true).put("level", 99))
            .put(new JSONObject().put("tool", "schedule_trigger")
                .put("label", "Marta returns").put("in_rooms", 2)
                .put("type", "help_quest"))
            .put(new JSONObject().put("tool", "delete_everything"))
            .put(new JSONObject().put("tool", "set_world_variable")
                .put("key", "alliance_reputation").put("value", 3));
        java.util.List<String> lines = w.applyToolCalls(calls);
        check(w.hasAllyRole("Cook") && w.feastHealBonus() >= 6, "cook bonus");
        check(w.findPerson("Runa").level == 20, "level cap");
        check(w.variable("alliance_reputation") == 3, "variable tool");
        check(lines.size() == 4, "unknown tool dropped: " + lines);

        // Triggers fire by engine tick, exactly once.
        check(w.tickTriggers().isEmpty(), "trigger not early");
        check(w.tickTriggers().size() == 1, "trigger fires");
        check(w.tickTriggers().isEmpty(), "trigger once");

        // Camp after boss: feast + visitors seeking help.
        java.util.List<String> camp = w.openCamp("Hollow Warden", 6);
        check(w.campOpen && !w.visitors.isEmpty() && camp.size() > 1, "camp opens");

        // Skill tree needs experience.
        w.experience = 2;
        check(w.learnNode("battle_cohesion") && w.experience == 0, "skill node");
        check(!w.learnNode("battle_cohesion"), "node once");

        // Set bonus caps.
        check(CampWorld.setBonus(java.util.Arrays.asList(
            "Dragon Sword", "Dragon Armor", "Dragon Amulet")) == 4, "set 3");
        check(CampWorld.setBonus(java.util.Arrays.asList(
            "Old Sword", "Iron Armor")) == 0, "no set");

        // Autopilot stop conditions.
        w.autopilot = true;
        check("stop:camp".equals(w.autopilotDecision(
            false, false, false, true, 90, true, false)), "autopilot camp stop");
        check("stop:boss".equals(w.autopilotDecision(
            false, true, true, false, 90, false, false)), "autopilot boss stop");
        check("flee".equals(w.autopilotDecision(
            false, true, false, false, 10, false, false)), "autopilot flee");
        check("attack".equals(w.autopilotDecision(
            false, true, false, false, 90, false, false)), "autopilot attack");

        // Save/load round trip.
        CampWorld back = CampWorld.fromJson(w.toJson());
        check("Cyberpunk".equals(back.stylePreset)
            && back.hasAllyRole("Cook")
            && back.skillNodes.contains("battle_cohesion")
            && back.campOpen, "camp save round trip");

        // Camp display hides an empty World row but preserves populated context.
        GameState display = new GameState(42L);
        check(!display.campText().contains("\nWorld: "), "empty World row is hidden");
        check(display.camp.setVariable("danger", 3), "danger fixture accepted");
        String campText = GameState.fromJson(display.toJson()).campText();
        check(campText.contains("\nWorld: {danger=3}\nStyle: "),
            "nonempty World context remains visible after save/load");

        // GameState: group manager bench/active + boss camp + save.
        GameState g = new GameState(42L);
        g.gold = 5000;
        g.hireCompanion(); g.hireCompanion(); g.hireCompanion();
        check(g.partySize() == 5, "party full at 5");
        g.enemyHp = 0; g.encounterResolved = true;
        String first = g.companions.get(0).split("\\|")[0];
        check(g.toggleCompanion(first).contains("rests"), "bench companion");
        check(g.partySize() == 4, "active party shrinks");
        g.hireCompanion();
        check(g.partySize() == 5, "hire fills active slot");
        g.camp.setStyle("A-Team", "");
        GameState restored = GameState.fromJson(g.toJson());
        check("A-Team".equals(restored.camp.stylePreset), "style in save");
        check(restored.partySize() == 5, "active flags in save");

        System.out.println("CampWorldTest OK");
    }
}
