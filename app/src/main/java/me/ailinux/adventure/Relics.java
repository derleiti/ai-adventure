package me.ailinux.adventure;

import java.util.*;
import org.json.*;

/** Gear carries a stable run-local reference in its visible name. */
final class Relics {
    private final Map<String,String> stats=new LinkedHashMap<>();
    private final Map<String,String> sets=new LinkedHashMap<>();
    private final Map<String,String> pieces=new LinkedHashMap<>();
    private String currentStat="Ember", currentSet="Wayfarer";
    private static final int[][] BONUS={{2,2},{3,4},{5,7}};

    Relics(){stats.put(currentStat,"damage_pct");sets.put(currentSet,currentStat);}

    String roll(Registry r,String item,int turn){
        JSONObject stat=r.plans.remove("define_stat"),set=r.plans.remove("create_set");
        JSONObject design=r.plans.remove("create_item");
        if(stat!=null){
            currentStat=stat.optString("name");
            stats.put(currentStat,stat.optString("effect"));
        }
        if(set!=null||stat!=null){
            currentSet=set==null?currentStat+" Circle":set.optString("name");
            sets.put(currentSet,currentStat);
        }
        String base=design==null?GameState.itemName(item):design.optString("name");
        String name=base+" · "+currentSet+" #"+(pieces.size()+1);
        String result=name+item.substring(item.indexOf('|'));
        pieces.put(result,currentSet);
        try{
            JSONObject record=new JSONObject().put("source","loot").put("turn",turn)
                .put("item",result).put("set",currentSet).put("stat",currentStat)
                .put("effect",stats.get(currentStat)).put("cap_pct",15);
            if(stat!=null)record.put("stat_design",stat);
            if(set!=null)record.put("set_design",set);
            if(design!=null)record.put("item_design",design);
            history.put(record);
        }catch(JSONException ex){throw new IllegalStateException(ex);}
        return result;
    }

    private final JSONArray history=new JSONArray();
    JSONArray json(){return history;}
    void read(JSONArray a)throws JSONException{
        if(a==null)return;
        for(int i=0;i<a.length();i++){
            JSONObject o=a.getJSONObject(i);
            currentStat=o.getString("stat");currentSet=o.getString("set");
            stats.put(currentStat,o.getString("effect"));sets.put(currentSet,currentStat);
            pieces.put(o.getString("item"),currentSet);history.put(o);
        }
    }
    boolean taken(String name){
        for(String s:stats.keySet())if(s.equalsIgnoreCase(name))return true;
        for(String s:sets.keySet())if(s.equalsIgnoreCase(name))return true;
        return false;
    }

    int percent(String effect,Collection<String> gear){
        Map<String,Integer> counts=new HashMap<>();
        int bonus=0;
        for(String item:new HashSet<>(gear)){
            String set=pieces.get(item);
            if(set==null||!effect.equals(stats.get(sets.get(set))))continue;
            counts.put(set,counts.getOrDefault(set,0)+1);
            bonus+=2;
        }
        for(int n:counts.values()){
            int extra=0;
            for(int[] step:BONUS)if(n>=step[0])extra=step[1];
            bonus+=extra;
        }
        return Math.min(15,bonus);
    }
    String summary(){return currentSet+" / "+currentStat+" "+stats.get(currentStat)+" · 2% per piece, 2/3/5 pieces +2/4/7%, cap 15%";}
}
