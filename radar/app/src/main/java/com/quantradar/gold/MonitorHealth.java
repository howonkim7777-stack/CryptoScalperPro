package com.quantradar.gold;

/** Notification policy ONLY. Does not authorize stale signal evaluation or fills. */
public final class MonitorHealth {
 public static final long STARTUP_MS=90_000, BAD_MS=60_000, GOOD_MS=30_000;
 public enum Event { NONE, ALERT, RESTORED }
 private long badSince=-1,goodSince=-1,lastAlertHour=Long.MIN_VALUE;
 private boolean fault;
 public boolean fault(){return fault;}
 public void reset(){badSince=goodSince=-1;lastAlertHour=Long.MIN_VALUE;fault=false;}
 public Event observe(long elapsed,long wall,boolean bad,boolean immediate){
  long hour=Math.floorDiv(wall,3600_000L); // KST also changes at each whole UTC hour
  if(bad){
   goodSince=-1;
   if(badSince<0)badSince=elapsed;
   if(!fault&&(immediate||elapsed-badSince>=BAD_MS)){fault=true;lastAlertHour=hour;return Event.ALERT;}
   if(fault&&hour>lastAlertHour){lastAlertHour=hour;return Event.ALERT;}
  }else{
   badSince=-1;
   if(!fault)return Event.NONE;
   if(goodSince<0)goodSince=elapsed;
   if(elapsed-goodSince>=GOOD_MS){reset();return Event.RESTORED;}
  }
  return Event.NONE;
 }
}
