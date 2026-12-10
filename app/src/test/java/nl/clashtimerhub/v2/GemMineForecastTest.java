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
}
