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
        check(g.roomsCompleted-start==8,"campfire bonus: eight rooms");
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
            check(g.researchScroll(k).contains("8 rooms"),k);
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
        // Issue #15: board of 10, policy bias, always available
        GameState b=new GameState(77L); b.gold=2000; b.camp.experience=10;
        b.enemyHp=0; b.encounterResolved=true; b.camp.campOpen=false;
        check(b.researchBoard().size()==10,"board 10");
        check(b.researchReady(),"research always available without campfire");
        b.camp.setPolicy("element","fire"); b.camp.setPolicy("forge","attack");
        long fire=b.researchBoard().stream().filter(c->c[7].equals("fire")).count();
        check(fire>=5,"element policy biases board: "+fire);
        String started=b.startResearchProject(8);
        check(started.contains("camp"),"camp project starts: "+started);
        GameState b2=GameState.fromJson(b.toJson());
        check(b2.camp.elementPolicy.equals("fire")&&b2.projectKind.equals("camp"),
            "policy+project saved");
        for(int i=0;i<12&&b.roomsLeft>0;i++)clearRoom(b);
        check(b.roomsLeft==0&&b.camp.experience>=11,"camp project completes with XP");
        // Issue #16: node names/effects, dead nodes wired
        for(String n:CampWorld.SKILL_NODES)
            check(CampWorld.nodeText(n).contains("-")||CampWorld.nodeText(n).contains("—"),"node text "+n);
        GameState d=new GameState(88L); d.camp.skillNodes.add("demon_pact");
        d.demonCharge=0; d.chargeDemon(10);
        check(d.demonCharge==15,"demon pact wired");
        check(GameState.itemText("Sigil|amulet|rare|3|Vampir|20").contains("mana focus"),
            "amulet truth text");
        System.out.println("ResearchTest OK");
    }
}
