package nl.clashtimerhub.v2;

/** Pure decisions shared by the foreground and Play-only background billing checks. */
final class PremiumEntitlementPolicy {
 private PremiumEntitlementPolicy(){}
 static boolean isDue(long now,long checked,int version,int currentVersion,long interval){
  return version!=currentVersion||checked<=0||now<checked||now-checked>=interval;
 }
 static boolean canRevoke(boolean previouslyPremium,boolean firstSuccessfulAbsence,
                          boolean secondSuccessfulAbsence){
  return previouslyPremium&&firstSuccessfulAbsence&&secondSuccessfulAbsence;
 }
 // An empty purchase list before returning from Play cannot end redemption.
 static boolean keepRedemptionOpen(boolean awaiting,boolean resumed,
                                   boolean pollingStarted,int remaining){
  return awaiting&&(!resumed||!pollingStarted||remaining>0);
 }
 // Only a new foreground Billing request consumes a redemption attempt.
 static boolean canStartRedeemCheck(boolean resumed,int remaining,
                                    boolean connecting,boolean queryInFlight){
  return resumed&&remaining>0&&!connecting&&!queryInFlight;
 }
 // Background verification must not hide checkout.
 static boolean canOpenPurchase(boolean premium,boolean pending,
                                boolean checkoutActive,boolean ownedRecovery){
  return !premium&&!pending&&!checkoutActive&&!ownedRecovery;
 }
}
