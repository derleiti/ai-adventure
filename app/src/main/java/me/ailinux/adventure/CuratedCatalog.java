package me.ailinux.adventure;
import org.json.*;
import java.util.*;
import java.net.*;
import java.io.*;

final class CuratedCatalog {
    static final String URL = "https://api.ailinux.me/v1/client/models";
    static final class Entry {
        final String id, availability, freeStatus;
        // Measured role profile from TriForce; empty when the payload has
        // no profile (old backend). Profile beats name heuristics.
        final Map<String,Double> profileScores=new HashMap<>();
        final Map<String,String> profileStatus=new HashMap<>();
        final Map<String,Long> profileLatency=new HashMap<>();
        Entry(String id,String availability,String freeStatus){
            this.id=id;this.availability=availability;this.freeStatus=freeStatus;
        }
        boolean available(){return "ok".equals(availability);}
        static String profileRole(String role){
            if("Dialog".equals(role))return "dialogue_fast";
            if("Gamemaster".equals(role))return "gamemaster_json";
            if("Companion".equals(role))return "companion_decision";
            return null;
        }
        boolean hasProfile(String role){
            String key=profileRole(role);
            return key!=null&&profileScores.containsKey(key)
                &&!"not_checked".equals(profileStatus.get(key))
                &&!"stale".equals(profileStatus.get(key));
        }
        int roleScore(String role){
            int score=available()?100:0;
            if(hasProfile(role)){
                String key=profileRole(role);
                score+=(int)Math.round(profileScores.get(key)*100);
                if("recommended".equals(profileStatus.get(key)))score+=30;
                Long latency=profileLatency.get(key);
                if(latency!=null&&latency>0)score-=Math.min(20,(int)(latency/500));
                return score;
            }
            // Fallback only when no measured profile exists.
            String name=id.toLowerCase(Locale.ROOT);
            if("Dialog".equals(role)&&(name.contains("flash")||name.contains("mini")||name.contains("small")||name.contains("nano")||name.contains("ministral")))score+=20;
            if("Gamemaster".equals(role)&&(name.contains("large")||name.contains("pro")||name.contains("397b")||name.contains("120b")||name.contains("medium")||name.contains("sonnet")||name.contains("gpt-5")||name.contains("ultra")))score+=20;
            if("Companion".equals(role)&&(name.contains("gemma")||name.contains("small")||name.contains("kimi")||name.contains("ministral")))score+=20;
            return score;
        }
        String profileLabel(String role){
            if(!hasProfile(role))return "";
            String key=profileRole(role);
            return " ["+role+": "+profileStatus.get(key)+" "
                +Math.round(profileScores.get(key)*100)+"]";
        }
        @Override public String toString(){
            return id+" [curated HTTP 200]";
        }
        String label(String role){return toString()+profileLabel(role);}
    }
    // Replacement for a stored model: null keeps the stored model. Switch
    // only when it left the curated list, or its measured Dialog profile
    // is clearly unsuitable and a recommended model exists.
    static String replacementFor(String current,List<Entry> entries){
        Entry stored=null;
        for(Entry entry:entries)if(entry.id.equals(current))stored=entry;
        List<Entry> choices=select(entries,"Dialog",true);
        if(choices.isEmpty())return null;
        if(stored==null){
            for(String preferred:new String[]{
                    "mistral/ministral-3b-latest","mistral/mistral-medium-latest"})
                for(Entry entry:choices)
                    if(entry.id.equals(preferred)&&!entry.hasProfile("Dialog"))
                        return preferred;
            return choices.get(0).id.equals(current)?null:choices.get(0).id;
        }
        if(stored.hasProfile("Dialog")
                &&"not_recommended".equals(stored.profileStatus.get("dialogue_fast"))){
            Entry best=choices.get(0);
            if(!best.id.equals(current)
                    &&"recommended".equals(best.profileStatus.get("dialogue_fast")))
                return best.id;
        }
        return null;
    }
    static List<Entry> select(List<Entry> entries,String role,boolean availableOnly){
        List<Entry> result=new ArrayList<>();
        for(Entry entry:entries)if(!availableOnly||entry.available())result.add(entry);
        result.sort((a,b)->Integer.compare(b.roleScore(role),a.roleScore(role)));
        return result;
    }
    static List<Entry> parse(String json)throws Exception {
        JSONObject root=new JSONObject(json);
        String tier=root.optString("tier","");
        if(!root.optBoolean("curated",false)&&!"curated".equals(root.optString("backend")))
            throw new IOException("Not a curated catalog");
        if(!("app".equals(tier)||"guest".equals(tier)||"registered".equals(tier)
                ||"pro".equals(tier)||"enterprise".equals(tier)))
            throw new IOException("Unexpected catalog tier");
        JSONArray ids=root.getJSONArray("models"),details=root.optJSONArray("model_details");
        Map<String,JSONObject> byId=new HashMap<>();
        if(details!=null)for(int i=0;i<details.length();i++){
            JSONObject d=details.optJSONObject(i);if(d!=null)byId.put(d.optString("id"),d);
        }
        List<Entry> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<ids.length();i++){
            String id=ids.getString(i);
            if(id.isEmpty()||id.length()>250||!seen.add(id))continue;
            JSONObject d=byId.get(id);
            if(d==null||!d.optBoolean("eligible_for_tier",true))continue;
            String state=d.optString("availability","unknown");
            if(!"ok".equals(state)||!d.optBoolean("curated",false))continue;
            JSONArray verified=d.optJSONArray("verified_capabilities");
            boolean verifiedChat=false;
            if(verified!=null)for(int j=0;j<verified.length();j++)
                if("chat".equals(verified.optString(j)))verifiedChat=true;
            if(!verifiedChat)continue;
            JSONArray capabilities=d.optJSONArray("capabilities");
            if(capabilities!=null){
                boolean chat=false;
                for(int j=0;j<capabilities.length();j++)if("chat".equals(capabilities.optString(j)))chat=true;
                if(!chat)continue;
            }
            Entry entry=new Entry(id,state,d.optString("free_status","unknown"));
            JSONObject profile=d.optJSONObject("profile");
            JSONObject roles=profile==null?null:profile.optJSONObject("roles");
            if(roles!=null){
                Iterator<String> keys=roles.keys();
                while(keys.hasNext()){
                    String role=keys.next();
                    JSONObject r=roles.optJSONObject(role);
                    if(r==null)continue;
                    if(r.has("score")&&!r.isNull("score"))
                        entry.profileScores.put(role,r.optDouble("score",0));
                    entry.profileStatus.put(role,r.optString("status","not_checked"));
                    if(r.has("latency_ms_p50")&&!r.isNull("latency_ms_p50"))
                        entry.profileLatency.put(role,r.optLong("latency_ms_p50",0));
                }
            }
            result.add(entry);
        }
        if(result.isEmpty())throw new IOException("Empty curated catalog");
        return result;
    }
    static String appKey(){
        try{
            Object value=Class.forName("me.ailinux.adventure.BuildConfig")
                .getField("AI_ADVENTURE_APP_KEY").get(null);
            if(value instanceof String&&!((String)value).isEmpty())return (String)value;
        }catch(Exception ignored){}
        String env=System.getenv("AI_ADVENTURE_APP_KEY");
        return env==null?"":env;
    }
    static List<Entry> fetch()throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(URL).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent","AIAdventure");
        String key=appKey();
        if(!key.isEmpty())c.setRequestProperty("X-AILinux-App-Key",key);
        try{
            if(c.getResponseCode()!=200)throw new IOException("Catalog unavailable");
            try(InputStream in=c.getInputStream()){return parse(SaveTransfer.read(in));}
        }finally{c.disconnect();}
    }
}
