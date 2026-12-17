package me.ailinux.adventure;

import org.json.JSONObject;

public class CampLoadoutTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        GameState g=new GameState(10);
        g.gold=1000;
        g.camp.openCamp("Ash",3);
        g.camp.experience=8;
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=true;
        g.inventory.add("Skill Scroll: Fireball");
        g.inventory.add("Skill Scroll: Ice Lance");
        g.inventory.add("Skill Scroll: Poison Arrow");
        g.learnAllScrolls();
        check(g.equipped("feuerball")&&g.equipped("eislanze")&&!g.equipped("giftpfeil"),"cap");
        check(g.owner("eislanze").equals("Brumo"),"spread");
        g.researchScroll("attack");
        int paid=g.gold;
        String id=g.project;
        g.researchScroll("heal");
        check(g.gold==paid&&id.equals(g.project)&&g.camp.experience==6,"pay once");
        g.discuss();g.smartHeal();
        check(g.roomsLeft==8&&!g.skills.contains(id),"no idle progress, campfire 8 rooms");
        for(int i=1;i<=7;i++)ResearchTest.clearRoom(g);
        g=SaveTransfer.parse(SaveTransfer.export(g));
        check(g.roomsLeft==1&&!g.skills.contains(id)&&g.project.equals(id),"still locked");
        ResearchTest.clearRoom(g);
        check(g.roomsLeft==0&&g.skills.contains(id)&&!g.equipped(id),"reserve at eight");
        g.enemyHp=0;g.extraEnemies.clear();g.lootClaimed=true;
        g.assignSkill(1,id,"Brumo");
        check(g.owner(id).equals("Brumo")&&!g.equipped("eislanze"),"replace");
        g.assignSkill(2,id,"You");
        check(g.slots[2]==null,"wrong category");
        g.encounter="combat";g.enemyHp=g.enemyMaxHp=100;g.enemyNeutral=false;
        g.assignSkill(1,"eislanze","You");
        check(g.owner(id).equals("Brumo"),"no swapping midfight");
        check(g.skillRejection("eislanze").contains("reserve"),"manual block");
        g.brumoDown=1;check(g.skillRejection(id).contains("Brumo"),"bearer down");
        g.brumoDown=0;
        g=SaveTransfer.parse(SaveTransfer.export(g));
        check(g.owner(id).equals("Brumo")&&g.skillRejection(id)==null,"assignment restored");
        g.inventory.clear();g.skillCooldowns.put("feuerball",5);
        check(g.smartAttack().contains(g.effect(id).name),"smart equipped only");
        JSONObject old=new JSONObject(g.toJson());old.remove("slots");
        GameState migrated=GameState.fromJsonStrict(old.toString());
        check(migrated.skills.size()==g.skills.size()&&migrated.slots[0]!=null&&migrated.slots[1]!=null,"migration");
        System.out.println("CampLoadoutTest OK");
    }
}
