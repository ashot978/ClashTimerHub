package nl.clashtimerhub.v2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Estimated whole gems and full time since the user's last confirmed collection.
 * Rates are hundredths of a gem per normal day (levels 1–10).
 * Sources: coc.guide/resource/gem-mine and cocmap.com/clash-of-clans/unit/gem-mine-builder-base.
 * A later observation changes the forecast, never the collection anchor.
 */
final class GemMineForecast {
 static final long DAY=86_400_000L, GEM=100L*DAY;
 private static final int[] RATE={0,216,240,264,288,312,336,384,432,480,504};
 private GemMineForecast(){}
 static boolean valid(int level){return level>=1&&level<RATE.length;}
 static int capacity(int level){return valid(level)?9+level:0;}
 static int rate(int level){return valid(level)?RATE[level]:0;}
 static final class Observation {
  final long at,upgradeEnd;
  final int level;
  Observation(long at,int level,long upgradeEnd){
   if(at<=0||!valid(level)||upgradeEnd<0)throw new IllegalArgumentException("Invalid mine observation");
   this.at=at;this.level=level;this.upgradeEnd=upgradeEnd;
  }
 }
 static final class Result {
  final long fullAt,collectedAt;
  final int gems,capacity,level;
  final boolean paused;
  // Absolute wall-clock boundaries: visual status only, not extra production.
  final long boostedUntil,nextBoostChangeAt;
  Result(long fullAt,long collectedAt,int gems,int capacity,int level,boolean paused,long boostedUntil,long nextBoostChangeAt){
   this.fullAt=fullAt;this.collectedAt=collectedAt;this.gems=gems;this.capacity=capacity;this.level=level;this.paused=paused;
   this.boostedUntil=boostedUntil;this.nextBoostChangeAt=nextBoostChangeAt;
  }
 }
 private static long ceil(long amount,long divisor){return amount/divisor+(amount%divisor==0?0:1);}
 private static List<ClockTowerForecast.Interval> pause(long start,long end){
  return end>start?Collections.singletonList(new ClockTowerForecast.Interval(start,end)):Collections.emptyList();
 }
 private static final class Progress {
  long amount,fullAt=-1L;
  int level;
  Progress(int level){this.level=level;}
  void level(int next){
   long cap=capacity(next)*GEM;
   amount=Math.min(amount,cap);
   if(amount<cap)fullAt=-1L;
   level=next;
  }
  void advance(long start,long end,long pauseUntil,List<ClockTowerForecast.Interval> boosts){
   if(end<=start)return;
   long cap=capacity(level)*GEM;
   if(amount>=cap){if(fullAt<0)fullAt=start;return;}
   int rate=rate(level);
   List<ClockTowerForecast.Interval> downtime=pause(start,pauseUntil);
   long work=ClockTowerForecast.productionBetween(start,end,boosts,downtime);
   long needed=ceil(cap-amount,rate);
   if(work>=needed){
    fullAt=ClockTowerForecast.finishAt(start,needed,boosts,downtime);
    amount=cap;
   }else amount+=work*rate;
  }
 }
 /** Each observation governs the following interval. Unknown upgrade starts and
  * unobserved boosts are not invented. If a later export confirms the next level,
  * use the previously observed upgrade end as its estimated effective start.
  */
 static Result calculate(long collectedAt,List<Observation> input,List<ClockTowerForecast.Interval> boosts,long now){
  if(collectedAt<=0||now<collectedAt||input.isEmpty())return null;
  ArrayList<Observation> obs=new ArrayList<>(input);
  obs.sort(Comparator.comparingLong(x->x.at));
  Observation current=null;
  for(Observation x:obs)if(x.at<=collectedAt)current=x;
  if(current==null)return null;
  Progress progress=new Progress(current.level);
  long cursor=collectedAt;
  for(Observation next:obs){
   if(next.at<=collectedAt||next.at>now)continue;
   long stop=current.upgradeEnd;
   // An observed ongoing same-level upgrade is evidence that production
   // remains paused until this export, even if an old estimate expired.
   if(stop>cursor&&next.upgradeEnd>next.at&&next.level==current.level)stop=Math.max(stop,next.at);
   if(stop>cursor&&stop<next.at&&next.upgradeEnd<=next.at&&next.level==current.level+1){
    progress.advance(cursor,stop,stop,boosts);
    progress.level(next.level);
    progress.advance(stop,next.at,0L,boosts);
   }else{
    progress.advance(cursor,next.at,stop,boosts);
    progress.level(next.level);
   }
   if(progress.amount>=capacity(progress.level)*GEM&&progress.fullAt<0)progress.fullAt=next.at;
   cursor=next.at;current=next;
  }
  progress.advance(cursor,now,current.upgradeEnd,boosts);
  int cap=capacity(progress.level);
  long needed=ceil(Math.max(0L,cap*GEM-progress.amount),rate(progress.level));
  long full=progress.fullAt>=0?progress.fullAt:
   ClockTowerForecast.finishAt(now,needed,boosts,pause(now,current.upgradeEnd));
  boolean paused=current.upgradeEnd>now;
  long boostedUntil=-1L,nextBoostChangeAt=Long.MAX_VALUE;
  if(full>now){
   // A known boost can color an active mine, but not a full or paused mine.
   // Keep the historical production credit after expiry; never apply 10x twice.
   for(ClockTowerForecast.Interval interval:ClockTowerForecast.union(boosts)){
    long start=Math.max(interval.start,current.upgradeEnd);
    long end=Math.min(interval.end,full);
    if(end<=start||end<=now)continue;
    if(start<=now){
     boostedUntil=end;
     nextBoostChangeAt=end;
    }else nextBoostChangeAt=start;
    break;
   }
  }
  return new Result(full,collectedAt,(int)(progress.amount/GEM),cap,progress.level,paused,boostedUntil,nextBoostChangeAt);
 }
}
