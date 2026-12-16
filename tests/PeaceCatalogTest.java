package me.ailinux.adventure;
import java.util.List;

public class PeaceCatalogTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        GameState g = new GameState(1612L);
        g.roomKind="boss";
        g.enemyDisplayName=g.bossName="Bitter Queen";
        int gold=g.gold;
        g.claimLoot();
        check(g.kills==0 && !g.lootClaimed && g.gold==gold);
        for(int i=0;i<50 && !g.enemyNeutral;i++) check(g.negotiate().contains("Bitter Queen"));
        check(g.enemyNeutral && !g.fighting() && g.camp.campOpen && !g.camp.visitors.isEmpty());
        g=GameState.fromJson(g.toJson());
        g.negotiate();
        g.claimLoot();
        check(g.kills==0 && g.camp.feastCount==1 && g.camp.campOpen);
        g.gold=2000;
        for(int i=0;i<5;i++){check(g.canHireCompanion()); g.hireCompanion();}
        check(!g.canHireCompanion() && g.partySize()==5 && g.companions.size()==5);
        var entries=List.of(new CuratedCatalog.Entry("a","ok","catalog_free"),
            new CuratedCatalog.Entry("b","ok","catalog_free"),
            new CuratedCatalog.Entry("dead","error","catalog_free"));
        var client=new LlmProvider("b","dead");
        check(client.candidates(entries,"Gamemaster").equals(List.of("b","a")));
        check(client.candidates(List.of(),"Dialog").isEmpty());
        System.out.println("PeaceCatalogTest OK");
    }
}
