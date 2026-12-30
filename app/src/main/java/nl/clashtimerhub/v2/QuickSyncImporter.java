package nl.clashtimerhub.v2;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Atomic, account-scoped clipboard import for the floating shortcut. */
public final class QuickSyncImporter {
 // Import Guardians alongside building and hero upgrades; entries without a timer are ignored.
 static final String[] TIMER_SECTIONS={"buildings","heroes","units","spells","siege_machines","squads","pets","traps","guardians"};
 static final String[] BUILDER_BASE_TIMER_SECTIONS={"buildings2","traps2","heroes2","units2"};
 /** Keep the existing Home Village source contract, with a separate Builder Base group. */
 static String[] allTimerSections(){
  String[] all=Arrays.copyOf(TIMER_SECTIONS,TIMER_SECTIONS.length+BUILDER_BASE_TIMER_SECTIONS.length);
  System.arraycopy(BUILDER_BASE_TIMER_SECTIONS,0,all,TIMER_SECTIONS.length,BUILDER_BASE_TIMER_SECTIONS.length);
  return all;
 }
 /** Both villages have independent builder/research category identities. */
 static String categoryForSection(String section){
  switch(section){
   case "buildings2":case "traps2":case "heroes2":return CategoryNotificationSettings.BB_BUILDERS;
   case "units2":return CategoryNotificationSettings.BB_RESEARCH;
   case "pets":return "Pets";
   case "units":case "spells":case "siege_machines":case "squads":return "Laboratorium";
   case "buildings":case "heroes":case "traps":case "guardians":return "Bouwers";
   default:throw new IllegalArgumentException("Unknown timer section: "+section);
  }
 }
 private QuickSyncImporter(){}
 public static String importJson(Context context,String raw)throws Exception{
  return importJson(context,raw,0L);
 }
 public static synchronized String importJson(Context context,String raw,long copiedAt)throws Exception{
  if(raw==null||raw.length()>10000000)throw new IllegalArgumentException("Klembord is leeg of te groot");
  int start=raw.indexOf('{'),end=raw.lastIndexOf('}');
  if(start<0||end<=start)throw new IllegalArgumentException("Geen JSON gevonden");
  JSONObject json=new JSONObject(raw.substring(start,end+1));
  // Reject truncated or malformed snapshots before touching previously stored timers.
  int availableSections=0;
  for(String section:allTimerSections()){
   if(!json.has(section))continue;
   if(!(json.opt(section) instanceof JSONArray))
    throw new IllegalArgumentException("Ongeldige sectie: "+section+". Bestaande timers blijven behouden.");
   availableSections++;
  }
  if(availableSections==0)throw new IllegalArgumentException("Geen Clash-spelerdata");
  if(!json.has("buildings")||!json.has("heroes")||!json.has("units"))
   throw new IllegalArgumentException("Export is onvolledig (buildings/heroes/units ontbreken). Maak een volledige Clash-export.");
  JSONObject player=json.optJSONObject("player");
  String tag=json.optString("tag",json.optString("playerTag",player==null?"":player.optString("tag",""))).trim().toUpperCase(Locale.ROOT);
  if(tag.isEmpty())throw new IllegalArgumentException("Player tag ontbreekt: importeer via de app");
  AppData.migrate(context);
  SharedPreferences prefs=AppData.prefs(context);
  JSONArray oldAccounts=new JSONArray(prefs.getString("accounts","[]"));
  JSONArray oldUpgrades=new JSONArray(prefs.getString("upgrades","[]"));
  JSONObject tags=new JSONObject(prefs.getString("playerTags","{}"));
  ArrayList<String> accounts=new ArrayList<>();
  for(int i=0;i<oldAccounts.length();i++)accounts.add(oldAccounts.optString(i));
  String account=null;
  for(String name:accounts)if(tag.equalsIgnoreCase(tags.optString(name,""))){account=name;break;}
  String playerName=json.optString("name",player==null?"":player.optString("name","")).trim();
  if(account==null&&!playerName.isEmpty())for(String existing:accounts){
   if(existing.equalsIgnoreCase(playerName)&&tags.optString(existing,"").isEmpty()){account=existing;break;}
  }
  // Preserve stable account keys, but save the real player name as a display label.
  // Never overwrite a name that the user chose manually.
  if(account!=null&&!playerName.isEmpty()&&!playerName.equalsIgnoreCase(account)){
   JSONObject names=new JSONObject(prefs.getString("accountNames","{}"));
   if(names.optString(account,"").trim().isEmpty()){
    names.put(account,playerName);
    prefs.edit().putString("accountNames",names.toString()).apply();
   }
  }
  if(account==null){
   String base=playerName.isEmpty()?tag:playerName;
   account=base;int suffix=2;
   while(accounts.contains(account))account=base+" ("+(suffix++)+")";
   accounts.add(account);
  }
  long now=System.currentTimeMillis();
  long timestamp=json.optLong("timestamp",now/1000L)*1000L;
  if(timestamp>now+3600000L||timestamp<now-30L*86400000L)throw new IllegalArgumentException("Exporttijd is ongeldig of te oud");
  // Never replace a newer account snapshot with a previously copied JSON.
  // The widget cannot know about a new in-game upgrade until it is imported.
  if(olderThanStoredExport(timestamp,prefs.getLong("lastExportAt_"+account,0L)))
   throw new IllegalArgumentException(
    "Deze Clash-export is ouder dan de laatste export voor dit account. Maak een nieuwe export in Clash.");

  // A missing section must never silently clear active timers of that category.
  HashSet<String> previousCategories=new HashSet<>();
  for(int i=0;i<oldUpgrades.length();i++){
   JSONObject old=oldUpgrades.optJSONObject(i);
   if(old!=null&&account.equals(old.optString("account"))&&old.optBoolean("exported",false)&&old.optLong("finish")>now)
    previousCategories.add(old.optString("category"));
  }
  for(String cat:previousCategories){
   if(BuilderBaseTimers.isUpgrade(cat))continue; // Optional village sections are merged by source section.
   boolean present="Pets".equals(cat)?json.has("pets"):
    "Laboratorium".equals(cat)?json.has("units")&&json.has("spells"):
    json.has("buildings")&&json.has("heroes")&&json.has("traps");
   if(!present)throw new IllegalArgumentException("Export mist "+cat+"; eerdere timers zijn niet overschreven.");
   // A full export with a Goblin Researcher timer must retain the siege-machine
   // section; do not silently erase that research from a partial export.
   // Do not delete a running Guardian upgrade when a partial export omits guardians.
   if("Bouwers".equals(cat)&&!json.has("guardians")){
    for(int index=0;index<oldUpgrades.length();index++){
     JSONObject previous=oldUpgrades.optJSONObject(index);
     if(previous!=null&&account.equals(previous.optString("account"))
       &&previous.optBoolean("exported",false)
       &&previous.optString("syncKey","").startsWith("guardians/")
       &&previous.optLong("finish")>now)
      throw new IllegalArgumentException("Export mist guardians; bestaande Guardian-timers blijven behouden.");
    }
   }
   if("Laboratorium".equals(cat)&&!json.has("squads")){
    for(int index=0;index<oldUpgrades.length();index++){
     JSONObject previous=oldUpgrades.optJSONObject(index);
     if(previous!=null&&account.equals(previous.optString("account"))
       &&previous.optBoolean("exported",false)
       &&previous.optString("syncKey","").startsWith("squads/")
       &&previous.optLong("finish")>now)
      throw new IllegalArgumentException("Export mist squads; bestaande Squad-timers blijven behouden.");
    }
   }
   if("Laboratorium".equals(cat)&&!json.has("siege_machines")){
    for(int index=0;index<oldUpgrades.length();index++){
     JSONObject previous=oldUpgrades.optJSONObject(index);
     if(previous!=null&&account.equals(previous.optString("account"))
       &&previous.optBoolean("exported",false)
       &&previous.optString("syncKey","").startsWith("siege_machines/")
       &&previous.optLong("finish")>now)
      throw new IllegalArgumentException("Export mist siege_machines; bestaand Goblin-onderzoek blijft behouden.");
    }
   }
  }
  int builderHelperLevel=0,labHelperLevel=0;
  JSONArray helpers=json.optJSONArray("helpers");
  if(helpers!=null)for(int h=0;h<helpers.length();h++){
   JSONObject item=helpers.optJSONObject(h);if(item==null)continue;
   int level=item.optInt("lvl",0);
   if(level<=0||level>32)continue;
   long kind=item.optLong("data",-1L);
   if(kind==93000000L)builderHelperLevel=level;
   else if(kind==93000001L)labHelperLevel=level;
  }
  JSONArray parsed=new JSONArray();
  String[] sections=allTimerSections();
  for(String section:sections){
   JSONArray arr=json.optJSONArray(section);if(arr==null)continue;
   for(int i=0;i<arr.length();i++){
    JSONObject entry=arr.optJSONObject(i);if(entry==null)continue;
    long id=entry.optLong("data",-1);if(id<0)continue;
    String category=categoryForSection(section);
    int helperLevel="Bouwers".equals(category)?builderHelperLevel:
     "Laboratorium".equals(category)?labHelperLevel:0;
    JSONArray types=entry.optJSONArray("types");
    if(types!=null)for(int t=0;t<types.length();t++){
     JSONObject type=types.optJSONObject(t);if(type==null)continue;
     JSONArray modules=type.optJSONArray("modules");if(modules==null)continue;
     for(int m=0;m<modules.length();m++){
      JSONObject module=modules.optJSONObject(m);if(module!=null)add(parsed,account,category,module.optLong("data",-1),module.optLong("timer"),timestamp,tag,section+"/module/"+id+"/"+t+"/"+m,module.optBoolean("extra",false)||entry.optBoolean("extra",false),module,helperLevel);
     }
    }
    JSONArray timers=entry.optJSONArray("timers");
    if(timers!=null){
     for(int j=0;j<timers.length();j++){
      Object value=timers.opt(j);
      long seconds=value instanceof JSONObject?((JSONObject)value).optLong("timer"):timers.optLong(j);
      // Attach a helper only to its specific timer, never to all instances.
      JSONObject timed=value instanceof JSONObject?(JSONObject)value:
       timers.length()==1?entry:null;
      add(parsed,account,category,id,seconds,timestamp,tag,
       section+"/timer/"+id+"/"+j,entry.optBoolean("extra",false),
       timed,helperLevel);
     }
    }else add(parsed,account,category,id,entry.optLong("timer"),timestamp,tag,section+"/item/"+id+"/"+i,entry.optBoolean("extra",false),entry,helperLevel);
   }
  }
  // Count actual differences against the previous export. Do not infer
  // whether a changed end time represents a new upgrade or an edit.
  ArrayList<JSONObject> previous=new ArrayList<>();
  for(int i=0;i<oldUpgrades.length();i++){
   JSONObject old=oldUpgrades.optJSONObject(i);
   if(old!=null&&account.equals(old.optString("account"))&&old.optBoolean("exported",false)&&!BuilderBaseTimers.preserveMissing(json,old))previous.add(old);
  }
  HashSet<Integer> matched=new HashSet<>();
  int newOrChanged=0;
  for(int i=0;i<parsed.length();i++){
   JSONObject incoming=parsed.optJSONObject(i);
   if(incoming==null)continue;
   long closest=Long.MAX_VALUE;int found=-1;
   for(int j=0;j<previous.size();j++){
    if(matched.contains(j))continue;
    JSONObject old=previous.get(j);
    if(!incoming.optString("category").equals(old.optString("category")))continue;
    long oldId=old.optLong("sourceId",-1),newId=incoming.optLong("sourceId",-1);
    if(oldId>=0&&newId>=0?oldId!=newId:!incoming.optString("name").equals(old.optString("name")))continue;
    long delta=Math.abs(old.optLong("finish")-incoming.optLong("finish"));
    if(delta<closest){closest=delta;found=j;}
   }
   // Timer finish times can drift slightly between exports.
   if(found>=0&&closest<=120000L)matched.add(found);
   else newOrChanged++;
  }
  int noLongerActive=0;
  for(int i=0;i<previous.size();i++)
   if(!matched.contains(i)&&previous.get(i).optLong("finish")>now)noLongerActive++;
  int differences=Math.max(newOrChanged,noLongerActive);
  JSONArray merged=new JSONArray();
  for(int i=0;i<oldUpgrades.length();i++){
   JSONObject upgrade=oldUpgrades.optJSONObject(i);
   if(upgrade!=null&&(!(account.equals(upgrade.optString("account"))&&upgrade.optBoolean("exported",false))||BuilderBaseTimers.preserveMissing(json,upgrade)))merged.put(upgrade);
  }
  for(int i=0;i<parsed.length();i++)merged.put(parsed.getJSONObject(i));
  if(!playerName.isEmpty()&&!playerName.equalsIgnoreCase(account)){
   JSONObject names=new JSONObject(prefs.getString("accountNames","{}"));
   if(names.optString(account,"").trim().isEmpty()){
    names.put(account,playerName);
    prefs.edit().putString("accountNames",names.toString()).apply();
   }
  }
  tags.put(account,tag);
  int builders=0,laboratory=0,pets=0;
  for(int i=0;i<parsed.length();i++){
   String cat=parsed.getJSONObject(i).optString("category");
   if("Bouwers".equals(cat))builders++;
   else if("Laboratorium".equals(cat))laboratory++;
   else if("Pets".equals(cat))pets++;
  }
  String status=AppData.displayName(context,account)+" ✓ "+parsed.length()+" timers (⚒ "+builders+" · "+WidgetV7.LAB_ICON+" "+laboratory+" · 🐾 "+pets+")";
  if(previous.isEmpty())status+="\nEerste volledige synchronisatie";
  else if(differences==0)status+="\nGeen verschillen met vorige sync";
  else status+="\nWijzigingen sinds vorige sync gevonden";
  long revision=prefs.getLong("syncRevision",0L)+1L;
  SharedPreferences.Editor editor=prefs.edit().putString("accounts",new JSONArray(accounts).toString())
   .putString("upgrades",merged.toString()).putString("playerTags",tags.toString())
   .putLong("ack_"+account,now).putLong("syncRevision",revision)
   .putLong("lastSyncAt_"+account,now)
   .putLong("lastExportAt_"+account,timestamp).putString("lastSyncSummary",status);
  // Helper snapshots are independent of upgrades. Exports without helpers
  // retain the last known helper state instead of erasing it.
  String helperJson=HelperTracker.merged(prefs,json,account,timestamp,parsed);
  if(helperJson!=null)editor.putString(HelperTracker.KEY,helperJson);
  // When Clash provides its own active lab boost duration, reconcile the
  // independent Research Potion timer within this same atomic account sync.
  // Absent/zero boost metadata never resets a user-entered Potion countdown.
  String researchBoost=ResearchPotionTracker.mergedFromExport(prefs,json,account,timestamp,now);
  if(researchBoost!=null)editor.putString(ResearchPotionTracker.KEY,researchBoost);
  // Builder boost is optional in exports; apply only when the game provides a
  // valid positive value, preserving manual Potion timers otherwise.
  String builderBoost=BuilderPotionTracker.mergedFromExport(prefs,json,account,timestamp,now);
  if(builderBoost!=null)editor.putString(BuilderPotionTracker.KEY,builderBoost);
  String petBoost=PetPotionTracker.mergedFromExport(prefs,json,account,timestamp,now);
  if(petBoost!=null)editor.putString(PetPotionTracker.KEY,petBoost);
  // Magic Snacks are distinct from Potions. Keep each per-account active
  // duration when provided, and do not infer snacks from an absent field.
  String snackBoost=MagicSnackTracker.mergedFromExport(prefs,json,account,timestamp,now);
  if(snackBoost!=null)editor.putString(MagicSnackTracker.KEY,snackBoost);
  // Only timestamped exports can establish authoritative Builder Base observations.
  if(json.has("timestamp")&&json.optLong("timestamp",0)>0){
   String base=BuilderBaseSyncState.mergedFromExport(prefs,json,account,timestamp);
   if(base!=null){
    editor.putString(BuilderBaseSyncState.KEY,base);
    String cycle=GemMineTracker.mergedFromExport(prefs,new JSONObject(base).optJSONObject(account),account);
    if(cycle!=null)editor.putString(GemMineTracker.KEY,cycle);
   }
   String tower=ClockTowerTracker.mergedFromExport(prefs,json,account,timestamp,copiedAt,now);
   if(tower!=null)editor.putString(ClockTowerTracker.KEY,tower);
  }
  String extras=SyncExtras.merged(prefs,json,account,timestamp);
  if(extras!=null)editor.putString(SyncExtras.KEY,extras);
  if(!editor.commit())throw new IllegalStateException("Opslaan mislukt");
  TimerWidget.schedule(context);
  // Run Drive backup independently: it must never make a successful Clash sync fail.
  
  return status;
 }

 /** True only when a snapshot predates the most recently imported account export. */
 static boolean olderThanStoredExport(long incoming,long previous){
  return previous>0L&&incoming<previous;
 }

 private static void add(JSONArray out,String account,String category,long id,long seconds,
  long timestamp,String tag,String key,boolean extra,JSONObject source,int helperLevel)
  throws JSONException{
  if(id<0||seconds<=0)return;
  long finish=timestamp+seconds*1000L;
  if(finish<=System.currentTimeMillis())return;
  JSONObject timer=new JSONObject();
  String stable=java.util.UUID.nameUUIDFromBytes((tag+"|"+key).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
  timer.put("id",stable);timer.put("syncKey",key);timer.put("account",account);
  timer.put("category",category);timer.put("name",ClashNames.name(id));
  timer.put("finish",finish);timer.put("exported",true);timer.put("sourceId",id);
  if(BuilderBaseTimers.isUpgrade(category))timer.put("exportedAt",timestamp);
  // extra=true flags a Goblin Researcher when attached to research data.
  if(extra)timer.put("extra",true);
  // helper_timer is the remaining duration of the shift ON THIS upgrade.
  // The shared helper_cooldown is not the remaining work time.
  attachHelper(timer,category,source,helperLevel,timestamp);
  out.put(timer);
 }
 static void attachHelper(JSONObject timer,String category,JSONObject source,int helperLevel,long timestamp)throws JSONException{
  long helperSeconds=source==null?0L:source.optLong("helper_timer",0L);
  if(helperLevel>0&&helperSeconds>0&&helperSeconds<=3600L
     &&("Bouwers".equals(category)||"Laboratorium".equals(category))){
   timer.put("helperUntil",timestamp+helperSeconds*1000L);
   timer.put("helperLevel",helperLevel);
  }
 }
}


