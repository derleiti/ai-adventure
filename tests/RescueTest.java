package me.ailinux.adventure;
import org.json.*;
public class RescueTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(4L);
        g.camp.openCamp("Boss",0);
        check(!g.helpVisitor(0).contains("arrived"),"no combat swap");
        g.enemyHp=0;g.lootClaimed=true;g.extraEnemies.clear();
        int rep=g.reputation;
        String title=g.currentRoomTitle;
        check(g.helpVisitor(0).contains("Quest")&&g.reputation==rep,"no early reward");
        check(g.currentRoomTitle.equals(title)&&!g.onRescue()&&g.roomsCompleted==0&&!g.fighting(),"no detour");
        g=GameState.fromJson(g.toJson());
        check(g.questStatus().contains("Secure")&&!g.canHelp(),"persist");
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=false;
        check(g.claimLoot().contains("Quest complete")&&g.reputation==rep+1,"win");
        check(!g.claimLoot().contains("Quest complete")&&g.reputation==rep+1,"only once");
        g.camp.openCamp("Boss",0);
        g.helpVisitor(0);g.enemyHp=10;g.enemyNeutral=false;g.lootClaimed=false;
        for(int i=0;i<100&&!g.enemyNeutral;i++)g.negotiate();
        check(g.enemyNeutral&&g.reputation==rep+3&&!g.questStatus().contains("Secure"),"peace");
        g.enemyHp=0;g.extraEnemies.clear();
        g.camp.addPerson("Tom","Cook",false,1,"Home");
        check(g.retire("Tom").contains("Home")&&!g.camp.hasAllyRole("Cook"),"retire");
        System.out.println("RescueTest OK");
    }
}
