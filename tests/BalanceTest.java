package me.ailinux.adventure;
import org.json.*;
public class BalanceTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(1L);
        g.enemyHp=0;g.lootClaimed=true;g.camp.openCamp("Boss",0);g.gold=200;
        String design=new JSONObject().put("name","Foxglove").put("description","Bitter leaves")
            .put("tool","create_skill").put("kind","heal").toString();
        check(g.researchReply(design,"attack").contains("Rejected"),"branch mismatch");
        check(g.researchReply(design,"heal").contains("queued"),"valid design");
        check(g.researchScroll("heal").contains("Foxglove"),"named research");
        ResearchTest.finish(g);g.discuss();g.campFeast();int xp=g.camp.experience;
        g=GameState.fromJson(g.toJson());g.discuss();g.campFeast();
        check(g.camp.experience==xp,"once per feast");
        g.learnAllScrolls();int before=g.skills.size();g.rollLoot("kill",true);g.learnAllScrolls();check(g.skills.size()==before+1,"boss skill scroll");
        int total=0;
        for(int i=1;i<=500;i++){
            GameState p=new GameState(i);
            p.inventory.clear();p.playerMaxHp=100;p.playerHp=1;p.companionHp=p.companionMaxHp;
            p.inventory.add("Heal Potion");p.usePotion();
            check(p.playerHp>=36&&p.playerHp<=46,"healing band");
            total+=p.playerHp-1;
            p.playerHp=100;p.playerMana=p.playerMaxMana;p.companionMana=p.companionMaxMana;
            p.smartUses=4;p.smartHeal();check(p.smartUses==4,"no idle XP");
        }
        System.out.println("500 healing rolls mean "+total/500.0);
        System.out.println("BalanceTest OK");
    }
}
