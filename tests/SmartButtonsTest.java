package me.ailinux.adventure;
public class SmartButtonsTest {
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("OK " + name);
    }
    public static void main(String[] args) {
        GameState g = new GameState(11L);
        if (!g.skills.contains("feuerball")) {g.skills.add("feuerball"); g.equipFreeSlot("feuerball");}
        if (!g.skills.contains("schildwall")) {g.skills.add("schildwall"); g.equipFreeSlot("schildwall");}
        if (!g.skills.contains("honigregen")) {g.skills.add("honigregen"); g.equipFreeSlot("honigregen");}
        g.playerMaxHp = 100; g.playerHp = 20;
        g.companionHp = g.companionMaxHp;
        g.playerMaxMana = 60; g.playerMana = 60;
        g.inventory.add("Heal Potion"); g.inventory.add("Mana Potion");
        g.inventory.add("Combat Scroll: Firestorm");
        String heal = g.smartHeal();
        check(g.playerHp >= 55 && g.playerHp <= 65,
            "critical smart heal potion 35-45%: " + heal + " hp=" + g.playerHp);
        g.playerMana = 10;
        String mana = g.useManaPotion();
        check(g.playerMana >= 31 && g.playerMana <= 37,
            "mana potion 35-45%: " + mana + " mp=" + g.playerMana);
        g.enemyHp = 80; g.enemyMaxHp = 80;
        int before = g.enemyHp;
        String atk = g.smartAttack();
        check(atk.contains("Smart Attack") && g.enemyHp <= before,
            "smart attack picks skill/scroll: " + atk);
        String def = g.smartDefense();
        check(def.contains("Smart Defense"), "smart defense: " + def);
        g.smartUses = 4;
        g.smartHeal();
        check(g.camp.experience >= 1, "skill research progress");
        GameState r = GameState.fromJson(g.toJson());
        check(r != null && r.smartUses == g.smartUses, "smartUses saved");
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=true;
        g.camp.openCamp("Test Arch-Enemy", 5);
        int invBefore = g.inventory.size();
        String help = g.helpVisitor(0);
        check(help.contains("arrived with loot") && g.inventory.size() > invBefore,
            "camp visitor loot: " + help);
        System.out.println("SmartButtonsTest OK");
    }
}
