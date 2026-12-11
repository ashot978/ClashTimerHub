package nl.clashtimerhub.v2;

import android.app.Activity;
import android.os.Bundle;

/** Standalone transparent dialog for direct widget/account taps, not the floating overlay. */
public final class GemMineActivity extends Activity {
 static final String ACCOUNT="gemMineAccount";
 private GemMineDialog dialog;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  dialog=new GemMineDialog(this,false,this::finish);
  dialog.show(getIntent());
 }
 @Override protected void onDestroy(){
  if(dialog!=null)dialog.dismiss();
  super.onDestroy();
 }
}
