package me.ailinux.adventure;
import java.util.*;
public class EquipmentTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static List<String> all(GameState g){
  List<String> a=new ArrayList<>(g.items);
  for(String i:Arrays.asList(g.weaponItem,g.armorItem,g.amuletItem))if(!i.isEmpty())a.add(i);
  a.addAll(g.partyGear.values());Collections.sort(a);return a;
 }
 public static void main(String[] args)throws Exception{
  String[] sources={"normal","boss","shop","mystery"};
  int[][] expected={{550,280,120,40,10},{50,200,400,270,80},{350,350,220,70,10},{600,260,100,35,5}};
  for(int s=0;s<4;s++){int[] counts=new int[5];for(int i=0;i<1000;i++)counts[GameState.rarityIndex(sources[s],i)]++;check(Arrays.equals(counts,expected[s]),"rarity");}
  for(int seed=0;seed<100;seed++){
   GameState g=new GameState(seed);g.gold=10000;
   for(int i=0;i<3;i++)g.hireCompanion();
   check(g.partySize()==5&&g.gearDropCount(false)==4&&g.gearDropCount(true)==8,"party loot");
   int initial=all(g).size();
   for(int i=0;i<60;i++)g.addItem(g.rollItem(i%3==0));
   List<String> before=all(g);
   check(before.size()==initial+60&&g.partyGear.size()==12,"gear count");
   for(int i=0;i<30;i++){
    g.equipBest(new String[]{"Balanced","Offensive","Defensive"}[i%3]);
    check(before.equals(all(g)),"gear lost or duplicated");
   }
   GameState.EquipmentPreview preview=g.previewEquipment("Offensive");
   check(before.equals(all(g)),"preview mutated equipment");
   check(g.confirmEquipment(preview),"profile confirmation");
   GameState.SalePreview sale=g.previewSale();
   int gold=g.gold;
   check(before.equals(all(g)),"sale preview mutated gear");
   g.sellLoot();check(before.equals(all(g))&&gold==g.gold,"unconfirmed sale");
   g.gold++;check(!g.confirmSale(sale),"stale sale accepted");g.gold--;
   sale=g.previewSale();
   if(sale.count>0){
    List<String> protectedGear=new ArrayList<>();
    for(String profile:new String[]{"Balanced","Offensive","Defensive"}){
     GameState copy=GameState.fromJson(g.toJson());copy.equipBest(profile);
     protectedGear.addAll(copy.partyGear.values());
     protectedGear.addAll(Arrays.asList(copy.weaponItem,copy.armorItem,copy.amuletItem));
    }
    check(g.confirmSale(sale),"sale confirmation");
    check(g.gold==gold+sale.total&&all(g).size()==before.size()-sale.count,"sale conservation");
    check(!g.confirmSale(sale),"duplicate sale");
    check(all(g).containsAll(protectedGear),"protected equipment sold");
   }
   before=all(g);
   GameState restored=SaveTransfer.parse(SaveTransfer.export(g));
   check(before.equals(all(restored))&&g.equipmentProfile.equals(restored.equipmentProfile),"save gear");
  }
  System.out.println("Equipment PASS: 4000 rarity boundaries, 3000 profile changes, 100 full-party save restores");
 }
}
