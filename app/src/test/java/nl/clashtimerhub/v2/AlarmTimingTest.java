package nl.clashtimerhub.v2;

import org.junit.Test;
import static org.junit.Assert.*;

public class AlarmTimingTest {
 private static final long FINISH=1_000_000L;
 @Test public void allTimerCompletionsRetryBeforeEnd(){
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(FINISH-60_001L,FINISH,FINISH));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(FINISH-60_000L,FINISH,FINISH));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(FINISH-1L,FINISH,FINISH));
 }
 @Test public void allTimerCompletionsDeliverAtOrAfterEnd(){
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(FINISH,FINISH,FINISH));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(FINISH+1L,FINISH,FINISH));
 }
 @Test public void laterRecalculatedEndMustAlsoHavePassed(){
  assertTrue(AlarmTiming.matchesForecast(FINISH,FINISH+2_000L));
  assertEquals(FINISH+2_000L,AlarmTiming.completionAt(FINISH,FINISH+2_000L));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(FINISH,FINISH,FINISH+2_000L));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(FINISH+1_999L,FINISH,FINISH+2_000L));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(FINISH+2_000L,FINISH,FINISH+2_000L));
 }
 @Test public void earlierRecalculatedEndDoesNotPrematurelyReleaseScheduledAlarm(){
  assertTrue(AlarmTiming.matchesForecast(FINISH,FINISH-2_000L));
  assertEquals(FINISH,AlarmTiming.completionAt(FINISH,FINISH-2_000L));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(FINISH-1L,FINISH,FINISH-2_000L));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(FINISH,FINISH,FINISH-2_000L));
 }
 @Test public void staleOrInvalidForecastIsRejected(){
  assertFalse(AlarmTiming.matchesForecast(FINISH,FINISH+2_001L));
  assertFalse(AlarmTiming.matchesForecast(FINISH,FINISH-2_001L));
  assertFalse(AlarmTiming.matchesForecast(FINISH,0));
  assertFalse(AlarmTiming.matchesForecast(0,FINISH));
 }
}
