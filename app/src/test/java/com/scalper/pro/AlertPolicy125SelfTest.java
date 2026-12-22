package com.scalper.pro;
public final class AlertPolicy125SelfTest {
 static void check(boolean pass){if(!pass)throw new AssertionError("Alert policy regression");}
 public static void main(String[] args){
  check(AlertPolicy125.entry("LONG").equals("long_entry"));check(AlertPolicy125.entry("SHORT").equals("short_entry"));
  check(AlertPolicy125.exit("고정 ROE 익절").equals("take_profit"));check(AlertPolicy125.exit("ATR 손절").equals("stop_loss"));check(AlertPolicy125.exit("비상손절 · 통신복구 청산").equals("emergency_exit"));check(AlertPolicy125.exit("수동청산").equals("manual_exit"));check(AlertPolicy125.exit("MACD 0선 이탈").equals("auto_exit"));check(AlertPolicy125.exit("장애 중 익절·손절 동시 도달").equals("auto_exit"));
  long onset=3600000L+37*60000L; check(!AlertPolicy125.repeat(onset,onset,1));check(AlertPolicy125.repeat(7200000L,onset,1));check(!AlertPolicy125.repeat(7200010L,onset,2));check(AlertPolicy125.repeat(10800000L,onset,2));check(!AlertPolicy125.repeat(10800000L,0,2));check(AlertPolicy125.nextCheck(7199000L)==7200000L);
  check(AlertPolicy125.stale(10000,1000,1000));check(!AlertPolicy125.stale(10000,9001,1000));System.out.println("AlertPolicy125 PASS");
 }
}
