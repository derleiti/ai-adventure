package me.ailinux.adventure;
import org.json.*;
public class ResearchTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void clearRoom(GameState g){
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=true;g.encounterResolved=true;
        g.nextRoom();
    }
    static void finish(GameState g){
        int start=g.roomsCompleted;
        for(int i=0;i<12&&g.roomsLeft>0;i++)clearRoom(g);
        check(g.roomsCompleted-start==8,"campfire bonus: eight rooms");
        check(g.roomsLeft==0,"ten rooms");
        g.enemyHp=0;g.extraEnemies.clear();g.encounterResolved=true;
        g.camp.campOpen=true;
    }
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(55L);
        g.gold=1000; g.camp.openCamp("Ash",3);g.camp.experience=8;
        check(g.researchScroll().contains("quiet"),"fight gate");
        g.enemyHp=0;g.encounterResolved=true;
        for(String k:new String[]{"attack","heal","defense","attack"})
        {
            check(g.researchScroll(k).contains("8 rooms"),k);
            finish(g);
        }
        check(g.effect("gen_4").tier>g.effect("gen_1").tier,"branch");
        g=GameState.fromJson(g.toJson());
        g.encounter="combat";g.enemyNeutral=false;g.enemyHp=100;g.encounterResolved=false;g.playerHp=5;g.playerMana=20;
        check(g.skillsText().contains("Hearthlight"),"saved");
        g.inventory.clear();g.companionMana=0;
        check(g.smartHeal().contains("Hearthlight")&&g.playerHp>5,"smart heal");
        Effect e=g.registry.forge("Cold star","Winter","attack","ice","scroll",4,1,"angriff");
        g.inventory.add("Combat Scroll: "+e.name);
        g=GameState.fromJson(g.toJson());
        check(g.useCombatScroll(e.name).contains("Cold star"),"scroll");
        check(!g.useCombatScroll(e.name).contains("Cold star"),"single use");
        // Issue #15: board of 10, policy bias, always available
        GameState b=new GameState(77L); b.gold=2000; b.camp.experience=10;
        b.enemyHp=0; b.encounterResolved=true; b.camp.campOpen=false;
        check(b.researchBoard().size()==10,"board 10");
        check(b.researchReady(),"research always available without campfire");
        b.camp.setPolicy("element","fire"); b.camp.setPolicy("forge","attack");
        long fire=b.researchBoard().stream().filter(c->c[7].equals("fire")).count();
        check(fire>=5,"element policy biases board: "+fire);
        String started=b.startResearchProject(8);
        check(started.contains("camp"),"camp project starts: "+started);
        GameState b2=GameState.fromJson(b.toJson());
        check(b2.camp.elementPolicy.equals("fire")&&b2.projectKind.equals("camp"),
            "policy+project saved");
        for(int i=0;i<12&&b.roomsLeft>0;i++)clearRoom(b);
        check(b.roomsLeft==0&&b.camp.experience>=11,"camp project completes with XP");
        // Issue #16: node names/effects, dead nodes wired
        for(String n:CampWorld.SKILL_NODES)
            check(CampWorld.nodeText(n).contains("-")||CampWorld.nodeText(n).contains("—"),"node text "+n);
        GameState d=new GameState(88L); d.camp.skillNodes.add("demon_pact");
        d.demonCharge=0; d.chargeDemon(10);
        check(d.demonCharge==15,"demon pact wired");
        check(GameState.itemText("Sigil|amulet|rare|3|Vampir|20").contains("mana focus"),
            "amulet truth text");
        // Card truth: board values are delivered exactly.
        for(int idx:new int[]{0,3,6}){
            GameState c=new GameState(100L+idx); c.gold=2000; c.camp.experience=10;
            c.enemyHp=0;c.encounterResolved=true;c.camp.campOpen=true;
            String[] card=c.researchBoard().get(idx);
            int power=Integer.parseInt(card[8]);
            c.startResearchProject(idx);
            check(c.projectElement.equals(card[7])&&c.projectRarity.equals(card[4])
                &&c.projectPower==power,"card stored "+idx);
            GameState c2=GameState.fromJson(c.toJson());
            check(c2.projectElement.equals(card[7])&&c2.projectPower==power
                &&c2.projectKind.equals(card[0]),"card save roundtrip "+idx);
            c=c2;
            for(int i=0;i<12&&c.roomsLeft>0;i++)clearRoom(c);
            check(c.roomsLeft==0,"card completes "+idx);
            if(idx==0){
                Effect delivered=null;
                for(String id:c.skills)if(id.startsWith("gen_"))delivered=c.effect(id);
                check(delivered!=null&&delivered.element.equals(card[7])
                    &&delivered.low==power,"skill card exact: "+delivered.element
                    +" "+delivered.low+" vs "+card[7]+" "+power);
            } else if(idx==3){
                String scroll=null;
                for(String it:c.inventory)if(it.startsWith("Combat Scroll: "))scroll=it.substring(15);
                Effect spec=scroll==null?null:c.effect(c.registry.scrolls.get(scroll));
                check(spec!=null&&spec.element.equals(card[7])&&spec.low==power,
                    "scroll card exact: "+scroll);
            } else {
                boolean found=false;
                java.util.List<String> all=new java.util.ArrayList<>(c.items);
                all.add(c.weaponItem);all.add(c.armorItem);all.add(c.amuletItem);
                all.addAll(c.partyGear.values());
                for(String it:all){ if(it==null||it.isEmpty())continue;
                    String[] f=it.split("\\|",-1);
                    if(f.length>=6&&f[2].equals(card[4])
                        &&Integer.parseInt(f[3])==power
                        &&f[4].equals("Resist"+Character.toUpperCase(card[7].charAt(0))
                            +card[7].substring(1)))found=true;
                }
                check(found,"item card exact rarity/power/element card="+java.util.Arrays.toString(card)+" items="+c.items);
            }
        }
        // Boss Hunter +3 is in the combat message number.
        GameState bh=new GameState(123L);
        bh.camp.skillNodes.add("boss_hunter");
        bh.roomKind="boss";bh.enemyHp=500;bh.enemyMaxHp=500;bh.encounter="combat";
        bh.enemyNeutral=false;bh.encounterResolved=false;
        int before=bh.enemyHp;
        String msg="";
        for(int i=0;i<20&&!msg.contains("hit for");i++){before=bh.enemyHp;msg=bh.playerAttack();}
        check(msg.contains("Boss Hunter"),"boss hunter note: "+msg);
        check(before-bh.enemyHp>=5,"boss hunter damage applied");
        System.out.println("ResearchTest OK");
    }
}
