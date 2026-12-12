package nl.clashtimerhub.v2;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Per-widget settings. Never mutates the imported or potion-adjusted upgrade data. */
final class AllTimersWidgetSettings {
 static final String LAB="lab",PETS="pets",BUILDERS="builders",HELPERS="helpers",
  BB_BUILDERS="bb_builders",BB_RESEARCH="bb_research",CLOCK_TOWER="clock_tower",GEM_MINE="gem_mine";
 static final String[] CATEGORIES={BUILDERS,LAB,PETS,HELPERS,BB_BUILDERS,BB_RESEARCH,CLOCK_TOWER,GEM_MINE};
 static String visibilityKey(String category,int id){return key(HELPERS.equals(category)?"helpers":"show_"+category,id);}
 static boolean shown(Context c,int id,String category){
  int i=java.util.Arrays.asList(CATEGORIES).indexOf(category);
  return i>=0&&preferences(c).getBoolean(visibilityKey(category,id),i<4);
 }
 static boolean[] visibility(Context c,int id){
  boolean[] result=new boolean[CATEGORIES.length];
  for(int i=0;i<result.length;i++)result[i]=shown(c,id,CATEGORIES[i]);
  return result;
 }
 static boolean villageVisible(boolean[] visible,int village){
  for(int i=village*4;i<Math.min(visible.length,village*4+4);i++)if(visible[i])return true;
  return false;
 }
 static boolean unified(boolean[] visible){
  return villageVisible(visible,1)||!visible[0]||!visible[1]||!visible[2]||!visible[3];
 }
 static boolean selected(boolean[] visible,int i){return i<visible.length&&visible[i];}
 /** Aligned wide rows: Clock Tower shares the helper column; each other
  * Builder Base category follows the actual configured Home Village order. */
 static int pairedBuilderBaseCategory(String[] homeOrder,int slot){
  if(slot==0)return 6; // Clock Tower under Helpers.
  String home=homeOrder[slot-1];
  if(BUILDERS.equals(home))return 4;
  if(LAB.equals(home))return 5;
  if(PETS.equals(home))return 7; // Remaining column: Gem Mine below Pets.
  throw new IllegalArgumentException("Unexpected Home Village column: "+home);
 }
 /** Wide widgets get one four-column Builder Base line. Narrow widgets keep
  * the original responsive Home Village layout and use two readable pairs. */
 static boolean builderBaseRowVisible(boolean[] visible,boolean wide,int row){
  if(wide)return row==0&&villageVisible(visible,1);
  int from=4+row*2;
  for(int i=from;i<from+2;i++)if(selected(visible,i))return true;
  return false;
 }
 static int accountRowDp(boolean[] visible,int mode){
  int standalone=mode==2?31:mode==1?49:71;
  if(!villageVisible(visible,1))return standalone;
  boolean home=villageVisible(visible,0),wide=mode==2;
  int height=(home?(wide?20:mode==1?45:65):20)+1; // One divider per account.
  if(home&&!wide&&selected(visible,4))height+=20; // Separate BB builder count header on smaller widgets.
  if(builderBaseRowVisible(visible,wide,0))height+=20;
  if(!wide&&builderBaseRowVisible(visible,false,1))height+=20;
  return height;
 }
 // Legacy callers cannot restore the removed manual two-line mode.
 static int accountRowDp(boolean[] visible,int mode,boolean ignored){return accountRowDp(visible,mode);}
 static boolean showGemControl(Context ctx,int id){
  return preferences(ctx).getBoolean(key("gemControl",id),true);
 }
 static int actionableCount(AllTimersTestData.Account a,boolean[] visible){
  int count=0;
  for(int i=0;i<CATEGORIES.length;i++)if(selected(visible,i))count+=a.readyFor(i);
  return count;
 }
 static long earliest(AllTimersTestData.Account a,boolean[] visible){
  long next=Long.MAX_VALUE;
  for(int i=0;i<CATEGORIES.length;i++)if(selected(visible,i)&&a.finishFor(i)>0)next=Math.min(next,a.finishFor(i));
  return next;
 }
 // Keep historical numeric IDs for persisted settings. Zero was ambiguous.
 static final int NEXT_BUILDER=0,NAME=1,MANUAL=2,
  HOME_NEXT_BUILDER=3,BB_NEXT_BUILDER=4,BOTH_NEXT_BUILDER=5,NEXT_VISIBLE_TIMER=6;
 private static final int[] SORT_OPTIONS={HOME_NEXT_BUILDER,BB_NEXT_BUILDER,BOTH_NEXT_BUILDER,NEXT_VISIBLE_TIMER,NAME,MANUAL};
 static int sortOptionAt(int position){return position>=0&&position<SORT_OPTIONS.length?SORT_OPTIONS[position]:HOME_NEXT_BUILDER;}
 static int sortOptionIndex(int mode){
  for(int i=0;i<SORT_OPTIONS.length;i++)if(SORT_OPTIONS[i]==mode)return i;
  return 0;
 }
 static int resolveSortMode(int stored,boolean[] visible){
  if(stored>=NAME&&stored<=NEXT_VISIBLE_TIMER)return stored;
  return unified(visible)?NEXT_VISIBLE_TIMER:HOME_NEXT_BUILDER;
 }
 static boolean[] sortingCategories(int mode,boolean[] visible){
  if(mode==NEXT_VISIBLE_TIMER)return visible;
  boolean[] result=new boolean[CATEGORIES.length];
  if(mode==HOME_NEXT_BUILDER||mode==BOTH_NEXT_BUILDER)result[0]=true;
  if(mode==BB_NEXT_BUILDER||mode==BOTH_NEXT_BUILDER)result[4]=true;
  return result;
 }
 static int compareTimerPriority(AllTimersTestData.Account a,AllTimersTestData.Account b,boolean[] categories){
  int aPending=actionableCount(a,categories),bPending=actionableCount(b,categories);
  if(aPending!=bPending)return Integer.compare(bPending,aPending);
  return Long.compare(earliest(a,categories),earliest(b,categories));
 }
 static final int SINGLE_LINE=0,TWO_LINES=1;
 private static final String PREFS="WidgetPreferences";
 private static final String[] DEFAULT={LAB,PETS,BUILDERS};
 private AllTimersWidgetSettings(){}
 static SharedPreferences preferences(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 static String key(String field,int widgetId){return "allTimers_"+field+"_"+widgetId;}
 static boolean validColumn(String value){return LAB.equals(value)||PETS.equals(value)||BUILDERS.equals(value);}
 static String[] order(Context ctx,int id){
  ArrayList<String> saved=new ArrayList<>();
  try{
   JSONArray raw=new JSONArray(preferences(ctx).getString(key("columns",id),"[]"));
   for(int i=0;i<raw.length();i++){
    String value=raw.optString(i);
    if(validColumn(value)&&!saved.contains(value))saved.add(value);
   }
  }catch(Exception ignored){}
  for(String item:DEFAULT)if(!saved.contains(item))saved.add(item);
  return saved.toArray(new String[0]);
 }
 static int sort(Context ctx,int id){
  int mode=preferences(ctx).getInt(key("sort",id),NEXT_BUILDER);
  return resolveSortMode(mode,visibility(ctx,id));
 }
 /** Category shown alongside account/helpers in optional two-line mode. */
 static String topCategory(Context ctx,int id){
  String category=preferences(ctx).getString(key("topCategory",id),BUILDERS);
  return validColumn(category)?category:BUILDERS;
 }
 static String[] twoLineOrder(Context ctx,int id){
  String top=topCategory(ctx,id);
  ArrayList<String> ordered=new ArrayList<>();
  ordered.add(top);
  for(String category:order(ctx,id))if(!top.equals(category))ordered.add(category);
  return ordered.toArray(new String[0]);
 }
 /** Live countdowns can opt out of the persistent foreground service. */
 static boolean liveCountdowns(Context ctx,int id){
  return preferences(ctx).getBoolean(key("liveCountdowns",id),true);
 }
 static boolean twoLines(Context ctx,int id){
  return false; // Layout now adapts automatically to widget width.
 }
 static boolean all(Context ctx,int id){return preferences(ctx).getBoolean(key("all",id),true);}
 static ArrayList<String> manualAccounts(Context ctx,int id,List<String> current){
  ArrayList<String> ordered=new ArrayList<>();
  try{
   JSONArray raw=new JSONArray(preferences(ctx).getString(key("accountsOrder",id),"[]"));
   for(int i=0;i<raw.length();i++){
    String name=raw.optString(i);
    if(current.contains(name)&&!ordered.contains(name))ordered.add(name);
   }
  }catch(Exception ignored){}
  for(String account:current)if(!ordered.contains(account))ordered.add(account);
  return ordered;
 }
 static ArrayList<String> savedSelected(Context ctx,int id){
  ArrayList<String> selected=new ArrayList<>();
  try{
   JSONArray raw=new JSONArray(preferences(ctx).getString(key("selected",id),"[]"));
   for(int i=0;i<raw.length();i++){
    String a=raw.optString(i);
    if(!a.isEmpty()&&!selected.contains(a))selected.add(a);
   }
  }catch(Exception ignored){}
  return selected;
 }
 /** A ready helper counts as one actionable slot, just like an unacknowledged upgrade. */
 static int actionableCount(AllTimersTestData.Account a,boolean includeHelpers){
  return a.ready+a.labReady+a.petReady+(includeHelpers?a.helperReady:0);
 }
 static ArrayList<AllTimersTestData.Account> visibleAccounts(Context ctx,int widgetId,
    AllTimersTestData.Snapshot snapshot){
  ArrayList<AllTimersTestData.Account> out=new ArrayList<>();
  boolean showAll=all(ctx,widgetId);
  HashSet<String> selection=new HashSet<>(savedSelected(ctx,widgetId));
  ArrayList<String> current=new ArrayList<>();
  for(AllTimersTestData.Account a:snapshot.overview){
   current.add(a.key);
   if(showAll||selection.contains(a.key))out.add(a);
  }
  ArrayList<String> manual=manualAccounts(ctx,widgetId,current);
  HashMap<String,Integer> ranks=new HashMap<>();
  for(int i=0;i<manual.size();i++)ranks.put(manual.get(i),i);
  int mode=sort(ctx,widgetId);
  boolean[] categories=sortingCategories(mode,visibility(ctx,widgetId));
  Collections.sort(out,(a,b)->{
   if(mode>=HOME_NEXT_BUILDER&&mode<=NEXT_VISIBLE_TIMER){
    int c=compareTimerPriority(a,b,categories);
    if(c!=0)return c;
   }else if(mode==NAME){
    int c=AppData.displayName(ctx,a.key).compareToIgnoreCase(AppData.displayName(ctx,b.key));
    if(c!=0)return c;
   }
   return Integer.compare(ranks.getOrDefault(a.key,9999),ranks.getOrDefault(b.key,9999));
  });
  return out;
 }
 static int boostedCount(AllTimersTestData.Snapshot data,List<AllTimersTestData.Account> rows){
  HashSet<String> keys=new HashSet<>();
  for(AllTimersTestData.Account a:rows)keys.add(a.key);
  int n=0;
  for(AllTimersTestData.Item item:data.items)if(item.boosted&&keys.contains(item.account))n++;
  return n;
 }
 static void delete(Context ctx,int id){
  SharedPreferences.Editor e=preferences(ctx).edit();
  for(String field:new String[]{"columns","sort","rowLines","topCategory","liveCountdowns","all","selected","accountsOrder","helpers","gemControl"})
   e.remove(key(field,id));
  for(String cat:CATEGORIES)e.remove(visibilityKey(cat,id));
  e.apply();
 }
}