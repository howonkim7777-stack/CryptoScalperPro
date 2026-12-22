package com.crosslab.swingauto;
import android.app.*;
import android.content.*;
import android.os.Build;
import android.provider.Settings;
import java.text.SimpleDateFormat;
import java.util.*;

final class Alerts {
 static final String STATUS="crosslab_swing", LONG="fill_long",SHORT="fill_short",WIN="exit_profit",LOSS="exit_loss",OTHER="exit_other",FAULT="engine_fault",RECOVER="engine_recovered",REPLAY="replayed_fill";
 static final int STATUS_ID=114,FAULT_ID=115,RECOVER_ID=116;
 static final String PREF="crosslab_watchdog";
 static void channels(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  // Existing channel ID is retained; Android owns existing user importance and sound.
  NotificationChannel st=new NotificationChannel(STATUS,"정상 감시 (무음)",NotificationManager.IMPORTANCE_MIN);
  st.setSound(null,null);st.enableVibration(false);st.setShowBadge(false);n.createNotificationChannel(st);
  String[][] defs={{LONG,"LONG 진입"},{SHORT,"SHORT 진입"},{WIN,"익절"},{LOSS,"손절"},{OTHER,"기타 청산"},{FAULT,"비정상 경고"},{RECOVER,"정상 복구"},{REPLAY,"통신 복구 재생"}};
  for(String[] d:defs){NotificationChannel ch=new NotificationChannel(d[0],d[1],NotificationManager.IMPORTANCE_HIGH);ch.enableVibration(true);ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);n.createNotificationChannel(ch);}
 }
 static PendingIntent tap(Context c){return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static String time(long t){if(t<=0)return "-";SimpleDateFormat f=new SimpleDateFormat("MM-dd HH:mm:ss",Locale.KOREA);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));return f.format(new Date(t));}
 static Notification status(Context c,String text){return new Notification.Builder(c,STATUS).setSmallIcon(R.drawable.status_icon).setContentTitle("CrossLab #102 · PAPER TRADING").setContentText(text).setContentIntent(tap(c)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PRIVATE).build();}
 static boolean permitted(Context c){return c.getSystemService(NotificationManager.class).areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED);}
 static String channel(Engine.FillEvent ev){
  if(ev.replay)return REPLAY;
  if(!ev.exit)return ev.d>0?LONG:SHORT;
  if(ev.reason!=null&&(ev.reason.contains("손절")||ev.reason.contains("비상"))&&ev.pnl<0)return LOSS;
  if(ev.reason!=null&&(ev.reason.contains("익절")||ev.reason.contains("트레일링")||ev.reason.contains("보호"))&&ev.pnl>0)return WIN;
  return OTHER;
 }
 static void fill(Context c,Engine.FillEvent ev){
  String dir=ev.d>0?"LONG":"SHORT",stage=ev.exit?"청산":"진입";
  String who=Engine.ACC[ev.account]+(ev.selected>=0&&ev.selected<4&&ev.selected!=ev.account?" / "+Engine.ACC[ev.selected]:"")+" · "+ev.source;
  String title="CrossLab · "+ev.symbol+" "+dir+" "+stage;
  String body=time(ev.at)+" 처리 · "+who+"\n"+String.format(Locale.US,"%s가 %.8g USDT · %.1fx",stage,ev.price,ev.lev);
  body+="\n"+(ev.replay?"통신복구 재생 · ":"1분봉 모의체결 · ")+"봉 "+time(ev.barTime);
  if(ev.exit)body+=String.format(Locale.US,"\n%s · ROE %+.2f%% · %+.2f USDT",ev.reason,ev.roe,ev.pnl);
  Notification n=new Notification.Builder(c,channel(ev)).setSmallIcon(R.drawable.status_icon).setContentTitle(title).setContentText(who+" · "+time(ev.at)).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(tap(c)).setWhen(ev.at).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
  c.getSystemService(NotificationManager.class).notify("trade-"+ev.seq,1000,n);
 }
 static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 static synchronized void expected(Context c,boolean on){
  SharedPreferences p=prefs(c);if(on&&!p.getBoolean("expected",false))p.edit().putLong("beat",System.currentTimeMillis()).putLong("lastRx",0).putString("reported","").apply();
  p.edit().putBoolean("expected",on).apply();if(on)WatchdogReceiver.schedule(c);else{p.edit().remove("since").remove("hour").remove("reason").remove("reported").apply();WatchdogReceiver.cancel(c);c.getSystemService(NotificationManager.class).cancel(FAULT_ID);}
 }
 static synchronized void beat(Context c,long lastRx){if(prefs(c).getBoolean("expected",false))prefs(c).edit().putLong("beat",System.currentTimeMillis()).putLong("lastRx",lastRx).apply();}
 static synchronized void report(Context c,boolean healthy,String reason,long lastRx){
  SharedPreferences p=prefs(c);if(p.getBoolean("expected",false)){p.edit().putString("reported",healthy?"":reason).putLong("lastRx",lastRx).apply();evaluate(c);}
 }
 static synchronized void evaluate(Context c){
  SharedPreferences p=prefs(c);long now=System.currentTimeMillis(),last=p.getLong("beat",0);
  AlertPolicy.State s=new AlertPolicy.State();s.expected=p.getBoolean("expected",false);s.since=p.getLong("since",0);s.lastHour=p.getLong("hour",-1);
  String reason=p.getString("reported","");if(s.expected&&(last<=0||now-last>180000||now<last-60000))reason="엔진 heartbeat 중단 / 서비스 감시 지연";
  if(s.expected&&!permitted(c))return; // Keep transition pending until notifications enabled.
  int out=AlertPolicy.apply(s,now,reason.isEmpty(),reason);
  if(out!=AlertPolicy.NONE&&s.expected){
   channels(c);boolean rec=out==AlertPolicy.RECOVER;
   String msg=rec?"정상 복구 · 반복 경고 종료":s.reason+"\n발생 "+time(s.since)+" / 마지막 수신 "+time(p.getLong("lastRx",0));
   Notification n=new Notification.Builder(c,rec?RECOVER:FAULT).setSmallIcon(R.drawable.status_icon).setContentTitle(rec?"CrossLab · 정상 복구":"CrossLab · 비정상 경고").setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setContentIntent(tap(c)).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
   NotificationManager nm=c.getSystemService(NotificationManager.class);if(rec)nm.cancel(FAULT_ID);nm.notify(rec?RECOVER_ID:FAULT_ID,n);
  }
  p.edit().putLong("since",s.since).putLong("hour",s.lastHour).putString("reason",s.reason).apply();
 }
 static void settings(Context c){c.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()));}
}
