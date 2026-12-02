package nl.clashtimerhub.v2;

import android.app.Activity;
import android.content.Intent;

/** GitHub distribution stays ad-free; all monetization dependencies are Play-only. */
final class Monetization {
 Monetization(Activity activity,Runnable refresh){}
 boolean enabled(){return false;}
 boolean isPremium(){return false;}
 boolean premiumStatusPending(){return false;}
 boolean redemptionNotConfirmed(){return false;}
 boolean canOpenPurchase(){return false;}
 String purchaseActionText(){return "";}
 String billingDiagnosis(){return "Niet beschikbaar in GitHub-build";}
 boolean shouldGateStartup(boolean newInstance,Intent intent){return false;}
 void renderLoading(){}
 void beginStartup(Runnable finish){finish.run();}
 void beginForegroundEntry(){}
 void skipStartup(){}
 void onResume(){}
 void onPause(){}
 void close(){}
 String statusText(){return "";}
 void purchase(){}
 void restore(){}
 void redeemCode(){}
 void checkRedeemedCode(){}
 boolean privacyOptionsRequired(){return false;}
 void showPrivacyOptions(){}
}
