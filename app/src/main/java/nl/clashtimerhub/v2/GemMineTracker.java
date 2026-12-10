package nl.clashtimerhub.v2;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.ArrayList;

/** Account-scoped collection anchor and observed level/upgrade history in local JSON. */
final class GemMineTracker {
 static final String KEY="gemMineCycles";
 private GemMineTracker(){}
 private static JSONObject accountState(SharedPreferences prefs,String account)throws JSONException{
  return new JSONObject(prefs.getString(KEY,"{}")).optJSONObject(account);
 }
 static JSONObject latest(SharedPreferences prefs,String account){
  try{
   JSONObject all=new JSONObject(prefs.getString(BuilderBaseSyncState.KEY,"{}"));
   return all.optJSONObject(account);
  }catch(Exception e){return null;}
 }
 static int level(SharedPreferences prefs,String account){
  JSONObject snapshot=latest(prefs,account),mine=snapshot==null?null:snapshot.optJSONObject("gemMine");
  return mine==null?-1:mine.optInt("reportedLevel",-1);
 }
 static GemMineForecast.Observation observation(JSONObject snapshot){
  if(snapshot==null)return null;
  JSONObject mine=snapshot.optJSONObject("gemMine");
  if(mine==null)return null;
  int lvl=mine.optInt("reportedLevel",-1);
  long at=snapshot.optLong("exportedAt",-1L),remaining=mine.optLong("upgradeRemainingSeconds",0L);
  if(!GemMineForecast.valid(lvl)||at<=0||remaining<0||remaining>30L*86400L)return null;
  return new GemMineForecast.Observation(at,lvl,remaining==0?0L:at+remaining*1000L);
 }
 private static JSONObject encode(GemMineForecast.Observation o)throws JSONException{
  return new JSONObject().put("at",o.at).put("level",o.level).put("upgradeEnd",o.upgradeEnd);
 }
 private static GemMineForecast.Observation decode(JSONObject o){
  if(o==null)return null;
  try{return new GemMineForecast.Observation(o.optLong("at",-1L),o.optInt("level",-1),o.optLong("upgradeEnd",-1L));}
  catch(IllegalArgumentException e){return null;}
 }
 static GemMineForecast.Result estimate(Context ctx,String account,long now){
  SharedPreferences prefs=AppData.prefs(ctx);
  try{
   JSONObject cycle=accountState(prefs,account);
   if(cycle==null)return null;
   long collected=cycle.optLong("collectedAt",-1L);
   JSONArray values=cycle.optJSONArray("observations");
   ArrayList<GemMineForecast.Observation> obs=new ArrayList<>();
   if(values!=null)for(int i=0;i<values.length();i++){
    GemMineForecast.Observation o=decode(values.optJSONObject(i));if(o!=null)obs.add(o);
   }
   return GemMineForecast.calculate(collected,obs,ClockTowerTracker.load(prefs,account).intervals,now);
  }catch(Exception e){return null;}
 }
 /** Called ONLY after explicit account selection and confirmation that gems were collected. */
 static boolean collected(Context ctx,String account,long now)throws JSONException{
  synchronized(QuickSyncImporter.class){
   SharedPreferences prefs=AppData.prefs(ctx);
   JSONArray accounts=new JSONArray(prefs.getString("accounts","[]"));
   boolean exists=false;for(int i=0;i<accounts.length();i++)if(account.equals(accounts.optString(i)))exists=true;
   if(!exists)throw new IllegalArgumentException("Unknown account");
   GemMineForecast.Observation latest=observation(latest(prefs,account));
   if(latest==null||latest.at>now+ClockTowerForecast.END_TOLERANCE_MS)
    throw new IllegalStateException("Sync this account in Clash first");
   JSONObject all=new JSONObject(prefs.getString(KEY,"{}")),prior=all.optJSONObject(account);
   if(prior!=null&&now<=prior.optLong("collectedAt",0L)+ClockTowerForecast.END_TOLERANCE_MS)return false;
   GemMineForecast.Observation anchor=new GemMineForecast.Observation(now,latest.level,latest.upgradeEnd);
   all.put(account,new JSONObject().put("collectedAt",now)
    .put("observations",new JSONArray().put(encode(anchor))));
   if(!prefs.edit().putString(KEY,all.toString())
    .putLong("syncRevision",prefs.getLong("syncRevision",0L)+1L).commit())
    throw new IllegalStateException("Cannot save Gem Mine");
  }
  TimerWidget.schedule(ctx);
  return true;
 }
 /** A normal export updates only the cycle's evidence. No automatic collection. */
 static String mergedFromExport(SharedPreferences prefs,JSONObject snapshot,String account)throws JSONException{
  GemMineForecast.Observation next=observation(snapshot);
  if(next==null)return null;
  JSONObject all=new JSONObject(prefs.getString(KEY,"{}")),cycle=all.optJSONObject(account);
  if(cycle==null)return null;
  long collected=cycle.optLong("collectedAt",-1L);
  JSONArray values=cycle.optJSONArray("observations");
  if(collected<=0||next.at<=collected||values==null||values.length()==0)return null;
  GemMineForecast.Observation last=decode(values.optJSONObject(values.length()-1));
  if(last==null||next.at<=last.at)return null;
  long end=next.upgradeEnd;
  if(end>0&&last.upgradeEnd>0&&ClockTowerForecast.sameEnd(last.upgradeEnd,end))end=last.upgradeEnd;
  if(next.level==last.level&&end==last.upgradeEnd)return null;
  values.put(encode(new GemMineForecast.Observation(next.at,next.level,end)));
  return all.toString();
 }
 static String alarmId(Context ctx,String account){
  try{
   JSONObject cycle=accountState(AppData.prefs(ctx),account);
   return "gem-mine-"+(cycle==null?0:cycle.optLong("collectedAt",0L));
  }catch(Exception e){return "gem-mine-0";}
 }
 /** One warning and one full notice per collection cycle, independent of resync. */
 static boolean notified(SharedPreferences p,String ac,String id,boolean early){
  return id.equals(p.getString(noticeKey(ac,early),""));
 }
 static void markNotified(SharedPreferences p,String ac,String id,boolean early){
  p.edit().putString(noticeKey(ac,early),id).apply();
 }
 private static String noticeKey(String ac,boolean early){return "gemMineNotice_"+(early?"early_":"full_")+ac;}
 /** The existing account-link operation changes the persistent account key. */
 static void moveAccount(Context ctx,String from,String to){
  SharedPreferences prefs=AppData.prefs(ctx);
  SharedPreferences.Editor edit=prefs.edit();
  for(String key:new String[]{KEY,BuilderBaseSyncState.KEY,ClockTowerTracker.KEY}){
   try{
    JSONObject all=new JSONObject(prefs.getString(key,"{}")),source=all.optJSONObject(from),target=all.optJSONObject(to);
    if(source!=null){
     String stamp=KEY.equals(key)?"collectedAt":BuilderBaseSyncState.KEY.equals(key)?"exportedAt":"observedAt";
     if(target==null||source.optLong(stamp,-1L)>target.optLong(stamp,-1L))all.put(to,source);
     all.remove(from);edit.putString(key,all.toString());
    }
   }catch(Exception ignored){}
  }
  edit.apply();
 }
}
