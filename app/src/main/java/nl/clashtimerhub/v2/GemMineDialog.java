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

/** One account picker and confirmation flow for both activity and real overlay windows. */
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
   for(int i=0;i<raw.length();i++){String a=raw.optString(i);if(!a.isEmpty()&&(selection==null||selection.contains(a)))accounts.add(a);}
  }catch(Exception ignored){}
  String chosen=intent.getStringExtra(GemMineActivity.ACCOUNT);
  if(chosen!=null&&accounts.contains(chosen)){confirm(chosen);return;}
  if(accounts.isEmpty()){
   showDialog(new AlertDialog.Builder(dialogContext,R.style.GemMineDialog).setTitle("Gem Mine")
    .setMessage(tr("Synchroniseer eerst een account via de normale Sync.","Sync an account using the normal Sync first."))
    .setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()));return;
  }
  String[] labels=new String[accounts.size()];
  for(int i=0;i<labels.length;i++){
   String a=accounts.get(i);int lvl=GemMineTracker.level(AppData.prefs(context),a);
   labels[i]=AppData.displayName(context,a)+(GemMineForecast.valid(lvl)?" · Lv "+lvl:" · "+tr("Sync nodig","Sync required"));
  }
  showDialog(new AlertDialog.Builder(dialogContext,R.style.GemMineDialog).setTitle(tr("💎 Gem Mine · kies account","💎 Gem Mine · select account"))
   .setItems(labels,(d,w)->confirm(accounts.get(w)))
   .setNegativeButton(tr("Annuleren","Cancel"),(d,w)->finish())
   .setOnCancelListener(d->finish()));
 }
 private void confirm(String account){
  int lvl=GemMineTracker.level(AppData.prefs(context),account);
  if(!GemMineForecast.valid(lvl)){
   showDialog(new AlertDialog.Builder(dialogContext,R.style.GemMineDialog).setTitle("Gem Mine · "+AppData.displayName(context,account))
    .setMessage(tr("Het Gem Mine-level ontbreekt. Synchroniseer dit account eerst met een volledige Clash-export.","Gem Mine level is missing. Sync this account with a complete Clash export first."))
    .setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()));return;
  }
  GemMineForecast.Result current=GemMineTracker.estimate(context,account,System.currentTimeMillis());
  String status=current==null?"":("\n\n"+tr("Huidige schatting: ","Current estimate: ")+current.gems+"/"+current.capacity+" gems.");
  showDialog(new AlertDialog.Builder(dialogContext,R.style.GemMineDialog).setTitle("💎 "+AppData.displayName(context,account)+" · Lv "+lvl)
   .setMessage(tr("Heb je de gems in Clash opgehaald? Bevestig om alleen voor dit account een nieuwe Gem Mine-timer te starten.",
    "Collected the gems in Clash? Confirm to start a new Gem Mine timer for this account only.")+status)
   .setPositiveButton(tr("Gems opgehaald","Gems collected"),(d,w)->{
    try{
     boolean changed=GemMineTracker.collected(context,account,System.currentTimeMillis());
     Toast.makeText(context,AppData.displayName(context,account)+" · "+(changed?tr("Gem Mine gestart","Gem Mine started"):tr("Timer is al gestart","Timer already started")),Toast.LENGTH_SHORT).show();
    }catch(Exception e){Toast.makeText(context,tr("Synchroniseer dit account eerst opnieuw.","Sync this account again first."),Toast.LENGTH_LONG).show();}
    finish();
   })
   .setNegativeButton(tr("Annuleren","Cancel"),(d,w)->finish()).setOnCancelListener(d->finish()));
 }
}
