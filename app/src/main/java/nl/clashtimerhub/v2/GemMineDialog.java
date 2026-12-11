package nl.clashtimerhub.v2;

import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.Context;
import android.os.Build;
import android.view.WindowManager;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;

/** Selecting an account registers collection immediately; single accounts skip the picker. */
final class GemMineDialog {
 private final Context context,dialogContext;
 private final boolean overlay,en;
 private final Runnable done;
 private AlertDialog current;
 GemMineDialog(Context context,boolean overlay,Runnable done){
  this.context=context;this.overlay=overlay;this.done=done;
  Context ui=context;
  if(overlay&&Build.VERSION.SDK_INT>=30){
   WindowManager wm=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);
   if(wm!=null)ui=context.createDisplayContext(wm.getDefaultDisplay()).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
  }
  dialogContext=ui;
  AppData.migrate(context);en=I18n.english(context);
 }
 private String tr(String nl,String eng){return en?eng:nl;}
 private void finish(){dismiss();done.run();}
 void dismiss(){AlertDialog active=current;current=null;if(active!=null)active.dismiss();}
 private void showDialog(AlertDialog.Builder builder){
  dismiss();
  AlertDialog dialog=builder.create();
  current=dialog;
  if(overlay&&dialog.getWindow()!=null)
   dialog.getWindow().setType(Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE);
  dialog.setOnDismissListener(ignored->{if(current==dialog)current=null;});
  dialog.show();
 }
 void show(Intent intent){
  ArrayList<String> accounts=new ArrayList<>();
  try{
   JSONArray raw=new JSONArray(AppData.prefs(context).getString("accounts","[]"));
   int widget=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
   ArrayList<String> selection=widget==AppWidgetManager.INVALID_APPWIDGET_ID||AllTimersWidgetSettings.all(context,widget)?
    null:AllTimersWidgetSettings.savedSelected(context,widget);
   for(int i=0;i<raw.length();i++){String a=raw.optString(i);if(!a.isEmpty()&&!accounts.contains(a)&&(selection==null||selection.contains(a)))accounts.add(a);}
  }catch(Exception ignored){}
  String chosen=intent.getStringExtra(GemMineActivity.ACCOUNT);
  String automatic=automaticAccount(accounts,chosen);
  if(automatic!=null){collect(automatic);return;}
  if(accounts.isEmpty()||chosen!=null){
   Toast.makeText(context,tr("Synchroniseer eerst het account via de normale Sync.","Sync the account using normal Sync first."),Toast.LENGTH_LONG).show();
   finish();return;
  }
  String[] labels=new String[accounts.size()];
  for(int i=0;i<labels.length;i++){
   String a=accounts.get(i);int lvl=GemMineTracker.level(AppData.prefs(context),a);
   labels[i]=AppData.displayName(context,a)+(GemMineForecast.valid(lvl)?" · Lv "+lvl:" · "+tr("Sync nodig","Sync required"));
  }
  showDialog(new AlertDialog.Builder(dialogContext,R.style.GemMineDialog).setTitle(tr("💎 Gem Mine · kies account","💎 Gem Mine · select account"))
   .setItems(labels,(d,w)->collect(accounts.get(w)))
   .setNegativeButton(tr("Annuleren","Cancel"),(d,w)->finish())
   .setOnCancelListener(d->finish()));
 }
 /** An explicit account must still exist; do not silently substitute another. */
 static String automaticAccount(java.util.List<String> accounts,String chosen){
  if(chosen!=null)return accounts.contains(chosen)?chosen:null;
  return accounts.size()==1?accounts.get(0):null;
 }
 private void collect(String account){
  // Selection (or tapping the shortcut for a single account) is the user action.
  // Keep the existing level/export validation and short duplicate-tap protection.
  try{
   if(!GemMineForecast.valid(GemMineTracker.level(AppData.prefs(context),account))){
    Toast.makeText(context,AppData.displayName(context,account)+" · "+tr("Synchroniseer eerst dit account","Sync this account first"),Toast.LENGTH_LONG).show();
    return;
   }
   boolean changed=GemMineTracker.collected(context,account,System.currentTimeMillis());
   Toast.makeText(context,AppData.displayName(context,account)+" · "+(changed?tr("Gem Mine gestart","Gem Mine started"):tr("Timer is al gestart","Timer already started")),Toast.LENGTH_SHORT).show();
  }catch(Exception e){
   Toast.makeText(context,tr("Synchroniseer dit account eerst opnieuw.","Sync this account again first."),Toast.LENGTH_LONG).show();
  }finally{finish();}
 }
}
