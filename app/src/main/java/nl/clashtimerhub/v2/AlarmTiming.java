package nl.clashtimerhub.v2;

/** Completion delivery policy; early warnings keep their existing timing rules. */
final class AlarmTiming {
 enum Decision { DELIVER, DROP, RETRY }
 private AlarmTiming(){}
 static Decision completion(boolean clockTower,long now,long finish){
  if(clockTower)return now<finish?Decision.RETRY:Decision.DELIVER;
  // Preserve the existing completion tolerance for all other timer categories.
  return now+60_000L<finish?Decision.DROP:Decision.DELIVER;
 }
}
