package nl.clashtimerhub.v2;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/**
 * Read the observed Builder Base metadata directly from the game export.
 * A building level is NOT an observation of collected/stored resources.
 * Keep raw upgrade timing and level semantics separate from production estimates.
 */
final class BuilderBaseSyncState {
 static final String KEY="builderBaseSnapshots";
 static final long GEM_MINE_ID=1000058L,CLOCK_TOWER_ID=1000039L;
 private BuilderBaseSyncState(){}

 static JSONObject observe(JSONObject export,long at)throws JSONException{
  JSONArray buildings=export.optJSONArray("buildings2");
  if(buildings==null||at<=0)return null;
  JSONObject state=new JSONObject().put("exportedAt",at)
   .put("gemMineCollectionKnown",false);
  for(int i=0;i<buildings.length();i++){
   JSONObject entry=buildings.optJSONObject(i);
   if(entry==null)continue;
   long id=entry.optLong("data",-1L);
   String key=id==GEM_MINE_ID?"gemMine":id==CLOCK_TOWER_ID?"clockTower":null;
   if(key==null)continue;
   int lvl=entry.optInt("lvl",-1);
   if(lvl<0)continue;
   JSONObject observed=new JSONObject().put("reportedLevel",lvl);
   // Retain the game's raw remaining timer. The reported level during an upgrade
   // and the boost-adjusted completion must be validated before forecasting.
   if(entry.has("timer")&&!entry.isNull("timer")){
    long seconds=entry.optLong("timer",-1L);
    if(seconds>=0)observed.put("upgradeRemainingSeconds",seconds);
   }
   if(state.has(key)){
    // Ambiguous duplicated unique building: do not infer a production level.
    state.remove(key);state.put(key+"Ambiguous",true);
   }else if(!state.optBoolean(key+"Ambiguous",false))state.put(key,observed);
  }
  return state;
 }

 static String mergedFromExport(SharedPreferences prefs,JSONObject export,String account,long at){
  try{
   JSONObject observation=observe(export,at);
   if(observation==null)return null;
   JSONObject all=new JSONObject(prefs.getString(KEY,"{}"));
   JSONObject old=all.optJSONObject(account);
   if(old!=null&&at<=old.optLong("exportedAt",0L))return null;
   all.put(account,observation);
   return all.toString();
  }catch(Exception e){
   android.util.Log.w("ClashTimerHub","Builder Base metadata retained after invalid export",e);
   return null;
  }
 }
}
