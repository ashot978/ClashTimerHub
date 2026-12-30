package nl.clashtimerhub.v2;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

/** User-controlled one-tap clipboard overlay. Never opens the main activity. */
public final class FloatingSyncService extends Service {
 private WindowManager manager;
 private View bubble,gemBubble;
 private GemMineDialog gemDialog;
 private WindowManager.LayoutParams gemParams;
 private WindowManager.LayoutParams params;
 private static final int CHANNEL_ID=11;
 private View dropTarget;
 private WindowManager.LayoutParams dropParams;
 private final Handler holdHandler=new Handler(Looper.getMainLooper());
 private Runnable holdAction;
 private Runnable pendingTap;
 private long previousTapAt;
 private static final long DOUBLE_TAP_WINDOW_MS=350L;
 static final String ACTION_IMPORT_RESULT="nl.clashtimerhub.v2.FLOATING_IMPORT_RESULT";
 static final String EXTRA_IMPORT_MESSAGE="importMessage";
 static final String EXTRA_IMPORT_SUCCESS="importSuccess";
 private View feedback;
 private Runnable feedbackDismiss;
 private boolean shuttingDown=false;
 // The overlay stays non-focusable except during a user-triggered clipboard read.
 private boolean syncReading=false;
 private boolean readScheduled=false;
 private Runnable focusTimeout;

 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
 private void cancelTap(){
  if(pendingTap!=null)holdHandler.removeCallbacks(pendingTap);
  pendingTap=null;
 }
 private void cancelHold(){
  if(holdAction!=null){holdHandler.removeCallbacks(holdAction);holdAction=null;}
 }
 @Override public void onCreate(){
  super.onCreate();
  if(!Settings.canDrawOverlays(this)){stopSelf();return;}
  if(Build.VERSION.SDK_INT>=26){
   NotificationChannel channel=new NotificationChannel("floating_sync",I18n.tr(this,"Zwevende synchronisatie"),NotificationManager.IMPORTANCE_LOW);
   NotificationManager nm=getSystemService(NotificationManager.class);if(nm!=null)nm.createNotificationChannel(channel);
  }
  Intent open=new Intent(this,MainActivity.class);
  PendingIntent pi=PendingIntent.getActivity(this,12,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Notification.Builder nb=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"floating_sync"):new Notification.Builder(this);
  nb.setSmallIcon(android.R.drawable.ic_menu_upload).setContentTitle("Clash Timer Hub").setContentText(I18n.tr(this,"Tik: sync · Dubbel tik: export · Sleep: verplaatsen")).setContentIntent(pi).setOngoing(true);
  if(Build.VERSION.SDK_INT>=29)startForeground(CHANNEL_ID,nb.build(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
  else startForeground(CHANNEL_ID,nb.build());
  manager=(WindowManager)getSystemService(WINDOW_SERVICE);
  initSyncPosition();
 }
 private void initSyncPosition(){
  int size=dp(52);
  params=new WindowManager.LayoutParams(size,size,Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.LEFT;
  android.util.DisplayMetrics m=getResources().getDisplayMetrics();
  android.content.SharedPreferences preferences=AppData.prefs(this);
  params.x=FloatingButtonPositions.clamp(preferences.getInt("floatingX",m.widthPixels-size),m.widthPixels,size);
  params.y=FloatingButtonPositions.clamp(preferences.getInt("floatingY",m.heightPixels/3),m.heightPixels,size);
  if(FloatingControls.enabled(this,false)&&FloatingControls.enabled(this,true))clampPairAnchor();
 }
 private void addSyncBubble(){
  if(manager==null||bubble!=null||params==null)return;
  TextView view=new TextView(this);view.setText("⚔");view.setTextSize(23);view.setTextColor(Color.WHITE);view.setGravity(Gravity.CENTER);
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff6840a0);bg.setCornerRadius(100);view.setBackground(bg);view.setAlpha(.88f);
  view.setOnTouchListener(new View.OnTouchListener(){
   float startX,startY;int originalX,originalY;boolean moved;
   @Override public boolean onTouch(View v,MotionEvent e){
    switch(e.getActionMasked()){
     case MotionEvent.ACTION_DOWN:
      startX=e.getRawX();startY=e.getRawY();originalX=params.x;originalY=params.y;moved=false;
      cancelHold();
      holdAction=()->{
       if(!moved&&!shuttingDown){
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        disableBubble();
       }
      };
      holdHandler.postDelayed(holdAction,1350);
      return true;
     case MotionEvent.ACTION_MOVE:
      int dx=(int)(e.getRawX()-startX),dy=(int)(e.getRawY()-startY);
      if(Math.abs(dx)>dp(10)||Math.abs(dy)>dp(10)){
       if(!moved){moved=true;cancelHold();cancelTap();showDropTarget();}
      }
      if(moved&&!shuttingDown){
       android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
       int requestedX=originalX+dx,requestedY=originalY+dy;
       if(gemBubble!=null&&gemParams!=null){
        movePair(requestedX,requestedY);
       }else{
        params.x=FloatingButtonPositions.clamp(requestedX,metrics.widthPixels,params.width);
        params.y=FloatingButtonPositions.clamp(requestedY,metrics.heightPixels,params.height);
        if(manager!=null)manager.updateViewLayout(v,params);
       }
       highlightDropTarget();
      }
      return true;
     case MotionEvent.ACTION_UP:
      cancelHold();
      if(shuttingDown)return true;
      if(moved){
       boolean discard=isNearDropTarget();
       hideDropTarget();
       if(discard)disableBubble();
       else AppData.prefs(FloatingSyncService.this).edit().putInt("floatingX",params.x).putInt("floatingY",params.y).apply();
      }else handleTap();
      return true;
     case MotionEvent.ACTION_CANCEL:
      cancelHold();hideDropTarget();return true;
    }
    return false;
   }
  });
  manager.addView(view,params);bubble=view;
  view.getViewTreeObserver().addOnWindowFocusChangeListener(focused->{
   if(focused&&syncReading)scheduleRead();
  });
 }
 /** Reconcile actual windows with the two independent switches. */
 private void reconcileBubbles(){
  if(manager==null||params==null)return;
  if(FloatingControls.enabled(this,false)){
   if(bubble==null&&FloatingControls.enabled(this,true)){
    clampPairAnchor();
    if(gemBubble!=null&&gemParams!=null)movePair(params.x,params.y);
   }
   if(bubble==null)try{addSyncBubble();}
   catch(RuntimeException error){
    AppData.prefs(this).edit().putBoolean(FloatingControls.SYNC,false).commit();
    android.util.Log.w("ClashTimerHub","Sync overlay unavailable",error);
   }
  }else removeSyncBubble();
  if(FloatingControls.enabled(this,true)){
   if(gemBubble==null)addGemBubble();
   else positionGemBubble();
  }else removeGemBubble();
  FloatingControls.refresh(this);
  if(!FloatingControls.any(this))stopSelf();
 }
 private void removeSyncBubble(){
  cancelHold();cancelTap();releaseOverlayFocus();hideDropTarget();clearFeedback();
  if(manager!=null&&bubble!=null)try{manager.removeView(bubble);}catch(RuntimeException ignored){}
  bubble=null;
 }
 private void removeGemBubble(){
  if(gemDialog!=null){gemDialog.dismiss();gemDialog=null;}
  if(manager!=null&&gemBubble!=null)try{manager.removeView(gemBubble);}catch(RuntimeException ignored){}
  gemBubble=null;gemParams=null;
 }
 /** A separate user-controlled collection overlay, with no Activity launch. */
 private void addGemBubble(){
  if(manager==null||params==null)return;
  TextView gem=new TextView(this);
  gem.setText("💎");gem.setTextSize(23);gem.setTextColor(Color.WHITE);gem.setGravity(Gravity.CENTER);
  gem.setContentDescription(I18n.english(this)?"Gem Mine · register collection":"Gem Mine · ophalen registreren");
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff6840a0);bg.setCornerRadius(100);
  gem.setBackground(bg);gem.setAlpha(.88f);
  gemParams=new WindowManager.LayoutParams(params.width,params.height,params.type,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|
   WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  gemParams.gravity=Gravity.TOP|Gravity.LEFT;
  updateGemPosition();
  gem.setOnClickListener(v->{
   if(shuttingDown||syncReading)return;
   cancelTap();
   try{
    if(gemDialog!=null)gemDialog.dismiss();
    gemDialog=new GemMineDialog(this,true,()->{});
    gemDialog.show(new Intent());
   }catch(RuntimeException error){
    android.util.Log.w("ClashTimerHub","Gem Mine overlay could not open",error);
    if(gemDialog!=null){gemDialog.dismiss();gemDialog=null;}
    Toast.makeText(this,I18n.english(this)?"Could not show Gem Mine overlay.":"Kon Gem Mine-overlay niet tonen.",Toast.LENGTH_SHORT).show();
   }
  });
  gem.setOnLongClickListener(v->{
   AppData.prefs(this).edit().putBoolean(FloatingControls.GEM,false).commit();
   reconcileBubbles();return true;
  });
  gem.setOnTouchListener(new View.OnTouchListener(){
   float x,y;int ox,oy;boolean moved;
   @Override public boolean onTouch(View v,MotionEvent event){
    if(bubble!=null||gemParams==null)return false;
    switch(event.getActionMasked()){
     case MotionEvent.ACTION_DOWN:
      x=event.getRawX();y=event.getRawY();ox=gemParams.x;oy=gemParams.y;moved=false;return false;
     case MotionEvent.ACTION_MOVE:
      int dx=(int)(event.getRawX()-x),dy=(int)(event.getRawY()-y);
      if(Math.abs(dx)>dp(10)||Math.abs(dy)>dp(10))moved=true;
      if(!moved)return false;
      v.cancelLongPress();v.setPressed(false);
      android.util.DisplayMetrics m=getResources().getDisplayMetrics();
      gemParams.x=Math.max(0,Math.min(m.widthPixels-gemParams.width,ox+dx));
      gemParams.y=Math.max(0,Math.min(m.heightPixels-gemParams.height,oy+dy));
      try{manager.updateViewLayout(v,gemParams);}catch(RuntimeException ignored){}
      return true;
     case MotionEvent.ACTION_UP:
      if(!moved)return false;
      AppData.prefs(FloatingSyncService.this).edit().putInt("floatingGemX",gemParams.x).putInt("floatingGemY",gemParams.y).apply();
      v.setPressed(false);return true;
     case MotionEvent.ACTION_CANCEL:v.setPressed(false);return moved;
    }
    return false;
   }
  });
  try{manager.addView(gem,gemParams);gemBubble=gem;}
  catch(RuntimeException error){gemParams=null;AppData.prefs(this).edit().putBoolean(FloatingControls.GEM,false).commit();android.util.Log.w("ClashTimerHub","Gem Mine overlay unavailable",error);}
 }
 private void updateGemPosition(){
  if(gemParams==null||params==null)return;
  android.util.DisplayMetrics m=getResources().getDisplayMetrics();
  if(bubble==null){
   android.content.SharedPreferences p=AppData.prefs(this);
   gemParams.x=Math.max(0,Math.min(m.widthPixels-gemParams.width,p.getInt("floatingGemX",params.x)));
   gemParams.y=Math.max(0,Math.min(m.heightPixels-gemParams.height,p.getInt("floatingGemY",params.y)));
   return;
  }
  movePair(params.x,params.y);
 }
 private void clampPairAnchor(){
  android.util.DisplayMetrics m=getResources().getDisplayMetrics();
  int gemWidth=gemParams==null?params.width:gemParams.width;
  int gemHeight=gemParams==null?params.height:gemParams.height;
  params.x=FloatingButtonPositions.pairSyncX(params.x,m.widthPixels,params.width,gemWidth,dp(6));
  params.y=FloatingButtonPositions.clamp(params.y,m.heightPixels,Math.max(params.height,gemHeight));
 }
 private void updateOverlay(View view,WindowManager.LayoutParams layout){
  if(manager==null||view==null||layout==null)return;
  try{manager.updateViewLayout(view,layout);}
  catch(RuntimeException error){android.util.Log.w("ClashTimerHub","Floating overlay position unavailable",error);}
 }
 private void movePair(int x,int y){
  if(params==null||gemParams==null)return;
  int previousGemX=gemParams.x;
  params.x=x;params.y=y;
  clampPairAnchor();
  gemParams.x=FloatingButtonPositions.pairGemX(params.x,params.width,dp(6));
  gemParams.y=params.y;
  if(gemParams.x>previousGemX){
   updateOverlay(gemBubble,gemParams);updateOverlay(bubble,params);
  }else{
   updateOverlay(bubble,params);updateOverlay(gemBubble,gemParams);
  }
 }
 private void positionGemBubble(){
  if(manager==null||gemBubble==null||gemParams==null)return;
  if(bubble!=null)movePair(params.x,params.y);
  else{
   updateGemPosition();updateOverlay(gemBubble,gemParams);
  }
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration config){
  super.onConfigurationChanged(config);
  if(manager==null||params==null||shuttingDown)return;
  int size=dp(52);
  params.width=params.height=size;
  if(gemParams!=null)gemParams.width=gemParams.height=size;
  android.util.DisplayMetrics m=getResources().getDisplayMetrics();
  if(bubble!=null&&gemBubble!=null)movePair(params.x,params.y);
  else if(bubble!=null){
   params.x=FloatingButtonPositions.clamp(params.x,m.widthPixels,size);
   params.y=FloatingButtonPositions.clamp(params.y,m.heightPixels,size);
   updateOverlay(bubble,params);
  }else if(gemBubble!=null){
   gemParams.x=FloatingButtonPositions.clamp(gemParams.x,m.widthPixels,size);
   gemParams.y=FloatingButtonPositions.clamp(gemParams.y,m.heightPixels,size);
   updateOverlay(gemBubble,gemParams);
  }
 }
 private void handleTap(){
  long now=SystemClock.uptimeMillis();
  if(pendingTap!=null&&now-previousTapAt<=DOUBLE_TAP_WINDOW_MS){
   cancelTap();
   previousTapAt=0;
   openExportSettings();
   return;
  }
  cancelTap();
  previousTapAt=now;
  pendingTap=()->{
   pendingTap=null;
   previousTapAt=0;
   if(!shuttingDown)beginOverlaySync();
  };
  holdHandler.postDelayed(pendingTap,DOUBLE_TAP_WINDOW_MS);
 }
 /** The game handles this public Clash of Clans deep link if installed and supported.
  * It never reads or changes game memory. If the game ignores the action,
  * the user can still export manually. */
 private void openExportSettings(){
  try{
   android.net.Uri uri=android.net.Uri.parse("https://link.clashofclans.com/en?action=OpenMoreSettings");
   Intent intent=new Intent(Intent.ACTION_VIEW,uri);
   intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   // Prefer Clash itself to avoid routing the app link through an unrelated browser.
   intent.setPackage("com.supercell.clashofclans");
   if(intent.resolveActivity(getPackageManager())==null)intent.setPackage(null);
   startActivity(intent);
   // Keep the floating sync button unchanged after opening export settings.
  }catch(Exception error){
   android.util.Log.w("ClashTimerHub","Unable to open Clash settings",error);
   Toast.makeText(this,I18n.tr(this,
    "Open Clash zelf: Profiel → Instellingen → Meer instellingen"),
    Toast.LENGTH_SHORT).show();
  }
 }
 private void showDropTarget(){
  if(dropTarget!=null||manager==null)return;
  TextView target=new TextView(this);
  target.setText(I18n.tr(this,"✕  Sleep hierheen om te sluiten"));target.setTextColor(Color.WHITE);
  target.setTextSize(14);target.setGravity(Gravity.CENTER);target.setTypeface(null,android.graphics.Typeface.BOLD);
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff873449);bg.setCornerRadius(dp(28));target.setBackground(bg);
  android.util.DisplayMetrics m=getResources().getDisplayMetrics();
  int w=Math.min(m.widthPixels-dp(24),dp(240)),h=dp(55);
  dropParams=new WindowManager.LayoutParams(w,h,params.type,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
   PixelFormat.TRANSLUCENT);
  dropParams.gravity=Gravity.TOP|Gravity.START;
  dropParams.x=Math.max(0,(m.widthPixels-w)/2);dropParams.y=Math.max(0,m.heightPixels-dp(140));
  try{manager.addView(target,dropParams);dropTarget=target;}
  catch(RuntimeException e){android.util.Log.w("ClashTimerHub","Cannot show discard target",e);}
 }
 private boolean isNearDropTarget(){
  if(dropTarget==null||dropParams==null||params==null)return false;
  int dx=params.x+params.width/2-(dropParams.x+dropParams.width/2);
  int dy=params.y+params.height/2-(dropParams.y+dropParams.height/2);
  return (long)dx*dx+(long)dy*dy<(long)dp(145)*dp(145);
 }
 private void highlightDropTarget(){
  if(dropTarget instanceof TextView){
   boolean near=isNearDropTarget();
   TextView text=(TextView)dropTarget;
   text.setText(I18n.tr(this,near?"✕  Laat los om te sluiten":"✕  Sleep hierheen om te sluiten"));
   ((GradientDrawable)text.getBackground()).setColor(near?0xffcc304f:0xff873449);
  }
 }
 private void hideDropTarget(){
  if(manager!=null&&dropTarget!=null){
   try{manager.removeView(dropTarget);}catch(RuntimeException ignored){}
  }
  dropTarget=null;dropParams=null;
 }
 private void disableBubble(){
  if(shuttingDown)return;
  AppData.prefs(this).edit().putBoolean(FloatingControls.SYNC,false).commit();
  reconcileBubbles();
  Toast.makeText(this,I18n.tr(this,"Zwevende plakknop uitgeschakeld"),Toast.LENGTH_SHORT).show();
 }
 /** Temporarily focus the small floating window to read the clipboard.
  * No Activity is launched: Clash remains visible during a one-tap Sync.
  * The overlay always returns to NOT_FOCUSABLE for the chat keyboard.
  */
 private void beginOverlaySync(){
  if(shuttingDown||syncReading||manager==null||bubble==null||params==null)return;
  syncReading=true;readScheduled=false;
  try{
   bubble.setFocusableInTouchMode(true);
   params.flags&=~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
   params.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
   manager.updateViewLayout(bubble,params);
   bubble.requestFocus();
   if(bubble.hasWindowFocus())scheduleRead();
   focusTimeout=()->{
    if(syncReading)finishOverlaySync(false,I18n.english(this)?
     "Clipboard focus unavailable. Try again.":"Klembordfocus niet beschikbaar. Probeer opnieuw.");
   };
   holdHandler.postDelayed(focusTimeout,1800L);
  }catch(Exception error){
   android.util.Log.w("ClashTimerHub","Overlay clipboard focus denied",error);
   finishOverlaySync(false,I18n.english(this)?
    "Unable to access clipboard focus.":"Kon klembordfocus niet verkrijgen.");
  }
 }
 private void scheduleRead(){
  if(!syncReading||readScheduled)return;
  readScheduled=true;
  holdHandler.postDelayed(()->readClipboardOnOverlay(0),80L);
 }
 private void readClipboardOnOverlay(int attempt){
  if(shuttingDown||!syncReading)return;
  if(bubble==null||!bubble.hasWindowFocus()){
   if(attempt<6)holdHandler.postDelayed(()->readClipboardOnOverlay(attempt+1),100L);
   return;
  }
  try{
   android.content.ClipboardManager clipboard=
    (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   android.content.ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
   if(clip==null||clip.getItemCount()==0){
    if(attempt<4){
     holdHandler.postDelayed(()->readClipboardOnOverlay(attempt+1),120L);
     return;
    }
    finishOverlaySync(false,I18n.english(this)?
     "Clipboard unavailable. Copy Clash JSON and tap Sync again.":
     "Klembord niet beschikbaar. Kopieer de Clash-JSON en tik opnieuw op Sync.");
    return;
   }
   CharSequence value=clip.getItemAt(0).coerceToText(this);
   if(value==null||value.length()==0){
    finishOverlaySync(false,I18n.english(this)?
     "Clipboard is empty. Copy Clash JSON first.":
     "Klembord is leeg. Kopieer eerst de Clash-JSON.");
    return;
   }
   finishOverlaySync(true,QuickSyncImporter.importJson(this,value.toString(),clip.getDescription().getTimestamp()));
  }catch(Exception error){
   android.util.Log.w("ClashTimerHub","Focused overlay import failed",error);
   finishOverlaySync(false,error.getMessage()==null?
    (I18n.english(this)?"Import failed.":"Import mislukt."):error.getMessage());
  }
 }
 private void releaseOverlayFocus(){
  if(focusTimeout!=null)holdHandler.removeCallbacks(focusTimeout);
  focusTimeout=null;syncReading=false;readScheduled=false;
  if(manager!=null&&bubble!=null&&params!=null){
   params.flags|=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
   try{manager.updateViewLayout(bubble,params);}
   catch(RuntimeException error){android.util.Log.w("ClashTimerHub","Restore overlay focus failed",error);}
   bubble.setFocusableInTouchMode(false);
  }
 }
 private void finishOverlaySync(boolean success,String message){
  if(!syncReading)return;
  releaseOverlayFocus();
  if(shuttingDown)return;
  flashBubble(success);
  showFeedback(success?message:
   (I18n.english(this)?"Sync failed\n":"Synchronisatie mislukt\n")+
    (message==null?"":message),success);
 }
 private void showFeedback(String message,boolean success){
  clearFeedback();
  // Accept both real and literal newlines from older exports; never print \\n on screen.
  String normalized=I18n.tr(this,(message==null?"":message).replace("\\n","\n").trim()).replace("⚗",WidgetV7.LAB_ICON);
  String[] parts=normalized.split("\n",3);
  String first=parts.length>0?parts[0]:"",last=parts.length>1?parts[1]:"";
  int marker=first.indexOf(" ✓ ");
  String title=I18n.tr(this,success&&marker>0?"✓ "+first.substring(0,marker).trim():
   success?"✓ Synchronisatie gelukt":"⚠ Synchronisatie mislukt");
  String details=success&&marker>0?first.substring(marker+3).trim():first;
  if(details.endsWith(")")){
   int open=details.indexOf(" (");
   if(open>0)details=details.substring(0,open)+"  ·  "+details.substring(open+2,details.length()-1);
  }
  if(last.isEmpty()&&parts.length>2)last=parts[2];
  if(manager==null||params==null){
   Toast.makeText(this,normalized,Toast.LENGTH_LONG).show();return;
  }
  LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
  card.setPadding(dp(12),dp(8),dp(12),dp(8));
  // The account title does not need a second wizard: the lab count has it.
  TextView heading=new TextView(this);heading.setText(title);heading.setTextColor(Color.WHITE);
  heading.setTextSize(13);heading.setTypeface(null,android.graphics.Typeface.BOLD);
  heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
  card.addView(heading);
  if(!details.isEmpty()){
   TextView meta=new TextView(this);meta.setText(details);meta.setTextColor(0xffe7ddeb);
   meta.setTextSize(11);meta.setSingleLine(true);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
   card.addView(meta);
  }
  if(!last.isEmpty()){
   TextView subtitle=new TextView(this);subtitle.setText(last);subtitle.setTextSize(10);
   subtitle.setTextColor(0xffc5e3d6);subtitle.setMaxLines(2);
   subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
   card.addView(subtitle);
  }
  GradientDrawable bg=new GradientDrawable();
  bg.setColor(success?0xe0204135:0xe0442435);
  bg.setStroke(dp(1),success?0xff65ba94:0xffd66b84);
  bg.setCornerRadius(dp(12));card.setBackground(bg);
  android.util.DisplayMetrics m=getResources().getDisplayMetrics();
  int width=Math.min(dp(295),m.widthPixels-dp(24));
  WindowManager.LayoutParams popup=new WindowManager.LayoutParams(width,WindowManager.LayoutParams.WRAP_CONTENT,
   params.type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
   WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|
   WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  popup.gravity=Gravity.TOP|Gravity.START;
  popup.x=Math.max(dp(8),Math.min(m.widthPixels-width-dp(8),params.x+params.width/2-width/2));
  popup.y=params.y+params.height+dp(8);
  if(popup.y>m.heightPixels-dp(125))popup.y=Math.max(dp(8),params.y-dp(105));
  try{
   manager.addView(card,popup);feedback=card;
   feedbackDismiss=this::clearFeedback;
   holdHandler.postDelayed(feedbackDismiss,3200);
  }catch(RuntimeException e){
   Toast.makeText(this,normalized,Toast.LENGTH_LONG).show();
  }
 }
 private void clearFeedback(){
  if(feedbackDismiss!=null)holdHandler.removeCallbacks(feedbackDismiss);
  feedbackDismiss=null;
  if(feedback!=null&&manager!=null){
   try{manager.removeView(feedback);}catch(RuntimeException ignored){}
  }
  feedback=null;
 }
 private void flashBubble(boolean success){
  if(!(bubble instanceof TextView))return;
  TextView text=(TextView)bubble;
  // Keep the laboratory icon visible even during a success or error flash.
  GradientDrawable shape=(GradientDrawable)text.getBackground();
  shape.setColor(success?0xff267c57:0xffa33b53);
  text.postDelayed(()->{
   if(bubble==text){
    shape.setColor(0xff6840a0);
   }
  },1200);
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(!Settings.canDrawOverlays(this)||!FloatingControls.any(this)){stopSelf();return START_NOT_STICKY;}
  reconcileBubbles();
  if(intent!=null&&ACTION_IMPORT_RESULT.equals(intent.getAction())&&!shuttingDown&&bubble!=null){
   boolean success=intent.getBooleanExtra(EXTRA_IMPORT_SUCCESS,false);
   String message=intent.getStringExtra(EXTRA_IMPORT_MESSAGE);
   flashBubble(success);
   showFeedback(success?message:
    I18n.tr(this,"Synchronisatie mislukt\n")+(message==null?"":message),success);
  }
  return START_STICKY;
 }
 @Override public void onDestroy(){
  shuttingDown=true;
  removeGemBubble();removeSyncBubble();
  // Do not overwrite the latest requested state: a rapid OFF -> ON may
  // have already started a replacement service while this one is stopping.
  WidgetV7.updateAll(this);
  AllTimersTestWidget.updateSyncStatus(this);
  super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}

