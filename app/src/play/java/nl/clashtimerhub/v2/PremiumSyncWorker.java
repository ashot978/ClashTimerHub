package nl.clashtimerhub.v2;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import androidx.work.WorkManager;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryPurchasesParams;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Deferred entitlement verification: no loading UI, no ads, no activity dependency. */
public final class PremiumSyncWorker extends Worker {
 private static final String PRODUCT="remove_ads";
 private static final long INTERVAL=24L*60L*60L*1000L;
 private static final int FAILED=-1,ABSENT=0,OWNED=1,PENDING=2;
 public PremiumSyncWorker(@NonNull Context context,@NonNull WorkerParameters params){
  super(context,params);
 }
 static void schedule(Context context){
  Constraints constraints=new Constraints.Builder()
   .setRequiredNetworkType(NetworkType.CONNECTED).build();
  PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(
   PremiumSyncWorker.class,24,TimeUnit.HOURS)
   .setConstraints(constraints).build();
  WorkManager.getInstance(context).enqueueUniquePeriodicWork(
   "clash-play-premium-verification",ExistingPeriodicWorkPolicy.KEEP,request);
 }
 @NonNull @Override public Result doWork(){
  if(BuildConfig.ISOLATED_PREVIEW)return Result.success();
  SharedPreferences prefs=getApplicationContext().getSharedPreferences(
   "playMonetization",Context.MODE_PRIVATE);
  if(!prefs.getBoolean("adFree",false))return Result.success();
  long checked=prefs.getLong("premiumLastCheckedAt",0L);
  if(!PremiumEntitlementPolicy.isDue(
   System.currentTimeMillis(),checked,
   prefs.getInt("premiumLastCheckedVersion",-1),BuildConfig.VERSION_CODE,INTERVAL))
   return Result.success();
  BillingClient billing=BillingClient.newBuilder(getApplicationContext())
   .setListener((r,p)->{})
   .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
   .enableAutoServiceReconnection().build();
  try{
   if(!connect(billing))return Result.retry();
   int first=query(billing);
   if(first==FAILED||first==PENDING)return Result.retry();
   if(first==OWNED){
    recordChecked(prefs,true);
    return Result.success();
   }
   Thread.sleep(1500L);
   int second=query(billing);
   if(second==FAILED||second==PENDING)return Result.retry();
   if(second==OWNED){
    recordChecked(prefs,true);
    return Result.success();
   }
   if(PremiumEntitlementPolicy.canRevoke(true,first==ABSENT,second==ABSENT)){
    // Do not revoke a newly confirmed purchase after this job started.
    if(prefs.getBoolean("adFree",false)&&
       prefs.getLong("premiumLastCheckedAt",0L)==checked)
     recordChecked(prefs,false);
   }
   return Result.success();
  }catch(InterruptedException ex){
   Thread.currentThread().interrupt();
   return Result.retry();
  }catch(RuntimeException ex){
   Log.w("ClashPremium","Background Google Play check failed",ex);
   return Result.retry();
  }finally{
   billing.endConnection();
  }
 }
 private void recordChecked(SharedPreferences prefs,boolean premium){
  prefs.edit().putBoolean("adFree",premium)
   .putLong("premiumLastCheckedAt",System.currentTimeMillis())
   .putInt("premiumLastCheckedVersion",BuildConfig.VERSION_CODE).commit();
 }
 private boolean connect(BillingClient billing)throws InterruptedException{
  CountDownLatch done=new CountDownLatch(1);
  AtomicInteger response=new AtomicInteger(FAILED);
  billing.startConnection(new BillingClientStateListener(){
   @Override public void onBillingSetupFinished(BillingResult result){
    response.set(result.getResponseCode()==BillingClient.BillingResponseCode.OK?OWNED:FAILED);
    done.countDown();
   }
   @Override public void onBillingServiceDisconnected(){done.countDown();}
  });
  return done.await(20,TimeUnit.SECONDS)&&response.get()==OWNED;
 }
 private int query(BillingClient billing)throws InterruptedException{
  CountDownLatch done=new CountDownLatch(1);
  AtomicInteger response=new AtomicInteger(FAILED);
  billing.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
   .setProductType(BillingClient.ProductType.INAPP).build(),(result,purchases)->{
    if(result.getResponseCode()==BillingClient.BillingResponseCode.OK&&purchases!=null){
     int state=ABSENT;
     for(Purchase purchase:purchases){
      List<String> products=purchase.getProducts();
      if(products==null||!products.contains(PRODUCT))continue;
      if(purchase.getPurchaseState()==Purchase.PurchaseState.PURCHASED){
       state=OWNED;break;
      }
      if(purchase.getPurchaseState()==Purchase.PurchaseState.PENDING)state=PENDING;
     }
     response.set(state);
    }
    done.countDown();
   });
  if(!done.await(20,TimeUnit.SECONDS))return FAILED;
  return response.get();
 }
}
