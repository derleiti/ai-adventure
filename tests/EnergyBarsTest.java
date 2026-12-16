package me.ailinux.adventure;
public class EnergyBarsTest {
    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        GameState g = new GameState(7L);
        g.gold = 5000;
        g.hireCompanion(); g.hireCompanion(); g.hireCompanion();
        check(g.partySegments(false).size() == 5, "party 5 segments");
        check(g.partySegments(true).size() == 5, "party mana 5");
        g.enemyHp = 0; g.encounterResolved = true;
        String first = g.companions.get(0).split("\\|")[0];
        g.toggleCompanion(first);
        check(g.partySegments(false).size() == 4, "benched not in bar");
        // Enemy segments carry name + HP + mana.
        GameState e = new GameState(11L);
        check(!e.enemySegments(false).isEmpty(), "enemy segments");
        check(e.enemySegments(true).get(0).maximum == e.enemyMaxMana,
            "enemy mana segment");
        check(e.enemySegments(false).get(0).name.equals(e.enemyDisplayName),
            "enemy name segment");
        // Energy regenerates fast per turn.
        GameState r = new GameState(13L);
        r.playerMana = 0; r.companionMana = 0; r.enemyMana = 0;
        r.playerAttack();
        check(r.playerMana >= 3, "fast energy regen " + r.playerMana);
        check(r.enemyMana >= 3, "enemy energy regen");
        // Partial mana: weaker cast, not a hard rejection.
        GameState p = new GameState(17L);
        if (!p.skills.contains("feuerball")) {p.skills.add("feuerball"); p.equipFreeSlot("feuerball");}
        p.playerMana = 2; // fireball costs 4
        check(p.skillRejection("feuerball") == null, "partial allowed");
        String msg = p.useSkill("feuerball");
        check(msg.contains("Fireball"), "partial cast happens: " + msg);
        check(p.playerMana <= 3, "partial spends energy");
        // Almost no energy: fizzle into desperate strike.
        GameState f = new GameState(19L);
        if (!f.skills.contains("baerensegen")) {f.skills.add("baerensegen"); f.equipFreeSlot("baerensegen");}
        f.playerMana = 1; // costs 5
        String fmsg = f.useSkill("baerensegen");
        check(fmsg.contains("fizzles"), "fizzle: " + fmsg);
        check(f.irritation > 0, "fizzle irritates");
        // Irritation bonus grows with mana deficit.
        GameState i = new GameState(23L);
        i.playerMana = i.playerMaxMana; i.irritation = 0;
        int calm = i.irritationHpBonus();
        i.playerMana = 0; i.irritation = 20;
        check(i.irritationHpBonus() > calm + 5, "irritation toughness");
        // Save round trip keeps enemy mana + irritation.
        e.enemyMana = 3; e.irritation = 12;
        GameState back = GameState.fromJson(e.toJson());
        check(back.enemyMana == 3 && back.irritation == 12, "save energy");
        System.out.println("EnergyBarsTest OK");
    }
}
