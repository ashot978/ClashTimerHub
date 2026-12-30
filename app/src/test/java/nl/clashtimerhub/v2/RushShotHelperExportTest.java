package nl.clashtimerhub.v2;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Collections;
import static org.junit.Assert.*;

/** An anonymized replay of the exact 30 Dec export fields. */
public class RushShotHelperExportTest {
 private static final long T=1798629444000L;
 @Test public void activeShiftsAndCooldownAreIndependent() throws Exception {
  JSONObject export=new JSONObject("{\"helpers\":[{\"data\":93000000,\"lvl\":8,\"helper_cooldown\":82790},{\"data\":93000001,\"lvl\":12,\"helper_cooldown\":82790}]}");
  JSONObject squad=new JSONObject().put("category","Bouwers").put("finish",T+411749000L);
  JSONObject witch=new JSONObject().put("category","Laboratorium").put("finish",T+290642000L);
  JSONObject lava=new JSONObject().put("category","Laboratorium").put("finish",T+251087000L);
  QuickSyncImporter.attachHelper(squad,"Bouwers",new JSONObject().put("helper_timer",688).put("helper_recurrent",true),8,T);
  QuickSyncImporter.attachHelper(witch,"Laboratorium",new JSONObject().put("helper_timer",3599).put("helper_recurrent",true),12,T);
  QuickSyncImporter.attachHelper(lava,"Laboratorium",new JSONObject().put("extra",true),12,T);
  JSONArray items=HelperTracker.normalize(export,T,new JSONArray().put(squad).put(witch).put(lava));
  JSONObject builder=items.getJSONObject(0),lab=items.getJSONObject(1);
  assertEquals(T+688000L,builder.getLong("workingUntil"));
  assertEquals(T+3599000L,lab.getLong("workingUntil"));
  assertEquals(T+82790000L,builder.getLong("readyAt"));
  assertEquals(T+82790000L,lab.getLong("readyAt"));
  assertFalse(lava.has("helperUntil"));
  HelperTracker.Helper h=new HelperTracker.Helper(93000000,8,builder.getLong("readyAt"),builder.getLong("workingUntil"));
  assertTrue(h.status(T,true).startsWith("Active · 11m 28s"));
  assertTrue(h.status(T+688000L,true).startsWith("Cooldown"));
  assertEquals("Ready",h.status(h.availableAt(),true));
  assertEquals(T+82790000L,h.availableAt());
  assertForecast(squad,411749-688*8,true);
  assertForecast(witch,290642-3599*12,false);
 }
 private static void assertForecast(JSONObject row,long seconds,boolean builder){
  long end=MagicSnackTracker.integrate(T,row.optLong("finish")-T,0,0,builder,
   Collections.emptyList(),T,row.optLong("helperUntil"),row.optInt("helperLevel"));
  assertEquals(T+seconds*1000L,end);
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(end-1,end,end));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(end,end,end));
 }
 @Test public void workingHelperCannotBeReadyEarly(){
  HelperTracker.Helper h=new HelperTracker.Helper(93000001,12,T+1000L,T+5000L);
  assertEquals(T+5000L,h.availableAt());
  assertTrue(h.active(T+1000L));
 }
}
