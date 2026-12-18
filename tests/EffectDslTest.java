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
        check(rec.getString("parent").equals("feuerball")
            &&rec.getInt("turn")==7&&rec.getInt("tier")==2,
            "forge compact record "+rec);
        check(!rec.has("power_min")&&!rec.has("scaling")
            &&!rec.has("side_effects")&&!rec.has("rarity"),
            "derived dsl fields stay out of save record");
        JSONObject dsl=e.toDslJson("research",7,"feuerball");
        check(dsl.getString("rarity").equals("common")
            &&dsl.getString("target").equals("single")
            &&dsl.getJSONArray("side_effects").length()==1
            &&dsl.getJSONObject("scaling").has("partial_energy"),
            "full dsl view "+dsl);
        // DSL matches executor: wall +1/level, stone/flame fixed,
        // attacks/mend +2/level, poison tick 3+depth.
        check(Effect.seeds.get("schildwall").levelPerLevel()==1
            &&Effect.seeds.get("steinhaut").levelPerLevel()==0
            &&Effect.seeds.get("flammenklinge").levelPerLevel()==0
            &&!Effect.seeds.get("steinhaut").partialEnergy(),
            "defense scaling truth");
        Registry pr=new Registry();
        Effect wall=pr.forge("Ember Wall","A warm wall","defense","",
            "research",1,1,"");
        check(wall.low==4&&wall.levelPerLevel()==1,
            "wall low4 lvl2 heals 5: low="+wall.low);
        Effect venom=pr.forge("Venom Kiss","A venom kiss","attack","poison",
            "research",1,1,"");
        JSONObject tick=venom.sideEffects().getJSONObject(0);
        check(tick.getInt("magnitude")==3
            &&tick.getInt("magnitude_per_depth")==1,
            "poison magnitude 3+depth");
        // Save roundtrip keeps registry + caps enforced on load.
        Registry back=Registry.read(r.json());
        check(back.effects.containsKey(e.id),"registry roundtrip");
        // Save recovery: over-cap stored numbers never reject the save;
        // the effect is re-derived inside caps and the repair reported.
        JSONObject bad=r.json();
        bad.getJSONArray("records").getJSONObject(0)
            .put("power_min",900).put("power_max",999);
        Registry healed=Registry.read(bad);
        check(healed.effects.containsKey(e.id)
            &&healed.effects.get(e.id).high<100
            &&healed.recovered.contains("Ember Waltz"),
            "over-cap record recovered, not rejected");
        // Damaged record fields clamp instead of rejecting the save.
        JSONObject damaged=r.json();
        JSONObject rec0=damaged.getJSONArray("records").getJSONObject(0);
        rec0.put("kind","bogus").put("element","plasma")
            .put("source","nowhere").put("tier",-5);
        Registry clamped=Registry.read(damaged);
        check(clamped.effects.containsKey(e.id)
            &&!clamped.recovered.isEmpty(),"damaged record clamped");
        // Full save with over-cap record loads with progress + journal.
        GameState save=new GameState(31L);
        Effect se=save.registry.forge("Old Ember","An old ember","attack",
            "fire","research",1,1,"");
        save.skills.add(se.id);save.gold=777;
        JSONObject saveJson=new JSONObject(save.toJson());
        saveJson.getJSONObject("registry").getJSONArray("records")
            .getJSONObject(0).put("power_min",900).put("power_max",999);
        GameState loaded=GameState.fromJsonStrict(saveJson.toString());
        check(loaded.gold==777&&loaded.skills.contains(se.id),
            "save progress survives over-cap record");
        check(loaded.log.toString().contains("Save recovery"),
            "recovery journal note");
        // Size budget: 400 compact records stay far below 16 MiB.
        Registry big=new Registry();
        for(int i=0;i<400;i++)big.forge("Technique "+i,"",
            GameState.BRANCHES[i%3],"ice","research",i,i+1,"angriff");
        int bytes=big.json().toString().length();
        check(bytes<400*220,"compact records size "+bytes);
        check(bytes<16*1024*1024/10,"well below 16MiB read limit "+bytes);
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
