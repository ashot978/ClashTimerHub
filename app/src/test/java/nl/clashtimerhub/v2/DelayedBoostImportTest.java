package nl.clashtimerhub.v2;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class DelayedBoostImportTest {
 private static final long T=1000000000L;
 private static final SharedPreferences EMPTY=(SharedPreferences)Proxy.newProxyInstance(
  SharedPreferences.class.getClassLoader(),new Class<?>[]{SharedPreferences.class},
  (obj,method,args)->{
   if("getString".equals(method.getName()))return args[1];
   throw new AssertionError(method.getName());
  });

 @Test public void expiredBetweenExportAndPasteStillCreditsExactlyExportedSeconds()throws Exception{
  JSONObject export=new JSONObject().put("boosts",new JSONObject()
   .put("builder_boost",20).put("lab_boost",20).put("pet_boost",20)
   .put("builder_consumable",20).put("lab_consumable",20));
  long paste=T+30000L;
  for(String json:new String[]{BuilderPotionTracker.mergedFromExport(EMPTY,export,"A",T,paste),
    ResearchPotionTracker.mergedFromExport(EMPTY,export,"A",T,paste),
    PetPotionTracker.mergedFromExport(EMPTY,export,"A",T,paste)}){
   JSONObject period=new JSONObject(json).getJSONObject("A").getJSONArray("periods").getJSONObject(0);
   assertEquals(T,period.getLong("start"));
   assertEquals(T+20000L,period.getLong("end"));
  }
  JSONObject snacks=new JSONObject(MagicSnackTracker.mergedFromExport(EMPTY,export,"A",T,paste)).getJSONObject("A");
  assertEquals(T+20000L,snacks.getLong("builderEnd"));
  assertEquals(T+20000L,snacks.getLong("labEnd"));
 }
 @Test public void towerTraceKeepsClipboardAndImportTimesSeparateFromExportDeadline()throws Exception{
  JSONObject export=new JSONObject().put("boosts",new JSONObject()
   .put("clocktower_boost",0).put("clocktower_cooldown",78));
  long copy=T+44_000L,paste=T+49_000L;
  JSONObject row=new JSONObject(ClockTowerTracker.mergedFromExport(EMPTY,export,"A",T,copy,paste)).getJSONObject("A");
  assertEquals(T, row.getLong("observedAt"));
  assertEquals(copy,row.getLong("copiedAt"));
  assertEquals(paste,row.getLong("importedAt"));
  assertEquals(78_000L,row.getLong("rawCooldownMs"));
  // Clipboard age is diagnostic, not a fictional addition to the export deadline.
  assertEquals(T+78_000L,row.getLong("cooldownEnd"));
 }
 @Test public void towerExportSeparatesRemainingBoostAndFreeUse()throws Exception{
  JSONObject export=new JSONObject().put("boosts",new JSONObject()
   .put("clocktower_boost",533).put("clocktower_cooldown",79733));
  JSONObject map=new JSONObject(ClockTowerTracker.mergedFromExport(EMPTY,export,"A",T));
  ClockTowerForecast.State state=ClockTowerTracker.decode(map.getJSONObject("A"));
  assertEquals(T+533000L,ClockTowerForecast.displayDeadline(state,T+1000L,T));
  assertEquals(T+79733000L,ClockTowerForecast.nextKnownReady(state));
  assertEquals(T+52000L,ClockTowerForecast.upgradeFinish(state,T,T+520000L));
  assertFalse(map.has("B"));
 }
}

