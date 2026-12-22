package com.scalper.pro;

/** Pure classification and clock logic; independent of Android and the strategy. */
final class SwingAlertPolicy {
 static String entry(String side){return "SHORT".equals(side)?"short_entry":"long_entry";}
 static String exit(String reason){
  if(reason.contains("수동"))return "manual_exit";
  // An ambiguous simultaneous hit is not a verified take-profit.
  if(reason.contains("동시"))return "auto_exit";
  if(reason.contains("비상손절"))return "emergency_exit";
  if(reason.contains("손절"))return "stop_loss";
  if(reason.contains("익절"))return "take_profit";
  return "auto_exit";
 }
 static double progress(double actual,double target,boolean maximum){if(!Double.isFinite(actual)||!Double.isFinite(target)||target<=0)return 0;if(maximum)return actual<=target?1:target/actual;return Math.max(0,Math.min(1,actual/target));}
 static long hour(long now){return Math.floorDiv(now,3600000L);}
 static boolean repeat(long now,long since,long lastHour){return since>0&&hour(now)>hour(since)&&hour(now)>lastHour;}
 static long nextCheck(long now){return Math.min(now+300000L,(hour(now)+1)*3600000L);}
 static boolean stale(long now,long time,long threshold){return time<=0||now-time>threshold||now<time;}
}
