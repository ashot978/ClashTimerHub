package nl.clashtimerhub.v2;
import android.app.*;
import android.content.*;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Only notification receiver for normal and Potion-affected upgrades. */
public final class BuilderAlarm extends android.content.BroadcastReceiver {
 public static void sendTest(Context ctx){
  NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
  if(nm==null)return;
  if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
    !=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
  if(Build.VERSION.SDK_INT>=26)
   nm.createNotificationChannel(new NotificationChannel(TimerWidget.CHANNEL,
    I18n.tr(ctx,"Upgrade meldingen"),NotificationManager.IMPORTANCE_HIGH));
  PendingIntent open=PendingIntent.getActivity(ctx,99,new Intent(ctx,MainActivity.class),
   PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder n=Build.VERSION.SDK_INT>=26?new Notification.Builder(ctx,TimerWidget.CHANNEL):new Notification.Builder(ctx);
  n.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(I18n.tr(ctx,"Clash Timer Hub · Testmelding"))
   .setContentText(I18n.tr(ctx,"Meldingen werken! Dit is een test vanuit de app."))
   .setAutoCancel(true).setContentIntent(open);
  nm.notify(880099,n.build());
 }
 /** Shared validation of the delivered alarm against the currently tracked timer. */
 static final class CurrentAlarm {
  final JSONObject row;
  final long finish;
  CurrentAlarm(JSONObject row,long finish){this.row=row;this.finish=finish;}
 }
 static CurrentAlarm currentAlarm(Context ctx,SharedPreferences prefs,Intent intent){
  String ac=intent.getStringExtra("account"),cat=intent.getStringExtra("category"),
   id=intent.getStringExtra("id"),name=intent.getStringExtra("name");
  long source=intent.getLongExtra("sourceFinish",0L),scheduled=intent.getLongExtra("finish",0L);
  int pos=intent.getIntExtra("row",-1);
  if(ac==null||cat==null||id==null||name==null||source<=0||scheduled<=0)return null;
  try{
   JSONArray upgrades=BuilderBaseTimers.alarmRows(ctx,prefs);
   for(int i=0;i<upgrades.length();i++){
    if(pos>=0&&i!=pos&&!BuilderBaseTimers.isReminder(cat))continue;
    JSONObject row=upgrades.optJSONObject(i);if(row==null)continue;
    if(!ac.equals(row.optString("account"))||!cat.equals(row.optString("category"))
     ||(!BuilderBaseTimers.isReminder(cat)&&!name.equals(row.optString("name")))||source!=row.optLong("finish",0L)
     ||!id.equals(row.optString("id","row-"+i)))continue;
    long current=UpgradeForecast.finish(ctx,row);
    return AlarmTiming.matchesForecast(scheduled,current)?new CurrentAlarm(row,current):null;
   }
  }catch(Exception e){android.util.Log.w("ClashTimerHub","Upgrade alert validation failed",e);}
  return null;
 }
 @Override public void onReceive(Context ctx,Intent intent){
  if(intent==null)return;
  if("nl.clashtimerhub.v2.TEST_SCHEDULED_ALARM".equals(intent.getAction())){sendTest(ctx);return;}
  // Older unboosted alarms have no action; after upgrade only V2 is valid.
  if(!TimerWidget.UPGRADE_ACTION.equals(intent.getAction()))return;
  android.content.SharedPreferences prefs=AppData.prefs(ctx);
  boolean early=intent.getBooleanExtra("early",false);
  if(!prefs.getBoolean("notifyEnabled",true)||(!early&&!prefs.getBoolean("notifyOnFinish",true)))return;
  int lead=Math.max(0,Math.min(10080,prefs.getInt("notifyLeadMinutes",15)));
  if(early&&lead<=0)return;
  String ac=intent.getStringExtra("account"),cat=intent.getStringExtra("category"),
   id=intent.getStringExtra("id"),name=intent.getStringExtra("name");
  long source=intent.getLongExtra("sourceFinish",0L),finish=intent.getLongExtra("finish",0L);
  int pos=intent.getIntExtra("row",-1);
  if(ac==null||cat==null||id==null||name==null||source<=0||finish<=0)return;
  if(!CategoryNotificationSettings.enabled(prefs,cat))return;
  long now=System.currentTimeMillis();
  if(early&&(now+60000L<finish-lead*60000L||now>=finish))return;
  if(!BuilderBaseTimers.isReminder(cat)&&finish<=prefs.getLong("ack_"+ac,0L))return;
  boolean gem=CategoryNotificationSettings.GEM_MINE.equals(cat);
  if(gem&&GemMineTracker.notified(prefs,ac,id,early))return;
  CurrentAlarm current=currentAlarm(ctx,prefs,intent);
  if(current==null)return;
  String resolvedName=ClashNames.displayName(current.row);
  // All completion notifications must wait for the calculated timer end.
  // Never drop a premature alarm if it still represents the current timer.
  if(!early&&AlarmTiming.completion(System.currentTimeMillis(),finish,current.finish)==AlarmTiming.Decision.RETRY){
   TimerWidget.retryCompletion(ctx,intent);
   return;
  }
  if(Build.VERSION.SDK_INT>=33&&ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
    !=android.content.pm.PackageManager.PERMISSION_GRANTED)return;
  NotificationManager nm=(NotificationManager)ctx.getSystemService(Context.NOTIFICATION_SERVICE);
  if(nm==null)return;
  if(Build.VERSION.SDK_INT>=26)
   nm.createNotificationChannel(new NotificationChannel(TimerWidget.CHANNEL,
    I18n.tr(ctx,"Upgrade meldingen"),NotificationManager.IMPORTANCE_HIGH));
  // A separate notification per upgrade; only copy changes, not scheduling.
  boolean english=I18n.english(ctx);
  String title=NotificationCopy.title(AppData.displayName(ctx,ac),early,english);
  String text=NotificationCopy.body(resolvedName,early,english,finish-now);
  if(gem){
   title=AppData.displayName(ctx,ac)+(english?(early?" · Gem Mine almost full":" · Gem Mine full"):(early?" · Gem Mine bijna vol":" · Gem Mine vol"));
   text=early?NotificationCopy.body("Gem Mine",true,english,finish-now):(english?"Collect your gems in Clash (estimated)":"Haal je gems op in Clash (geschat)");
  }
  Intent open=new Intent(ctx,MainActivity.class).setAction("nl.clashtimerhub.v2.OPEN_UPGRADE_"+id);
  open.putExtra("openAccount",ac);
  PendingIntent click=PendingIntent.getActivity(ctx,("click:"+ac+":"+cat+":"+id).hashCode(),open,
   PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder note=Build.VERSION.SDK_INT>=26?
   new Notification.Builder(ctx,TimerWidget.CHANNEL):new Notification.Builder(ctx);
  note.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title)
   .setContentText(text).setAutoCancel(true).setContentIntent(click);
  nm.notify(("unified:"+ac+":"+cat+":"+id+":"+pos+":"+early).hashCode(),note.build());
  if(gem)GemMineTracker.markNotified(prefs,ac,id,early);
  TimerWidget.update(ctx);
 }
}

