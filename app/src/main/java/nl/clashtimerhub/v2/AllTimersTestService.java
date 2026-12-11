package nl.clashtimerhub.v2;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.util.ArrayList;

/**
 * Single account-overview collection. Every category is one compact
 * icon + realtime countdown + wall-clock finish pair, with a visible
 * gap BETWEEN pairs. Per-widget order and sorting are independent.
 */
public final class AllTimersTestService extends RemoteViewsService {
 static boolean showMixedLabReady(String category,int ready,long finish,long now){
  return AllTimersWidgetSettings.LAB.equals(category)&&ready>0&&finish!=Long.MAX_VALUE&&finish>now;
 }
 /** An inactive Chronometer must not leave an empty fixed-width frame in front of MAX. */
 static boolean showCountdownFrame(long finish,long now){
  return finish!=Long.MAX_VALUE&&finish>now;
 }
 /** A ready research badge never hides the finish time of another running job. */
 static boolean showEndTime(boolean active,boolean mixedLab){
  return active;
 }
 /** Keep completed/ready statuses together and leave the gap BETWEEN categories. */
 static String compactIdleLabel(boolean checkedMax,boolean pendingSync,boolean english){
  if(checkedMax)return "✓ MAX";
  if(pendingSync)return english?"! Ready":"! Klaar";
  return "—";
 }
 @Override public RemoteViewsFactory onGetViewFactory(Intent intent){
  int id=intent==null?AppWidgetManager.INVALID_APPWIDGET_ID:
   intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
  return new Factory(getApplicationContext(),id);
 }
 private static final class Factory implements RemoteViewsFactory {
  private static final int GOLD=0xffffd783,GREEN=0xff8be3ad,
   LAVENDER=0xffcbb5d9,ICON=0xffd6bcea;
  private static final int[] GROUPS={
   R.id.all_slot_0_group,R.id.all_slot_1_group,R.id.all_slot_2_group};
  private static final int[] ICONS={
   R.id.all_slot_0_icon,R.id.all_slot_1_icon,R.id.all_slot_2_icon};
  private static final int[] CLOCKS={
   R.id.all_slot_0_clock,R.id.all_slot_1_clock,R.id.all_slot_2_clock};
  private static final int[] TIMER_FRAMES={
   R.id.all_slot_0_timer_frame,R.id.all_slot_1_timer_frame,R.id.all_slot_2_timer_frame};
  private static final int[] IDLES={
   R.id.all_slot_0_idle,R.id.all_slot_1_idle,R.id.all_slot_2_idle};
  private static final int[] ENDS={
   R.id.all_slot_0_end,R.id.all_slot_1_end,R.id.all_slot_2_end};
  private static final int[] READY={
   R.id.all_slot_0_ready,R.id.all_slot_1_ready,R.id.all_slot_2_ready};
  private final Context ctx;
  private final int widgetId;
  private final ArrayList<AllTimersTestData.Account> accounts=new ArrayList<>();
  private String[] columns={AllTimersWidgetSettings.LAB,AllTimersWidgetSettings.PETS,AllTimersWidgetSettings.BUILDERS};
  private int layoutMode=1; // 0 narrow, 1 compact, 2 wide.
  private boolean twoLines;
  private boolean[] visible;
  Factory(Context c,int id){ctx=c;widgetId=id;}
  @Override public void onCreate(){onDataSetChanged();}
  @Override public void onDataSetChanged(){
   AllTimersTestData.Snapshot snapshot=AllTimersTestData.load(ctx);
   accounts.clear();
   accounts.addAll(AllTimersWidgetSettings.visibleAccounts(ctx,widgetId,snapshot));
   columns=AllTimersWidgetSettings.order(ctx,widgetId);
   layoutMode=AllTimersTestWidget.layoutMode(ctx,widgetId);
   twoLines=AllTimersWidgetSettings.twoLines(ctx,widgetId);
   visible=AllTimersWidgetSettings.visibility(ctx,widgetId);
   if(twoLines)columns=AllTimersWidgetSettings.twoLineOrder(ctx,widgetId);
  }
  @Override public void onDestroy(){accounts.clear();}
  @Override public int getCount(){return accounts.size();}
  @Override public RemoteViews getViewAt(int position){
   if(position<0||position>=accounts.size())return null;
   AllTimersTestData.Account a=accounts.get(position);
   long now=System.currentTimeMillis();
   if(AllTimersWidgetSettings.unified(visible))return renderVillages(a,now);
   // Two-line mode uses the compact row with account/status above all three timers.
   // Single-line mode remains unchanged and keeps its original responsive layouts.
   int layout=twoLines?R.layout.widget_all_timers_account_two_line:
    layoutMode==2?R.layout.widget_all_timers_account_wide:
    layoutMode==1?R.layout.widget_all_timers_account_compact:
     R.layout.widget_all_timers_account_narrow;
   RemoteViews rv=new RemoteViews(ctx.getPackageName(),layout);
   rv.setTextViewText(R.id.all_account_name,AppData.displayName(ctx,a.key));
   rv.setTextViewText(R.id.all_account_builders,a.ready+"✓ "+a.builders+"⚒");
   boolean helpers=AllTimersWidgetSettings.preferences(ctx).getBoolean(
    AllTimersWidgetSettings.key("helpers",widgetId),true);
   rv.setTextViewText(R.id.all_account_helpers,
    helpers&&!a.helpers.isEmpty()?a.helpers:"");
   rv.setTextColor(R.id.all_account_helpers,GOLD);
   // One winner across every visible account and timer type, regardless of row/column order.
   NextTimerHighlight.Selection highlight=NextTimerHighlight.find(accounts,helpers,now);
   setTimerOutline(rv,R.id.all_account_helpers,
    helpers&&highlight!=null&&highlight.matches(a.key,NextTimerHighlight.HELPERS,a.helperNext));
   for(int slot=0;slot<3;slot++){
    renderSlot(rv,slot,columns[slot],a,now,highlight);
    // Every point in the row opens the same account, never a potion editor.
    rv.setOnClickFillInIntent(GROUPS[slot],new Intent().putExtra("account",a.key));
   }
   rv.setOnClickFillInIntent(R.id.all_account_row,new Intent().putExtra("account",a.key));
   return rv;
  }

  /** RemoteViews padding uses physical pixels: convert the requested dp to px.
   * Reset every cell on each bind because launcher hosts may recycle row views.
   * Only the highlighted countdown gets the extra room; column widths stay fixed.
   */
  private RemoteViews renderVillages(AllTimersTestData.Account a,long now){
   RemoteViews rv=new RemoteViews(ctx.getPackageName(),R.layout.widget_all_timers_villages);
   rv.setTextViewText(R.id.all_account_name,AppData.displayName(ctx,a.key));
   NextTimerHighlight.Selection highlight=NextTimerHighlight.find(accounts,visible,now);
   int[] rows={R.id.village_home_row,R.id.village_builder_row};
   for(int v=0;v<2;v++)rv.setViewVisibility(rows[v],AllTimersWidgetSettings.villageVisible(visible,v)?View.VISIBLE:View.GONE);
   String[] icons={"⚒","🧙","🐾","🤝","⚒","🧙","🕰","💎"};
   String[] labels={"Builders","Research","Pets","Helpers","Builders","Research","Clock Tower","Gem Mine"};
   int[] display={0,1,2,3,4,5,6,7};
   // Keep the user's existing Home Village category order; helpers are the fourth cell.
   String[] homeOrder=AllTimersWidgetSettings.order(ctx,widgetId);
   for(int i=0;i<3;i++)display[i]=java.util.Arrays.asList(AllTimersWidgetSettings.CATEGORIES).indexOf(homeOrder[i]);
   for(int slot=0;slot<8;slot++){
    int i=display[slot];
    int group=cellId(slot,"group"),icon=cellId(slot,"icon"),clock=cellId(slot,"clock"),idle=cellId(slot,"idle"),end=cellId(slot,"end");
    rv.setViewVisibility(group,visible[i]?View.VISIBLE:View.GONE);
    if(!visible[i])continue;
    long finish=a.finishFor(i);boolean active=showCountdownFrame(finish,now);
    int ready=a.readyFor(i);
    rv.setTextViewText(icon,i==7?"💎":icons[i]+(ready>0?" "+ready+"✓":""));
    rv.setContentDescription(group,i==7?(I18n.english(ctx)?"Gem Mine · estimated · tap to register collection":"Gem Mine · schatting · tik om ophalen te registreren"):labels[i]);
    rv.setViewVisibility(clock,active?View.VISIBLE:View.GONE);
    rv.setViewVisibility(idle,active?View.GONE:View.VISIBLE);
    // Keep the second line reserved in every cell: missing/ready timers must not shift the icon or countdown down.
    rv.setViewVisibility(end,active||(i==7&&a.gemCount>=0)?View.VISIBLE:View.INVISIBLE);
    String status=!a.knownFor(i)?(i==7&&a.gemLevel>0?"Lv "+a.gemLevel+" · ?":"?"):
     a.maxFor(i)&&ready==0?"✓ MAX":ready>0?(I18n.english(ctx)?"Ready":"Klaar"):"—";
    rv.setTextViewText(idle,status);
    rv.setTextColor(idle,ready>0||a.maxFor(i)?GREEN:LAVENDER);
    if(active){
     rv.setChronometer(clock,SystemClock.elapsedRealtime()+finish-now,null,true);
     rv.setChronometerCountDown(clock,true);
     rv.setTextViewText(end,i==7&&a.gemCount>=0?a.gemCount+"/"+a.gemCapacity:AllTimersTestData.compactEnd(ctx,finish,now));
     rv.setTextColor(clock,a.boostedFor(i)?GREEN:GOLD);
    }
    if(i==7&&a.gemCount>=0&&!active)rv.setTextViewText(end,a.gemCount+"/"+a.gemCapacity);
    setTimerOutline(rv,clock,active&&highlight!=null&&highlight.matches(a.key,AllTimersWidgetSettings.CATEGORIES[i],finish));
    Intent tap=new Intent().putExtra("account",a.key);
    if(i==7)tap.putExtra(GemMineActivity.ACCOUNT,a.key);
    rv.setOnClickFillInIntent(group,tap);
   }
   rv.setOnClickFillInIntent(R.id.all_account_row,new Intent().putExtra("account",a.key));
   return rv;
  }
  private int cellId(int slot,String part){
   switch(part){
    case "group":return new int[]{R.id.village_slot_0_group,R.id.village_slot_1_group,R.id.village_slot_2_group,R.id.village_slot_3_group,R.id.village_slot_4_group,R.id.village_slot_5_group,R.id.village_slot_6_group,R.id.village_slot_7_group}[slot];
    case "icon":return new int[]{R.id.village_slot_0_icon,R.id.village_slot_1_icon,R.id.village_slot_2_icon,R.id.village_slot_3_icon,R.id.village_slot_4_icon,R.id.village_slot_5_icon,R.id.village_slot_6_icon,R.id.village_slot_7_icon}[slot];
    case "clock":return new int[]{R.id.village_slot_0_clock,R.id.village_slot_1_clock,R.id.village_slot_2_clock,R.id.village_slot_3_clock,R.id.village_slot_4_clock,R.id.village_slot_5_clock,R.id.village_slot_6_clock,R.id.village_slot_7_clock}[slot];
    case "idle":return new int[]{R.id.village_slot_0_idle,R.id.village_slot_1_idle,R.id.village_slot_2_idle,R.id.village_slot_3_idle,R.id.village_slot_4_idle,R.id.village_slot_5_idle,R.id.village_slot_6_idle,R.id.village_slot_7_idle}[slot];
    case "end":return new int[]{R.id.village_slot_0_end,R.id.village_slot_1_end,R.id.village_slot_2_end,R.id.village_slot_3_end,R.id.village_slot_4_end,R.id.village_slot_5_end,R.id.village_slot_6_end,R.id.village_slot_7_end}[slot];
    default:throw new IllegalArgumentException(part);
   }
  }
  private int dp(int dip){
   return Math.round(dip*ctx.getResources().getDisplayMetrics().density);
  }
  private void setTimerOutline(RemoteViews rv,int viewId,boolean outlined){
   rv.setInt(viewId,"setBackgroundResource",
    outlined?R.drawable.widget_next_timer_border:0);
   rv.setViewPadding(viewId,dp(outlined?4:2),dp(outlined?2:1),
    dp(outlined?4:2),dp(outlined?2:1));
  }
  private void renderSlot(RemoteViews rv,int slot,String category,AllTimersTestData.Account a,
   long now,NextTimerHighlight.Selection highlight){
   long finish;
   int ready;
   boolean maxed,boosted;
   String icon;
   if(AllTimersWidgetSettings.BUILDERS.equals(category)){
    finish=a.builderAt;ready=a.ready;maxed=a.builderMax;boosted=a.builderBoost;icon="⚒";
   }else if(AllTimersWidgetSettings.PETS.equals(category)){
    finish=a.petAt;ready=a.petReady;maxed=a.petMax;boosted=a.petBoost;icon="🐾";
   }else{
    finish=a.labAt;ready=a.labReady;maxed=a.labMax;boosted=a.labBoost;icon="🧙";
   }
   int clock=CLOCKS[slot],idle=IDLES[slot],end=ENDS[slot],marker=ICONS[slot];
   boolean active=showCountdownFrame(finish,now);
   // Hide the whole timer frame in idle/MAX states. Hiding only the Chronometer
   // left a 52-55dp empty column between the icon and its status text.
   rv.setViewVisibility(TIMER_FRAMES[slot],active?View.VISIBLE:View.GONE);
   // Outline only the active countdown, not the entire category or its finish date.
   setTimerOutline(rv,clock,
    active&&highlight!=null&&highlight.matches(a.key,category,finish));
   // Show completed research alongside an active job without hiding its finish.
   // Both the countdown and finish time remain visible in mixed lab states.
   boolean mixedLab=showMixedLabReady(category,ready,finish,now);
   rv.setViewVisibility(READY[slot],mixedLab?View.VISIBLE:View.GONE);
   rv.setTextViewText(READY[slot],ready+"✓");
   rv.setTextColor(READY[slot],GREEN);
   rv.setViewVisibility(end,showEndTime(active,mixedLab)?View.VISIBLE:View.GONE);
   // Do not hide an unsynced completion behind a manually checked MAX flag.
   boolean pendingSync=!active&&ready>0;
   boolean checkedMax=!active&&maxed&&!pendingSync;
   rv.setViewVisibility(clock,active?View.VISIBLE:View.GONE);
   rv.setViewVisibility(idle,active?View.GONE:View.VISIBLE);
   rv.setTextViewText(idle,compactIdleLabel(checkedMax,pendingSync,I18n.english(ctx)));
   if(active)rv.setTextViewText(end,!twoLines&&layoutMode==2?
    AllTimersTestData.endTime(ctx,finish,now):AllTimersTestData.compactEnd(ctx,finish,now));
   if(active){
    // This is the predicted REAL completion time. Never speed the Chronometer
    // by 10x/24x a second time: that multiplier is already in estimateFinish.
    rv.setChronometer(clock,SystemClock.elapsedRealtime()+finish-now,null,true);
    rv.setChronometerCountDown(clock,true);
   }
   rv.setTextViewText(marker,icon); // Original category icon; no lightning glyph.
   rv.setTextColor(marker,ICON);
   rv.setTextColor(clock,active&&boosted?GREEN:GOLD);
   rv.setTextColor(idle,checkedMax?GREEN:pendingSync?GOLD:LAVENDER);
   rv.setTextColor(end,checkedMax?GREEN:pendingSync?GOLD:
    active&&boosted?GREEN:LAVENDER);
  }
  @Override public RemoteViews getLoadingView(){return null;}
  @Override public int getViewTypeCount(){return 5;}
  @Override public long getItemId(int position){
   return position<0||position>=accounts.size()?position:
    ("account:"+accounts.get(position).key).hashCode();
  }
  @Override public boolean hasStableIds(){return true;}
 }
}