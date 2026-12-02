package nl.clashtimerhub.v2;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.appopen.AppOpenAd;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * One Play-managed non-consumable entitlement: remove_ads.
 *
 * Only a PURCHASED item returned by Google Play grants Premium.
 * A previously confirmed Premium entitlement is cached for instant
 * startup. Premium accounts only reconcile silently after an app update,
 * periodically, or after a new purchase; never at every app start.
 * Play Store promo codes can be redeemed outside the app; non-Premium
 * accounts query Play on foreground entry to discover those purchases.
 */
final class Monetization {
 private static final String TAG="ClashPremium";
 private static final String PRODUCT="remove_ads";
 private static final String TEST_APP_OPEN="ca-app-pub-3940256099942544/9257395921";
 private static final long STARTUP_TIMEOUT_MS=6500L;
 // Bound each Billing operation independently of the ad/startup overlay.
 private static final long BILLING_TIMEOUT_MS=8000L;
 private static final long PREMIUM_RECHECK_MS=24L*60L*60L*1000L;
 private static final long[] REDEEM_RETRY_MS={2000L,5000L,10000L,20000L};
 // Six scheduled checks: immediately and after 8, 16, 24, 32, 40 seconds.
 private static final long REDEEM_POLL_INTERVAL_MS=8000L;
 private static final int REDEEM_POLL_CHECKS=6;
 private enum Status { CHECKING, FREE, PREMIUM, UNVERIFIED, PENDING }

 private final Activity activity;
 private final Runnable refresh;
 private final SharedPreferences prefs;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private BillingClient billing;
 private final ConsentInformation consent;
 private final Set<String> acknowledging=new HashSet<>();
 private Status status;
 private boolean resumed,closed,connecting,queryInFlight,queryAgain,redeemReturn;
 private boolean startAdEligible,loading,consentRequested,consentReady,consentShowing,adRequested,adShowing,adDisplayed;
 private int billingGeneration,queryGeneration,retriesLeft,missingConfirmations;
 private int redeemChecksRemaining;
 private boolean redeemNotFound,redeemPollingStarted,ownedRecoveryPending,purchaseFlowActive;
 private Runnable finishStartup;
 private View foregroundOverlay;
 private ProductDetails product;
 private ProductDetails.OneTimePurchaseOfferDetails offer;
 private String billingDiagnosis="";
 private long lastPurchaseCheckAt;
 private final Runnable timeout=this::finish;
 private final Runnable billingTimeout=this::onBillingTimeout;
 private final Runnable retry=this::retryPurchaseCheck;
 private final Runnable redeemPoll=this::pollRedeemedPurchase;
 private final Runnable ownedRecovery=this::recoverAlreadyOwned;
 private final Runnable checkoutRecovery=this::recoverReturnedCheckout;
 private final Runnable confirmMissing=this::confirmMissingPurchase;

 Monetization(Activity activity,Runnable refresh){
  this.activity=activity;
  this.refresh=refresh;
  prefs=activity.getSharedPreferences("playMonetization",Activity.MODE_PRIVATE);
  status=prefs.getBoolean("adFree",false)?Status.PREMIUM:Status.CHECKING;
  // Do not lose the return marker if the OS kills our activity in Play Store.
  redeemReturn=prefs.getBoolean("awaitingRedeem",false);
  ownedRecoveryPending=redeemReturn&&prefs.getBoolean("awaitingOwnedRecovery",false);
  consent=UserMessagingPlatform.getConsentInformation(activity);
  billing=createBillingClient();
  if(!BuildConfig.ISOLATED_PREVIEW)PremiumSyncWorker.schedule(activity.getApplicationContext());
 }

 boolean enabled(){return true;}
 boolean isPremium(){return status==Status.PREMIUM;}
 boolean premiumStatusPending(){return status==Status.CHECKING;}
 boolean redemptionNotConfirmed(){return status==Status.UNVERIFIED||status==Status.PENDING;}
 boolean canOpenPurchase(){
  return PremiumEntitlementPolicy.canOpenPurchase(isPremium(),status==Status.PENDING,
   purchaseFlowActive,ownedRecoveryPending);
 }
 String purchaseActionText(){
  if(offer!=null)return text("Eenmalig · geen abonnement · ","One-time · no subscription · ")+offer.getFormattedPrice();
  return text("Open het Google Play-betaalvenster","Open Google Play checkout");
 }
 private BillingClient createBillingClient(){
  final int generation=++billingGeneration;
  return BillingClient.newBuilder(activity.getApplicationContext())
   .setListener((result,purchases)->onMain(()->{
    if(generation==billingGeneration)purchasesUpdated(result,purchases);
   }))
   .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
   .enableAutoServiceReconnection()
   .build();
 }
 String billingDiagnosis(){
  String last=billingDiagnosis;
  if(lastPurchaseCheckAt>0){
   String time=java.text.DateFormat.getTimeInstance(java.text.DateFormat.MEDIUM)
    .format(new java.util.Date(lastPurchaseCheckAt));
   last=text("Laatste controle om ","Last checked at ")+time+" · "+last;
  }
  if(connecting||queryInFlight){
   String progress=connecting?text("Verbinding maken met Google Play…","Connecting to Google Play…"):
    text("Aankopen ophalen…","Fetching purchases…");
   return last.isEmpty()?progress:progress+"\n"+last;
  }
  return last.isEmpty()?text("Nog geen aankoopcontrole afgerond.","No purchase check completed yet."):last;
 }

 boolean shouldGateStartup(boolean newInstance,Intent intent){
  boolean fullAppLaunch=intent!=null
   &&!Intent.ACTION_SEND.equals(intent.getAction())
   &&!Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction());
  startAdEligible=newInstance&&fullAppLaunch&&!redeemReturn&&eligibleEntry();
  return startAdEligible;
 }

 private boolean eligibleEntry(){
  if(isPremium()||redemptionNotConfirmed())return false;
  int starts=prefs.getInt("launcherStarts",0);
  if(starts<Integer.MAX_VALUE)starts++;
  prefs.edit().putInt("launcherStarts",starts).apply();
  return ColdStartAdPolicy.cooldownElapsed(System.currentTimeMillis(),
   prefs.getLong("lastAdShownAt",0));
 }

 void renderLoading(){activity.setContentView(createLoadingView());}

 private LinearLayout createLoadingView(){
  LinearLayout screen=new LinearLayout(activity);
  screen.setOrientation(LinearLayout.VERTICAL);
  screen.setGravity(Gravity.CENTER);
  screen.setPadding(24,24,24,24);
  screen.setBackgroundColor(0xff160f25);
  TextView title=new TextView(activity);
  title.setText("CLASH TIMER HUB");title.setTextSize(24);
  title.setTextColor(0xffffd88a);title.setGravity(Gravity.CENTER);
  screen.addView(title);
  ProgressBar progress=new ProgressBar(activity);screen.addView(progress);
  TextView subtitle=new TextView(activity);
  subtitle.setText(text("App wordt gestart…","Starting app…"));
  subtitle.setTextColor(Color.WHITE);subtitle.setGravity(Gravity.CENTER);
  screen.addView(subtitle);
  Button skip=new Button(activity);
  skip.setText(text("Doorgaan","Continue"));
  skip.setOnClickListener(v->skipStartup());
  screen.addView(skip);
  return screen;
 }

 void onResume(){
  resumed=true;
  // A background verification may have revoked locally cached Premium.
  // Reflect that status silently; never interrupt an existing screen or show an ad.
  if(isPremium()&&!prefs.getBoolean("adFree",false)){
   status=Status.FREE;
   refresh.run();
  }
  retriesLeft=REDEEM_RETRY_MS.length;
  // Some devices resume the activity just before onPurchasesUpdated arrives.
  if(purchaseFlowActive){
   handler.removeCallbacks(checkoutRecovery);
   handler.postDelayed(checkoutRecovery,1500L);
   return;
  }
  // Confirmed Premium always starts instantly. Rechecks never gate startup.
  if(isPremium()){
   if(redeemReturn)clearRedemption();
   if(premiumRecheckDue())connectAndCheck(); // silent, never gates the UI or ads
   return;
  }
  // Always recheck on return from Play, even if the original 40-second
  // window expired or Android recreated the Activity.
  if(redeemReturn){
   if(status!=Status.PENDING)updateStatus(Status.UNVERIFIED);
   // An already-owned result may arrive just before the payment UI closes.
   // Let Play finish updating its cache before reconnecting in the foreground.
   if(ownedRecoveryPending)scheduleOwnedRecovery();
   else startRedeemPolling();
   return;
  }
  // Keep a useful status visible during retries. An unknown or pending
  // entitlement is not proof that the user is Free.
  if(!redemptionNotConfirmed()){
   status=Status.CHECKING;
   refresh.run();
  }
  connectAndCheck();
 }

 void onPause(){
  resumed=false;
  handler.removeCallbacks(retry);
  // Time spent entering a code in the Play Store is not verification time.
  // Keep the durable redemption marker, but restart the checks on return.
  handler.removeCallbacks(redeemPoll);
  handler.removeCallbacks(ownedRecovery);
  handler.removeCallbacks(checkoutRecovery);
  redeemChecksRemaining=0;
  redeemPollingStarted=false;
  handler.removeCallbacks(confirmMissing);
  missingConfirmations=0;
  if(loading&&!adShowing&&!consentShowing)finish();
 }

 void beginStartup(Runnable next){
  if(closed)return;
  finishStartup=next;
  loading=true;
  if(isPremium()||redeemReturn||redemptionNotConfirmed()){finish();return;}
  handler.postDelayed(timeout,STARTUP_TIMEOUT_MS);
  prepareConsent();
  maybeShowAd();
 }

 void beginForegroundEntry(){
  if(closed||!resumed||loading||isPremium()||redeemReturn||!eligibleEntry())return;
  FrameLayout root=activity.findViewById(android.R.id.content);
  if(root==null)return;
  foregroundOverlay=createLoadingView();
  root.addView(foregroundOverlay,new FrameLayout.LayoutParams(-1,-1));
  finishStartup=()->{};
  loading=true;
  consentRequested=false;consentReady=false;adRequested=false;adDisplayed=false;
  handler.postDelayed(timeout,STARTUP_TIMEOUT_MS);
  prepareConsent();
  maybeShowAd();
 }

 void skipStartup(){if(!adShowing&&!consentShowing)finish();}

 private void finish(){
  handler.removeCallbacks(timeout);
  loading=false;
  if(foregroundOverlay!=null){
   FrameLayout root=activity.findViewById(android.R.id.content);
   if(root!=null)root.removeView(foregroundOverlay);
   foregroundOverlay=null;
  }
  Runnable next=finishStartup;finishStartup=null;
  if(!closed&&next!=null)next.run();
 }

 private void prepareConsent(){
  if(consentRequested||isPremium())return;
  consentRequested=true;
  consent.requestConsentInfoUpdate(activity,new ConsentRequestParameters.Builder().build(),
   ()->onMain(()->{
    if(closed)return;
    refresh.run();
    if(!loading||isPremium())return;
    if(consent.canRequestAds()){consentReady=true;maybeShowAd();}
    else if(resumed&&consent.isConsentFormAvailable()){
     UserMessagingPlatform.loadConsentForm(activity,form->onMain(()->{
      if(!loading||!resumed||isPremium())return;
      consentShowing=true;
      handler.removeCallbacks(timeout);
      form.show(activity,error->onMain(()->{
       consentShowing=false;
       if(consent.canRequestAds()){consentReady=true;maybeShowAd();}
       else finish();
      }));
     }),error->onMain(this::finish));
    }else finish();
   }),error->onMain(()->{if(loading)finish();}));
 }

 private boolean mayShowAd(){
  return !closed&&loading&&resumed&&!activity.isFinishing()&&!activity.isDestroyed()
   &&status==Status.FREE&&!redeemReturn&&consentReady&&consent.canRequestAds()
   &&!adDisplayed;
 }

 private void maybeShowAd(){
  if(!loading||isPremium())return;
  if(!mayShowAd()||adRequested)return;
  adRequested=true;
  new Thread(()->MobileAds.initialize(activity.getApplicationContext(),ignored->onMain(()->{
   if(!mayShowAd())return;
   AppOpenAd.load(activity,TEST_APP_OPEN,new AdRequest.Builder().build(),
    new AppOpenAd.AppOpenAdLoadCallback(){
     @Override public void onAdLoaded(AppOpenAd ad){onMain(()->{
      if(!mayShowAd())return;
      adDisplayed=true;adShowing=true;
      handler.removeCallbacks(timeout);
      ad.setFullScreenContentCallback(new FullScreenContentCallback(){
       @Override public void onAdShowedFullScreenContent(){
        prefs.edit().putLong("lastAdShownAt",System.currentTimeMillis()).apply();
       }
       @Override public void onAdDismissedFullScreenContent(){onMain(()->{adShowing=false;finish();});}
       @Override public void onAdFailedToShowFullScreenContent(AdError error){onMain(()->{adShowing=false;finish();});}
      });
      try{ad.show(activity);}catch(RuntimeException error){adShowing=false;finish();}
     });}
     @Override public void onAdFailedToLoad(LoadAdError error){onMain(Monetization.this::finish);}
    });
  })),"cth-test-ads").start();
 }

 private boolean premiumRecheckDue(){
  return PremiumEntitlementPolicy.isDue(
   System.currentTimeMillis(),prefs.getLong("premiumLastCheckedAt",0L),
   prefs.getInt("premiumLastCheckedVersion",-1),BuildConfig.VERSION_CODE,
   PREMIUM_RECHECK_MS);
 }
 private void confirmMissingPurchase(){
  if(!closed&&resumed&&!queryInFlight&&isPremium())queryPurchases();
 }

 private void armBillingTimeout(){
  handler.removeCallbacks(billingTimeout);
  handler.postDelayed(billingTimeout,BILLING_TIMEOUT_MS);
 }

 private void resetBillingClient(){
  // Retire the entire client: a delayed callback from an expired query or
  // connection must not overwrite a newer verified purchase.
  ++billingGeneration;
  ++queryGeneration;
  connecting=false;
  queryInFlight=false;
  queryAgain=false;
  product=null;offer=null;
  acknowledging.clear();
  handler.removeCallbacks(billingTimeout);
  BillingClient old=billing;
  try{old.endConnection();}catch(RuntimeException ex){Log.w(TAG,"Closing Billing client",ex);}
  billing=createBillingClient();
 }

 private void verificationFailed(String diagnosis){
  billingDiagnosis=diagnosis;
  lastPurchaseCheckAt=System.currentTimeMillis();
  Log.w(TAG,diagnosis);
  missingConfirmations=0;
  handler.removeCallbacks(confirmMissing);
  if(!isPremium())updateStatus(Status.UNVERIFIED);
  scheduleRedeemRetry();
  refresh.run();
  if(loading&&!adShowing&&!consentShowing)finish();
 }

 private void onBillingTimeout(){
  if(closed||(!connecting&&!queryInFlight))return;
  resetBillingClient();
  verificationFailed(text("Google Play reageert niet (timeout).","Google Play did not respond (timeout)."));
 }

 private void connectAndCheck(){
  if(closed||purchaseFlowActive||BuildConfig.ISOLATED_PREVIEW)return;
  if(connecting)return;
  if(billing.isReady()){queryPurchases();queryProduct();return;}
  if(queryInFlight){
   // A previous connection disappeared while a query was outstanding.
   resetBillingClient();
  }
  connecting=true;
  final int generation=billingGeneration;
  armBillingTimeout();
  if(!isPremium())refresh.run();
  try{
   billing.startConnection(new BillingClientStateListener(){
    @Override public void onBillingSetupFinished(BillingResult result){onMain(()->{
     if(generation!=billingGeneration||!connecting)return;
     handler.removeCallbacks(billingTimeout);
     connecting=false;
     if(ok(result)){queryPurchases();queryProduct();}
     else{
      resetBillingClient();
      verificationFailed(text("Verbinding met Google Play mislukt. Foutcode: ","Google Play connection failed. Response code: ")+result.getResponseCode());
     }
    });}
    @Override public void onBillingServiceDisconnected(){onMain(()->{
     if(generation!=billingGeneration)return;
     // Keep the purchase listener alive until checkout returns.
     if(purchaseFlowActive)return;
     resetBillingClient();
     verificationFailed(text("Google Play-verbinding verbroken.","Google Play disconnected."));
    });}
   });
  }catch(RuntimeException ex){
   resetBillingClient();
   Log.w(TAG,"Starting Billing connection",ex);
   verificationFailed(text("Google Play-verbinding mislukt.","Google Play connection failed."));
  }
 }

 private void queryPurchases(){
  if(closed||purchaseFlowActive)return;
  if(!billing.isReady()){
   if(!connecting)connectAndCheck();
   return;
  }
  if(queryInFlight){queryAgain=true;return;}
  queryInFlight=true;
  final int generation=++queryGeneration;
  armBillingTimeout();
  if(!isPremium())refresh.run();
  try{
   billing.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
    .setProductType(BillingClient.ProductType.INAPP).build(),
    (result,purchases)->onMain(()->{
     if(closed||generation!=queryGeneration)return;
     handler.removeCallbacks(billingTimeout);
     queryInFlight=false;
    if(ok(result)&&purchases!=null){
     boolean owned=false,pending=false;
     int matches=0;
     for(Purchase purchase:purchases){
      if(!purchase.getProducts().contains(PRODUCT))continue;
      matches++;
      if(purchase.getPurchaseState()==Purchase.PurchaseState.PURCHASED){
       owned=true;
       acknowledge(purchase);
      }else if(purchase.getPurchaseState()==Purchase.PurchaseState.PENDING)pending=true;
     }
     lastPurchaseCheckAt=System.currentTimeMillis();
     billingDiagnosis=(owned?text("Premium-aankoop bevestigd.","Premium purchase confirmed."):
      pending?text("Premium-aankoop in behandeling.","Premium purchase pending."):
      text("Google Play vindt geen actieve Premium-aankoop.","Google Play found no active Premium purchase."))
      +" ("+text("aankopen: ","purchases: ")+purchases.size()+", remove_ads: "+matches+")";
     Log.i(TAG,billingDiagnosis);
     if(owned){
      missingConfirmations=0;
      handler.removeCallbacks(confirmMissing);
      prefs.edit()
       .putLong("premiumLastCheckedAt",System.currentTimeMillis())
       .putInt("premiumLastCheckedVersion",BuildConfig.VERSION_CODE).apply();
      clearRedemption();
      redeemNotFound=false;
      retriesLeft=0;
      handler.removeCallbacks(retry);
      updateStatus(Status.PREMIUM);
     }else if(isPremium()){
      // No refund-driven downgrade after a single empty list or a pending item.
      // Keep instant Premium UI while checking a second successful Play result.
      if(pending){
       missingConfirmations=0;
       handler.removeCallbacks(confirmMissing);
      }else{
       missingConfirmations++;
       if(PremiumEntitlementPolicy.canRevoke(
         true,missingConfirmations>=1,missingConfirmations>=2)){
        prefs.edit().putBoolean("adFree",false)
         .putLong("premiumLastCheckedAt",System.currentTimeMillis())
         .putInt("premiumLastCheckedVersion",BuildConfig.VERSION_CODE).apply();
        status=Status.FREE;
        missingConfirmations=0;
        handler.removeCallbacks(confirmMissing);
        // No ad is shown midway through an existing foreground session.
       }else{
        handler.removeCallbacks(confirmMissing);
        if(resumed)handler.postDelayed(confirmMissing,2500L);
       }
      }
     }else{
      missingConfirmations=0;
      if(pending){
       updateStatus(Status.PENDING);
       scheduleRedeemRetry();
      }else if(PremiumEntitlementPolicy.keepRedemptionOpen(
        redeemReturn,resumed,redeemPollingStarted,redeemChecksRemaining)){
       // A successful but empty query is expected while the code is being
       // entered. Never consume the return marker while Play is open.
       updateStatus(Status.UNVERIFIED);
      }else{
       redeemNotFound=redeemReturn||redeemNotFound;
       clearRedemption();
       handler.removeCallbacks(retry);
       updateStatus(Status.FREE);
      }
     }
    }else{
     // A failed query is never evidence that Premium is absent.
     resetBillingClient();
     verificationFailed(text("Aankoopcontrole mislukt. Google Play-code: ","Purchase check failed. Google Play response code: ")+result.getResponseCode());
     return;
    }
    refresh.run();
    if(queryAgain){
     queryAgain=false;
     queryPurchases();
    }else if(loading){
     if((isPremium()||redemptionNotConfirmed())&&!adShowing&&!consentShowing)finish();
     else maybeShowAd();
    }
   }));
  }catch(RuntimeException ex){
   resetBillingClient();
   Log.w(TAG,"Querying Billing purchases",ex);
   verificationFailed(text("Google Play-aankoopcontrole mislukt.","Google Play purchase check failed."));
  }
 }

 private void scheduleRedeemRetry(){
  // Explicit redemptions use their own fixed-interval, lifecycle-aware
  // polling window, not the general transient-error backoff.
  if(redeemReturn||retriesLeft<=0||!resumed||closed)return;
  int index=REDEEM_RETRY_MS.length-retriesLeft;
  long delay=REDEEM_RETRY_MS[Math.min(index,REDEEM_RETRY_MS.length-1)];
  retriesLeft--;
  handler.removeCallbacks(retry);
  handler.postDelayed(retry,delay);
 }

 private void retryPurchaseCheck(){if(resumed&&!closed&&!redeemReturn)connectAndCheck();}

 private void startRedeemPolling(){
  if(closed||!resumed||!redeemReturn||isPremium()||purchaseFlowActive)return;
  handler.removeCallbacks(retry);
  handler.removeCallbacks(redeemPoll);
  handler.removeCallbacks(ownedRecovery);
  ownedRecoveryPending=false;
  prefs.edit().remove("awaitingOwnedRecovery").apply();
  // Recreate even an idle, connected client. This mirrors reopening the
  // app after a Play cache refresh and discards pre-redemption queries.
  resetBillingClient();
  redeemPollingStarted=true;
  redeemChecksRemaining=REDEEM_POLL_CHECKS;
  pollRedeemedPurchase();
 }

 private void pollRedeemedPurchase(){
  if(closed||!resumed||isPremium()||purchaseFlowActive||!redeemReturn||redeemChecksRemaining<=0)return;
  if(!PremiumEntitlementPolicy.canStartRedeemCheck(
     resumed,redeemChecksRemaining,connecting,queryInFlight)){
   // Do not spend one of the six attempts on an already running request.
   // The separate Billing watchdog guarantees that a stuck request expires.
   handler.postDelayed(redeemPoll,REDEEM_POLL_INTERVAL_MS);
   return;
  }
  redeemChecksRemaining--;
  if(redeemChecksRemaining>0)
   handler.postDelayed(redeemPoll,REDEEM_POLL_INTERVAL_MS);
  refresh.run();
  connectAndCheck();
 }

 private void clearRedemption(){
  redeemReturn=false;
  redeemChecksRemaining=0;
  redeemPollingStarted=false;
  ownedRecoveryPending=false;
  handler.removeCallbacks(redeemPoll);
  handler.removeCallbacks(ownedRecovery);
  prefs.edit().remove("awaitingRedeem").remove("awaitingOwnedRecovery").apply();
 }

 // Play may return ITEM_ALREADY_OWNED when queryPurchasesAsync still has
 // stale local data. This response prompts Play to refresh its own cache.
 // Do not grant the entitlement from the error code: obtain the actual
 // PURCHASED remove_ads transaction and acknowledge it as usual.
 private void onAlreadyOwned(){
  if(closed||isPremium())return;
  finishCheckout();
  redeemReturn=true;
  ownedRecoveryPending=true;
  redeemNotFound=false;
  redeemPollingStarted=false;
  redeemChecksRemaining=0;
  handler.removeCallbacks(retry);
  handler.removeCallbacks(redeemPoll);
  prefs.edit().putBoolean("awaitingRedeem",true)
   .putBoolean("awaitingOwnedRecovery",true).apply();
  billingDiagnosis=text("Google Play meldt dat je Premium al bezit. Aankoop wordt opnieuw opgehaald.",
   "Google Play reports you already own Premium. Refreshing purchase details.");
  lastPurchaseCheckAt=System.currentTimeMillis();
  Log.i(TAG,"ITEM_ALREADY_OWNED: reconciling purchase after Play cache update");
  updateStatus(Status.UNVERIFIED);
  refresh.run();
  if(resumed)scheduleOwnedRecovery();
 }

 private void scheduleOwnedRecovery(){
  handler.removeCallbacks(ownedRecovery);
  handler.postDelayed(ownedRecovery,750L);
 }

 private void recoverAlreadyOwned(){
  if(closed||!resumed||!ownedRecoveryPending||isPremium())return;
  // Some devices show the already-owned message before giving focus back.
  // Wait until the user dismisses it before recreating the Billing client.
  if(!activity.hasWindowFocus()){
   scheduleOwnedRecovery();
   return;
  }
  startRedeemPolling();
 }

 private void updateStatus(Status next){
  if(status==next)return;
  status=next;
  boolean premium=next==Status.PREMIUM;
  // Preserve old verified Premium grants through app updates and offline use.
  if(premium){
   missingConfirmations=0;
   handler.removeCallbacks(confirmMissing);
   prefs.edit().putBoolean("adFree",true)
    .putLong("premiumLastCheckedAt",System.currentTimeMillis())
    .putInt("premiumLastCheckedVersion",BuildConfig.VERSION_CODE).apply();
   adRequested=false;
   if(loading&&!adShowing)finish();
  }
  refresh.run();
 }

 private void purchasesUpdated(BillingResult result,List<Purchase> purchases){
  if(closed)return;
  final boolean returnedFromCheckout=purchaseFlowActive;
  finishCheckout();
  if(ok(result)&&purchases!=null){
   for(Purchase purchase:purchases){
    if(!purchase.getProducts().contains(PRODUCT))continue;
    if(purchase.getPurchaseState()==Purchase.PurchaseState.PURCHASED){
     acknowledge(purchase);
     updateStatus(Status.PREMIUM);
     clearRedemption();redeemNotFound=false;retriesLeft=0;
     handler.removeCallbacks(retry);
    }else if(purchase.getPurchaseState()==Purchase.PurchaseState.PENDING&&!isPremium()){
     updateStatus(Status.PENDING);
    }
   }
   if(returnedFromCheckout&&!isPremium()&&redeemReturn){
    if(resumed)startRedeemPolling();
   }else connectAndCheck();
  }else if(result.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED){
   onAlreadyOwned();
  }else{
   if(result.getResponseCode()!=BillingClient.BillingResponseCode.USER_CANCELED)
    toast(text("Aankoop niet afgerond.","Purchase not completed."));
   if(returnedFromCheckout&&redeemReturn&&resumed&&!isPremium())startRedeemPolling();
   refresh.run();
  }
 }

 private void queryProduct(){
  if(!BuildConfig.MONETIZATION_TEST_PURCHASES||!billing.isReady())return;
  final int generation=billingGeneration;
  QueryProductDetailsParams params=QueryProductDetailsParams.newBuilder().setProductList(
   Collections.singletonList(QueryProductDetailsParams.Product.newBuilder()
    .setProductId(PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build();
  billing.queryProductDetailsAsync(params,(result,details)->onMain(()->{
   if(closed||generation!=billingGeneration)return;
   product=null;offer=null;
   if(ok(result)){
    for(ProductDetails detail:details.getProductDetailsList()){
     if(!PRODUCT.equals(detail.getProductId()))continue;
     ProductDetails.OneTimePurchaseOfferDetails candidate=detail.getOneTimePurchaseOfferDetails();
     if(candidate!=null){product=detail;offer=candidate;break;}
    }
   }
   refresh.run();
  }));
 }

 String statusText(){
  if(isPremium())return text("Premium actief","Premium active");
  if(status==Status.CHECKING)return text("Google Play controleert je aankoop…","Checking purchase with Google Play…");
  if(status==Status.PENDING)return text("Je aankoop is nog in behandeling bij Google Play.","Your purchase is pending in Google Play.");
  if(ownedRecoveryPending)return text("Je bezit Premium al. Aankoop wordt opnieuw opgehaald…",
   "You already own Premium. Refreshing purchase details…");
  if(status==Status.UNVERIFIED&&redeemReturn&&(redeemChecksRemaining>0||connecting||queryInFlight))
   return text("Code wordt gecontroleerd. Poging ","Checking your code. Attempt ")
    +Math.min(REDEEM_POLL_CHECKS,Math.max(1,REDEEM_POLL_CHECKS-redeemChecksRemaining))
    +"/"+REDEEM_POLL_CHECKS+".";
  if(status==Status.UNVERIFIED&&redeemReturn)
   return text("Google Play kon de code niet bevestigen. Probeer opnieuw.","Google Play could not confirm the code. Try again.");
  if(status==Status.UNVERIFIED)return text("Premium nog niet bevestigd. Controleer je Google Play-account of probeer opnieuw.","Premium not confirmed yet. Check your Google Play account or try again.");
  if(offer==null)return text("Google Play is nog niet beschikbaar","Google Play not ready");
  return text("Eenmalig · geen abonnement · ","One-time · no subscription · ")+offer.getFormattedPrice();
 }

 private void finishCheckout(){
  purchaseFlowActive=false;
  handler.removeCallbacks(checkoutRecovery);
 }

 private void recoverReturnedCheckout(){
  if(closed||!resumed||!purchaseFlowActive)return;
  // Never retire the Billing client while a Play dialog still owns focus.
  if(!activity.hasWindowFocus()){
   handler.postDelayed(checkoutRecovery,1500L);
   return;
  }
  finishCheckout();
  if(!isPremium()&&redeemReturn)startRedeemPolling();
  refresh.run();
 }

 void purchase(){
  if(closed||!resumed||!canOpenPurchase())return;
  if(!billing.isReady()||offer==null||product==null){
   toast(text("Google Play wordt verbonden. Probeer zo opnieuw.","Connecting to Google Play. Try again shortly."));
   // Do not restart the verification window while product details load.
   if(!connecting&&!queryInFlight)connectAndCheck();
   return;
  }
  BillingFlowParams.ProductDetailsParams.Builder line=BillingFlowParams.ProductDetailsParams.newBuilder()
   .setProductDetails(product);
  if(offer.getOfferToken()!=null&&!offer.getOfferToken().isEmpty())
   line.setOfferToken(offer.getOfferToken());
  // Suspend polling and invalidate the old query, but retain the purchase listener.
  handler.removeCallbacks(retry);
  handler.removeCallbacks(redeemPoll);
  handler.removeCallbacks(ownedRecovery);
  handler.removeCallbacks(billingTimeout);
  ++queryGeneration;
  queryInFlight=false;queryAgain=false;
  redeemReturn=true;
  redeemPollingStarted=false;
  redeemChecksRemaining=0;
  prefs.edit().putBoolean("awaitingRedeem",true).apply();
  purchaseFlowActive=true;
  try{
   BillingResult result=billing.launchBillingFlow(activity,BillingFlowParams.newBuilder()
    .setProductDetailsParamsList(Collections.singletonList(line.build())).build());
   if(result.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)onAlreadyOwned();
   else if(!ok(result)){
    finishCheckout();
    toast(text("Aankoop kon niet worden gestart.","Could not start purchase."));
    startRedeemPolling();
   }else if(purchaseFlowActive&&resumed){
    handler.postDelayed(checkoutRecovery,15000L);
   }
  }catch(RuntimeException ex){
   finishCheckout();
   Log.w(TAG,"Opening Google Play checkout",ex);
   toast(text("Aankoop kon niet worden gestart.","Could not start purchase."));
   startRedeemPolling();
  }
  refresh.run();
 }

 void redeemCode(){
  if(isPremium()||status==Status.PENDING||purchaseFlowActive||ownedRecoveryPending)return;
  try{
   Intent intent=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://play.google.com/redeem"));
   // Persist before launching Play, even if Android kills our Activity.
   redeemReturn=true;
   redeemNotFound=false;
   redeemPollingStarted=false;
   redeemChecksRemaining=0;
   handler.removeCallbacks(redeemPoll);
   handler.removeCallbacks(retry);
   prefs.edit().putBoolean("awaitingRedeem",true).apply();
   activity.startActivity(intent);
   updateStatus(Status.UNVERIFIED);
   // onResume starts verification when the user has left the Play Store.
  }catch(RuntimeException error){
   clearRedemption();
   restore();
   toast(text("Kan Google Play niet openen.","Could not open Google Play."));
  }
 }

 // Compatibility with old settings actions. Does not grant Premium locally.
 void checkRedeemedCode(){restore();}
 void restore(){
  if(closed||!resumed||purchaseFlowActive||BuildConfig.ISOLATED_PREVIEW)return;
  toast(text("Aankoopcontrole gestart.","Checking your Google Play purchases."));
  handler.removeCallbacks(retry);
  retriesLeft=REDEEM_RETRY_MS.length;
  // A deliberate retry starts a fresh Billing session, even when the
  // old connection is idle. No need to close and reopen the entire app.
  if(redeemReturn){
   if(ownedRecoveryPending)scheduleOwnedRecovery();
   else startRedeemPolling();
   refresh.run();
   return;
  }
  resetBillingClient();
  if(status==Status.FREE)updateStatus(Status.CHECKING);
  connectAndCheck();
  refresh.run();
 }

 boolean privacyOptionsRequired(){
  return !isPremium()&&consent.getPrivacyOptionsRequirementStatus()
   ==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
 }
 void showPrivacyOptions(){
  if(!resumed||!privacyOptionsRequired())return;
  UserMessagingPlatform.showPrivacyOptionsForm(activity,error->onMain(()->{
   if(error!=null)toast(text("Privacyopties niet beschikbaar.","Privacy options unavailable."));
   refresh.run();
  }));
 }

 private void acknowledge(Purchase purchase){
  if(purchase.isAcknowledged()||!acknowledging.add(purchase.getPurchaseToken()))return;
  String token=purchase.getPurchaseToken();
  final int generation=billingGeneration;
  billing.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build(),
   result->onMain(()->{
    if(generation!=billingGeneration)return;
    acknowledging.remove(token);
    if(!ok(result))Log.w(TAG,"Purchase acknowledgement returned "+result.getResponseCode());
   }));
 }

 void close(){
  closed=true;resumed=false;
  handler.removeCallbacksAndMessages(null);
  finishStartup=null;
  if(foregroundOverlay!=null){
   FrameLayout root=activity.findViewById(android.R.id.content);
   if(root!=null)root.removeView(foregroundOverlay);
  }
  billing.endConnection();
 }

 private static boolean ok(BillingResult result){
  return result.getResponseCode()==BillingClient.BillingResponseCode.OK;
 }
 private void onMain(Runnable runnable){
  if(Looper.myLooper()==Looper.getMainLooper()){if(!closed)runnable.run();}
  else handler.post(()->{if(!closed)runnable.run();});
 }
 private String text(String nl,String en){return I18n.english(activity)?en:nl;}
 private void toast(String message){
  if(resumed&&!closed)Toast.makeText(activity,message,Toast.LENGTH_SHORT).show();
 }
}
