package nl.clashtimerhub.v2;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class AlarmTimingTest {
 private static final long FINISH=1_000_000L;
 @Test public void clockTowerRetriesEveryPrematureCompletion(){
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(true,FINISH-60_001L,FINISH));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(true,FINISH-60_000L,FINISH));
  assertEquals(AlarmTiming.Decision.RETRY,AlarmTiming.completion(true,FINISH-1L,FINISH));
 }
 @Test public void clockTowerDeliversAtOrAfterEnd(){
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(true,FINISH,FINISH));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(true,FINISH+1L,FINISH));
 }
 @Test public void otherTimersRetainExistingCompletionTolerance(){
  assertEquals(AlarmTiming.Decision.DROP,AlarmTiming.completion(false,FINISH-60_001L,FINISH));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(false,FINISH-60_000L,FINISH));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(false,FINISH-1L,FINISH));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(false,FINISH,FINISH));
  assertEquals(AlarmTiming.Decision.DELIVER,AlarmTiming.completion(false,FINISH+1L,FINISH));
 }
}
