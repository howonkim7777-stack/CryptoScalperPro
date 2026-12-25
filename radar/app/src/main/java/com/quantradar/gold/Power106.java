package com.quantradar.gold;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;

/** One authoritative minute stream. Higher intervals use the same exchange UTC bucket
 * and only complete, contiguous minute candles. Missing source bars never become synthetic data. */
public final class Power106 {
 public static final int FRONT_PREVIEW_MS=1000,BACK_PREVIEW_MS=2500;
 public static Bar merge(Bar first,Bar last){if(first==null)return last;return new Bar(first.t,first.o,Math.max(first.h,last.h),Math.min(first.l,last.l),last.c,first.v+last.v,first.q+last.q);}
 public static Bar aggregate(Series one,long start,long end){
  Bar out=null;for(long t=start;t<end;t+=MIN){Bar b=one.at(t);if(b==null)return null;out=merge(out,b);}return out;
 }
 public static final class Aggregator {
  private final long[] revisions=new long[TF.length],minutes=new long[TF.length];
  private final Bar[] prefixes=new Bar[TF.length];private final boolean[] valid=new boolean[TF.length];
  public Aggregator(){Arrays.fill(revisions,-1);Arrays.fill(minutes,-1);}
  /** Returns bitmask of higher timeframe closes, 1h index 4. */
  public int update(Market m,Bar minute,boolean closed,long event){
   int mask=0;Series one=m.frames[0];for(int i=1;i<TF.length;i++){int tf=TF[i];long width=tf*MIN,start=minute.t/width*width;
    if(minutes[i]!=minute.t||revisions[i]!=one.revision()){minutes[i]=minute.t;revisions[i]=one.revision();prefixes[i]=aggregate(one,start,minute.t);valid[i]=start==minute.t||prefixes[i]!=null;}
    if(!valid[i])continue;Bar bar=merge(prefixes[i],minute);boolean finalBar=closed&&minute.t+MIN==start+width;Series higher=m.frames[i];
    if(higher.put(bar,finalBar)){higher.lastEvent=event;if(finalBar)mask|=1<<i;}
   }return mask;
  }
  /** Fill only complete missing higher bars from cached minute history; startup older history uses REST. */
  public static void repairHigher(Market m,long now){
   Series one=m.frames[0];for(int i=1;i<TF.length;i++){Series s=m.frames[i];if(s.size()<120)continue;long width=s.tf*MIN,expected=now/width*width-width;
    for(long t=s.last()+width;t<=expected&&t>=one.first()&&t>=0;t+=width){Bar b=aggregate(one,t,t+width);if(b==null)break;s.put(b,true);}
   }
  }
 }
 /** Virtual history stays stored; only unfinished or still-within-120m records need per-candle work. */
 public static boolean track(Virtual v,long now){return !v.done()||v.entryTime>0&&!"취소".equals(v.status)&&now<=v.entryTime+121*MIN;}
}
