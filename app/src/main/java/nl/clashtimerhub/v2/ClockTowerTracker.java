package nl.clashtimerhub.v2;

import android.content.SharedPreferences;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Persist one Clock Tower observation and canonical boost history per account.
 * Use export time, never clipboard paste time. Does not infer a potion count
 * or add cooldown duration to Gem Mine production.
 */
final class ClockTowerTracker {
 static final String KEY="clockTowerForecasts";
 private static final long MAX_SECONDS=30L*24L*60L*60L;
 private ClockTowerTracker(){}

 static ClockTowerForecast.State decode(JSONObject saved){
  if(saved==null)return ClockTowerForecast.State.empty();
  ArrayList<ClockTowerForecast.Interval> windows=new ArrayList<>();
  JSONArray periods=saved.optJSONArray("intervals");
  if(periods!=null)for(int i=0;i<periods.length();i++){
   JSONObject x=periods.optJSONObject(i);
   if(x==null)continue;
   long start=x.optLong("start",-1L),end=x.optLong("end",-1L);
   if(start>=0&&end>start)windows.add(new ClockTowerForecast.Interval(start,end));
  }
  return new ClockTowerForecast.State(saved.optLong("observedAt",-1L),
   saved.optLong("boostEnd",-1L),saved.optLong("cooldownEnd",-1L),windows);
 }

 static ClockTowerForecast.State load(SharedPreferences prefs,String account){
  try{return decode(new JSONObject(prefs.getString(KEY,"{}")).optJSONObject(account));}
  catch(Exception ignored){return ClockTowerForecast.State.empty();}
 }

 /** A shareable timing-only trace; no player tag, export payload or credentials. */
 static String diagnostic(SharedPreferences prefs,String account,long now){
  try{
   JSONObject saved=new JSONObject(prefs.getString(KEY,"{}")).optJSONObject(account);
   if(saved==null)return "No Clock Tower observation";
   StateDetails d=new StateDetails(saved,now,prefs.getLong("lastExportAt_"+account,0L));
   return d.toString();
  }catch(Exception e){return "Clock Tower diagnostic unavailable";}
 }
 private static final class StateDetails {
  final JSONObject saved;final long now,lastExport;
  StateDetails(JSONObject saved,long now,long lastExport){this.saved=saved;this.now=now;this.lastExport=lastExport;}
  private String time(long millis){
   if(millis<=0)return "unknown";
   return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z",java.util.Locale.ROOT).format(new java.util.Date(millis));
  }
  @Override public String toString(){
   ClockTowerForecast.State state=decode(saved);
   long shown=ClockTowerForecast.displayDeadline(state,now,lastExport);
   return "Export: "+time(state.observedAt)+"\nClipboard copy: "+time(saved.optLong("copiedAt",0L))+
    "\nImport: "+time(saved.optLong("importedAt",0L))+"\nLatest account export: "+time(lastExport)+
    "\nRaw boost (ms): "+saved.optLong("rawBoostMs",-1L)+"\nRaw cooldown (ms): "+saved.optLong("rawCooldownMs",-1L)+
    "\nBoost end: "+time(state.boostEnd)+"\nCooldown end: "+time(state.cooldownEnd)+
    "\nReadiness alarm: "+time(ClockTowerForecast.confirmedDeadline(state,lastExport))+
    "\nDisplayed end: "+time(shown)+"\nChecked: "+time(now)+
    "\nRemaining (ms): "+(shown<0?-1L:Math.max(0L,shown-now));
  }
 }

 /** Unknown/absent is not zero; validate numeric seconds and avoid overflow. */
 static long milliseconds(JSONObject boosts,String key){
  if(boosts==null||!boosts.has(key)||boosts.isNull(key))return ClockTowerForecast.UNKNOWN;
  Object raw=boosts.opt(key);
  if(!(raw instanceof Number))return ClockTowerForecast.UNKNOWN;
  double value=((Number)raw).doubleValue();
  if(Double.isNaN(value)||Double.isInfinite(value)||value<0||value>MAX_SECONDS||
   Math.floor(value)!=value)return ClockTowerForecast.UNKNOWN;
  return ((Number)raw).longValue()*1000L;
 }

 static String mergedFromExport(SharedPreferences prefs,JSONObject export,String account,long exportedAt){
  return mergedFromExport(prefs,export,account,exportedAt,0L,0L);
 }
 static String mergedFromExport(SharedPreferences prefs,JSONObject export,String account,long exportedAt,long copiedAt,long importedAt){
  JSONObject boosts=export.optJSONObject("boosts");
  long active=milliseconds(boosts,"clocktower_boost"),cooldown=milliseconds(boosts,"clocktower_cooldown");
  if(active<0&&cooldown<0)return null;
  try{
   JSONObject all=new JSONObject(prefs.getString(KEY,"{}"));
   ClockTowerForecast.State old=decode(all.optJSONObject(account));
   ClockTowerForecast.State state=ClockTowerForecast.reconcile(old,exportedAt,active,cooldown);
   if(state==old)return null;
   // Until Gem Mine collection persistence is wired in, retain all observations
   // (do not discard elapsed boost windows needed by an ongoing collection cycle).
   JSONArray intervals=new JSONArray();
   for(ClockTowerForecast.Interval x:state.intervals)
    intervals.put(new JSONObject().put("start",x.start).put("end",x.end));
   JSONObject previous=all.optJSONObject(account);
   long lastActive=active>0?exportedAt:previous==null?-1L:previous.optLong("lastActiveSyncAt",-1L);
   boolean newFree=ClockTowerForecast.newFreeBoostCandidate(old,state);
   long lastFree=newFree?exportedAt:previous==null?-1L:previous.optLong("lastFreeCandidateAt",-1L);
   all.put(account,new JSONObject().put("lastActiveSyncAt",lastActive).put("lastFreeCandidateAt",lastFree).put("observedAt",state.observedAt)
    .put("boostEnd",state.boostEnd).put("cooldownEnd",state.cooldownEnd)
    .put("rawBoostMs",active).put("rawCooldownMs",cooldown)
    .put("copiedAt",copiedAt).put("importedAt",importedAt)
    .put("intervals",intervals));
   return all.toString();
  }catch(Exception e){
   android.util.Log.w("ClashTimerHub","Clock Tower state retained after invalid export",e);
   return null;
  }
 }
}

