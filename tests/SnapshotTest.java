package me.ailinux.adventure;
import java.nio.file.*;
import java.util.Random;
import org.json.JSONObject;
public class SnapshotTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{
  RunRandom r=new RunRandom(77); Random baseline=new Random(77);
  for(int i=0;i<10000;i++)check(r.nextInt(97)==baseline.nextInt(97),"rng parity");
  GameState g=new GameState(42);g.applyProceduralDungeon();
  for(int i=0;i<37;i++)g.rollD20();
  JSONObject data=new JSONObject(SaveTransfer.export(g)).put("pendingLine","For Brumo").put("prefetch",g.dungeon.toJson());
  GameState h=SaveTransfer.parse(data.toString());
  for(int i=0;i<1000;i++)check(g.rollD20()==h.rollD20(),"rng resume");
  check(h.dungeon!=null,"dungeon missing");
  Path dir=Files.createTempDirectory("adventure-snapshot-test");
  SnapshotStore store=new SnapshotStore(dir.toFile());
  store.save(data);store.save(data);check(store.list().size()==1,"duplicate snapshot");
  h.gold=123;store.save(new JSONObject(SaveTransfer.export(h)));
  check(store.list().size()==2,"history lost");
  check(SaveTransfer.parse(store.latest().toString()).gold==123,"latest wrong");
  Files.write(store.list().get(0).toPath(),new byte[]{1,2,3});
  check(store.latest().getString("pendingLine").equals("For Brumo"),"corrupt recovery");
  check(store.list().size()==2,"corrupt history removed");
  for(String bad:new String[]{"{}","not json","{\"format\":\"other\",\"schema\":1}"}){
   boolean rejected=false;try{SaveTransfer.parse(bad);}catch(Exception e){rejected=true;}
   check(rejected,"bad import accepted");
  }
  java.util.List<CuratedCatalog.Entry> catalog=CuratedCatalog.parse("{\"tier\":\"app\",\"curated\":true,\"models\":[\"a\",\"a\",\"b\"],\"verified_free_models\":[\"a\",\"flash\",\"large\",\"image\"],\"model_details\":[{\"id\":\"a\",\"eligible_for_tier\":true,\"availability\":\"ok\",\"curated\":true,\"verified_capabilities\":[\"chat\"]},{\"id\":\"b\",\"eligible_for_tier\":false}]}");
  check(catalog.size()==1 && catalog.get(0).id.equals("a"),"catalog filtering");
  boolean denied=false;
  try { CuratedCatalog.parse("{\"tier\":\"admin\",\"curated\":true,\"models\":[\"a\"]}"); } catch(Exception e) { denied=true; }
  check(denied,"non curated catalog accepted");
  java.util.List<CuratedCatalog.Entry> models=CuratedCatalog.parse("{\"tier\":\"app\",\"curated\":true,\"models\":[\"flash\",\"large\",\"paid\",\"image\",\"unknown\"],\"verified_free_models\":[\"a\",\"flash\",\"large\",\"image\"],\"model_details\":[{\"id\":\"flash\",\"eligible_for_tier\":true,\"availability\":\"ok\",\"curated\":true,\"verified_capabilities\":[\"chat\"]},{\"id\":\"large\",\"eligible_for_tier\":true,\"availability\":\"ok\",\"curated\":true,\"verified_capabilities\":[\"chat\"]},{\"id\":\"paid\",\"eligible_for_tier\":true,\"availability\":\"ok\",\"curated\":true,\"verified_capabilities\":[\"chat\"]},{\"id\":\"image\",\"eligible_for_tier\":true,\"availability\":\"ok\",\"capabilities\":[\"image\"],\"verified_capabilities\":[\"vision\"]}]}");
  check(models.size()==2,"paid/nonchat model accepted");
  check(CuratedCatalog.select(models,"Dialog",true).size()==2,"curated filter");
  check(CuratedCatalog.select(models,"Dialog",true).get(0).id.equals("flash"),"dialog role");
  check(CuratedCatalog.select(models,"Gamemaster",true).get(0).id.equals("large"),"GM role");
  check(models.get(0).toString().contains("verified free"),"curated label");
  System.out.println("Snapshot checks PASS: RNG parity, exact resume, dungeon, dedup, corruption recovery, invalid imports");
 }
}
