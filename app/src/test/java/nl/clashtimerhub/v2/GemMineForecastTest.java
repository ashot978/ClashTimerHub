package nl.clashtimerhub.v2;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GemMineForecastTest {
 private static final long H=3600000L,M=60000L,T=1000L*H;
 private static GemMineForecast.Observation o(long at,int level,long stop){return new GemMineForecast.Observation(at,level,stop);}
 private static List<ClockTowerForecast.Interval> boosts(ClockTowerForecast.Interval... b){return Arrays.asList(b);}
 @Test public void correctLevelRatesAndCapacity(){
  assertEquals(10,GemMineForecast.capacity(1));assertEquals(19,GemMineForecast.capacity(10));
  assertEquals(504,GemMineForecast.rate(10));assertEquals(0,GemMineForecast.capacity(11));
 }
 @Test public void maxLevelFullTimeAndProgress(){
  GemMineForecast.Result a=GemMineForecast.calculate(T,Arrays.asList(o(T,10,0)),boosts(),T+24*H);
  assertEquals(5,a.gems);assertEquals(19,a.capacity);
  assertEquals(T+(19*GemMineForecast.GEM+503)/504,a.fullAt);
 }
 @Test public void boostsOnlyOnceAndOnlyAfterCollection(){
  List<ClockTowerForecast.Interval> b=boosts(new ClockTowerForecast.Interval(T-10*M,T+20*M),new ClockTowerForecast.Interval(T+10*M,T+50*M));
  GemMineForecast.Result a=GemMineForecast.calculate(T,Arrays.asList(o(T,10,0)),b,T+H);
  assertEquals(1,a.gems);assertEquals(T+(19*GemMineForecast.GEM+503)/504-450*M,a.fullAt);
 }
 @Test public void upgradesPauseProductionIncludingBoost(){
  GemMineForecast.Result a=GemMineForecast.calculate(T,Arrays.asList(o(T,10,T+2*H)),
   boosts(new ClockTowerForecast.Interval(T,T+H)),T+H);
  assertEquals(0,a.gems);assertTrue(a.paused);
  assertEquals(T+2*H+(19*GemMineForecast.GEM+503)/504,a.fullAt);
 }
 @Test public void ordinarySyncDoesNotResetCollectionAndLevelChangesKeepProgress(){
  GemMineForecast.Result a=GemMineForecast.calculate(T,Arrays.asList(o(T,9,0),o(T+24*H,10,0)),boosts(),T+48*H);
  assertEquals(T,a.collectedAt);assertEquals(9,a.gems);assertEquals(19,a.capacity);
 }
 @Test public void fullMineStopsProducing(){
  GemMineForecast.Result a=GemMineForecast.calculate(T,Arrays.asList(o(T,10,0)),boosts(),T+20*24*H);
  assertEquals(19,a.gems);assertTrue(a.fullAt<T+4*24*H);
 }
 @Test public void missingAnchorIsUnknown(){
  assertNull(GemMineForecast.calculate(-1,Collections.emptyList(),boosts(),T));
 }

 @Test public void activeBoostIsGreenOnlyUntilItsEndAndKeepsSameForecast(){
  List<ClockTowerForecast.Interval> b=boosts(new ClockTowerForecast.Interval(T,T+32*M));
  List<GemMineForecast.Observation> obs=Arrays.asList(o(T,10,0));
  GemMineForecast.Result during=GemMineForecast.calculate(T,obs,b,T+10*M);
  GemMineForecast.Result expired=GemMineForecast.calculate(T,obs,b,T+32*M);
  assertEquals(T+32*M,during.boostedUntil);
  assertEquals(T+32*M,during.nextBoostChangeAt);
  assertEquals(-1L,expired.boostedUntil);
  assertEquals(Long.MAX_VALUE,expired.nextBoostChangeAt);
  assertEquals(during.fullAt,expired.fullAt);
 }
 @Test public void pausedMineTurnsGreenOnlyAfterUpgradeEndsDuringBoost(){
  List<ClockTowerForecast.Interval> b=boosts(new ClockTowerForecast.Interval(T,T+32*M));
  List<GemMineForecast.Observation> obs=Arrays.asList(o(T,10,T+10*M));
  GemMineForecast.Result paused=GemMineForecast.calculate(T,obs,b,T+M);
  GemMineForecast.Result resumed=GemMineForecast.calculate(T,obs,b,T+10*M);
  assertTrue(paused.paused);
  assertEquals(-1L,paused.boostedUntil);
  assertEquals(T+10*M,paused.nextBoostChangeAt);
  assertEquals(T+32*M,resumed.boostedUntil);
 }
 @Test public void cooldownAndFutureBoostNeverColorCurrentCountdown(){
  ClockTowerForecast.State cooldown=ClockTowerForecast.reconcile(ClockTowerForecast.State.empty(),T,0,22*H);
  List<GemMineForecast.Observation> obs=Arrays.asList(o(T,10,0));
  assertEquals(-1L,GemMineForecast.calculate(T,obs,cooldown.intervals,T+M).boostedUntil);
  GemMineForecast.Result future=GemMineForecast.calculate(T,obs,
   boosts(new ClockTowerForecast.Interval(T+10*M,T+42*M)),T+M);
  assertEquals(-1L,future.boostedUntil);
  assertEquals(T+10*M,future.nextBoostChangeAt);
 }
 @Test public void fullMineIsNeverMarkedBoosted(){
  long now=T+20*24*H;
  GemMineForecast.Result full=GemMineForecast.calculate(T,Arrays.asList(o(T,10,0)),
   boosts(new ClockTowerForecast.Interval(now,now+32*M)),now);
  assertEquals(full.capacity,full.gems);
  assertEquals(-1L,full.boostedUntil);
  assertEquals(Long.MAX_VALUE,full.nextBoostChangeAt);
 }
}
