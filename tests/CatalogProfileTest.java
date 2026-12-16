package me.ailinux.adventure;
import java.util.*;
public class CatalogProfileTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 static String detail(String id,String profile){
  return "{\"id\":\""+id+"\",\"availability\":\"ok\",\"curated\":true,"
   +"\"verified_capabilities\":[\"chat\"]"+profile+"}";
 }
 static String profile(double score,String status,long latency){
  return ",\"profile\":{\"profile_version\":1,\"roles\":{\"dialogue_fast\":{"
   +"\"score\":"+score+",\"status\":\""+status+"\",\"latency_ms_p50\":"+latency+"}}}";
 }
 public static void main(String[] args)throws Exception{
  // Old payload without profile: name heuristic fallback still works.
  String old="{\"tier\":\"app\",\"curated\":true,\"models\":[\"flash\",\"large\"],"
   +"\"model_details\":["+detail("flash","")+","+detail("large","")+"]}";
  List<CuratedCatalog.Entry> entries=CuratedCatalog.parse(old);
  check(CuratedCatalog.select(entries,"Dialog",true).get(0).id.equals("flash"),"fallback heuristic");
  check(CuratedCatalog.replacementFor("flash",entries)==null,"stored kept");
  check(CuratedCatalog.replacementFor("gone",entries)!=null,"non-curated switches");

  // Profile score beats model name: "large" measured fast wins Dialog.
  String withProfile="{\"tier\":\"app\",\"curated\":true,\"models\":[\"flash\",\"large\"],"
   +"\"model_details\":["
   +detail("flash",profile(0.20,"not_recommended",3000))+","
   +detail("large",profile(0.95,"recommended",600))+"]}";
  entries=CuratedCatalog.parse(withProfile);
  check(CuratedCatalog.select(entries,"Dialog",true).get(0).id.equals("large"),"profile beats name");
  check(entries.get(1).label("Dialog").contains("recommended"),"label marks recommendation");
  // Clearly unsuitable stored model switches to recommended one.
  check("large".equals(CuratedCatalog.replacementFor("flash",entries)),"unsuitable switches");
  check(CuratedCatalog.replacementFor("large",entries)==null,"recommended kept");

  // Offline/garbage payloads throw instead of clearing the selection;
  // MainActivity catches and keeps stored model + offline fallback.
  boolean threw=false;
  try{CuratedCatalog.parse("not json");}catch(Exception e){threw=true;}
  check(threw,"garbage throws");
  System.out.println("CatalogProfileTest PASS");
 }
}
