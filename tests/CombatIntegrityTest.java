package me.ailinux.adventure;

public final class CombatIntegrityTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        GameState g = new GameState(3);
        g.enemyHp = 0;
        g.enemyAcBonus = 2;
        g.enemyDmgBonus = 3;
        g.enemyStunned = g.enemySlowed = g.enemyAngry = true;
        g.extraEnemies.add("Minion|Goblin|14|14|0|0|0|0");
        g.promoteEnemy();
        check(g.enemyAcBonus == 0 && g.enemyDmgBonus == 0, "boss bonus leaks");
        check(!g.enemyStunned && !g.enemySlowed && !g.enemyAngry, "status leaks");

        for (int seed = 0; seed < 100; seed++) {
            g = new GameState(seed);
            g.enemyStunned = true;
            g.enemyDmgBonus = 3;
            g.extraEnemies.add("Minion|Goblin|14|14|0|0|0|0");
            g.enemyTurn();
            check(54 - g.playerHp - g.companionHp <= 6, "minion inherits boss damage");
        }

        g = new GameState(4);
        g.gold = 100;
        g.hireCompanion();
        String live = g.companions.get(0);
        g.inventory.add("Revive Scroll");
        g.useReviveScroll();
        check(g.companions.get(0).equals(live), "living companion mutated");
        check(g.inventory.contains("Revive Scroll"), "revive wasted");
        g.companions.set(0, "Fenn|Ranger|0|22|6|3|9|5");
        g.useReviveScroll();
        check(g.companions.get(0).equals("Fenn|Ranger|11|22|6|3|9|0"), "wrong revive fields");

        g.playerHp = 0;
        g.playerDown = 2;
        g.playerAttack();
        check(g.turn == 0, "downed attack consumed turn");
        g.waitWhileDown();
        check(g.playerDown == 1 && g.turn == 1, "downed round stalled");
        g.waitWhileDown();
        check(g.playerDown == 0 && g.playerHp == 15, "hero did not recover");

        g = new GameState(5);
        check(g.acceptBattleLine("Blood and fire!") > 0, "first line not accepted");
        g.enemyStunned = g.enemySlowed = true;
        GameState h = GameState.fromJson(g.toJson());
        check(h.acceptBattleLine("BLOOD  and FIRE.") == 0 && h.demonCharge == g.demonCharge, "repeat bypasses save");
        check(h.enemyStunned && h.enemySlowed, "status not saved");
        check(g.skillRejection("heiltrank") != null, "full health potion allowed");
        g.useSkill("heiltrank");
        check(g.inventory.contains("Heal Potion") && g.turn == 0, "potion wasted");
        g.playerHp = 10;
        g.companionHp = 0;
        g.brumoDown = 5;
        g.companionHealSpell();
        check(g.playerHp == 10 && g.companionMana == 6, "downed healer cast");
        int power = g.partyPower();
        g.gold = 100000;
        check(g.partyPower() == power, "gold counts as combat strength");
        // A long narrative remains intact across persistence and filtering.
        g = new GameState(42);
        String longLine = "Brumo: " + "A long sentence with many words. ".repeat(600);
        int start = g.log.size();
        g.recordJournal(longLine, Journal.DIALOGUE);
        g.recordJournal("Enemy defeated! Loot: +10 Gold.", Journal.COMBAT | Journal.LOOT);
        g.recordJournal("The ancient gate opens.", Journal.STORY);
        for (int i = 0; i < 1000; i++) g.recordJournal("Combat event " + i, Journal.COMBAT);
        g.recordJournal("", Journal.COMBAT);
        h = GameState.fromJson(g.toJson());
        check(h.log.equals(g.log), "journal text/order lost");
        check(h.log.size() == start + 1003, "journal truncated");
        check(h.log.get(start).equals(longLine), "long dialogue cut");
        check(h.journalKind(start) == Journal.DIALOGUE, "dialogue metadata lost");
        check(Journal.matches(h.journalKind(start + 1), Journal.LOOT), "loot filter");
        check(Journal.matches(h.journalKind(start + 1), Journal.COMBAT), "combat filter");
        check(!Journal.matches(h.journalKind(start), Journal.LOOT), "dialogue in loot");
        check(Journal.matches(h.journalKind(start + 2), Journal.STORY), "story filter");
        check(Journal.matches(h.journalKind(start), Journal.ALL), "all filter");
        check(Journal.withRewards(Journal.COMBAT, "Peace. Loot: +10 Gold") == (Journal.COMBAT | Journal.LOOT), "negotiation rewards missing");
        org.json.JSONObject legacy = new org.json.JSONObject(g.toJson());
        legacy.remove("journalTags");
        h = GameState.fromJson(legacy.toString());
        check(h.log.equals(g.log), "legacy save text lost");
        check(h.journalKind(start) == Journal.DIALOGUE, "legacy dialogue inference failed");
        legacy.put("journalTags", new org.json.JSONObject()
            .put("-1", 1).put("bogus", 2).put("999999", 4).put(String.valueOf(start), 0));
        h = GameState.fromJson(legacy.toString());
        check(h.log.equals(g.log) && h.journalTags.isEmpty(), "invalid metadata damaged save");
        g = new GameState(81);
        g.encounter = "trader";
        g.gold = 1000;
        for (int i = 0; i < 5; i++) g.buyReviveScroll();
        check(g.reviveCount() == 5 && g.gold == 400, "revive shop");
        g.buyReviveScroll();
        check(g.reviveCount() == 5 && g.gold == 400, "cap spends gold");
        g.inventory.add("Revive Scroll");
        h = GameState.fromJson(g.toJson());
        check(h.reviveCount() == 5, "old revive cap");
        g = new GameState(82);
        int drops = 0;
        for (int i = 0; i < 10000; i++) {
            g.damageMonster("Minion", 1, 1);
            drops += g.reviveCount();
            g.inventory.remove("Revive Scroll");
        }
        check(drops > 330 && drops < 470, "revive drop distribution " + drops);
        g.damagePrimary(1000);
        g.damagePrimary(1000);
        check(g.monstersDefeated == 10001, "duplicate kill");
        g.questText = "Amber Seal";
        g.recordJournal("Brumo: I promised to find the seal.", Journal.DIALOGUE);
        for (int i = 0; i < 100; i++) g.recordJournal("Attack event", Journal.COMBAT);
        check(g.storyContext().contains("I promised to find the seal"), "combat evicts dialogue");
        check(g.storyContext().contains("Amber Seal"), "quest missing");
        check(g.dialogueAddressee("Brumocious").isEmpty(), "substring address");
        System.out.println("Revive and story tests PASS; drops=" + drops + "/10000");
        System.out.println("Java journal checks PASS (long dialogue, 1000 events, legacy save, filters)");
        System.out.println("Java combat integrity checks PASS (100 seed minion regression)");
    }
}
