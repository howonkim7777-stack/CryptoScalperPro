package com.crosslab.swingauto;

/** Presentation and notification policy only: never used by the trading engine. */
final class QuietAlertPolicy {
 static boolean trade(int index){return index>=1&&index<=7;}
 static boolean mayPost(int index,boolean individual,boolean group,boolean test){return trade(index)&&(test||(individual&&group));}
 static long seconds(int value,int fallback){return (value>=5&&value<=3600?value:fallback)*1000L;}
 static final class State {
  long since,stableSince,lastFault,lastRecovery,lastDuration,lastHour=-1,count;
  String reason="";
  boolean network,engine;
 }
 static String update(State s,long now,boolean expected,boolean ready,String net,String err,long longMs,long recoveryMs){
  if(!expected){s.since=0;s.stableSince=0;s.reason="";s.network=false;s.engine=false;s.lastHour=-1;return "사용자 중지";}
  boolean bad=!net.isEmpty()||!err.isEmpty();
  if(bad){
   if(s.since==0||now<s.since){s.since=now;s.lastFault=now;s.count++;s.lastHour=now/3600000L;}
   s.stableSince=0;s.network=!net.isEmpty();s.engine=!err.isEmpty();
   s.reason=(s.network?"통신 장애 · "+net:"")+(s.network&&s.engine?" / ":"")+(s.engine?"엔진 오류 · "+err:"");
   s.lastHour=Math.max(s.lastHour,now/3600000L);
   return (now-s.since>=longMs?"장기 장애 · ":"")+s.reason+" ("+Math.max(0,(now-s.since)/1000)+"초)";
  }
  if(s.since>0){
   if(!ready){s.stableSince=0;return "복구 확인 대기 · "+s.reason;}
   if(s.stableSince==0||now<s.stableSince)s.stableSince=now;
   if(now-s.stableSince<recoveryMs)return "복구 안정성 확인 · "+Math.max(0,(recoveryMs-(now-s.stableSince)+999)/1000)+"초";
   s.lastRecovery=now;s.lastDuration=Math.max(0,s.stableSince-s.since);s.since=0;s.stableSince=0;s.reason="";s.network=false;s.engine=false;s.lastHour=-1;
  }
  return ready?"정상 감시·매매":"초기 시세 및 지표 확인 중";
 }
}
