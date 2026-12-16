package me.ailinux.adventure;
import org.json.*;
public class FreeCatalogTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        JSONObject detail=new JSONObject().put("id","a").put("availability","ok").put("curated",true)
            .put("eligible_for_tier",true).put("verified_capabilities",new JSONArray().put("chat"));
        JSONObject root=new JSONObject().put("tier","app").put("curated",true)
            .put("verified_free_models",new JSONArray().put("a")).put("models",new JSONArray().put("a"))
            .put("model_details",new JSONArray().put(detail));
        check(CuratedCatalog.parse(root.toString()).size()==1,"verified");
        JSONObject profile=new JSONObject().put("schema",1).put("source","self_report")
            .put("tasks",new JSONArray().put("storytelling").put("structured_json"));
        detail.put("public_profile",profile);
        CuratedCatalog.Entry gm=CuratedCatalog.parse(root.toString()).get(0);
        check(gm.toString().contains("Reported: storytelling"),"reported category visible");
        check(gm.roleScore("Gamemaster")>new CuratedCatalog.Entry("large","ok","catalog_free")
            .roleScore("Gamemaster"),"profile ranks above name");
        detail.put("verified_capabilities",new JSONArray());
        try{CuratedCatalog.parse(root.toString());throw new AssertionError("self-report granted access");}
        catch(java.io.IOException expected){}
        detail.put("verified_capabilities",new JSONArray().put("chat"));
        profile.put("schema",2);
        check(CuratedCatalog.parse(root.toString()).get(0).tasks.isEmpty(),"unknown schema");
        for(int i=0;i<3;i++){
            if(i==0)detail.put("free_status","paid");
            if(i==1){detail.remove("free_status");root.put("verified_free_models",new JSONArray());}
            if(i==2)root.remove("verified_free_models");
            try{CuratedCatalog.parse(root.toString());throw new AssertionError("fail closed");}
            catch(java.io.IOException|JSONException expected){}
        }
        System.out.println("FreeCatalogTest OK");
    }
}
