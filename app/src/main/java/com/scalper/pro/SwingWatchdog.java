package com.scalper.pro;
import android.app.*;
import android.content.*;
import org.json.*;

/** Separate monitoring thread plus inexact OS alarm fallback; no orders or strategy mutations. */
public final class SwingWatchdog extends BroadcastReceiver {
 static final Object LOCK=new Object();
 static volatile boolean live=false;
 static PendingIntent pending(Context c){return PendingIntent.getBroadcast(c,12501,new Intent(c,SwingWatchdog.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static void schedule(Context c){try{c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,SwingAlertPolicy.nextCheck(System.currentTimeMillis()),pending(c));}catch(Exception ignored){}}
 static void cancel(Context c){try{c.getSystemService(AlarmManager.class).cancel(pending(c));}catch(Exception ignored){}}
 static boolean expected(Context c){JSONObject s=Upgrade122.state(c.getSharedPreferences(SwingMarket.PREF,0));return s.optBoolean("running")&&!s.optBoolean("systemStopped");}
 static void started(Context c){live=true;c.getSharedPreferences(SwingMarket.PREF,0).edit().putLong("sbWatchStart",System.currentTimeMillis()).remove("serviceError").remove("riskError").remove("engineNetError").apply();schedule(c);}
 static void stopped(Context c){live=false;check(c);if(expected(c))schedule(c);else cancel(c);}
 @Override public void onReceive(Context c,Intent i){check(c);SwingAlerts.drain(c);if(expected(c))schedule(c);else cancel(c);}
 static String status(Context c){return SwingAlerts.prefs(c).getString("health","감시 준비");}
 static void check(Context c){
  synchronized(LOCK){try{
   SharedPreferences p=c.getSharedPreferences(SwingMarket.PREF,0),a=SwingAlerts.prefs(c);JSONObject s=Upgrade122.state(p);
   if(!expected(c)){QuietHealth.observe(a,System.currentTimeMillis(),false,false,"","");return;}
   long now=System.currentTimeMillis(),start=p.getLong("sbWatchStart",0),progress=p.getLong("sbScanStart",0),completed=p.getLong("serviceHeartbeat",0),last=p.getLong("engineLastOk",0);
   boolean grace=live&&start>0&&now-start<120000;
   String net=p.getString("engineNetError","");
   boolean network=!net.isEmpty()||(!grace&&SwingAlertPolicy.stale(now,last,90000));
   String error=p.getString("serviceError","");String riskError=p.getString("riskError","");if(!riskError.isEmpty())error+=" · 위험감시 "+riskError;
   boolean engine=!live||!error.isEmpty()||network||(!grace&&(SwingAlertPolicy.stale(now,progress,120000)||SwingAlertPolicy.stale(now,completed,120000)));
   // The scanner publishes valid confirmed indicators even if there is no entry.
   long scan=p.getLong("sbScanComplete",0),risk=p.getLong("riskLastScan",0);
   if(!grace&&(SwingAlertPolicy.stale(now,scan,120000)||SwingAlertPolicy.stale(now,risk,90000)))engine=true;
   // A blocked network can delay indicators and risk scans; never duplicate it as an internal fault.
   String engineReason=!live?"서비스 실행 중단 · 앱을 열어 재개":!error.trim().isEmpty()?error:engine&&!network?"분석/포지션 감시 heartbeat 지연":"";
   long since=a.getLong(QuietHealth.P+"since",0);
   boolean ready=!grace&&!network&&engineReason.isEmpty()&&(since==0||(completed>=since&&scan>=since&&risk>=since));
   QuietHealth.observe(a,now,true,ready,network?(net.isEmpty()?"최신 데이터 지연":net):"",engineReason);

  }catch(Exception e){SwingAlerts.prefs(c).edit().putString("health","감시 오류: "+e).apply();}}
 }
}
