package nl.clashtimerhub.v2;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;

/** Explicitly register collection for one account; normal Sync remains separate. */
public final class GemMineActivity extends Activity {
 static final String ACCOUNT="gemMineAccount";
 private boolean en;
 private String tr(String nl,String eng){return en?eng:nl;}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);AppData.migrate(this);en=I18n.english(this);
  ArrayList<String> accounts=new ArrayList<>();
  try{
   JSONArray raw=new JSONArray(AppData.prefs(this).getString("accounts","[]"));
   int widget=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
   ArrayList<String> selection=widget==AppWidgetManager.INVALID_APPWIDGET_ID||AllTimersWidgetSettings.all(this,widget)?
    null:AllTimersWidgetSettings.savedSelected(this,widget);
   for(int i=0;i<raw.length();i++){String a=raw.optString(i);if(!a.isEmpty()&&(selection==null||selection.contains(a)))accounts.add(a);}
  }catch(Exception ignored){}
  String chosen=getIntent().getStringExtra(ACCOUNT);
  if(chosen!=null&&accounts.contains(chosen)){confirm(chosen);return;}
  if(accounts.isEmpty()){
   new AlertDialog.Builder(this,R.style.GemMineDialog).setTitle("Gem Mine")
    .setMessage(tr("Synchroniseer eerst een account via de normale Sync.","Sync an account using the normal Sync first."))
    .setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()).show();return;
  }
  String[] labels=new String[accounts.size()];
  for(int i=0;i<labels.length;i++){
   String a=accounts.get(i);int lvl=GemMineTracker.level(AppData.prefs(this),a);
   labels[i]=AppData.displayName(this,a)+(GemMineForecast.valid(lvl)?" · Lv "+lvl:" · "+tr("Sync nodig","Sync required"));
  }
  new AlertDialog.Builder(this,R.style.GemMineDialog).setTitle(tr("💎 Gem Mine · kies account","💎 Gem Mine · select account"))
   .setItems(labels,(d,w)->confirm(accounts.get(w)))
   .setNegativeButton(tr("Annuleren","Cancel"),(d,w)->finish())
   .setOnCancelListener(d->finish()).show();
 }
 private void confirm(String account){
  int lvl=GemMineTracker.level(AppData.prefs(this),account);
  if(!GemMineForecast.valid(lvl)){
   new AlertDialog.Builder(this,R.style.GemMineDialog).setTitle("Gem Mine · "+AppData.displayName(this,account))
    .setMessage(tr("Het Gem Mine-level ontbreekt. Synchroniseer dit account eerst met een volledige Clash-export.","Gem Mine level is missing. Sync this account with a complete Clash export first."))
    .setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()).show();return;
  }
  GemMineForecast.Result current=GemMineTracker.estimate(this,account,System.currentTimeMillis());
  String status=current==null?"":("\n\n"+tr("Huidige schatting: ","Current estimate: ")+current.gems+"/"+current.capacity+" gems.");
  new AlertDialog.Builder(this,R.style.GemMineDialog).setTitle("💎 "+AppData.displayName(this,account)+" · Lv "+lvl)
   .setMessage(tr("Heb je de gems in Clash opgehaald? Bevestig om alleen voor dit account een nieuwe Gem Mine-timer te starten.",
    "Collected the gems in Clash? Confirm to start a new Gem Mine timer for this account only.")+status)
   .setPositiveButton(tr("Gems opgehaald","Gems collected"),(d,w)->{
    try{
     boolean changed=GemMineTracker.collected(this,account,System.currentTimeMillis());
     Toast.makeText(this,AppData.displayName(this,account)+" · "+(changed?tr("Gem Mine gestart","Gem Mine started"):tr("Timer is al gestart","Timer already started")),Toast.LENGTH_SHORT).show();
    }catch(Exception e){Toast.makeText(this,tr("Synchroniseer dit account eerst opnieuw.","Sync this account again first."),Toast.LENGTH_LONG).show();}
    finish();
   })
   .setNegativeButton(tr("Annuleren","Cancel"),(d,w)->finish()).setOnCancelListener(d->finish()).show();
 }
}
