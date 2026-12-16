package me.ailinux.adventure;
import org.json.*;
public class EnduranceTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        for(String name:GameState.COMBAT_SCROLLS){
            GameState g=new GameState(4L);g.playerHp=8;
            g.inventory.add("Combat Scroll: "+name);
            check(g.useCombatScroll(name).contains(name),name);
            check(!g.useCombatScroll(name).contains(name),"spent");
        }
        for(int max=5;max<=100;max++)for(int pct=35;pct<=45;pct++){
            int n=GameState.potionAmount(max,pct);
            if((max*35+99)/100<=max*45/100)check(n*100>=max*35&&n*100<=max*45,"band");
        }
        GameState g=new GameState(1L);
        g.enemyHp=0;g.extraEnemies.clear();g.gold=100000;
        g.camp.openCamp("Boss",0);g.camp.experience=900;
        for(int i=0;i<400;i++){
            // Stress the registry independently of time advancement.
            Effect e=g.registry.forge("Technique "+i,"",GameState.BRANCHES[i%3],"ice","research",i,i+1,"angriff");
            g.skills.add(e.id);g.equipFreeSlot(e.id);
        }
        String data=SaveTransfer.export(g);
        GameState h=SaveTransfer.parse(data);
        check(h.skills.size()==407&&h.effect("gen_400").tier>100,"long run");
        check(h.registry.summary(h).length()<1600,"bounded");
        System.out.println("400 research unlocks saved in "+data.length()+" characters");
        System.out.println("EnduranceTest OK");
    }
}
