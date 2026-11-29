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
 private static final long PREMIUM_RECHECK_MS=24L*60L*60L*1000L;
 private static final long[] REDEEM_RETRY_MS={2000L,5000L,10000L,20000L};
 private enum Status { CHECKING, FREE, PREMIUM }

 private final Activity activity;
 private final Runnable refresh;
 private final SharedPreferences prefs;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final BillingClient billing;
 private final ConsentInformation consent;
 private final Set<String> acknowledging=new HashSet<>();
 private Status status;
 private boolean resumed,closed,connecting,queryInFlight,queryAgain,redeemReturn;
 private boolean startAdEligible,loading,consentRequested,consentReady,consentShowing,adRequested,adShowing,adDisplayed;
 private int queryGeneration,retriesLeft,missingConfirmations;
 private int retryIndex;
 private Runnable finishStartup;
 private View foregroundOverlay;
 private ProductDetails product;
 private ProductDetails.OneTimePurchaseOfferDetails offer;
 private String billingDiagnosis="Niet gecontroleerd";
 private final Runnable timeout=this::finish;
 private final Runnable retry=this::retryPurchaseCheck;
 private final Runnable confirmMissing=this::confirmMissingPurchase;

 Monetization(Activity activity,Runnable refresh){
  this.activity=activity;
  this.refresh=refresh;
  prefs=activity.getSharedPreferences("playMonetization",Activity.MODE_PRIVATE);
  status=prefs.getBoolean("adFree",false)?Status.PREMIUM:Status.CHECKING;
  // Do not lose the return marker if the OS kills our activity in Play Store.
  redeemReturn=prefs.getBoolean("awaitingRedeem",false);
  consent=UserMessagingPlatform.getConsentInformation(activity);
  billing=BillingClient.newBuilder(activity.getApplicationContext())
   .setListener((result,purchases)->onMain(()->purchasesUpdated(result,purchases)))
   .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
   .enableAutoServiceReconnection()
   .build();
  if(!BuildConfig.ISOLATED_PREVIEW)PremiumSyncWorker.schedule(activity.getApplicationContext());
 }

 boolean enabled(){return true;}
 boolean isPremium(){return status==Status.PREMIUM;}
 boolean premiumStatusPending(){return status==Status.CHECKING;}
 boolean redemptionNotConfirmed(){return false;}
 String billingDiagnosis(){return billingDiagnosis;}

 boolean shouldGateStartup(boolean newInstance,Intent intent){
  boolean fullAppLaunch=intent!=null
   &&!Intent.ACTION_SEND.equals(intent.getAction())
   &&!Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction());
  startAdEligible=newInstance&&fullAppLaunch&&!redeemReturn&&eligibleEntry();
  return startAdEligible;
 }

 private boolean eligibleEntry(){
  if(isPremium())return false;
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
  // Confirmed Premium always starts instantly. Rechecks never gate startup.
  if(isPremium()){
   if(premiumRecheckDue())connectAndCheck(); // silent, never gates the UI or ads
   return;
  }
  // Free/unknown accounts still check every entry, including previously
  // redeemed promo codes from older versions and other Play surfaces.
  status=Status.CHECKING;
  refresh.run();
  if(redeemReturn){retryIndex=0;retriesLeft=REDEEM_RETRY_MS.length;}
  connectAndCheck();
 }

 void onPause(){
  resumed=false;
  handler.removeCallbacks(retry);
  handler.removeCallbacks(confirmMissing);
  missingConfirmations=0;
  if(loading&&!adShowing&&!consentShowing)finish();
 }

 void beginStartup(Runnable next){
  if(closed)return;
  finishStartup=next;
  loading=true;
  if(isPremium()||redeemReturn){finish();return;}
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

 private void connectAndCheck(){
  if(closed||BuildConfig.ISOLATED_PREVIEW)return;
  if(billing.isReady()){queryPurchases();queryProduct();return;}
  if(connecting)return;
  connecting=true;
  billing.startConnection(new BillingClientStateListener(){
   @Override public void onBillingSetupFinished(BillingResult result){onMain(()->{
    connecting=false;
    if(closed)return;
    if(ok(result)){queryPurchases();queryProduct();}
    else{
     billingDiagnosis="Play verbinding: "+result.getResponseCode();
     Log.w(TAG,billingDiagnosis);
     if(redeemReturn&&retriesLeft>0)scheduleRedeemRetry();
     else if(!isPremium())updateStatus(Status.FREE);
     refresh.run();
     if(loading)finish();
    }
   });}
   @Override public void onBillingServiceDisconnected(){onMain(()->{
    connecting=false;
    billingDiagnosis="Play verbinding verbroken";
   });}
  });
 }

 private void queryPurchases(){
  if(closed||!billing.isReady())return;
  if(queryInFlight){queryAgain=true;return;}
  queryInFlight=true;
  final int generation=++queryGeneration;
  billing.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
   .setProductType(BillingClient.ProductType.INAPP).build(),
   (result,purchases)->onMain(()->{
    if(closed||generation!=queryGeneration)return;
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
     billingDiagnosis="Play OK / aankopen "+purchases.size()+" / remove_ads "+matches+
      (owned?" / gekocht":pending?" / in behandeling":" / niet gevonden");
     Log.i(TAG,billingDiagnosis);
     if(owned){
      missingConfirmations=0;
      handler.removeCallbacks(confirmMissing);
      prefs.edit()
       .putLong("premiumLastCheckedAt",System.currentTimeMillis())
       .putInt("premiumLastCheckedVersion",BuildConfig.VERSION_CODE).apply();
      redeemReturn=false;
      retriesLeft=0;
      handler.removeCallbacks(retry);
      prefs.edit().remove("awaitingRedeem").apply();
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
      if(redeemReturn&&retriesLeft>0){
       updateStatus(Status.CHECKING);
       scheduleRedeemRetry();
      }else{
       updateStatus(pending?Status.CHECKING:Status.FREE);
       if(redeemReturn){
        redeemReturn=false;
        prefs.edit().remove("awaitingRedeem").apply();
       }
      }
     }
    }else{
     missingConfirmations=0;
     handler.removeCallbacks(confirmMissing);
     billingDiagnosis="Play aankopen fout "+result.getResponseCode();
     Log.w(TAG,billingDiagnosis);
     // No network / temporary failure is not proof of no entitlement.
     if(redeemReturn&&retriesLeft>0)scheduleRedeemRetry();
     else if(!isPremium())updateStatus(Status.FREE);
    }
    refresh.run();
    if(queryAgain){queryAgain=false;queryPurchases();}
    else if(loading){
     if(isPremium())finish();
     else maybeShowAd();
    }
   }));
 }

 private void scheduleRedeemRetry(){
  if(retriesLeft<=0||!resumed||closed)return;
  int index=REDEEM_RETRY_MS.length-retriesLeft;
  long delay=REDEEM_RETRY_MS[Math.min(index,REDEEM_RETRY_MS.length-1)];
  retriesLeft--;
  handler.removeCallbacks(retry);
  handler.postDelayed(retry,delay);
 }

 private void retryPurchaseCheck(){if(resumed&&!closed)connectAndCheck();}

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
  if(ok(result)&&purchases!=null){
   for(Purchase purchase:purchases){
    if(!purchase.getProducts().contains(PRODUCT))continue;
    if(purchase.getPurchaseState()==Purchase.PurchaseState.PURCHASED){
     acknowledge(purchase);
     updateStatus(Status.PREMIUM);
     redeemReturn=false;retriesLeft=0;
     handler.removeCallbacks(retry);
     prefs.edit().remove("awaitingRedeem").apply();
    }
   }
   queryPurchases();
  }else if(result.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED){
   queryPurchases();
  }else if(result.getResponseCode()!=BillingClient.BillingResponseCode.USER_CANCELED){
   toast(text("Aankoop niet afgerond.","Purchase not completed."));
  }
 }

 private void queryProduct(){
  if(!BuildConfig.MONETIZATION_TEST_PURCHASES)return;
  QueryProductDetailsParams params=QueryProductDetailsParams.newBuilder().setProductList(
   Collections.singletonList(QueryProductDetailsParams.Product.newBuilder()
    .setProductId(PRODUCT).setProductType(BillingClient.ProductType.INAPP).build())).build();
  billing.queryProductDetailsAsync(params,(result,details)->onMain(()->{
   if(closed)return;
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
  if(offer==null)return text("Google Play is nog niet beschikbaar","Google Play not ready");
  return text("Eenmalig · geen abonnement · ","One-time · no subscription · ")+offer.getFormattedPrice();
 }

 void purchase(){
  if(isPremium())return;
  if(status!=Status.FREE||!billing.isReady()||offer==null||product==null){
   toast(text("Google Play controleert je aankoop. Probeer opnieuw.","Checking Google Play. Try again."));
   connectAndCheck();return;
  }
  BillingFlowParams.ProductDetailsParams.Builder line=BillingFlowParams.ProductDetailsParams.newBuilder()
   .setProductDetails(product);
  if(offer.getOfferToken()!=null&&!offer.getOfferToken().isEmpty())
   line.setOfferToken(offer.getOfferToken());
  BillingResult result=billing.launchBillingFlow(activity,BillingFlowParams.newBuilder()
   .setProductDetailsParamsList(Collections.singletonList(line.build())).build());
  if(result.getResponseCode()==BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED)queryPurchases();
  else if(!ok(result))toast(text("Aankoop kon niet worden gestart.","Could not start purchase."));
 }

 void redeemCode(){
  if(isPremium())return;
  try{
   Intent intent=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://play.google.com/redeem"));
   activity.startActivity(intent);
   redeemReturn=true;
   prefs.edit().putBoolean("awaitingRedeem",true).apply();
  }catch(RuntimeException error){
   toast(text("Kan Google Play niet openen.","Could not open Google Play."));
  }
 }

 // Compatibility with old settings actions. Does not grant Premium locally.
 void checkRedeemedCode(){connectAndCheck();}
 void restore(){connectAndCheck();}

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
  billing.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build(),
   result->onMain(()->{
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
