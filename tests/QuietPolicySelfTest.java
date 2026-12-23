package com.crosslab.swingauto;
class QuietPolicySelfTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 public static void main(String[] args){
  for(int i=-1;i<15;i++){boolean t=i>=1&&i<=7;check(QuietAlertPolicy.mayPost(i,true,true,false)==t,"allowlist "+i);check(QuietAlertPolicy.mayPost(i,false,false,true)==t,"test allowlist "+i);check(!QuietAlertPolicy.mayPost(i,false,true,false),"individual OFF");check(!QuietAlertPolicy.mayPost(i,true,false,false),"group OFF");}
  QuietAlertPolicy.State s=new QuietAlertPolicy.State();long t=1000000;
  check(QuietAlertPolicy.update(s,t,true,true,"","",180000,30000).startsWith("정상"),"normal");
  for(int i=0;i<3;i++){long n=t+100000+i*180000;check(QuietAlertPolicy.update(s,n,true,false,"수신 중단","",180000,30000).contains("통신 장애"),"red immediately");check(QuietAlertPolicy.update(s,n+15000,true,true,"","",180000,30000).contains("복구 안정성"),"15s drop");check(QuietAlertPolicy.update(s,n+45000,true,true,"","",180000,30000).startsWith("정상"),"stable30");}
  check(s.count==3&&s.lastDuration==15000,"short outage history");
  long n=t+1000000;QuietAlertPolicy.update(s,n,true,false,"수신","",180000,30000);check(QuietAlertPolicy.update(s,n+180000,true,false,"수신","",180000,30000).startsWith("장기 장애"),"long");
  check(QuietAlertPolicy.update(s,n+181000,true,false,"","서비스 오류",180000,30000).contains("엔진 오류"),"independent error");check(QuietAlertPolicy.update(s,n+211000,true,false,"","",180000,30000).contains("복구 확인"),"no fresh cycle");
  check(QuietAlertPolicy.update(s,n+212000,false,false,"","",180000,30000).equals("사용자 중지")&&s.since==0,"intentional stop");
  System.out.println("PASS trade-only allowlist including TEST, individual/master OFF, short outages, stable recovery, long outage, engine error and intentional stop");
 }
}
