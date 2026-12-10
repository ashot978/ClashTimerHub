package nl.clashtimerhub.v2;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.Collections;

/** Single account-scoped source for Builder Base upgrades and readiness alarms. */
final class BuilderBaseTimers {
 private BuilderBaseTimers(){}
 static boolean isUpgrade(String cat){
  return CategoryNotificationSettings.BB_BUILDERS.equals(cat)||CategoryNotificationSettings.BB_RESEARCH.equals(cat);
 }
 static boolean isReminder(String cat){
  return CategoryNotificationSettings.HOME_HELPERS.equals(cat)||CategoryNotificationSettings.CLOCK_TOWER.equals(cat)||CategoryNotificationSettings.GEM_MINE.equals(cat);
 }
 static boolean preserveMissing(JSONObject export,JSONObject row){
  if(!isUpgrade(row.optString("category")))return false;
  String key=row.optString("syncKey","");
  int slash=key.indexOf('/');
  return slash>0&&!export.has(key.substring(0,slash));
 }
 static String categoryLabel(String cat,boolean en){
  if(CategoryNotificationSettings.HOME_BUILDERS.equals(cat)||CategoryNotificationSettings.BB_BUILDERS.equals(cat))return en?"Builders":"Bouwers";
  if(CategoryNotificationSettings.HOME_RESEARCH.equals(cat)||CategoryNotificationSettings.BB_RESEARCH.equals(cat))return en?"Research":"Onderzoek";
  if(CategoryNotificationSettings.HOME_PETS.equals(cat))return "Pets";
  if(CategoryNotificationSettings.HOME_HELPERS.equals(cat))return "Helpers";
  if(CategoryNotificationSettings.CLOCK_TOWER.equals(cat))return "Clock Tower";
  if(CategoryNotificationSettings.GEM_MINE.equals(cat))return "Gem Mine";
  return cat;
 }
 static long finish(Context ctx,JSONObject row){
  long original=row.optLong("finish",0L),at=row.optLong("exportedAt",0L);
  if(at<=0||original<=at)return original;
  ClockTowerForecast.State state=ClockTowerTracker.load(AppData.prefs(ctx),row.optString("account"));
  // Forecast remaining exported workload against the single observed 10x timeline.
  // Live exports must confirm whether timer is unaccelerated work or wall time.
  // Until then use the game's exported finish unchanged rather than double-speed it.
  return original;
 }
 static long clockReady(Context ctx,String account){
  return ClockTowerForecast.nextKnownReady(ClockTowerTracker.load(AppData.prefs(ctx),account));
 }
 static long gemReady(Context ctx,String account){
  GemMineForecast.Result result=GemMineTracker.estimate(ctx,account,System.currentTimeMillis());
  return result==null?ClockTowerForecast.UNKNOWN:result.fullAt;
 }
 private static void reminder(JSONArray out,String ac,String cat,String id,String name,long at)throws JSONException{
  if(at<=0||at==Long.MAX_VALUE)return;
  out.put(new JSONObject().put("account",ac).put("category",cat).put("id",id)
   .put("name",name).put("finish",at));
 }
 /** Deterministic rows derived from observations, not added to persisted upgrade data. */
 static JSONArray alarmRows(Context ctx,SharedPreferences prefs)throws JSONException{
  JSONArray rows=new JSONArray(prefs.getString("upgrades","[]"));
  JSONArray names=new JSONArray(prefs.getString("accounts","[]"));
  boolean en=I18n.english(ctx);
  for(int i=0;i<names.length();i++){
   String ac=names.optString(i);
   HelperTracker.Snapshot helpers=HelperTracker.forAccount(ctx,ac);
   if(helpers!=null)for(HelperTracker.Helper helper:helpers.items)
    reminder(rows,ac,CategoryNotificationSettings.HOME_HELPERS,"helper-"+helper.id,helper.name(en),helper.readyAt);
   reminder(rows,ac,CategoryNotificationSettings.CLOCK_TOWER,"clock-tower","Clock Tower",clockReady(ctx,ac));
   reminder(rows,ac,CategoryNotificationSettings.GEM_MINE,GemMineTracker.alarmId(ctx,ac),"Gem Mine",gemReady(ctx,ac));
  }
  return rows;
 }
}
