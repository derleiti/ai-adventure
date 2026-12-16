package me.ailinux.adventure;
import org.json.*;
public class RelicsTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        for(String type:new String[]{"damage_pct","defense_pct","heal_pct"}){
            GameState g=new GameState(3L);
            g.applyTools(new JSONArray().put(new JSONObject().put("tool","define_stat")
                .put("name","Spirit").put("effect",type).put("description","Camp blessing"))
                .put(new JSONObject().put("tool","create_set").put("name","Winter").put("description","Frost gear")));
            java.util.List<String> gear=new java.util.ArrayList<>();
            for(int i=0;i<6;i++)gear.add(g.rollItem("boss",i%3));
            check(g.registry.relics.percent(type,gear.subList(0,2))==6,"two");
            check(g.registry.relics.percent(type,gear.subList(0,3))==10,"three");
            check(g.registry.relics.percent(type,gear)==15,"cap");
            g.weaponItem=gear.get(0);g.armorItem=gear.get(1);
            GameState copy=GameState.fromJson(g.toJson());
            check(copy.boosted(100,type)==106&&copy.skillsText().contains("Winter"),"save "+type);
        }
        System.out.println("RelicsTest OK");
    }
}
