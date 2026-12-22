package com.crosslab.swingauto;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;

public class PaperService extends Service{
 private volatile boolean stop;private Thread worker;private Engine e;private Store store;
 private static final String CHANNEL="crosslab_swing";
 public static volatile boolean active=false;
 @Override public void onCreate(){super.onCreate();store=Store.get(this);e=Store.model(this);NotificationChannel c=new NotificationChannel(CHANNEL,"CrossLab 모의매매",NotificationManager.IMPORTANCE_LOW);getSystemService(NotificationManager.class).createNotificationChannel(c);}
 private Notification notification(String text){Intent i=new Intent(this,MainActivity.class);PendingIntent click=PendingIntent.getActivity(this,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.status_icon).setContentTitle("CrossLab Swing Auto · 모의매매").setContentText(text).setContentIntent(click).setOngoing(true).build();}
 @Override public int onStartCommand(Intent i,int flags,int id){startForeground(114,notification("공식 공개 시세 연결 중"));if(worker==null){stop=false;active=true;synchronized(e){e.running=true;e.settings.live=true;e.status="연결 중";}worker=new Thread(this::loop,"CrossLab-market");worker.start();}return START_STICKY;}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){stop=true;active=false;if(worker!=null)worker.interrupt();synchronized(e){e.running=false;e.status="엔진 중지";}try{store.save(e);}catch(Exception x){}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
 private void loop(){long wait=2000,prev=SystemClock.elapsedRealtime();int rounds=0;
  while(!stop){
   boolean all=true,dirty=false;long now;
   try{now=MarketClient.time();}catch(Exception ex){now=0;all=false;}
   if(now>0)for(String sym:Engine.SYMBOLS){if(stop)break;try{
    long last; synchronized(e){last=e.markets.get(sym).last;}
    if(last<0){synchronized(e){e.status=sym+" 지표 초기화";}Engine.Market m=MarketClient.bootstrap(sym,now);if(stop)break;synchronized(e){m.allow=e.markets.get(sym).allow;e.markets.put(sym,m);store.save(e);}last=m.last;}
    if(stop)break;now=MarketClient.time();double quote=MarketClient.quote(sym);synchronized(e){e.setQuote(sym,quote,now);e.markets.get(sym).net="연결 정상";e.lastRx=System.currentTimeMillis();}
    long end=(now/Engine.MIN)*Engine.MIN;
    while(!stop&&last+Engine.MIN<end){
     long from=last+Engine.MIN;List<Engine.Bar> bars=MarketClient.bars(sym,"1m",1000,from,now);if(bars.isEmpty())break;
     Map<Long,MarketClient.Funding> funding=MarketClient.funding(sym,Math.max(0,from-2*86400000L),bars.get(bars.size()-1).t+Engine.MIN-1);
     synchronized(e){for(Map.Entry<Long,MarketClient.Funding> f:funding.entrySet())if(f.getKey()<=last&&Double.isFinite(f.getValue().mark))e.reconcileFunding(sym,f.getKey(),f.getValue().rate*f.getValue().mark);}
     for(Engine.Bar b:bars){if(stop)break;if(b.t<=last)continue;MarketClient.Funding f=funding.get(b.t);
      double fundingPrice=f==null?0:f.rate*(Double.isFinite(f.mark)?f.mark:b.o);
      boolean fresh=b.t==end-Engine.MIN&&end-from<=2*Engine.MIN;
      synchronized(e){e.minute(sym,b,fundingPrice,fresh, fresh?"실시간 1분 재생":"통신복구 재생");}last=b.t;dirty=true;
     }
     if(bars.size()<1000)break;
    }
   }catch(Exception ex){all=false;synchronized(e){e.markets.get(sym).net=ex.getMessage()==null?"연결 오류":ex.getMessage();}}}
   long m=SystemClock.elapsedRealtime();
   synchronized(e){e.uptimeMs+=Math.max(0,m-prev);prev=m;
    if(all&&now>0){if(e.offlineSince>0){e.offlineMs+=System.currentTimeMillis()-e.offlineSince;e.offlineSince=0;}e.status="분석 중 · "+(e.settings.entry?"신규진입 허용":"진입 중지");wait=10000;}
    else{if(e.offlineSince==0){e.offlineSince=System.currentTimeMillis();e.reconnects++;}if(!e.settings.bypass)e.settings.entry=false;e.status="통신 복구 중 (새 진입은 신선한 봉만)";wait=Math.min(120000,Math.max(3000,wait*2));}
   }
   try{if(dirty||++rounds%12==0)store.save(e);getSystemService(NotificationManager.class).notify(114,notification(e.status));Thread.sleep(wait);}catch(InterruptedException x){break;}catch(Exception x){synchronized(e){e.status="저장/알림 오류: "+x.getMessage();e.settings.entry=false;}}
  }
 }
}
