package nl.clashtimerhub.v2;

/** Shared ad frequency rules for full-screen app entries. */
final class ColdStartAdPolicy {
 private boolean claimed;
 synchronized boolean claim(boolean newInstance,boolean opensFullApp){
  if(claimed)return false;
  claimed=true;
  return newInstance&&opensFullApp;
 }
 static final long COOLDOWN_MS=15L*60L*1000L;
 static boolean eligible(int launcherStarts,boolean cachedPremium){
  return launcherStarts>=2&&!cachedPremium;
 }
 static boolean cooldownElapsed(long now,long lastShown){
  return lastShown<=0||now<lastShown||now-lastShown>=COOLDOWN_MS;
 }
 static boolean mayShow(boolean loading,boolean resumed,boolean consent,boolean ownershipKnown,
   boolean premium,boolean pendingPurchase,boolean displayed){
  return loading&&resumed&&consent&&ownershipKnown&&!premium&&!pendingPurchase&&!displayed;
 }
}
