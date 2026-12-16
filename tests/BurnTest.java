package me.ailinux.adventure;
import org.json.*;
public class BurnTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        boolean hit=false;
        for(int i=1;i<100&&!hit;i++){
            GameState g=new GameState(i);
            g.enemyHp=g.enemyMaxHp=100;g.enemyName="Goblin";
            Effect e=g.registry.forge("Scorching Ember","A searing flash","attack","fire","research",0,1,"angriff");
            {g.skills.add(e.id); g.equipFreeSlot(e.id);}
            String msg=g.useSkill(e.id);
            if(!msg.contains("burning")){check(g.burnTurns==0,"miss");continue;}
            hit=true;
            g=SaveTransfer.parse(SaveTransfer.export(g));
            int hp=g.enemyHp;
            check(g.burnTurns==2&&g.enemyTurn().contains("Burn deals")&&g.enemyHp==hp-2,"first");
            check(g.enemyTurn().contains("Burn deals")&&g.burnTurns==0,"second");
            check(!g.enemyTurn().contains("Burn deals"),"expired");
            g.enemyHp=0;g.burnTurns=1;g.extraEnemies.add("Minion|Goblin|10|10|0|0|0|0|6|6");
            g.promoteEnemy();check(g.burnTurns==0,"no carry");
        }
        check(hit,"hit");
        System.out.println("BurnTest OK");
    }
}
