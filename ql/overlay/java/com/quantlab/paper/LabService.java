package com.quantlab.paper;
import android.app.*;
import android.content.*;
import android.os.*;
public final class LabService extends Service {
 static final String CHANNEL="ql_monitor"; static final int ID=90101;
 final Handler h=new Handler(Looper.getMainLooper());boolean alive;int idle;
 final Runnable tick=new Runnable(){public void run(){if(!alive)return;boolean any=false;
  for(int i=0;i<3;i++)if(LabRuntime.desired(LabService.this,i)){any=true;if(!LabRuntime.active(i))try{startService(new Intent(LabService.this,LabRuntime.WORKERS[i]));}catch(Exception e){LabRuntime.prefs(LabService.this).edit().putString("error_"+i,e.toString()).apply();}}
  if(any){idle=0;}else if(++idle>=3){stopSelf();return;}
  h.postDelayed(this,15000);
 }};
 @Override public void onCreate(){super.onCreate();NotificationManager nm=getSystemService(NotificationManager.class);NotificationChannel c=new NotificationChannel(CHANNEL,"QL 공통 정상 감시",NotificationManager.IMPORTANCE_LOW);c.setSound(null,null);c.enableVibration(false);c.setShowBadge(false);nm.createNotificationChannel(c);
  PendingIntent tap=PendingIntent.getActivity(this,90101,new Intent(this,LabActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  startForeground(ID,new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ql_small).setContentTitle("QUANT TRADING LAB · 모의매매").setContentText("통합 감시 · 상세 상태는 앱에서 확인").setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE).build());alive=true;h.postDelayed(tick,1000);
 }
 @Override public int onStartCommand(Intent i,int flags,int id){if(i!=null){int m=i.getIntExtra("worker",-1);if(m>=0&&m<3&&LabRuntime.desired(this,m))try{startService(new Intent(this,LabRuntime.WORKERS[m]));}catch(Exception e){LabRuntime.prefs(this).edit().putString("error_"+m,e.toString()).apply();}}return START_STICKY;}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){alive=false;h.removeCallbacksAndMessages(null);for(Class<?> c:LabRuntime.WORKERS)stopService(new Intent(this,c));stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
