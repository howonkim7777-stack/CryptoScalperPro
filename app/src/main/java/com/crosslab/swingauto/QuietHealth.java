package com.crosslab.swingauto;
import android.content.SharedPreferences;
import android.graphics.Color;

/** Persistent, app-only operational diagnostics; no notification dispatch or account writes. */
final class QuietHealth {
 static final String P="quiet.";
 static void observe(SharedPreferences p,long now,boolean expected,boolean ready,String net,String err){
  QuietAlertPolicy.State s=new QuietAlertPolicy.State();
  s.since=p.getLong(P+"since",0);s.stableSince=p.getLong(P+"stable",0);s.lastFault=p.getLong(P+"lastFault",0);s.lastRecovery=p.getLong(P+"lastRecovery",0);s.lastDuration=p.getLong(P+"lastDuration",0);s.lastHour=p.getLong(P+"hour",-1);s.count=p.getLong(P+"count",0);
  s.reason=p.getString(P+"reason","");s.network=p.getBoolean(P+"network",false);s.engine=p.getBoolean(P+"engine",false);
  String health=QuietAlertPolicy.update(s,now,expected,ready,net,err,QuietAlertPolicy.seconds(p.getInt(P+"longSeconds",180),180),QuietAlertPolicy.seconds(p.getInt(P+"recoverySeconds",30),30));
  p.edit().putLong(P+"since",s.since).putLong(P+"stable",s.stableSince).putLong(P+"lastFault",s.lastFault).putLong(P+"lastRecovery",s.lastRecovery).putLong(P+"lastDuration",s.lastDuration).putLong(P+"hour",s.lastHour).putLong(P+"count",s.count).putBoolean(P+"network",s.network).putBoolean(P+"engine",s.engine).putString(P+"reason",s.reason).putString("health",health).apply();
 }
 static int color(SharedPreferences p,int normal,int red,int muted){String s=p.getString("health","");return s.startsWith("정상")?normal:p.getLong(P+"since",0)>0||s.contains("오류")||s.contains("장애")?red:muted;}
 static String history(SharedPreferences p){long f=p.getLong(P+"lastFault",0),r=p.getLong(P+"lastRecovery",0);return "감시 장애 "+p.getLong(P+"count",0)+"회 · 최근 장애 "+date(f)+" · 복구 "+date(r)+" · 최근 지속 "+p.getLong(P+"lastDuration",0)/1000+"초";}
 static String date(long t){if(t==0)return "-";java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("MM-dd HH:mm:ss",java.util.Locale.KOREA);f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Seoul"));return f.format(new java.util.Date(t));}
}
