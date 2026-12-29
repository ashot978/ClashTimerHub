package nl.clashtimerhub.v2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Single 10x Builder Base acceleration timeline, independent of the cooldown.
 * All timestamps and durations are milliseconds; -1 denotes an unknown field.
 * Never accumulate a time saving on each import. Reconcile intervals instead.
 */
final class ClockTowerForecast {
 static final long UNKNOWN=-1L, MINUTE=60_000L, COOLDOWN=22L*60L*MINUTE;
 static final int MULTIPLIER=10;
 static final long END_TOLERANCE_MS=5_000L;

 static boolean sameEnd(long oldEnd,long newEnd){
  return oldEnd>=0&&newEnd>=0&&Math.abs(oldEnd-newEnd)<=END_TOLERANCE_MS;
 }
 private ClockTowerForecast(){}

 static final class Interval {
  final long start,end;
  Interval(long start,long end){
   if(start<0||end<=start)throw new IllegalArgumentException("Invalid interval");
   this.start=start;this.end=end;
  }
 }

 static final class State {
  final long observedAt,boostEnd,cooldownEnd;
  final List<Interval> intervals;
  State(long observedAt,long boostEnd,long cooldownEnd,List<Interval> intervals){
   this.observedAt=observedAt;this.boostEnd=boostEnd;this.cooldownEnd=cooldownEnd;
   this.intervals=Collections.unmodifiableList(union(intervals));
  }
  static State empty(){return new State(UNKNOWN,UNKNOWN,UNKNOWN,Collections.emptyList());}
 }

 static long freeDuration(int level){
  return level>=1&&level<=10?(12L+2L*level)*MINUTE:UNKNOWN;
 }

 /**
  * The game exports the total remaining active Clock Tower boost. A potion
  * can extend that window but is not a second speed multiplier. A cooldown
  * describes free-boost availability; it is not itself a production boost.
  *
  * Missing fields are unknown, not zero. Duplicate or stale export timestamps
  * are ignored. A new authoritative active duration replaces only the future
  * portion of the prior forecast, leaving elapsed history intact.
  */
 static State reconcile(State old,long at,long boostRemaining,long cooldownRemaining){
  if(at<0||at<=old.observedAt)return old;
  ArrayList<Interval> windows=new ArrayList<>(old.intervals);
  long boostEnd=old.boostEnd,cooldownEnd=old.cooldownEnd;
  long candidate=boostRemaining>=0?Math.addExact(at,boostRemaining):UNKNOWN;
  // Keep the original anchor for small positive-duration export rounding differences.
  // Explicit zero is authoritative and must end any active forecast.
  if(boostRemaining>=0&&(boostRemaining==0||boostEnd<=at||!sameEnd(boostEnd,candidate))){
   windows.clear();
   for(Interval period:old.intervals){
    long end=Math.min(at,period.end);
    if(end>period.start)windows.add(new Interval(period.start,end));
   }
   boostEnd=candidate;
   if(boostRemaining>0)windows.add(new Interval(at,boostEnd));
  }
  // An expired cooldown from an older activation cannot establish when
  // another free boost becomes available after a newly observed boost.
  if(boostRemaining>0&&cooldownRemaining<0&&cooldownEnd<=at)cooldownEnd=UNKNOWN;
  if(cooldownRemaining>=0){
   long nextCooldown=Math.addExact(at,cooldownRemaining);
   if(cooldownRemaining==0||!sameEnd(cooldownEnd,nextCooldown))cooldownEnd=nextCooldown;
  }
  return new State(at,boostEnd,cooldownEnd,windows);
 }

 /**
  * Optional reconstruction from a CONFIRMED ready -> completed-free-boost
  * transition. Only call after real exports verify that cooldown starts after
  * the free boost ends and that the observed transition is a free activation.
  * A potion or a changing cooldown during the same activation is not enough.
  * This helper is deliberately NOT called by the importer until validated.
  */
 static State withVerifiedCompletedFreeBoost(State old,State current,int level){
  long duration=freeDuration(level);
  if(current.observedAt<=old.observedAt||duration<=0||
    old.cooldownEnd<0||old.boostEnd<0||
    current.cooldownEnd<=current.observedAt||current.boostEnd!=current.observedAt)
   return current;
  long end=current.cooldownEnd-COOLDOWN,start=end-duration;
  if(start<old.observedAt||start<old.cooldownEnd||start<old.boostEnd||
    end>current.observedAt)return current;
  ArrayList<Interval> windows=new ArrayList<>(current.intervals);
  windows.add(new Interval(start,end));
  return new State(current.observedAt,current.boostEnd,current.cooldownEnd,windows);
 }

 /** A free boost is not available during a running boost or an active cooldown.
  * Unknown cooldown must not be interpreted as ready. A positive cooldown
  * can be displayed on its own. This is a lower bound
  * only; the precise post-potion cooldown behavior needs live-export validation.
  */
 static boolean newFreeBoostCandidate(State old,State current){
  return old.cooldownEnd>=0&&current.observedAt>old.cooldownEnd+END_TOLERANCE_MS&&
   current.cooldownEnd>current.observedAt&&current.cooldownEnd>old.cooldownEnd+END_TOLERANCE_MS;
 }

 // The tower's active countdown and its free-use alarm are distinct events.
 static long displayDeadline(State state,long now,long lastExport){
  return state.boostEnd>now?state.boostEnd:confirmedDeadline(state,lastExport);
 }

 static long upgradeFinish(State state,long exportedAt,long original){
  if(exportedAt<=0||original<=exportedAt||state.intervals.isEmpty())return original;
  // Only work remaining at the export can still be accelerated.
  return finishAt(exportedAt,original-exportedAt,state.intervals,Collections.emptyList());
 }

 // A newer export without tower fields cannot confirm an old Ready status.
 static long confirmedDeadline(State state,long lastExport){
  long ready=nextKnownReady(state);
  return lastExport>state.observedAt&&ready<=lastExport?UNKNOWN:ready;
 }

 static long nextKnownReady(State state){
  if(state.cooldownEnd<0)return UNKNOWN;
  // A positive observed cooldown is useful even if the optional active
  // boost key was absent. Its expiry is a lower bound, not proof of readiness.
  if(state.boostEnd<0)
   return state.cooldownEnd>state.observedAt?state.cooldownEnd:UNKNOWN;
  return Math.max(state.cooldownEnd,state.boostEnd);
 }

 static ArrayList<Interval> union(List<Interval> intervals){
  ArrayList<Interval> sorted=new ArrayList<>(intervals);
  sorted.sort(Comparator.comparingLong(x->x.start));
  ArrayList<Interval> result=new ArrayList<>();
  for(Interval x:sorted){
   if(result.isEmpty()){result.add(x);continue;}
   Interval last=result.get(result.size()-1);
   if(x.start<=last.end)result.set(result.size()-1,new Interval(last.start,Math.max(last.end,x.end)));
   else result.add(x);
  }
  return result;
 }

 private static long overlap(long start,long end,List<Interval> intervals){
  long total=0L;
  for(Interval x:intervals){
   long a=Math.max(start,x.start),b=Math.min(end,x.end);
   if(b>a)total=Math.addExact(total,b-a);
  }
  return total;
 }

 /** Equivalent normal-production time. Boosts are counted once, at 10x,
  * and production is zero during upgrades/other known downtime.
  * A collection simply changes start; pre-collection boost time is excluded.
  */
 static long productionBetween(long start,long end,List<Interval> boosts,List<Interval> pauses){
  if(end<=start)return 0L;
  List<Interval> active=union(boosts),stopped=union(pauses);
  long normal=end-start-overlap(start,end,stopped),accelerated=0L;
  for(Interval boost:active){
   long a=Math.max(start,boost.start),b=Math.min(end,boost.end);
   if(b>a)accelerated=Math.addExact(accelerated,b-a-overlap(a,b,stopped));
  }
  return Math.addExact(normal,Math.multiplyExact(MULTIPLIER-1L,accelerated));
 }

 /** Earliest time the target normal-production workload has been reached.
  * Can finish inside a boost instead of subtracting the whole boost blindly.
  * Only finite, known pause and boost intervals are modeled.
  */
 static long finishAt(long start,long target,List<Interval> boosts,List<Interval> pauses){
  if(target<=0)return start;
  long upper=Math.addExact(start,target);
  for(Interval pause:union(pauses))
   if(pause.end>start)upper=Math.addExact(upper,pause.end-Math.max(start,pause.start));
  long lower=start;
  while(lower<upper){
   long middle=lower+(upper-lower)/2;
   if(productionBetween(start,middle,boosts,pauses)>=target)upper=middle;
   else lower=middle+1;
  }
  return lower;
 }
}
