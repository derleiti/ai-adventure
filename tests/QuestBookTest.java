package me.ailinux.adventure;
import org.json.*;
public class QuestBookTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        // Starter board: 3 deterministic quests, guaranteed money+gear, no expiry
        QuestBook b=QuestBook.starter();
        check(b.quests.size()==3,"starter 3");
        for(QuestBook.Quest q:b.quests)
            check(q.rewardGold>0&&q.gearSlot!=null&&"offered".equals(q.state),"guaranteed reward "+q.id);
        check(b.text().contains("0/10 active")&&b.text().contains("0/3 pinned"),"slots/pins text");

        // Accept + progress only via state-machine events
        check(b.accept("starter_kills")==null,"accept kills");
        check(b.accept("starter_kills")!=null,"double accept rejected");
        check(b.onEvent("dialogue",99).isEmpty(),"dialogue is not an event");
        check(b.find("starter_kills").progress==0,"no dialogue progress");
        check(b.onEvent("kill",4).isEmpty(),"4/5 not ready");
        check(b.claim("starter_kills")==null,"claim before ready rejected");
        check(b.onEvent("kill",1).size()==1,"5/5 ready");
        check("ready".equals(b.find("starter_kills").state),"ready state");
        QuestBook.Quest claimed=b.claim("starter_kills");
        check(claimed!=null&&claimed.rewardGold==80,"claim pays data once");
        check(b.claim("starter_kills")==null,"second claim rejected");

        // LLM claim never completes or pays
        GameState g=new GameState(4242L);
        g.enemyHp=0;g.extraEnemies.clear();g.encounterResolved=true;
        int goldBefore=g.gold;
        check(g.acceptQuest("starter_rooms").contains("accepted"),"game accept");
        String rejected=g.llmQuestClaim("starter_rooms");
        check(rejected.contains("rejected")&&g.gold==goldBefore,"llm claim rejected, no gold");
        check("active".equals(g.questBook.find("starter_rooms").state),"still active");

        // Room events drive reach quest; claim pays gold + gear exactly once
        for(int i=0;i<10;i++)g.questEvent("room",1);
        check("ready".equals(g.questBook.find("starter_rooms").state),"rooms ready");
        int itemsBefore=g.items.size();
        String paid=g.claimQuest("starter_rooms");
        check(paid.contains("+120 gold")&&g.gold==goldBefore+120,"gold paid: "+paid);
        check(g.items.size()>=itemsBefore,"gear granted or equipped: "+paid);
        check(g.claimQuest("starter_rooms").contains("not ready"),"no double pay");
        check(g.gold==goldBefore+120,"gold unchanged after double claim");

        // Pins cap 3, active cap 10 (validator/load enforcement)
        QuestBook many=new QuestBook();
        JSONArray arr=new JSONArray();
        for(int i=0;i<14;i++){
            JSONObject q=new JSONObject().put("id","q_"+i).put("type","kill")
                .put("title","Quest "+i).put("giver","Camp board")
                .put("state","active").put("progress",0).put("target",3)
                .put("pinned",true).put("rewardGold",10).put("gearSlot","weapon")
                .put("expiresAfterRuns",1);
            arr.put(q);
        }
        QuestBook loaded=QuestBook.fromJson(new JSONObject()
            .put("schema",1).put("quests",arr));
        check(loaded.activeCount()==10,"active cap 10: "+loaded.activeCount());
        check(loaded.pinCount()<=3,"pin cap 3: "+loaded.pinCount());
        check(!loaded.recovered.isEmpty(),"cap repairs named");

        // Schema validator negative tests
        check(!QuestBook.validQuest(new JSONObject().put("id","Bad Id!")),"bad id");
        check(!QuestBook.validQuest(new JSONObject()
            .put("id","ok_id").put("type","fly").put("state","active")
            .put("gearSlot","weapon").put("target",1).put("progress",0)
            .put("rewardGold",1).put("title","X")),"bad type");
        check(!QuestBook.validQuest(new JSONObject()
            .put("id","ok_id").put("type","kill").put("state","active")
            .put("gearSlot","weapon").put("target",0).put("progress",0)
            .put("rewardGold",1).put("title","X")),"target 0");
        check(!QuestBook.validResearch("skill","attack",99),"research rooms cap");
        check(!QuestBook.validResearch("magic","attack",5),"research kind");
        check(QuestBook.validResearch("skill","attack",8),"research ok");
        check(QuestBook.validResearch("skill","",0),"research idle ok");

        // Malformed entries dropped, run survives
        QuestBook messy=QuestBook.fromJson(new JSONObject().put("quests",
            new JSONArray().put(new JSONObject().put("id","broken"))
                .put("nonsense")));
        check(messy.quests.size()==3,"starter restored after garbage");
        check(!messy.recovered.isEmpty(),"garbage named");

        // Save migration: old save without questBook gets starter board
        GameState old=new GameState(777L);
        JSONObject save=new JSONObject(old.toJson());
        save.remove("questBook");
        GameState migrated=GameState.fromJsonStrict(save.toString());
        check(migrated.questBook.quests.size()==3,"migration starter board");
        check(migrated.log.toString().contains("Quest book added"),"migration journal");

        // Roundtrip keeps progress/pins/state
        GameState rt=new GameState(888L);
        rt.enemyHp=0;rt.extraEnemies.clear();rt.encounterResolved=true;
        rt.acceptQuest("starter_loot");rt.pinQuest("starter_loot");
        rt.questEvent("loot",2);
        GameState rt2=GameState.fromJsonStrict(rt.toJson());
        QuestBook.Quest q=rt2.questBook.find("starter_loot");
        check(q!=null&&q.progress==2&&q.pinned&&"active".equals(q.state),
            "roundtrip progress/pin/state");
        System.out.println("QuestBookTest PASS");
    }
}
