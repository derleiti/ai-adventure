package me.ailinux.adventure;
import org.json.*;
import java.util.*;
import java.net.*;
import java.io.*;

final class GuestCatalog {
    static final String URL = "https://api.ailinux.me/v1/client/models";
    static final class Entry {
        final String id, availability;
        Entry(String id,String availability){this.id=id;this.availability=availability;}
        @Override public String toString(){return id+"  ["+availability+"]";}
    }
    static List<Entry> parse(String json)throws Exception {
        JSONObject root=new JSONObject(json);
        if(!"guest".equals(root.getString("tier")))throw new IOException("Not a guest catalog");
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
            if(d!=null&&!d.optBoolean("eligible_for_tier",true))continue;
            String state=d==null?"unknown":d.optString("availability","unknown");
            result.add(new Entry(id,"ok".equals(state)?"ok":state));
        }
        if(result.isEmpty())throw new IOException("Empty guest catalog");
        return result;
    }
    static List<Entry> fetch()throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(URL).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent","AIAdventure");
        try{
            if(c.getResponseCode()!=200)throw new IOException("Catalog unavailable");
            try(InputStream in=c.getInputStream()){return parse(SaveTransfer.read(in));}
        }finally{c.disconnect();}
    }
}
