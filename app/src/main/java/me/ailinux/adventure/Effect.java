package me.ailinux.adventure;

import java.util.LinkedHashMap;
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
