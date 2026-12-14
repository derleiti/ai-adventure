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
        System.out.println("Java combat integrity checks PASS (100 seed minion regression)");
    }
}
