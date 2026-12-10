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
    .put("intervals",intervals));
   return all.toString();
  }catch(Exception e){
   android.util.Log.w("ClashTimerHub","Clock Tower state retained after invalid export",e);
   return null;
  }
 }
}
