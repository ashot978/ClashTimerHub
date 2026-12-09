package nl.clashtimerhub.v2;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class ClockTowerForecastTest {
 private static final long M=60_000L,H=60L*M,T=100L*H;
 @Test public void sameExportIsIdempotentAndStaleExportCannotUndoIt(){
  ClockTowerForecast.State first=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,32*M,0);
  assertSame(first,ClockTowerForecast.reconcile(first,T,32*M,0));
  assertSame(first,ClockTowerForecast.reconcile(first,T-M,0,22*H));
  ClockTowerForecast.State next=ClockTowerForecast.reconcile(first,T+5*M,27*M,0);
  assertEquals(1,next.intervals.size());
  assertEquals(32*M*10,ClockTowerForecast.productionBetween(T,T+32*M,next.intervals,Collections.emptyList()));
 }
 @Test public void potionExtendsActiveWindowWithoutMultiplyingIt(){
  ClockTowerForecast.State first=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,32*M,0);
  ClockTowerForecast.State extended=ClockTowerForecast.reconcile(first,T+10*M,52*M,0);
  assertEquals(T+62*M,extended.boostEnd);
  assertEquals(1,extended.intervals.size());
  assertEquals(62*M*10,ClockTowerForecast.productionBetween(T,T+62*M,extended.intervals,Collections.emptyList()));
  ClockTowerForecast.State again=ClockTowerForecast.reconcile(extended,T+11*M,51*M,0);
  assertEquals(extended.boostEnd,again.boostEnd);
  assertEquals(62*M*10,ClockTowerForecast.productionBetween(T,T+62*M,again.intervals,Collections.emptyList()));
 }
 @Test public void cooldownAloneDoesNotCreateBoostAndPotionDuringCooldownCounts(){
  ClockTowerForecast.State cooldown=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,0,20*H);
  assertEquals(T+20*H,ClockTowerForecast.nextKnownReady(cooldown));
  assertTrue(cooldown.intervals.isEmpty());
  ClockTowerForecast.State potion=ClockTowerForecast.reconcile(cooldown,T+M,30*M,20*H-M);
  assertEquals(cooldown.cooldownEnd,potion.cooldownEnd);
  assertEquals(30*M*10,ClockTowerForecast.productionBetween(T+M,T+31*M,potion.intervals,Collections.emptyList()));
 }
 @Test public void explicitZeroCancelsFutureButMissingDoesNot(){
  ClockTowerForecast.State a=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,32*M,0);
  ClockTowerForecast.State b=ClockTowerForecast.reconcile(a,T+10*M,-1,22*H);
  assertEquals(a.boostEnd,b.boostEnd);
  ClockTowerForecast.State c=ClockTowerForecast.reconcile(b,T+12*M,0,22*H);
  assertEquals(12*M*10+20*M,ClockTowerForecast.productionBetween(T,T+32*M,c.intervals,Collections.emptyList()));
 }
 @Test public void collectionAndMineDowntimeClipBoostHistory(){
  ClockTowerForecast.Interval a=new ClockTowerForecast.Interval(T,T+32*M);
  ClockTowerForecast.Interval b=new ClockTowerForecast.Interval(T+10*M,T+62*M);
  ClockTowerForecast.Interval pause=new ClockTowerForecast.Interval(T+20*M,T+30*M);
  assertEquals(22*M*10,ClockTowerForecast.productionBetween(T+40*M,T+62*M,Arrays.asList(a,b),Collections.emptyList()));
  assertEquals(42*M*10,ClockTowerForecast.productionBetween(T+10*M,T+62*M,Arrays.asList(a,b),Arrays.asList(pause)));
 }
 @Test public void mineCanFillDuringTheBoost(){
  ClockTowerForecast.Interval a=new ClockTowerForecast.Interval(T,T+32*M);
  assertEquals(T+6*M,ClockTowerForecast.finishAt(T,H,Arrays.asList(a),Collections.emptyList()));
  assertEquals(T+32*M+40*M,ClockTowerForecast.finishAt(T,6*H,Arrays.asList(a),Collections.emptyList()));
 }
 @Test public void observedCooldownCanBeDisplayedWithoutOptionalBoostField(){
  ClockTowerForecast.State a=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,-1,20*H);
  assertEquals(T+20*H,ClockTowerForecast.nextKnownReady(a));
  assertTrue(a.intervals.isEmpty());
 }
 @Test public void zeroCooldownWithoutActiveFieldIsNotProofOfReady(){
  ClockTowerForecast.State a=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,-1,0);
  assertEquals(ClockTowerForecast.UNKNOWN,ClockTowerForecast.nextKnownReady(a));
 }
 @Test public void noReadinessWhenCooldownUnknown(){
  ClockTowerForecast.State a=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,30*M,-1);
  assertEquals(ClockTowerForecast.UNKNOWN,ClockTowerForecast.nextKnownReady(a));
 }
 @Test public void verifiedCompletedFreeBoostIsNotInferredFromExistingCooldown(){
  ClockTowerForecast.State ready=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,0,0);
  ClockTowerForecast.State ended=ClockTowerForecast.reconcile(ready,T+H,0,22*H-10*M);
  ClockTowerForecast.State inferred=ClockTowerForecast.withVerifiedCompletedFreeBoost(ready,ended,10);
  assertEquals(1,inferred.intervals.size());
  assertEquals(32*M,inferred.intervals.get(0).end-inferred.intervals.get(0).start);
  ClockTowerForecast.State repeated=ClockTowerForecast.reconcile(inferred,T+H+M,0,22*H-11*M);
  assertEquals(1,ClockTowerForecast.withVerifiedCompletedFreeBoost(inferred,repeated,10).intervals.size());
 }
}
