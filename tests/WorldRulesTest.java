package me.ailinux.adventure;
import org.json.*;
public class WorldRulesTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(19L);
        g.roomKind="boss";g.enemyHp=g.enemyMaxHp=100;
        g.applyTools(new JSONArray().put(new JSONObject().put("tool","schedule_trigger")
            .put("condition","on_boss_hp_below").put("label","Nora").put("type","help_quest").put("threshold",40)));
        check(g.camp.tickTriggers().isEmpty(),"not room timer");
        g=GameState.fromJson(g.toJson());
        g.damagePrimary(60);check(g.camp.visitors.isEmpty(),"strict");
        g.damagePrimary(1);g.damagePrimary(1);check(g.camp.visitors.size()==1,"once");
        g.camp.scheduleTrigger("Ellis",1,"camp_visitor","on_stat_threshold",5);
        g.rollLoot("kill",false);check(g.camp.visitors.size()==2,"gold");
        g.camp.setVariable("research_speed",500);
        check(GameState.fromJson(g.toJson()).camp.variable("research_speed")==10,"cap");
        System.out.println("WorldRulesTest OK");
    }
}
