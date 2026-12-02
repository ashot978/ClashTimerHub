package nl.clashtimerhub.v2;
import org.junit.Test;
import static org.junit.Assert.*;
public class PremiumEntitlementPolicyTest {
 private static final long DAY=24L*60L*60L*1000L;
 @Test public void revalidationDoesNotRunBeforeDailyInterval(){
  assertFalse(PremiumEntitlementPolicy.isDue(100L*DAY-1,99L*DAY,1606,1606,DAY));
  assertTrue(PremiumEntitlementPolicy.isDue(100L*DAY,99L*DAY,1606,1606,DAY));
  assertTrue(PremiumEntitlementPolicy.isDue(100L*DAY-1,99L*DAY,1605,1606,DAY));
  assertTrue(PremiumEntitlementPolicy.isDue(100L*DAY,0L,1606,1606,DAY));
 }
 @Test public void onlyTwoSuccessfulMissingEntitlementsMayRevoke(){
  assertFalse(PremiumEntitlementPolicy.canRevoke(true,true,false));
  assertFalse(PremiumEntitlementPolicy.canRevoke(true,false,true));
  assertFalse(PremiumEntitlementPolicy.canRevoke(false,true,true));
  assertTrue(PremiumEntitlementPolicy.canRevoke(true,true,true));
 }
 @Test public void redemptionCannotExpireWhileUserIsEnteringCode(){
  assertTrue(PremiumEntitlementPolicy.keepRedemptionOpen(true,false,false,0));
  assertTrue(PremiumEntitlementPolicy.keepRedemptionOpen(true,true,false,0));
  assertTrue(PremiumEntitlementPolicy.keepRedemptionOpen(true,true,true,1));
  assertFalse(PremiumEntitlementPolicy.keepRedemptionOpen(true,true,true,0));
  assertFalse(PremiumEntitlementPolicy.keepRedemptionOpen(false,true,true,1));
 }
 @Test public void backgroundAndBusyChecksNeverConsumeAttempts(){
  assertFalse(PremiumEntitlementPolicy.canStartRedeemCheck(false,6,false,false));
  assertFalse(PremiumEntitlementPolicy.canStartRedeemCheck(true,6,true,false));
  assertFalse(PremiumEntitlementPolicy.canStartRedeemCheck(true,6,false,true));
  assertFalse(PremiumEntitlementPolicy.canStartRedeemCheck(true,0,false,false));
  assertTrue(PremiumEntitlementPolicy.canStartRedeemCheck(true,6,false,false));
 }
 @Test public void checkoutIsAvailableDuringOrdinaryVerificationButNotPendingPurchase(){
  assertTrue(PremiumEntitlementPolicy.canOpenPurchase(false,false,false,false));
  assertFalse(PremiumEntitlementPolicy.canOpenPurchase(true,false,false,false));
  assertFalse(PremiumEntitlementPolicy.canOpenPurchase(false,true,false,false));
  assertFalse(PremiumEntitlementPolicy.canOpenPurchase(false,false,true,false));
  assertFalse(PremiumEntitlementPolicy.canOpenPurchase(false,false,false,true));
 }
}
