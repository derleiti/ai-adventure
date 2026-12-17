package me.ailinux.adventure;
import org.json.*;
public class FreeCatalogTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void inferenceTests() throws Exception {
        JSONObject good=new JSONObject().put("tier","app").put("model","a").put("response","Hello");
        check("Hello".equals(LlmProvider.decode(200,"   "+good,"a")),"keepalive");
        check(LlmProvider.outputBudget("Brumo",true)==1024,"reasoning budget");
        check(LlmProvider.outputBudget("Brumo",false)==512,"ordinary budget");
        check(CuratedCatalog.Entry.looksReasoning("openrouter/nvidia/nemotron-3.5-lightning:free"),"nemotron reasoning");
        check(!CuratedCatalog.Entry.looksReasoning("mistral/mistral-small-latest"),"mistral not reasoning");
        var freeOnly=java.util.List.of(
            new CuratedCatalog.Entry("openrouter/nvidia/nemotron-3.5-lightning:free","ok","catalog_free"),
            new CuratedCatalog.Entry("openrouter/flint:free","ok","catalog_free"));
        LlmProvider stale=new LlmProvider("mistral/mistral-small-latest","mistral/mistral-medium-latest");
        check(!stale.candidates(freeOnly,"Dialog").contains("mistral/mistral-small-latest"),"stale default not chosen");
        check(stale.candidates(freeOnly,"Dialog").get(0).startsWith("openrouter/"),"active model honest");
        check(LlmProvider.outputBudget("Gamemaster",true)==4096,"dungeon budget");
        for (String code : new String[]{"app_rate_limited","app_daily_budget_exhausted","empty_provider_response"}) {
            JSONObject detail=new JSONObject().put("error",code).put("provider_diagnostics",
                new JSONObject().put("finish_reason","length"));
            JSONObject payload=new JSONObject().put("error",new JSONObject()
                .put("status",code.startsWith("app")?429:502).put("detail",detail));
            try{ LlmProvider.decode(200,payload.toString(),"a"); throw new AssertionError(code); }
            catch(LlmProvider.Failure e){check(e.retry==code.startsWith("empty"),"retry "+code);}
        }
        try{LlmProvider.decode(200,good.toString(),"different");throw new AssertionError("wrong route");}
        catch(LlmProvider.Failure e){check(!e.retry,"route");}
        try{LlmProvider.decode(429,"<html>private error</html>","a");throw new AssertionError("unknown rate");}
        catch(LlmProvider.Failure e){check(!e.retry&&!e.getMessage().contains("private"),"rate limit");}
        var entries=java.util.List.of(new CuratedCatalog.Entry("a","ok","catalog_free"),
            new CuratedCatalog.Entry("b","ok","catalog_free"),new CuratedCatalog.Entry("c","ok","catalog_free"));
        java.util.List<String> sent=new java.util.ArrayList<>();
        LlmProvider p=new LlmProvider("a","b") {
            @Override String post(JSONObject body,int timeout)throws Exception {
                String id=body.getString("model");sent.add(id);
                if(!id.equals("c"))return decode(502,"<html>Bad gateway</html>",id);
                return "ok";
            }
        };
        check("ok".equals(p.request(entries,"Brumo","","test")),"third model");
        check(sent.equals(java.util.List.of("a","b","c")),"fallback order");
        check(p.candidates(entries,"Brumo").equals(java.util.List.of("c")),"temporary cooldown");
        JSONObject chapter = Dungeon.procedural(42L,1).toJson();
        String valid = LlmProvider.dungeonJson("~~~"+chapter+"~~~");
        check(new JSONObject(valid).getJSONArray("rooms").length()==10,"ten rooms");
        LlmProvider gm=new LlmProvider("a","b") {
            @Override String post(JSONObject body,int timeout)throws Exception {
                return body.getString("model").equals("b")?"{}":valid;
            }
        };
        check(gm.request(entries,"Gamemaster","","",true).contains("rooms"),"bad dungeon retries");
        for(String invalid:new String[]{"", "{}", "{bad}", "{\"rooms\":[{}]}"}) {
            try {LlmProvider.dungeonJson(invalid);throw new AssertionError("invalid dungeon accepted");}
            catch(LlmProvider.Failure expected){check(expected.retry,"dungeon retry");}
        }
        check(p.statusText().contains("Brumo via c")||!p.isConfigured(),"actual route");
    }
    public static void main(String[] args) throws Exception {
        inferenceTests();
        JSONObject detail=new JSONObject().put("id","a").put("availability","ok").put("curated",true)
            .put("eligible_for_tier",true).put("verified_capabilities",new JSONArray().put("chat"));
        JSONObject root=new JSONObject().put("tier","app").put("curated",true)
            .put("verified_free_models",new JSONArray().put("a")).put("models",new JSONArray().put("a"))
            .put("model_details",new JSONArray().put(detail));
        check(CuratedCatalog.parse(root.toString()).size()==1,"verified");
        JSONObject profile=new JSONObject().put("schema",1).put("source","self_report")
            .put("tasks",new JSONArray().put("storytelling").put("structured_json"));
        detail.put("capabilities",new JSONArray().put("chat").put("reasoning"));
        check(CuratedCatalog.parse(root.toString()).get(0).reasoning,"live reasoning flag");
        detail.put("active",false);
        try{CuratedCatalog.parse(root.toString());throw new AssertionError("inactive");}
        catch(java.io.IOException expected){}
        detail.put("active",true);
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
