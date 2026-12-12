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
 static String gemIdleLabel(boolean known,boolean full,boolean english){
  return !known?"?":full?(english?"Full":"Vol"):"—";
 }
 /** Same completion/active count format for both villages. */
 static String builderCountLabel(int ready,int active){return ready+"✓ "+active+"⚒";}
 /** Only research has an inline mixed-completion badge. Builder counts live in their own field. */
 static boolean showBuilderBaseReadyBadge(int category,int ready,long finish,long now){
  return category==5&&ready>0&&showCountdownFrame(finish,now);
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
  private boolean[] visible;
  Factory(Context c,int id){ctx=c;widgetId=id;}
  @Override public void onCreate(){onDataSetChanged();}
  @Override public void onDataSetChanged(){
   AllTimersTestData.Snapshot snapshot=AllTimersTestData.load(ctx);
   accounts.clear();
   accounts.addAll(AllTimersWidgetSettings.visibleAccounts(ctx,widgetId,snapshot));
   columns=AllTimersWidgetSettings.order(ctx,widgetId);
   layoutMode=AllTimersTestWidget.layoutMode(ctx,widgetId);
   visible=AllTimersWidgetSettings.visibility(ctx,widgetId);
  }
  @Override public void onDestroy(){accounts.clear();}
  @Override public int getCount(){return accounts.size();}
  @Override public RemoteViews getViewAt(int position){
   if(position<0||position>=accounts.size())return null;
   AllTimersTestData.Account a=accounts.get(position);
   long now=System.currentTimeMillis();
   boolean combined=AllTimersWidgetSettings.villageVisible(visible,1);
   boolean wide=layoutMode==2;
   boolean home=AllTimersWidgetSettings.villageVisible(visible,0);
   boolean pairedWide=combined&&wide&&home;
   int layout=combined?
    (wide?(pairedWide?R.layout.widget_all_timers_combined_wide:R.layout.widget_all_timers_bb_only_wide):
      layoutMode==1?R.layout.widget_all_timers_combined_compact:R.layout.widget_all_timers_combined_narrow):
    (wide?R.layout.widget_all_timers_account_wide:
      layoutMode==1?R.layout.widget_all_timers_account_compact:R.layout.widget_all_timers_account_narrow);
   RemoteViews rv=new RemoteViews(ctx.getPackageName(),layout);
   NextTimerHighlight.Selection highlight=NextTimerHighlight.find(accounts,visible,now);
   Intent accountTap=new Intent().putExtra("account",a.key);
   if(combined){
    rv.setViewVisibility(R.id.all_account_row,home?View.VISIBLE:View.GONE);
    rv.setInt(R.id.all_account_row,"setBackgroundResource",0);
    if(pairedWide){
     rv.setViewVisibility(R.id.bb_only_name,View.GONE);
    }else{
     // Compact/narrow layouts need a header for the count; BB-only widgets
     // reuse their existing account-name row rather than adding another row.
     rv.setViewVisibility(R.id.bb_header,!home||visible[4]?View.VISIBLE:View.GONE);
     rv.setTextViewText(R.id.bb_only_name,home?"Builder Base":AppData.displayName(ctx,a.key));
     rv.setViewVisibility(R.id.bb_only_name,View.VISIBLE);
    }
    rv.setTextViewText(R.id.bb_builder_count,builderCountLabel(a.bbBuilderReady,a.bbBuilders));
    rv.setViewVisibility(R.id.bb_builder_count,visible[4]?View.VISIBLE:pairedWide?View.INVISIBLE:View.GONE);
    rv.setContentDescription(R.id.bb_builder_count,"Builder Base · "+builderCountLabel(a.bbBuilderReady,a.bbBuilders));
    rv.setOnClickFillInIntent(R.id.bb_builder_count,accountTap);
    rv.setOnClickFillInIntent(R.id.all_combined_row,accountTap);
    rv.setOnClickFillInIntent(R.id.bb_only_name,accountTap);
    rv.setViewVisibility(R.id.bb_row_0,AllTimersWidgetSettings.builderBaseRowVisible(visible,wide,0)?View.VISIBLE:View.GONE);
    if(!wide)rv.setViewVisibility(R.id.bb_row_1,AllTimersWidgetSettings.builderBaseRowVisible(visible,false,1)?View.VISIBLE:View.GONE);
    for(int slot=0;slot<4;slot++){
     int category=pairedWide?AllTimersWidgetSettings.pairedBuilderBaseCategory(columns,slot):slot+4;
     renderBuilderBaseSlot(rv,slot,category,a,now,highlight,wide,pairedWide);
    }
   }
   if(home){
    // Use the existing Home Village layout, renderer, order, helper summary and builder count.
    rv.setTextViewText(R.id.all_account_name,AppData.displayName(ctx,a.key));
    rv.setTextViewText(R.id.all_account_builders,builderCountLabel(a.ready,a.builders));
    rv.setViewVisibility(R.id.all_account_builders,visible[0]?View.VISIBLE:pairedWide?View.INVISIBLE:View.GONE);
    boolean helpers=visible[3];
    rv.setTextViewText(R.id.all_account_helpers,helpers&&!a.helpers.isEmpty()?a.helpers:"");
    rv.setTextColor(R.id.all_account_helpers,GOLD);
    setTimerOutline(rv,R.id.all_account_helpers,
     helpers&&highlight!=null&&highlight.matches(a.key,NextTimerHighlight.HELPERS,a.helperNext));
    for(int slot=0;slot<3;slot++){
     int category=java.util.Arrays.asList(AllTimersWidgetSettings.CATEGORIES).indexOf(columns[slot]);
     boolean show=category>=0&&visible[category];
     rv.setViewVisibility(GROUPS[slot],show?View.VISIBLE:pairedWide?View.INVISIBLE:View.GONE);
     if(show)renderSlot(rv,slot,columns[slot],a,now,highlight);
     rv.setOnClickFillInIntent(GROUPS[slot],accountTap);
    }
    rv.setOnClickFillInIntent(R.id.all_account_row,accountTap);
   }
   return rv;
  }

  private static final int[] BB_GROUPS={R.id.bb_slot_0_group,R.id.bb_slot_1_group,R.id.bb_slot_2_group,R.id.bb_slot_3_group};
  private static final int[] BB_ICONS={R.id.bb_slot_0_icon,R.id.bb_slot_1_icon,R.id.bb_slot_2_icon,R.id.bb_slot_3_icon};
  private static final int[] BB_CLOCKS={R.id.bb_slot_0_clock,R.id.bb_slot_1_clock,R.id.bb_slot_2_clock,R.id.bb_slot_3_clock};
  private static final int[] BB_FRAMES={R.id.bb_slot_0_timer_frame,R.id.bb_slot_1_timer_frame,R.id.bb_slot_2_timer_frame,R.id.bb_slot_3_timer_frame};
  private static final int[] BB_IDLES={R.id.bb_slot_0_idle,R.id.bb_slot_1_idle,R.id.bb_slot_2_idle,R.id.bb_slot_3_idle};
  private static final int[] BB_ENDS={R.id.bb_slot_0_end,R.id.bb_slot_1_end,R.id.bb_slot_2_end,R.id.bb_slot_3_end};
  private static final int[] BB_READY={R.id.bb_slot_0_ready,R.id.bb_slot_1_ready,R.id.bb_slot_2_ready,R.id.bb_slot_3_ready};
  /** Same inline icon + countdown + finish time layout as Home Village. */
  private void renderBuilderBaseSlot(RemoteViews rv,int slot,int i,AllTimersTestData.Account a,long now,
    NextTimerHighlight.Selection highlight,boolean wide,boolean pairedWide){
   int group=BB_GROUPS[slot],clock=BB_CLOCKS[slot],idle=BB_IDLES[slot],end=BB_ENDS[slot],marker=BB_ICONS[slot];
   rv.setViewVisibility(group,visible[i]?View.VISIBLE:pairedWide?View.INVISIBLE:View.GONE);
   if(!visible[i])return;
   String[] icons={"⚒","🧙","🕰","💎"};
   String[] labels={"Builders","Research","Clock Tower","Gem Mine"};
   long finish=a.finishFor(i);
   int ready=a.readyFor(i);
   boolean active=showCountdownFrame(finish,now),gem=i==7,known=a.knownFor(i);
   rv.setTextViewText(marker,icons[i-4]);
   rv.setTextColor(marker,ICON);
   rv.setContentDescription(group,gem?(I18n.english(ctx)?"Gem Mine · estimated · tap to register collection":"Gem Mine · schatting · tik om ophalen te registreren"):labels[i-4]);
   rv.setViewVisibility(BB_FRAMES[slot],active?View.VISIBLE:View.GONE);
   rv.setViewVisibility(clock,active?View.VISIBLE:View.GONE);
   rv.setViewVisibility(idle,active?View.GONE:View.VISIBLE);
   rv.setViewVisibility(end,active?View.VISIBLE:View.GONE);
   // Gem Mine shows only its icon, countdown and end time; no count/capacity badge.
   boolean badge=showBuilderBaseReadyBadge(i,ready,finish,now);
   rv.setViewVisibility(BB_READY[slot],badge?View.VISIBLE:View.GONE);
   rv.setTextViewText(BB_READY[slot],gem?"":ready+"✓");
   rv.setTextColor(BB_READY[slot],GREEN);
   String status=gem?gemIdleLabel(known,ready>0,I18n.english(ctx)):
    !known?"?":compactIdleLabel(a.maxFor(i)&&ready==0,ready>0,I18n.english(ctx));
   rv.setTextViewText(idle,status);
   rv.setTextColor(idle,ready>0?GOLD:a.maxFor(i)?GREEN:LAVENDER);
   if(active){
    rv.setChronometer(clock,SystemClock.elapsedRealtime()+finish-now,null,true);
    rv.setChronometerCountDown(clock,true);
    rv.setTextViewText(end,pairedWide&&slot==0?
     new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(new java.util.Date(finish)):
     wide?AllTimersTestData.endTime(ctx,finish,now):AllTimersTestData.compactEnd(ctx,finish,now));
    boolean boosted=gem?a.gemBoostUntil>now:a.boostedFor(i);
    rv.setTextColor(clock,boosted?GREEN:GOLD);
    rv.setTextColor(end,boosted?GREEN:LAVENDER);
   }
   setTimerOutline(rv,clock,active&&highlight!=null&&highlight.matches(a.key,AllTimersWidgetSettings.CATEGORIES[i],finish));
   Intent tap=new Intent().putExtra("account",a.key);
   if(gem)tap.putExtra(GemMineActivity.ACCOUNT,a.key);
   rv.setOnClickFillInIntent(group,tap);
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
   if(active)rv.setTextViewText(end,layoutMode==2?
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
  @Override public int getViewTypeCount(){return 9;}
  @Override public long getItemId(int position){
   return position<0||position>=accounts.size()?position:
    ("account:"+accounts.get(position).key).hashCode();
  }
  @Override public boolean hasStableIds(){return true;}
 }
}