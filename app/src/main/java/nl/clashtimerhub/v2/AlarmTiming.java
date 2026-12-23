package nl.clashtimerhub.v2;

/** Shared completion delivery policy; early warnings keep their existing timing rules. */
final class AlarmTiming {
 enum Decision { DELIVER, RETRY }
 private AlarmTiming(){}
 // A small forecast-matching tolerance is only for rejecting stale alarms.
 // It must never permit a notification before either calculated deadline.
 static boolean matchesForecast(long scheduled,long current){
  return scheduled>0L&&current>0L&&Math.abs(current-scheduled)<=2_000L;
 }
 static long completionAt(long scheduled,long current){
  return Math.max(scheduled,current);
 }
 static Decision completion(long now,long scheduled,long current){
  return now<completionAt(scheduled,current)?Decision.RETRY:Decision.DELIVER;
 }
}
