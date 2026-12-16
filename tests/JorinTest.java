package me.ailinux.adventure;

import org.json.JSONObject;

public class JorinTest {
    static final class Visit extends GameState {
        int rolls;
        int result;
        Visit(int result) {
            super(123L);
            this.result = result;
            rolls = 0;
            encounter = "wanderer";
            encounterResolved = false;
            enemyHp = 0;
            extraEnemies.clear();
            inventory.clear();
            addConsumable("Heal Potion", 6);
        }
        public int rollD20() { rolls++; return result; }
        public int luckBonus() { return 0; }
        public int charismaBonus() { return 0; }
    }

    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) throws Exception {
        for (int roll : new int[]{1, 5, 11, 12, 16, 20}) {
            Visit g = new Visit(roll);
            int xp = g.camp.experience;
            String first = g.encounterAction("story");
            check(g.countInventory("Heal Potion") == (roll >= 12 ? 7 : 6), "threshold");
            check(!g.encounterResolved && !g.canHearStory(), "keep dialogue open");
            g.encounterAction("geschichte");
            check(g.rolls == 1 && g.camp.experience == xp + 1, "no repeat");
            GameState restored = GameState.fromJson(g.toJson());
            check(!restored.canHearStory(), "saved");
            restored.encounterAction("story");
            check(restored.camp.experience == xp + 1, "no repeat after reload");
            restored.encounterAction("leave");
            check(restored.encounterResolved, "leave");
            restored.nextRoom();
            restored.encounter = "wanderer";
            restored.encounterResolved = false;
            check(restored.canHearStory(), "new room");
            check(!restored.encounterAction("story").contains(first.split("”")[0]), "rotate");
        }
        Visit full = new Visit(16);
        full.addConsumable("Heal Potion", Mechanics.HEAL_POTION_CAP - 6);
        full.camp.experience = 999;
        int gold = full.gold;
        check(full.encounterAction("story").contains("over cap sold"), "visible overflow");
        check(full.gold == gold + Mechanics.POTION_OVERFLOW_GOLD && full.camp.experience == 999, "caps");
        JSONObject old = new JSONObject(full.toJson());
        old.remove("lastJorinStoryRoom");
        old.remove("nextJorinTale");
        GameState legacy = GameState.fromJson(old.toString());
        check(legacy.canHearStory(), "old save");
        legacy.encounterAction("leave");
        legacy.encounterAction("story");
        check(legacy.gold == full.gold, "closed dialogue");
        System.out.println("JorinTest PASS");
    }
}
