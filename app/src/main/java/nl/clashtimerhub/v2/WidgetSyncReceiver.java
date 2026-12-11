package nl.clashtimerhub.v2;
import android.content.*;

/** Widget user actions toggle each floating shortcut independently. */
public final class WidgetSyncReceiver extends BroadcastReceiver {
 static final String TOGGLE="nl.clashtimerhub.v2.WIDGET_TOGGLE_FLOATING";
 static final String TOGGLE_GEM="nl.clashtimerhub.v2.WIDGET_TOGGLE_GEM";
 @Override public void onReceive(Context context,Intent intent){
  if(intent==null)return;
  String action=intent.getAction();
  if(TOGGLE.equals(action))FloatingControls.toggle(context,false);
  else if(TOGGLE_GEM.equals(action))FloatingControls.toggle(context,true);
 }
}
