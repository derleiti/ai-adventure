package me.ailinux.adventure;
import org.json.*;
public class RegistryTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(7L);
        JSONObject design=new JSONObject().put("tool","create_skill").put("kind","attack")
            .put("name","Cinder").put("description","Hot sparks").put("element","fire");
        JSONArray calls=new JSONArray().put(design);
        check(g.applyTools(calls).get(0).contains("queued"),"queue");
        check(g.skills.size()==7,"no free skill");
        check(g.applyTools(calls).get(0).contains("Rejected"),"duplicate");
        GameState copy=GameState.fromJson(g.toJson());
        check(copy.registry.plans.size()==1&&copy.registry.summary(copy).contains("Rejected"),"reload");
        design.put("power",9999);
        check(new Registry().propose(design).contains("Rejected"),"numeric override");
        check(Registry.read(null).effects.size()==19,"legacy");
        System.out.println("RegistryTest OK");
    }
}
