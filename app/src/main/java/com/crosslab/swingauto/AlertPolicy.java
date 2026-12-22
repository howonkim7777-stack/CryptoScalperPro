package com.crosslab.swingauto;
/** Pure state machine, timestamps in UTC; exact hour boundaries also KST :00. */
final class AlertPolicy {
 static final int NONE=0,FAULT=1,REPEAT=2,RECOVER=3;
 static class State {boolean expected;long since,lastHour=-1;String reason="";}
 static int apply(State s,long now,boolean healthy,String reason){
  if(!s.expected){s.since=0;s.lastHour=-1;s.reason="";return NONE;}
  if(healthy){boolean was=s.since>0;s.since=0;s.lastHour=-1;s.reason="";return was?RECOVER:NONE;}
  long hour=now/3600000L;
  if(s.since==0){s.since=Math.max(1,now);s.lastHour=hour;s.reason=reason;return FAULT;}
  s.reason=reason;
  if(hour>s.lastHour){s.lastHour=hour;return REPEAT;}return NONE;
 }
}
