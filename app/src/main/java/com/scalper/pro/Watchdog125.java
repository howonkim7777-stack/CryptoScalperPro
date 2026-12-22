package com.scalper.pro;
import android.app.*;
import android.content.*;
import org.json.*;

/** Separate monitoring thread plus inexact OS alarm fallback; no orders or strategy mutations. */
public final class Watchdog125 extends BroadcastReceiver {
 static final Object LOCK=new Object();
 static volatile boolean live=false;
 static PendingIntent pending(Context c){return PendingIntent.getBroadcast(c,12501,new Intent(c,Watchdog125.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static void schedule(Context c){try{c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,AlertPolicy125.nextCheck(System.currentTimeMillis()),pending(c));}catch(Exception ignored){}}
 static void cancel(Context c){try{c.getSystemService(AlarmManager.class).cancel(pending(c));}catch(Exception ignored){}}
 static boolean expected(Context c){JSONObject s=Upgrade122.state(c.getSharedPreferences("v071",0));return s.optBoolean("running")&&!s.optBoolean("systemStopped");}
 static void started(Context c){live=true;c.getSharedPreferences("v071",0).edit().putLong("watchStart125",System.currentTimeMillis()).apply();schedule(c);}
 static void stopped(Context c){live=false;check(c);if(expected(c))schedule(c);else cancel(c);}
 @Override public void onReceive(Context c,Intent i){check(c);TradeAlerts125.drain(c);if(expected(c))schedule(c);else cancel(c);}
 static String status(Context c){return TradeAlerts125.prefs(c).getString("health","감시 준비");}
 static void check(Context c){
  synchronized(LOCK){try{
   SharedPreferences p=c.getSharedPreferences("v071",0),a=TradeAlerts125.prefs(c);JSONObject s=Upgrade122.state(p);
   if(!expected(c)){a.edit().putString("health","사용자 중지").remove("since").remove("hour").remove("network").remove("engine").apply();return;}
   long now=System.currentTimeMillis(),start=p.getLong("watchStart125",0),progress=p.getLong("watchProgress125",0),completed=p.getLong("watchCompleted125",0),last=p.getLong("engineLastOk",0);
   boolean grace=live&&start>0&&now-start<120000;
   String net=p.getString("engineNetError","");
   boolean network=!net.isEmpty()||(!grace&&AlertPolicy125.stale(now,last,360000));
   String error=p.getString("serviceError","");
   boolean engine=!live||!error.isEmpty()||(!grace&&(AlertPolicy125.stale(now,progress,240000)||AlertPolicy125.stale(now,completed,240000)));
   // The scanner publishes valid confirmed indicators even if there is no entry.
   long scan=p.getLong("watchScan125",0),risk=p.getLong("watchRisk125",0);
   if(!grace&&(AlertPolicy125.stale(now,scan,240000)||AlertPolicy125.stale(now,risk,180000)))engine=true;
   long since=a.getLong("since",0),lastHour=a.getLong("hour",-1);
   // No recovery merely on successful HTTP: require a completed post-outage cycle with current analysis and risk checks.
   if(since>0&&!engine&&!network&&(completed<since||scan<since||risk<since))engine=true;
   String reason=(!live?"서비스 실행 중단 · 앱을 열어 재개":!error.isEmpty()?error:engine?"분석/포지션 감시 heartbeat 지연":"")+(network?" · 통신 "+(net.isEmpty()?"최신 데이터 지연":net):"");
   JSONArray ps=s.optJSONArray("positions");String context="보유 "+(ps==null?0:ps.length())+"개 · "+(live?"자동 재조회 중":"사용자 재개 필요");
   if(network&&!a.getBoolean("network",false))TradeAlerts125.send(c,"network_error","network:"+now,TradeAlerts125.stamp(now)+" 통신 장애",reason+"\n"+context,now,false);
   if(engine&&!a.getBoolean("engine",false))TradeAlerts125.send(c,"engine_error","engine:"+now,TradeAlerts125.stamp(now)+" 비정상 작동",reason+"\n"+context,now,false);
   if(network||engine){
    if(since==0){since=now;lastHour=AlertPolicy125.hour(now);}
    if(AlertPolicy125.repeat(now,since,lastHour)){TradeAlerts125.send(c,"hourly_warning","hour:"+AlertPolicy125.hour(now),TradeAlerts125.stamp(now)+" 미복구 정시 경고",reason+"\n장애 "+Math.max(0,(now-since)/60000)+"분 · "+context,now,false);lastHour=AlertPolicy125.hour(now);}
    a.edit().putLong("since",since).putLong("hour",lastHour).putBoolean("network",network||a.getBoolean("network",false)).putBoolean("engine",engine||a.getBoolean("engine",false)).putString("health",reason.trim()).apply();
   }else if(!grace){
    if(since>0){if(a.getBoolean("network",false))TradeAlerts125.send(c,"network_recovered","net-ok:"+since,TradeAlerts125.stamp(now)+" 통신 복구","최신 시세 및 분석 확인",now,false);
     TradeAlerts125.send(c,"engine_recovered","ok:"+since,TradeAlerts125.stamp(now)+" 정상 감시 복구","장애 "+Math.max(0,(now-since)/60000)+"분 · "+context,now,false);}
    a.edit().remove("since").remove("hour").remove("network").remove("engine").putString("health","정상 감시·매매").apply();
   }else a.edit().putString("health","초기 시세 및 지표 확인 중").apply();
  }catch(Exception e){TradeAlerts125.prefs(c).edit().putString("health","감시 오류: "+e).apply();}}
 }
}
