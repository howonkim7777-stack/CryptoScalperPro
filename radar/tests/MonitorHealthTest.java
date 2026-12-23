package com.quantradar.gold;
import static com.quantradar.gold.MonitorHealth.Event.*;
public class MonitorHealthTest {
 static void expect(MonitorHealth.Event actual,MonitorHealth.Event expected,String label){
  if(actual!=expected)throw new AssertionError(label+": "+actual+" != "+expected);
  System.out.println("PASS "+label);
 }
 public static void main(String[] args){
  MonitorHealth h=new MonitorHealth();
  for(int k=0;k<20;k++){
   long t=k*60_000L;
   expect(h.observe(t,t,true,false),NONE,"minute boundary temporary delay "+k);
   expect(h.observe(t+4000,t+4000,false,false),NONE,"brief sync completes "+k);
  }
  h.reset();
  long t=1_000_000;
  expect(h.observe(t,t,true,false),NONE,"start delay");
  expect(h.observe(t+59999,t+59999,true,false),NONE,"under 60 sec");
  expect(h.observe(t+60000,t+60000,true,false),ALERT,"one sustained fault");
  expect(h.observe(t+62000,t+62000,true,false),NONE,"no repeat within hour");
  expect(h.observe(3_600_000,3_600_000,true,false),ALERT,"repeat at hour");
  expect(h.observe(3_602_000,3_602_000,true,false),NONE,"once at hour");
  expect(h.observe(3_604_000,3_604_000,false,false),NONE,"recovery candidate");
  expect(h.observe(3_620_000,3_620_000,true,false),NONE,"brief recovery flaps");
  expect(h.observe(3_621_000,3_621_000,false,false),NONE,"new stable recovery candidate");
  expect(h.observe(3_650_999,3_650_999,false,false),NONE,"under 30 secs");
  expect(h.observe(3_651_000,3_651_000,false,false),RESTORED,"single stable recovery");
  expect(h.observe(3_652_000,3_652_000,false,false),NONE,"no duplicate recovery");
  expect(h.observe(3_653_000,3_653_000,true,true),ALERT,"immediate real engine error");
  expect(h.observe(3_654_000,3_654_000,true,true),NONE,"repeated engine exception suppressed");
  h.reset();expect(h.observe(7_200_000,7_200_000,false,false),NONE,"manual stop/reset no recovery alert");
 }
}
