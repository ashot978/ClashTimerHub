package nl.clashtimerhub.v2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/** Both overlay shortcuts have independent persistent switches. */
final class FloatingControls {
 static final String SYNC="floatingEnabled",GEM="floatingGemEnabled";
 private FloatingControls(){}
 static String key(boolean gem){return gem?GEM:SYNC;}
 static boolean enabled(Context ctx,boolean gem){return AppData.prefs(ctx).getBoolean(key(gem),false);}
 static boolean any(Context ctx){return enabled(ctx,false)||enabled(ctx,true);}
 static void toggle(Context ctx,boolean gem){
  boolean previous=enabled(ctx,gem);
  if(!previous&&!Settings.canDrawOverlays(ctx)){
   try{
    Intent permission=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+ctx.getPackageName()));
    permission.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    ctx.startActivity(permission);
   }catch(RuntimeException ignored){}
   Toast.makeText(ctx,I18n.english(ctx)?"Allow display over other apps, then tap the button again.":"Sta weergave over andere apps toe en tik daarna opnieuw op de knop.",Toast.LENGTH_LONG).show();
   return;
  }
  SharedPreferences prefs=AppData.prefs(ctx);
  if(!prefs.edit().putBoolean(key(gem),!previous).commit())return;
  Intent service=new Intent(ctx,FloatingSyncService.class);
  try{
   if(any(ctx)){
    if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(service);
    else ctx.startService(service);
   }else ctx.stopService(service);
  }catch(RuntimeException error){
   prefs.edit().putBoolean(key(gem),previous).commit();
   Toast.makeText(ctx,I18n.english(ctx)?"Could not change floating button.":"Kon zwevende knop niet aanpassen.",Toast.LENGTH_LONG).show();
  }
  refresh(ctx);
 }
 static void refresh(Context ctx){
  WidgetV7.updateAll(ctx);
  AllTimersTestWidget.updateSyncStatus(ctx);
 }
}
