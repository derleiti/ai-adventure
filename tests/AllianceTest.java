package me.ailinux.adventure;
import org.json.*;
public class AllianceTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(15L);
        g.gold=500;g.hireCompanion();g.hireAlly("Scout");
        String name=g.companions.get(0).split("\\|")[0];
        check(g.registry.talents.size()==1,"talent");
        check(g.retireCompanion(name).contains("Wait"),"combat");
        g.camp.setStyle("A-Team","");g.camp.openCamp("Boss",0);
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=false;g.roomKind="boss";
        check(g.claimLoot().contains("Mana Potion"),"supply");
        check(g.retireCompanion(name).contains("gear"),"retire");
        g=GameState.fromJson(g.toJson());
        check(g.camp.retired.contains(name)&&g.registry.talents.size()==1,"persist");
        g.hireCompanion();check(!g.companions.get(0).startsWith(name+"|"),"no rehire");
        check(g.camp.setVariable("faction_reputation:Nora",50),"faction");
        check(GameState.fromJson(g.toJson()).camp.variable("faction_reputation:Nora")==10,"faction cap");
        System.out.println("AllianceTest OK");
    }
}
