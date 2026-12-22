package com.crosslab.swingauto;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;

/** One shared data stream for all six virtual accounts. No authenticated/order API. */
public class PaperService extends Service {
 private volatile boolean stop;private boolean storageHealthy=true;private Thread worker;private Engine e;private Store store;private java.util.concurrent.ScheduledExecutorService watchdog;
 public static volatile boolean active=false,scannerBusy=false;
 private final Map<String,Map<Long,MarketClient.Funding>> fundingCache=new HashMap<>();
 private final Map<String,Long> fundingAt=new HashMap<>();
 private Set<String> contracts=Collections.emptySet();private long contractsAt=0;
 private static class EngineStepException extends java.io.IOException{EngineStepException(String m,Throwable e){super(m,e);}}
 @Override public void onCreate(){super.onCreate();store=Store.get(this);e=Store.model(this);Alerts.channels(this);}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null&&!e.settings.live){Alerts.expected(this,false);stopSelf();return START_NOT_STICKY;}
  startForeground(Alerts.STATUS_ID,Alerts.status(this,"공개 시세 확인 중"));
  if(worker==null){synchronized(e){if(!e.settings.live){e.settings.live=true;store.save(e);}e.running=true;e.status="연결 중";}
   Alerts.expected(this,true);Alerts.beat(this,e.lastRx);stop=false;active=true;watchdog=java.util.concurrent.Executors.newSingleThreadScheduledExecutor();watchdog.scheduleWithFixedDelay(()->{try{if(!stop)Alerts.evaluate(this);}catch(Exception ignored){}},0,2,java.util.concurrent.TimeUnit.SECONDS);worker=new Thread(this::loop,"CrossLab-market");worker.start();}
  return START_STICKY;
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){stop=true;active=false;if(watchdog!=null)watchdog.shutdownNow();if(worker!=null)worker.interrupt();
  synchronized(e){e.running=false;e.status="엔진 중지";if(!e.settings.live)Alerts.expected(this,false);else Alerts.report(this,false,"백그라운드 서비스 중단",e.lastRx);}
  try{store.save(e);}catch(Exception x){Alerts.report(this,false,"저장 오류",e.lastRx);}stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
 private void pulse(){Alerts.beat(this,e.lastRx);}
 private void fault(String sym,Exception ex){String msg=sym+" · "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage());
  synchronized(e){e.recentError=msg;Engine.Market m=e.markets.get(sym);if(m!=null)m.net=msg;if(e.offlineSince==0){e.offlineSince=System.currentTimeMillis();e.reconnects++;}e.status="통신/처리 복구 중";}
  if(ex instanceof EngineStepException||sym.equals("DB/알림"))Alerts.report(this,false,msg,e.lastRx);else Alerts.reportNetwork(this,msg,e.lastRx);
 }
 private void flush() {
  storageHealthy=false;
  synchronized(e){
   // Save first, so fill notifications only follow a persisted virtual fill. Stable tags prevent duplicate cards.
   store.save(e);
   if(!e.events.isEmpty()){boolean changed=false;long now=System.currentTimeMillis();
    for(Iterator<Engine.FillEvent> it=e.events.iterator();it.hasNext();){Engine.FillEvent ev=it.next();
     if(!AlertRouting.recent(ev,now)){it.remove();changed=true;}
     else if(Alerts.permitted(this)){Alerts.fill(this,ev);it.remove();changed=true;}
    }if(changed)store.save(e);
   }
  }
  storageHealthy=true;
 }
 private Map<Long,MarketClient.Funding> funding(String sym,long from,long end)throws Exception{
  long at=fundingAt.getOrDefault(sym,0L);
  if(!fundingCache.containsKey(sym)||end-at>=5*Engine.MIN||from<at-2*86400000L){
   // Backfill funding covering all buffered minutes including delayed publications.
   Map<Long,MarketClient.Funding> f=MarketClient.funding(sym,Math.max(0,from-2*86400000L),end);
   fundingCache.put(sym,f);fundingAt.put(sym,end);
  }return fundingCache.get(sym);
 }
 @android.annotation.SuppressLint("MissingPermission")
 private void loop(){
  long wait=2000,prev=SystemClock.elapsedRealtime();int rounds=0;
  boolean globalReady=false;
  while(!stop){
   boolean all=true,dirty=false;long server=0,clock=SystemClock.elapsedRealtime();
   Map<String,Double> quotes=Collections.emptyMap();
   try{
    pulse();server=MarketClient.time();clock=SystemClock.elapsedRealtime();
    if(contractsAt==0||server-contractsAt>=3600000L){contracts=MarketClient.contracts();contractsAt=server;}
    quotes=MarketClient.quotes();pulse();
   }catch(Exception ex){all=false;fault("시세/거래소",ex);}
   if(server>0)for(String sym:Engine.SYMBOLS){if(stop)break;try{
    pulse();long now=server+Math.max(0,SystemClock.elapsedRealtime()-clock);boolean supported=contracts.contains(sym);long last;
    synchronized(e){Engine.Market m=e.markets.get(sym);m.contract=supported?"USDT-M 무기한 거래 확인":"거래지원 미확인/중지";last=m.last;
     Double price=quotes.get(sym);if(price!=null){e.setQuote(sym,price,server);m.lastReceive=System.currentTimeMillis();e.lastRx=m.lastReceive;}}
    if(!supported&&last<0)throw new java.io.IOException("USDT-M 계약 미확인");
    if(last<0){
     synchronized(e){e.status=sym+" 지표 초기화";}
     Engine.Market m=MarketClient.bootstrap(sym,now,this::pulse);pulse();if(stop)break;
     synchronized(e){m.allow=e.markets.get(sym).allow;m.contract="USDT-M 무기한 거래 확인";m.lastReceive=System.currentTimeMillis();e.markets.put(sym,m);last=m.last;}dirty=true;
    }
    now=server+Math.max(0,SystemClock.elapsedRealtime()-clock);long end=(now/Engine.MIN)*Engine.MIN;
    while(!stop&&last+Engine.MIN<end){
     long from=last+Engine.MIN;List<Engine.Bar> bars=MarketClient.bars(sym,"1m",1000,from,now);pulse();
     if(bars.isEmpty())throw new java.io.IOException("완료 봉 수신 없음");
     Map<Long,MarketClient.Funding> funding=funding(sym,from,bars.get(bars.size()-1).t+Engine.MIN-1);pulse();
     synchronized(e){for(Map.Entry<Long,MarketClient.Funding> f:funding.entrySet())if(f.getKey()<=last&&Double.isFinite(f.getValue().mark))e.reconcileFunding(sym,f.getKey(),f.getValue().rate*f.getValue().mark);}
     for(Engine.Bar b:bars){if(stop)break;if(b.t<=last)continue;
      MarketClient.Funding f=funding.get(b.t);double rate=f==null?0:f.rate*(Double.isFinite(f.mark)?f.mark:b.o);
      long actual=server+Math.max(0,SystemClock.elapsedRealtime()-clock),actualEnd=actual/Engine.MIN*Engine.MIN;
      boolean fresh=b.t==actualEnd-Engine.MIN&&actualEnd-from<=2*Engine.MIN;
      synchronized(e){boolean entry=storageHealthy&&fresh&&supported&&quotes.containsKey(sym)&&actual-server<=120000&&(e.settings.bypass||globalReady&&all);
       try{e.minute(sym,b,rate,entry,fresh?"실시간 1분 재생":"통신복구 재생");}catch(RuntimeException ex){int ix=e.processingAccount;throw new EngineStepException((ix>=0&&ix<6?Engine.ACC[ix]:"공통 분석")+" 처리 오류",ex);}e.markets.get(sym).lastReceive=System.currentTimeMillis();e.lastRx=e.markets.get(sym).lastReceive;}
      last=b.t;dirty=true;
     }
     if(bars.size()<1000)break;
    }
    synchronized(e){if(!stop){Engine.Market m=e.markets.get(sym);if(!supported)throw new java.io.IOException("거래지원 중지");if(last+Engine.MIN<end||!quotes.containsKey(sym))throw new java.io.IOException("현재 시세/완료봉 지연");m.net="연결 정상";}}
    // Persist any new trades before moving to the next symbol, including same-minute open/close.
    boolean pending;synchronized(e){pending=!e.events.isEmpty();}if(pending)flush();
   }catch(Exception ex){all=false;fault(sym,ex);}}
   long elapsed=SystemClock.elapsedRealtime();synchronized(e){e.uptimeMs+=Math.max(0,elapsed-prev);prev=elapsed;
    if(all&&server>0){if(e.offlineSince>0){e.offlineMs+=System.currentTimeMillis()-e.offlineSince;e.offlineSince=0;}e.status="분석 중 · "+(e.settings.entry?"신규진입 허용":"진입 중지");wait=10000;}
    else{e.status="통신 복구 중 · 신선한 봉만 진입";wait=Math.min(120000,Math.max(3000,wait*2));}
   }
   globalReady=all&&server>0;pulse();
   try{boolean pending;synchronized(e){pending=!e.events.isEmpty();}if(dirty||pending||++rounds%6==0)flush();if(globalReady)Alerts.cycleHealthy(this,e.lastRx,e.accountBeat);else Alerts.accountBeats(this,e.accountBeat);if(Alerts.permitted(this))getSystemService(NotificationManager.class).notify(Alerts.STATUS_ID,Alerts.status(this,e.status));Thread.sleep(wait);}
   catch(InterruptedException ex){break;}catch(Exception ex){globalReady=false;fault("DB/알림",ex);try{Thread.sleep(3000);}catch(InterruptedException ignored){break;}}
  }
 }
}
