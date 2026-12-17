package me.ailinux.adventure;
import org.json.*;
public class EffectDslTest {
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);
        System.out.println("OK "+m);}
    public static void main(String[] args) throws Exception {
        // Seed migration: every seed has full DSL view.
        for(Effect e:Effect.seeds.values()){
            JSONObject d=e.toDslJson("seed",0,"");
            check(d.getInt("schema")==1&&d.has("target")&&d.has("rarity")
                &&d.has("scaling")&&d.has("side_effects")
                &&d.has("cost_energy")&&d.has("cooldown_rounds"),"dsl "+e.id);
        }
        // Caps: budget, free-too-strong, cost ratio.
        check(Effect.capViolation("attack",1,40,50,3,2)!=null,"budget cap");
        check(Effect.capViolation("attack",1,10,12,0,0)!=null,"free cap");
        check(Effect.capViolation("attack",5,20,24,1,0)!=null,"ratio cap");
        check(Effect.capViolation("attack",1,6,12,4,2)==null,"inside caps");
        check(Effect.capViolation("heal",1,8,12,4,3)==null,"heal inside caps");
        // Forge writes DSL record with provenance.
        Registry r=new Registry();
        Effect e=r.forge("Ember Waltz","A turning ember step","attack","fire",
            "research",7,2,"feuerball");
        JSONObject rec=r.records.getJSONObject(0);
        check(rec.getString("rarity").equals("common")
            &&rec.getString("target").equals("single")
            &&rec.getJSONArray("side_effects").length()==1
            &&rec.getJSONObject("scaling").has("partial_energy")
            &&rec.getString("parent").equals("feuerball")
            &&rec.getInt("turn")==7,"forge dsl record "+rec);
        // Save roundtrip keeps registry + caps enforced on load.
        Registry back=Registry.read(r.json());
        check(back.effects.containsKey(e.id),"registry roundtrip");
        JSONObject bad=r.json();
        bad.getJSONArray("records").getJSONObject(0).put("power_max",999);
        boolean rejected=false;
        try{Registry.read(bad);}catch(JSONException ex){rejected=true;}
        check(rejected,"over-cap record rejected on load");
        // Game-MCP propose: rejection reasons + cap preview.
        Registry p=new Registry();
        String num=p.propose(new JSONObject().put("tool","create_skill")
            .put("name","Nova Blast").put("description","A bright blast")
            .put("kind","attack").put("element","fire").put("power_max",99));
        check(num.startsWith("Rejected:"),"numbers rejected: "+num);
        String ok=p.propose(new JSONObject().put("tool","create_skill")
            .put("name","Nova Blast").put("description","A bright blast")
            .put("kind","attack").put("element","fire"));
        check(ok.contains("Engine caps"),"queued with caps: "+ok);
        String dup=p.propose(new JSONObject().put("tool","create_scroll")
            .put("name","Nova Blast").put("description","A bright blast")
            .put("kind","attack").put("element","fire"));
        check(dup.startsWith("Rejected:"),"duplicate rejected: "+dup);
        // Executor: generated skill casts, partial weaker, fizzle desperate.
        GameState g=new GameState(23L);
        Effect gen=g.registry.forge("Test Ember","A test ember","attack","fire",
            "research",1,1,"");
        g.skills.add(gen.id); g.equipFreeSlot(gen.id);
        g.enemyHp=200; g.enemyMaxHp=200; g.playerMana=20;
        String cast=g.useSkill(gen.id);
        check(cast.contains("Test Ember"),"executor cast: "+cast);
        GameState f=new GameState(29L);
        Effect gen2=f.registry.forge("Test Ember","A test ember","attack","fire",
            "research",1,1,"");
        f.skills.add(gen2.id); f.equipFreeSlot(gen2.id);
        f.enemyHp=200; f.enemyMaxHp=200; f.playerMana=1;
        String fizzle=f.useSkill(gen2.id);
        check(fizzle.contains("fizzles"),"executor fizzle: "+fizzle);
        // LLM summary carries DSL fields.
        check(g.registry.summary(g).contains("power "),"summary dsl");
        System.out.println("EffectDslTest OK");
    }
}
