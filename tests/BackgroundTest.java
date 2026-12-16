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
        System.out.println("BackgroundTest OK");
    }
}
