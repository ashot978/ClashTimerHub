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
}
