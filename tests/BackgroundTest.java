package me.ailinux.adventure;
import org.json.*;
public class BackgroundTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(2L);
        g.camp.autopilot=true;g.roomKind="boss";
        check(g.backgroundStep().contains("boss")&&g.camp.autopilotActions==0,"boss");
        g.roomKind="combat";g.camp.autopilot=true;g.camp.autopilotBudget=1;
        g.backgroundStep();
        check(!g.camp.autopilot&&g.camp.autopilotActions==1,"one action");
        g=SaveTransfer.parse(SaveTransfer.export(g));
        check(!g.camp.autopilot,"persist");
        g.camp.autopilot=true;g.finished=true;
        check(g.backgroundStep().contains("finished"),"death");
        // P1 regression: boss room, not fighting, unresolved -> hard stop
        // before any resolution (negotiate/pay/leave), journal-visible.
        g=new GameState(3L);
        g.camp.autopilot=true;g.roomKind="boss";g.encounter="combat";
        g.enemyHp=50;g.enemyMaxHp=50;g.enemyNeutral=false;g.encounterResolved=false;
        g.bossName="The Hollow Warden";g.currentRoomTitle="Boss Room";
        int goldBefore=g.gold;
        String stop=g.backgroundStep();
        check(stop.contains("stopped at boss")&&stop.contains("The Hollow Warden"),"boss stop msg: "+stop);
        check(!g.camp.autopilot&&g.camp.autopilotStoppedAtBoss,"boss stop state");
        check(g.camp.autopilotActions==0&&g.enemyHp==50&&!g.enemyNeutral
            &&g.gold==goldBefore,"no boss resolution");
        check(g.log.stream().anyMatch(l->l.contains("stopped at boss")),"boss journal entry");
        g.camp.autopilot=true;g.enemyNeutral=true;
        check(!"stop:boss".equals(g.camp.autopilotDecision(false,false,true,false,100,true,false)),"resolved boss passes");
        CampWorld c=new CampWorld();c.autopilotTickSeconds=30;
        check(c.tryConsumeAutopilotAction(1_000_000L),"first action");
        check(!c.tryConsumeAutopilotAction(1_001_000L),"no burst 1s later");
        c.autopilotPolicy="balanced";
        check(!c.tryConsumeAutopilotAction(1_029_000L),"policy change no burst");
        check(c.tryConsumeAutopilotAction(1_030_000L),"next tick allowed");
        GameState j=new GameState(4L);
        j.recordJournal("Mira: x Dialogue ended.",Journal.STORY);
        j.recordJournal("Mira: x Dialogue ended.",Journal.STORY);
        check(j.log.stream().filter(l->l.endsWith("Dialogue ended.")).count()==1,"journal dedup");
        System.out.println("BackgroundTest OK");
    }
}
