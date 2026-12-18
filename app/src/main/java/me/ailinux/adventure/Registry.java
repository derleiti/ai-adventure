package me.ailinux.adventure;

import java.util.*;
import org.json.*;

/** One registry per run. Serialized atomically with the RNG and inventory.
 * Numeric attributes are derived on load too, never imported from prose. */
final class Registry {
    final Map<String,Effect> effects=new LinkedHashMap<>(Effect.seeds);
    private final Set<String> names=new HashSet<>();
    Registry(){
        for(Effect e:Effect.seeds.values())names.add(key(e.name));
        seedScroll(0,"attack","fire","area",6,12);
        seedScroll(1,"attack","thunder","bolt",12,22);
        seedScroll(2,"attack","poison","cloud",3,3);
        seedScroll(3,"defense","","courage",3,3);
        seedScroll(4,"heal","","party",10,10);
    }

    private void seedScroll(int i,String kind,String element,String op,int low,int high){
        String name=GameState.COMBAT_SCROLLS[i],id="scroll_"+i;
        effects.put(id,new Effect(id,name,GameState.combatScrollDesc(name),"📜",kind,element,
            op,0,0,low,high,0,1,1,false,true));
        names.add(key(name));scrolls.put(name,id);
    }

    final Map<String,JSONObject> plans=new LinkedHashMap<>();
    final Map<String,String> scrolls=new LinkedHashMap<>();
    final JSONArray records=new JSONArray();
    final Map<String,String> talents=new LinkedHashMap<>();
    String talent(CampWorld.Person p,int turn){
        if(p.combatant)return "";
        String id=talents.get(p.name);
        if(id==null){
            String title=p.name+" · "+p.role+" #"+(records.length()+1);
            String kind=p.role.equals("Scholar")||p.role.equals("Scout")?"defense":"heal";
            Effect e=forge(title,"Camp supply craft",kind,"","ally",turn,1,p.role);
            talents.put(p.name,e.id);id=e.id;
        }
        return id;
    }
    boolean usable(String id){
        return effects.containsKey(id)&&!scrolls.containsValue(id)&&!talents.containsValue(id);
    }
    final Relics relics=new Relics();
    /** Save-recovery notes from read(): records clamped/repaired on load. */
    final List<String> recovered=new ArrayList<>();
    String feedback="";
    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");
    }
    boolean taken(String name) {
        String k=key(name);
        if(k.length()<3||relics.taken(name))return true;
        if(names.contains(k))return true;
        for(JSONObject p:plans.values())if(key(p.optString("name")).equals(k))return true;
        return false;
    }

    Effect forge(String name,String description,String kind,String element,String source,
                 int turn,int tier,String parent) {
        if(!Arrays.asList("research","loot","scroll","ally").contains(source)||taken(name)||!Arrays.asList("attack","defense","heal").contains(kind)
            ||!Arrays.asList("fire","ice","thunder","poison","").contains(element)
            ||tier<1||tier>1000000)throw new IllegalArgumentException("Invalid effect");
        String id="gen_"+(records.length()+1);
        boolean attack=kind.equals("attack"),heal=kind.equals("heal");
        int low=(attack?5:heal?7:3)+tier;
        String op=attack?("ice".equals(element)?"slow":"poison".equals(element)?"poison":"fire".equals(element)?"burn":"hit")
            :heal?"mend":"wall";
        int cost=3+Math.min(4,tier/3)+(op.equals("hit")?0:1);
        int cd=2+(op.equals("hit")?0:1);
        if(source.equals("scroll")||source.equals("ally")){cost=0;cd=0;}
        // Exchange direct power for a two-tick burn, never stack burns.
        if(op.equals("burn"))low-=2;
        int high=low+(attack?6:heal?4:0);
        Effect e=new Effect(id,name,description,attack?"⚔":heal?"💚":"🛡",kind,
            attack?element:"",op,cost,cd,low,high,0,1,tier,false,false);
        String violation=Effect.capViolation(kind,tier,low,high,cost,cd);
        if(violation!=null)throw new IllegalArgumentException("Rejected: "+violation);
        try {
            records.put(e.toRecordJson(source,turn,parent));
        } catch(JSONException ex){throw new IllegalStateException(ex);}
        names.add(key(name));
        effects.put(id,e);
        if(source.equals("scroll"))scrolls.put(name,id);
        return e;
    }

    JSONObject json() throws JSONException {
        return new JSONObject().put("schema",1).put("records",records).put("gear",relics.json()).put("talents",new JSONObject(talents))
            .put("plans",new JSONObject(plans)).put("feedback",feedback);
    }
    static Registry read(JSONObject data) throws JSONException {
        Registry r=new Registry();
        if(data==null)return r;
        if(data.getInt("schema")!=1)throw new JSONException("Unsupported registry");
        JSONArray a=data.optJSONArray("records");
        if(a==null)a=new JSONArray();
        for(int i=0;i<a.length();i++){
            // Save recovery: a single damaged or over-cap record must
            // never reject the whole adventure. Stored numbers are
            // ignored (forge re-derives them); invalid fields are
            // clamped to safe defaults and the repair is reported.
            JSONObject o=a.optJSONObject(i);
            if(o==null)o=new JSONObject();
            String name=o.optString("name","").trim();
            String kind=o.optString("kind","");
            String element=o.optString("element","");
            String source=o.optString("source","");
            int tier=o.optInt("tier",1);
            boolean repaired=false;
            if(o.has("power_min")||o.has("power_max")){
                String v=Effect.capViolation(kind,tier,
                    o.optInt("power_min",0),o.optInt("power_max",0),
                    o.optInt("cost_energy",0),o.optInt("cooldown_rounds",0));
                if(v!=null)repaired=true; // stored numbers dropped
            }
            if(!Arrays.asList("attack","defense","heal").contains(kind)){
                kind="attack";repaired=true;}
            if(!Arrays.asList("fire","ice","thunder","poison","").contains(element)){
                element="";repaired=true;}
            if(!Arrays.asList("research","loot","scroll","ally").contains(source)){
                source="research";repaired=true;}
            if(tier<1){tier=1;repaired=true;}
            if(tier>1000000){tier=1000000;repaired=true;}
            if(name.length()<3||r.taken(name)){
                name="Recovered Effect "+(i+1);repaired=true;}
            try{
                r.forge(name,o.optString("description",""),kind,element,
                    source,o.optInt("turn",0),tier,o.optString("parent",""));
            }catch(IllegalArgumentException ex){
                // Last resort: harmless tier-1 placeholder keeps the
                // gen_N id (slots/talents/research references) alive.
                r.forge("Recovered Effect "+(i+1),"Recovered on load",
                    "defense","","research",0,1,"");
                repaired=true;
            }
            if(repaired)r.recovered.add(name);
        }
        JSONObject talents=data.optJSONObject("talents");
        if(talents!=null)for(Iterator<String> it=talents.keys();it.hasNext();){
            String name=it.next();String id=talents.optString(name);
            if(r.effects.containsKey(id))r.talents.put(name,id);
        }
        r.relics.read(data.optJSONArray("gear"));
        JSONObject plans=data.optJSONObject("plans");
        if(plans!=null)for(Iterator<String> it=plans.keys();it.hasNext();){
            String key=it.next();
            r.propose(plans.getJSONObject(key));
        }
        r.feedback=data.optString("feedback","");
        return r;
    }

    private boolean nearMatch(String name){
        String k=key(name);
        if(k.length()<5)return false;
        for(String existing:names){
            if(existing.length()!=k.length())continue;
            int edits=0;
            for(int i=0;i<k.length()&&edits<2;i++)if(k.charAt(i)!=existing.charAt(i))edits++;
            if(edits<=1)return true;
        }
        return false;
    }

    String propose(JSONObject o) throws JSONException {
        String tool=o.getString("tool");
        boolean spell=tool.equals("create_skill")||tool.equals("create_scroll");
        boolean stat=tool.equals("define_stat");
        if(!spell&&!stat&&!tool.equals("create_item")&&!tool.equals("create_set"))
            return "Rejected: unknown tool";
        Set<String> fields=new HashSet<>(Arrays.asList("tool","name","description"));
        if(spell){fields.add("kind");fields.add("element");}
        if(stat)fields.add("effect");
        for(Iterator<String> it=o.keys();it.hasNext();){
            String k=it.next();
            if(!fields.contains(k)||!(o.get(k) instanceof String))
                return "Rejected: text fields only, engine owns numbers";
        }
        String n=o.optString("name"),d=o.optString("description");
        if(!n.matches("[\\p{L}][\\p{L} '\\-]{2,32}")||d.length()<4||d.length()>120
            ||d.matches("(?s).*[\\p{N}\\p{Cntrl}|].*"))return "Rejected: short plain name and description without numbers required";
        if(plans.containsKey(tool)||taken(n)||nearMatch(n))return "Rejected: duplicate name or pending design";
        if(stat&&!Arrays.asList("damage_pct","heal_pct","defense_pct").contains(o.optString("effect")))
            return "Rejected: use damage_pct, defense_pct or heal_pct";
        if(spell&&(!Arrays.asList("attack","defense","heal").contains(o.optString("kind"))
            ||!Arrays.asList("fire","ice","thunder","poison","").contains(o.optString("element",""))))
            return "Rejected: invalid kind or element";
        plans.put(tool,new JSONObject(o.toString()));
        if(spell){
            int budget="attack".equals(o.optString("kind"))?14
                :"heal".equals(o.optString("kind"))?15:10;
            return "Design queued: "+n+" ("+tool+"). Engine caps: tier-1 power "
                +"budget avg <="+budget+", cost/cooldown set by engine. "
                +"Requires earned research or loot.";
        }
        return "Design queued: "+n+" ("+tool+"). Requires earned research or loot.";
    }
    String summary(GameState g){
        StringBuilder b=new StringBuilder("Engine: one pending design per tool. No numbers. Skills: ");
        for(String id:g.slots){
            Effect e=effects.get(id);
            if(e!=null)b.append(g.owner(id)).append(": ").append(e.name).append("/").append(e.kind)
                .append("/").append(e.target()).append("/").append(e.rarity()).append(" T").append(e.tier)
                .append(" power ").append(e.low).append("-").append(e.high)
                .append(" cost ").append(e.cost).append(" cd ").append(g.skillCooldown(e.id)).append(", ");
        }
        return b+" "+g.researchStatus()+" "+g.questStatus()+" World integer -5..10: "+g.camp.variables
            +" faction_reputation:Name=visitor trust, enemy_density=count, loot_richness=gold%, camp_visitor_rate=visitors, dialogue_weight=negotiation, boss_aggression=damage, research_speed=discount%, weather=enemy AC. schedule_trigger condition on_room (in_rooms 1..10); for help_quest/camp_visitor also on_boss_hp_below (threshold %), on_visitor_helped, on_stat_threshold (gold). "+relics.summary()+" pending="+plans.keySet()+" last decisions="+feedback;
    }
}
