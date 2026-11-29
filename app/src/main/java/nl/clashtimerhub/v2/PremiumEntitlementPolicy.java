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
}
