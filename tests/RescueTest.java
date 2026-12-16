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
        check(g.helpVisitor(0).contains("1/2")&&g.reputation==rep,"no early reward");
        g=GameState.fromJson(g.toJson());
        check(g.onRescue()&&g.fighting(),"resume");
        g.enemyNeutral=true;g.lootClaimed=true;
        check(g.nextRoom().contains("2/2"),"peace");
        g.enemyHp=0;g.extraEnemies.clear();
        check(g.nextRoom().contains("is safe")&&g.reputation==rep+1&&!g.onRescue(),"return");
        check(g.roomsCompleted==0&&g.camp.campOpen,"no main skip");
        g.camp.addPerson("Tom","Cook",false,1,"Home");
        check(g.retire("Tom").contains("Home")&&!g.camp.hasAllyRole("Cook"),"retire");
        System.out.println("RescueTest OK");
    }
}
