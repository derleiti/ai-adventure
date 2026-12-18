package me.ailinux.adventure;

import java.util.LinkedHashMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Map;

/** Immutable engine vocabulary. Only cosmetic fields originate in model text. */
final class Effect {
    static final Map<String, Effect> seeds = new LinkedHashMap<>();
    final String id, name, description, icon, kind, element, operation;
    final int cost, cooldown, low, high, accuracy, strikes, tier;
    final boolean weapon, depth;

    Effect(String id, String name, String description, String icon, String kind,
           String element, String operation, int cost, int cooldown, int low, int high,
           int accuracy, int strikes, int tier, boolean weapon, boolean depth) {
        this.id=id; this.name=name; this.description=description; this.icon=icon;
        this.kind=kind; this.element=element; this.operation=operation;
        this.cost=cost; this.cooldown=cooldown; this.low=low; this.high=high;
        this.accuracy=accuracy; this.strikes=strikes; this.tier=tier;
        this.weapon=weapon; this.depth=depth;
    }

    /** Formal effect DSL view: data the executor, caps and LLM summary share. */
    String target(){
        switch(operation){
            case "mend": return "ally_lowest";
            case "wall": case "stone": case "flame": case "verteidigen":
                return "self";
            case "honey": case "blessing": case "party": return "party";
            case "area": case "cloud": return "enemy_group";
            default: return "single";
        }
    }
    String rarity(){
        if(!id.startsWith("gen_")) return "seed";
        return tier>=10?"legendary":tier>=6?"epic":tier>=3?"rare":"common";
    }
    /** Executor truth: attacks/mend/heals scale +2 per level via
     *  skillHit/scaled, wall heals low+(lvl-1), stone/flame are fixed
     *  durations with no level or partial-energy scaling. */
    int levelPerLevel(){
        switch(operation){
            case "wall": return 1;
            case "stone": case "flame": case "verteidigen": return 0;
            default: return 2;
        }
    }
    boolean partialEnergy(){
        return !operation.equals("stone")&&!operation.equals("flame")
            &&!operation.equals("verteidigen");
    }
    JSONObject scaling() throws JSONException {
        return new JSONObject().put("weapon",weapon).put("depth",depth)
            .put("level_per_level",levelPerLevel())
            .put("partial_energy",partialEnergy());
    }
    JSONArray sideEffects() throws JSONException {
        JSONArray a=new JSONArray();
        switch(operation){
            case "burn": a.put(new JSONObject().put("type","burn")
                .put("chance",100).put("duration",2).put("magnitude",2)); break;
            // Executor poison tick is 3+depth, no resistance correction.
            case "poison": case "cloud": a.put(new JSONObject().put("type","poison")
                .put("chance",100).put("duration",3).put("magnitude",3)
                .put("magnitude_per_depth",1)); break;
            case "slow": a.put(new JSONObject().put("type","slow")
                .put("chance",100).put("duration",1).put("magnitude",1)); break;
            case "stun": a.put(new JSONObject().put("type","stun")
                .put("chance",60).put("duration",1).put("magnitude",1)); break;
            case "wall": case "courage": a.put(new JSONObject().put("type","guard")
                .put("chance",100).put("duration",1).put("magnitude",50)); break;
            default: break;
        }
        return a;
    }
    JSONObject toDslJson(String source,int turn,String parent) throws JSONException {
        return new JSONObject().put("schema",1).put("id",id).put("name",name)
            .put("description",description).put("kind",kind).put("element",element)
            .put("operation",operation).put("target",target())
            .put("cost_energy",cost).put("cooldown_rounds",cooldown)
            .put("power_min",low).put("power_max",high).put("accuracy",accuracy)
            .put("strikes",strikes).put("scaling",scaling())
            .put("side_effects",sideEffects()).put("rarity",rarity())
            .put("tier",tier).put("source",source).put("turn",turn)
            .put("parent",parent);
    }
    /** Compact save record: numbers are re-derived by Registry.forge on
     *  load, so derived DSL fields stay out of the save (size budget). */
    JSONObject toRecordJson(String source,int turn,String parent)
            throws JSONException {
        JSONObject o=new JSONObject().put("id",id).put("name",name)
            .put("kind",kind).put("source",source).put("tier",tier);
        if(!description.isEmpty())o.put("description",description);
        if(!element.isEmpty())o.put("element",element);
        if(turn!=0)o.put("turn",turn);
        if(parent!=null&&!parent.isEmpty())o.put("parent",parent);
        return o;
    }
    /** Cap validation: power budget per tier + cost/cooldown ratio.
     *  Returns a rejection reason, or null when inside the caps. */
    static String capViolation(String kind,int tier,int low,int high,int cost,int cd){
        if(tier<1) return "tier below 1";
        if(low<0||high<low) return "invalid power range "+low+"-"+high;
        int avg=(low+high)/2;
        int budget="attack".equals(kind)?12+2*tier
            :"heal".equals(kind)?13+2*tier:8+2*tier;
        if(avg>budget) return "power budget exceeded: avg "+avg
            +" > "+budget+" for "+kind+" tier "+tier;
        if(cost<0||cd<0) return "negative cost/cooldown";
        if(cost==0&&cd==0&&avg>budget-4)
            return "free effect too strong: avg "+avg+" without cost/cooldown";
        if(cost>0&&avg>6+4*cost+2*cd+2*tier)
            return "cost/cooldown ratio exceeded: avg "+avg
                +" for cost "+cost+" cd "+cd;
        return null;
    }

    String rules(){
        if(!id.startsWith("gen_"))return description;
        String action;
        switch(operation){
            case "mend":action="Heal the ally with least HP";break;
            case "wall":action="Guard and recover HP";break;
            case "slow":action="Ice hit, weaken the next attack";break;
            case "poison":action="Poison hit, three poison ticks";break;
            case "burn":action="Fire hit, two burn ticks of 1–2 damage";break;
            default:action=element+" hit";
        }
        return "Effect · "+action+" · base "+low+"–"+high+
            (description.isEmpty()?"":"\\nStory · "+description);
    }

    private static void seed(int i, String kind, String op, int lo, int hi, int ac,
                             int strikes, boolean weapon, boolean depth) {
        String id=GameState.SKILL_IDS[i];
        seeds.put(id,new Effect(id,GameState.SKILL_NAMES[i],GameState.SKILL_DESC[i],
            GameState.SKILL_ICONS[i],kind,Mechanics.skillElement(id),op,
            GameState.SKILL_MANA[i],GameState.SKILL_CD[i],lo,hi,ac,strikes,1,weapon,depth));
    }

    static {
        for(int i=0;i<7;i++) seed(i, "action", GameState.SKILL_IDS[i],0,0,0,1,false,false);
        seed(7,"attack","hit",2,7,1,2,true,false);
        seed(8,"attack","hit",6,14,-2,1,false,true);
        seed(9,"attack","slow",4,10,0,1,false,false);
        seed(10,"attack","critical",8,14,0,1,true,false);
        seed(11,"attack","blood",10,18,0,1,true,false);
        seed(12,"attack","stun",5,11,0,1,false,false);
        seed(13,"attack","poison",3,7,0,1,false,false);
        seed(14,"heal","honey",8,13,0,1,false,false);
        seed(15,"defense","wall",5,5,0,1,false,false);
        seed(16,"defense","stone",3,3,0,1,false,false);
        seed(17,"buff","flame",3,3,0,1,false,false);
        seed(18,"heal","blessing",10,16,0,1,false,false);
    }
}
