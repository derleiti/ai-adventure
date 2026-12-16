package me.ailinux.adventure;
import org.json.*;
public class EffectTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        check(Effect.seeds.size()==19,"seed count");
        for(String id:GameState.SKILL_IDS){
            GameState g=new GameState(17L);
            if(!g.skills.contains(id)){g.skills.add(id); g.equipFreeSlot(id);}
            Effect e=g.effect(id);
            check(e.cost==GameState.SKILL_MANA[GameState.skillIndex(id)],id);
            if(!e.kind.equals("action")){
                g.playerHp=12; g.playerMana=20; g.enemyHp=100;
                String msg=g.useSkill(id);
                check(msg.contains(e.name)&&g.skillCooldown(id)==e.cooldown,msg);
                check(g.skillRejection(id)!=null,"cooldown "+id);
            }
        }
        System.out.println("EffectTest OK");
    }
}
