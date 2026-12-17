package me.ailinux.adventure;
import org.json.*;
import java.util.*;
import java.net.*;
import java.io.*;

final class CuratedCatalog {
    static final String URL = "https://api.ailinux.me/v1/client/models";
    static final class Entry {
        final String id, availability, freeStatus;
        final Set<String> tasks;
        final boolean reasoning;
        Entry(String id,String availability,String freeStatus){
            this(id,availability,freeStatus,null);
        }
        Entry(String id,String availability,String freeStatus,JSONObject profile){
            this(id,availability,freeStatus,profile,null);
        }
        Entry(String id,String availability,String freeStatus,JSONObject profile,JSONArray capabilities){
            this.id=id;this.availability=availability;this.freeStatus=freeStatus;
            Set<String> reported=new LinkedHashSet<>();
            if(profile!=null && profile.optInt("schema")==1
                    && "self_report".equals(profile.optString("source"))){
                JSONArray items=profile.optJSONArray("tasks");
                if(items!=null)for(int i=0;i<Math.min(16,items.length());i++){
                    String task=items.optString(i);
                    if(task.matches("[a-z_]{1,32}"))reported.add(task);
                }
            }
            tasks=Collections.unmodifiableSet(reported);
            reasoning=has(capabilities,"reasoning") || looksReasoning(id)
                || (profile!=null && profile.optInt("schema")==1
                && "self_report".equals(profile.optString("source"))
                && has(profile.optJSONArray("capabilities"),"reasoning"));
        }
        // Reasoning models without a capability flag still burn the small
        // dialogue budget on thinking; treat known families as reasoning.
        static boolean looksReasoning(String id) {
            String n=id.toLowerCase(Locale.ROOT);
            return n.contains("nemotron")||n.contains("thinking")
                ||n.contains("reasoning")||n.contains("-r1")||n.contains("qwq");
        }
        private static boolean has(JSONArray items,String label) {
            if(items!=null)for(int i=0;i<items.length();i++)if(label.equals(items.optString(i)))return true;
            return false;
        }
        boolean available(){return "ok".equals(availability);}
        int roleScore(String role){
            String name=id.toLowerCase(Locale.ROOT);
            int score=available()?100:0;
            if(!tasks.isEmpty()){
                if("Gamemaster".equals(role)){
                    if(tasks.contains("gamemaster"))score+=40;
                    if(tasks.contains("structured_json"))score+=30;
                    if(tasks.contains("storytelling"))score+=20;
                }else if(tasks.contains("dialogue"))score+=40;
                return score;
            }
            if("Dialog".equals(role)&&(name.contains("flash")||name.contains("mini")||name.contains("small")||name.contains("nano")||name.contains("ministral")))score+=20;
            if("Gamemaster".equals(role)&&(name.contains("large")||name.contains("pro")||name.contains("397b")||name.contains("120b")||name.contains("medium")||name.contains("sonnet")||name.contains("gpt-5")||name.contains("ultra")))score+=20;
            if("Companion".equals(role)&&(name.contains("gemma")||name.contains("small")||name.contains("kimi")||name.contains("ministral")))score+=20;
            return score;
        }
        @Override public String toString(){
            return id+" [verified free]"+(tasks.isEmpty()?"":"\nReported: "+String.join(", ",tasks));
        }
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
        if(!"app".equals(tier))throw new IOException("App catalog required");
        JSONArray free=root.getJSONArray("verified_free_models");
        Set<String> allowed=new HashSet<>();
        for(int i=0;i<free.length();i++)allowed.add(free.getString(i));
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
            if(d==null||!allowed.contains(id)||!d.optBoolean("active",true)||"paid".equals(d.optString("free_status"))||!d.optBoolean("eligible_for_tier",false))continue;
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
            result.add(new Entry(id,state,d.optString("free_status","unknown"),d.optJSONObject("public_profile"),capabilities));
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
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent","AIAdventure");
        String key=appKey();
        if(!key.isEmpty())c.setRequestProperty("X-AILinux-App-Key",key);
        try{
            int code=c.getResponseCode();
            if(code!=200)throw new IOException("HTTP "+code);
            try(InputStream in=c.getInputStream()){return parse(SaveTransfer.read(in));}
        }finally{c.disconnect();}
    }
}
