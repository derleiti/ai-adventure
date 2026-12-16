package me.ailinux.adventure;
import org.json.*;
public class ResearchTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void clearRoom(GameState g){
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=true;g.encounterResolved=true;
        g.nextRoom();
    }
    static void finish(GameState g){
        int start=g.roomsCompleted;
        for(int i=0;i<12&&g.roomsLeft>0;i++)clearRoom(g);
        check(g.roomsCompleted-start==10,"exactly ten completed rooms");
        check(g.roomsLeft==0,"ten rooms");
        g.enemyHp=0;g.extraEnemies.clear();g.encounterResolved=true;
        g.camp.campOpen=true;
    }
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(55L);
        g.gold=1000; g.camp.openCamp("Ash",3);g.camp.experience=8;
        check(g.researchScroll().contains("quiet"),"fight gate");
        g.enemyHp=0;g.encounterResolved=true;
        for(String k:new String[]{"attack","heal","defense","attack"})
        {
            check(g.researchScroll(k).contains("10/10"),k);
            finish(g);
        }
        check(g.effect("gen_4").tier>g.effect("gen_1").tier,"branch");
        g=GameState.fromJson(g.toJson());
        g.encounter="combat";g.enemyNeutral=false;g.enemyHp=100;g.encounterResolved=false;g.playerHp=5;g.playerMana=20;
        check(g.skillsText().contains("Hearthlight"),"saved");
        g.inventory.clear();g.companionMana=0;
        check(g.smartHeal().contains("Hearthlight")&&g.playerHp>5,"smart heal");
        Effect e=g.registry.forge("Cold star","Winter","attack","ice","scroll",4,1,"angriff");
        g.inventory.add("Combat Scroll: "+e.name);
        g=GameState.fromJson(g.toJson());
        check(g.useCombatScroll(e.name).contains("Cold star"),"scroll");
        check(!g.useCombatScroll(e.name).contains("Cold star"),"single use");
        System.out.println("ResearchTest OK");
    }
}
