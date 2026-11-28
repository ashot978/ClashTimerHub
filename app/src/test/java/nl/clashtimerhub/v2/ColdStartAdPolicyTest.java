package nl.clashtimerhub.v2;

import org.junit.Test;
import static org.junit.Assert.*;

public class ColdStartAdPolicyTest {
 @Test public void directColdLauncherGetsOnlyOneOpportunity(){
  ColdStartAdPolicy p=new ColdStartAdPolicy();
  assertTrue(p.claim(true,true));
  assertFalse(p.claim(true,true));
  assertFalse(p.claim(false,true));
  assertTrue(new ColdStartAdPolicy().claim(true,true));
 }
 @Test public void tappingAnyWidgetCanStartAnAdOnColdLaunch(){
  // Widget account, settings, and overlay navigation launch the full activity.
  for(int widgetType=0;widgetType<3;widgetType++)
   assertTrue(new ColdStartAdPolicy().claim(true,true));
 }
 @Test public void backgroundWidgetUpdatesAndRecreatedActivitiesNeverStartAds(){
  ColdStartAdPolicy backgroundOnly=new ColdStartAdPolicy();
  assertFalse(backgroundOnly.claim(true,false));
  assertFalse(backgroundOnly.claim(true,true));
  assertFalse(new ColdStartAdPolicy().claim(false,true));
 }
 @Test public void openingAlreadyRunningAppNeverClaimsAnotherAd(){
  ColdStartAdPolicy process=new ColdStartAdPolicy();
  assertTrue(process.claim(true,true));
  assertFalse(process.claim(false,true));
  assertFalse(process.claim(true,true));
 }
 @Test public void firstLaunchAndPremiumAreExempt(){
  assertFalse(ColdStartAdPolicy.eligible(1,false));
  assertTrue(ColdStartAdPolicy.eligible(2,false));
  assertFalse(ColdStartAdPolicy.eligible(10,true));
 }
 @Test public void fifteenMinuteCooldownCountsFromActualDisplay(){
  long shown=1700000000000L;
  assertTrue(ColdStartAdPolicy.cooldownElapsed(shown,0));
  assertFalse(ColdStartAdPolicy.cooldownElapsed(shown+14*60*1000L,shown));
  assertFalse(ColdStartAdPolicy.cooldownElapsed(shown+899999L,shown));
  assertTrue(ColdStartAdPolicy.cooldownElapsed(shown+900000L,shown));
  assertTrue(ColdStartAdPolicy.cooldownElapsed(shown-1,shown)); // Clock reset.
 }
 @Test public void displayOnlyDuringLoadingWithConsentAndVerifiedUnownedState(){
  assertTrue(ColdStartAdPolicy.mayShow(true,true,true,true,false,false,false));
  assertFalse(ColdStartAdPolicy.mayShow(false,true,true,true,false,false,false));
  assertFalse(ColdStartAdPolicy.mayShow(true,false,true,true,false,false,false));
  assertFalse(ColdStartAdPolicy.mayShow(true,true,false,true,false,false,false));
  assertFalse(ColdStartAdPolicy.mayShow(true,true,true,false,false,false,false));
  assertFalse(ColdStartAdPolicy.mayShow(true,true,true,true,true,false,false));
  assertFalse(ColdStartAdPolicy.mayShow(true,true,true,true,false,true,false));
  assertFalse(ColdStartAdPolicy.mayShow(true,true,true,true,false,false,true));
 }
}
