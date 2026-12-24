package com.quantlab.paper;
import android.app.*;
import android.content.*;
import android.os.*;
public final class LabService extends Service {
 static final String CHANNEL="ql_monitor"; static final int ID=90101;
 final Handler h=new Handler(Looper.getMainLooper());boolean alive;int idle;long sampleAt=0;
 final java.util.concurrent.ScheduledExecutorService daily=java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
 final Runnable tick=new Runnable(){public void run(){if(!alive)return;boolean any=false;
  for(int i=0;i<3;i++)if(LabRuntime.desired(LabService.this,i)){any=true;if(!LabRuntime.active(i))try{startService(new Intent(LabService.this,LabRuntime.WORKERS[i]));}catch(Exception e){LabRuntime.prefs(LabService.this).edit().putString("error_"+i,e.toString()).apply();}}
  if(any){idle=0;sampleHealth();}else if(++idle>=3){stopSelf();return;}
  h.postDelayed(this,15000);
 }};
 @Override public void onCreate(){super.onCreate();NotificationManager nm=getSystemService(NotificationManager.class);NotificationChannel c=new NotificationChannel(CHANNEL,"QL 공통 정상 감시",NotificationManager.IMPORTANCE_LOW);c.setSound(null,null);c.enableVibration(false);c.setShowBadge(false);nm.createNotificationChannel(c);
  PendingIntent tap=PendingIntent.getActivity(this,90101,new Intent(this,LabActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  startForeground(ID,new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ql_small).setContentTitle("QUANT TRADING LAB · 모의매매").setContentText("통합 감시 · 상세 상태는 앱에서 확인").setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE).build());alive=true;h.postDelayed(tick,1000);daily.scheduleWithFixedDelay(()->{try{sampleDaily();}catch(Exception ignored){}},5,30,java.util.concurrent.TimeUnit.SECONDS);
 }
 void sampleDaily()throws Exception{long now=System.currentTimeMillis(),day=now/86400000L*86400000L;SharedPreferences p=LabRuntime.prefs(this);for(int i=0;i<3;i++)for(int j=0;j<(i==2?6:1);j++){String key="daily_"+i+"_"+j;org.json.JSONObject rows=new org.json.JSONObject(p.getString(key,"{}"));if(rows.has(Long.toString(day))||!LabRuntime.active(i))continue;ModuleSnapshot s=LabRuntime.snapshot(this,i,j);if(!s.fresh||!s.active||s.last<=0||now-s.last>90000||s.last>now+5000||!Double.isFinite(s.equity))continue;rows.put(Long.toString(day),new org.json.JSONObject().put("time",now).put("equity",s.equity).put("delayed",now-day>300000));if(rows.length()>1000){long oldest=Long.MAX_VALUE;java.util.Iterator<String> it=rows.keys();while(it.hasNext())oldest=Math.min(oldest,Long.parseLong(it.next()));rows.remove(Long.toString(oldest));}p.edit().putString(key,rows.toString()).apply();}}
 void sampleHealth(){long elapsed=SystemClock.elapsedRealtime(),now=System.currentTimeMillis(),diff=sampleAt==0?0:Math.min(30000,Math.max(0,elapsed-sampleAt));sampleAt=elapsed;SharedPreferences p=LabRuntime.prefs(this);boolean good=MarketHub.lastOk>0&&MarketHub.lastOk>=MarketHub.lastError&&now-MarketHub.lastOk<90000;boolean old=p.getBoolean("comm_healthy",true);p.edit().putBoolean("comm_healthy",good).putLong("comm_total",p.getLong("comm_total",0)+diff).putLong("comm_bad",p.getLong("comm_bad",0)+(good?0:diff)).putLong("comm_outages",p.getLong("comm_outages",0)+(!good&&old?1:0)).apply();}
 @Override public int onStartCommand(Intent i,int flags,int id){if(i!=null){int m=i.getIntExtra("worker",-1);if(m>=0&&m<3&&LabRuntime.desired(this,m))try{startService(new Intent(this,LabRuntime.WORKERS[m]));}catch(Exception e){LabRuntime.prefs(this).edit().putString("error_"+m,e.toString()).apply();}}return START_STICKY;}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){alive=false;daily.shutdownNow();h.removeCallbacksAndMessages(null);for(Class<?> c:LabRuntime.WORKERS)stopService(new Intent(this,c));stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
