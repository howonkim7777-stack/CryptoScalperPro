package com.quantradar.gold;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import org.json.*;
import okhttp3.*;
import java.util.*;
import java.util.concurrent.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;

/** Read-only market data. Only whitelisted public GET endpoints and public WebSocket. */
public final class RadarService extends Service {
 public static final String[] CHANNELS={"monitor","prepare","near","confirm","late","cancel","exit","fault","restore"};
 static final String[] LABELS={"정상 감시","진입 준비","진입 임박","진입 확정","준비시간 부족","취소 및 만료","청산 검토","통신·엔진 장애","통신·엔진 복구"};
 private RadarStore db;private NotificationManager nm;private ScheduledExecutorService clock,rest;
 private final OkHttpClient http=new OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS).pingInterval(25,TimeUnit.SECONDS).build();
 public static final String QUIET_MONITOR="monitor_silent_102", COMMON_SIGNAL="radar_signal_sound";
 private static final String HEALTH_TAG="radar-health";private static final int HEALTH_ID=1;
 private volatile WebSocket socket;private volatile boolean alive;private long lastSocket,nextConnect,lastSave,startedElapsed;private int backoff=1;
 private final MonitorHealth health=new MonitorHealth();private boolean faultNotified;
 private final long[][] oldAt=new long[12][2];private final int[][] oldScore=new int[12][2];private final long[] evalClock=new long[12];private int repairIndex;
 public static void channels(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  // Existing signal channel IDs and user-selected sounds remain intact.
  for(int i=1;i<CHANNELS.length;i++){NotificationChannel ch=new NotificationChannel(CHANNELS[i],LABELS[i],i==5?NotificationManager.IMPORTANCE_LOW:NotificationManager.IMPORTANCE_HIGH);ch.setShowBadge(true);n.createNotificationChannel(ch);}
  NotificationChannel monitor=new NotificationChannel(QUIET_MONITOR,"정상 감시 (무음)",NotificationManager.IMPORTANCE_LOW);
  monitor.setSound(null,null);monitor.enableVibration(false);monitor.enableLights(false);monitor.setShowBadge(false);monitor.setDescription("백그라운드 감시 유지용 · 소리 없음");n.createNotificationChannel(monitor);
  NotificationChannel common=new NotificationChannel(COMMON_SIGNAL,"레이더 공통 신호 알림음",NotificationManager.IMPORTANCE_HIGH);
  common.setDescription("준비·임박·확정·준비시간 부족·취소·청산 검토 공통 소리");n.createNotificationChannel(common);
 }
 public static boolean commonSound(Context c){return c.getSharedPreferences("radar-notification",MODE_PRIVATE).getBoolean("common-signal",false);}
 public static void commonSound(Context c,boolean enabled){c.getSharedPreferences("radar-notification",MODE_PRIVATE).edit().putBoolean("common-signal",enabled).apply();}
 // Remove only stale #101 health notifications, not trading signals.
 private void cleanupOldHealth(){if(getSharedPreferences("radar-notification",MODE_PRIVATE).getBoolean("health-cleanup-102",false))return;
  for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications()){String key=n.getNotification().getChannelId();if("fault".equals(key)||"restore".equals(key)||"monitor".equals(key))nm.cancel(n.getTag(),n.getId());}
  getSharedPreferences("radar-notification",MODE_PRIVATE).edit().putBoolean("health-cleanup-102",true).apply();
 }
 @Override public void onCreate(){super.onCreate();db=RadarStore.get(this);nm=getSystemService(NotificationManager.class);channels(this);cleanupOldHealth();}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent in,int flags,int id){
  if(in!=null&&"STOP".equals(in.getAction())){synchronized(db){db.d.settings.running=false;db.save();}stopSelf();return START_NOT_STICKY;}
  if(!db.d.settings.running){stopSelf();return START_NOT_STICKY;}
  startForeground(100,notification(QUIET_MONITOR,"QUANT RADAR (GOLD)","공개시세 감시 · 주문 없음",-1,true));
  if(!alive){alive=true;startedElapsed=SystemClock.elapsedRealtime();health.reset();faultNotified=false;synchronized(db){db.monitorActive=true;db.started=System.currentTimeMillis();Arrays.fill(db.d.lastBoundary,0);for(Market m:db.market){m.lastClosedEval=0;m.lastEvent=0;}db.network="접속 중";}clock=Executors.newSingleThreadScheduledExecutor();rest=Executors.newSingleThreadScheduledExecutor();clock.scheduleWithFixedDelay(()->safe(this::tick),0,2,TimeUnit.SECONDS);rest.scheduleWithFixedDelay(()->safe(this::repair),0,8,TimeUnit.SECONDS);}
  return START_STICKY;
 }
 private void safe(Runnable r){try{if(alive)r.run();}catch(Throwable ex){synchronized(db){if(!alive||!db.d.settings.running)return;db.network="엔진 오류: "+ex.getClass().getSimpleName();db.online=false;healthAlert(health.observe(SystemClock.elapsedRealtime(),System.currentTimeMillis(),true,true),"엔진 작업 오류",db.network);}}}
 private void healthAlert(MonitorHealth.Event event,String title,String body){
  if(event==MonitorHealth.Event.ALERT){faultNotified=post("fault",title,body,-1)||faultNotified;}
  else if(event==MonitorHealth.Event.RESTORED){nm.cancel(HEALTH_TAG,HEALTH_ID);if(faultNotified)post("restore","감시 복구",body,-1);faultNotified=false;}
 }
 private Notification notification(String key,String title,String body,int symbol,boolean permanent){
  Intent open=new Intent(this,MainActivity.class).putExtra("symbol",symbol).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,symbol+20,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder b=new Notification.Builder(this,key).setSmallIcon(R.drawable.ic_status).setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setOngoing(permanent).setOnlyAlertOnce(permanent).setShowWhen(!permanent);
  if(permanent)b.setCategory(Notification.CATEGORY_SERVICE).setPriority(Notification.PRIORITY_LOW);
  else b.setAutoCancel(true);
  return b.build();
 }
 private boolean post(String key,String title,String body,int i){
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
  NotificationChannel ch=nm.getNotificationChannel(key);if(!nm.areNotificationsEnabled()||ch==null||ch.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
  boolean isHealth="fault".equals(key)||"restore".equals(key);
  String actual=!isHealth&&commonSound(this)?COMMON_SIGNAL:key;
  NotificationChannel chosen=nm.getNotificationChannel(actual);if(chosen==null||chosen.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
  try{Notification n=notification(actual,title,body,i,false);
   if(isHealth){nm.cancel(HEALTH_TAG,HEALTH_ID);nm.notify(HEALTH_TAG,HEALTH_ID,n);}
   else nm.notify("radar-signal",(int)(System.nanoTime()&0x7fffffff),n);
   return true;
  }catch(Exception e){return false;}
 }
 private static String fmt(double a){return Double.isFinite(a)?String.format(Locale.US,"%.5f",a):"N/A";}
 private String msg(int i,int d,Eval e,int mask){return SYMBOLS[i]+" "+direction(d)+" | "+MainActivity.time(db.now())+" | "+fmt(db.market[i].price)+" | "+e.score[d]+"/"+e.available[d]+" "+models(mask)+" | 교차 예상 "+fmt(e.eta[d])+"분 | 이격 "+fmt(e.distance[d])+" ATR";}
 private void connect(){if(!alive)return;StringBuilder streams=new StringBuilder();for(String s:SYMBOLS)for(int tf:TF){if(streams.length()>0)streams.append('/');streams.append(s.toLowerCase(Locale.US)).append("@kline_").append(tf==60?"1h":tf+"m");}
  socket=http.newWebSocket(new Request.Builder().url("wss://fstream.binance.com/market/stream?streams="+streams).build(),new WebSocketListener(){
   @Override public void onOpen(WebSocket w,Response r){if(!alive||w!=socket)return;synchronized(db){lastSocket=System.currentTimeMillis();backoff=1;db.network="시세 연결 · 누락봉 확인";}}
   @Override public void onMessage(WebSocket w,String txt){if(!alive||w!=socket)return;try{handle(new JSONObject(txt).getJSONObject("data"));}catch(Exception ignored){}}
   @Override public void onClosing(WebSocket w,int c,String r){w.close(c,r);lost(w);}
   @Override public void onFailure(WebSocket w,Throwable t,Response r){lost(w);}
   @Override public void onClosed(WebSocket w,int c,String r){lost(w);}
  });
 }
 private void lost(WebSocket w){synchronized(db){if(socket!=w)return;socket=null;db.online=false;Arrays.fill(db.d.lastBoundary,0);db.network="재연결 대기";nextConnect=System.currentTimeMillis()+backoff*1000L;backoff=Math.min(60,backoff*2);}}
 private void tick(){long wall=System.currentTimeMillis();synchronized(db){if(!alive)return;Settings s=db.d.settings;if(!s.running){stopSelf();return;}if(socket!=null&&lastSocket>0&&wall-lastSocket>s.stale*1000L){WebSocket w=socket;w.cancel();lost(w);}if(socket==null&&wall>=nextConnect&&(s.reconnect||db.reconnects==0)){db.reconnects++;lastSocket=wall;connect();}
  long now=db.now();int ready=0,needed=0;for(int i=0;i<12;i++)if(s.monitor[i]){needed++;Market m=db.market[i];if(m.fresh(now,s)&&m.ready(now))ready++;for(int d=0;d<2;d++){Watch w=db.d.watches[i][d];if(w.active()&&now>=w.expires)cancel(i,d,m.preview,"유효시간 만료",now);}}
  db.online=needed>0&&ready==needed;db.network=(needed==0?"감시 종목 없음":db.online?"정상":"동기화/지연")+" "+ready+"/"+needed+(s.bypass?" · BYPASS":"");
  long elapsed=SystemClock.elapsedRealtime();
  if(needed==0){health.reset();faultNotified=false;nm.cancel(HEALTH_TAG,HEALTH_ID);}
  else {
   // Keep strict per-symbol freshness/history checks; debounce only sounds.
   boolean grace=elapsed-startedElapsed<MonitorHealth.STARTUP_MS&&!health.fault();
   if(grace)health.reset();
   else healthAlert(health.observe(elapsed,wall,!db.online,false),"감시 데이터 지연",db.network+(db.online?"":" · 지연 종목 확정/가상 신규체결 보류"));
   if(health.fault()&&db.online)db.network+=" · 복구 확인 중";
  }
  for(Virtual v:db.d.virtual)if(v.entryTime==0&&!v.done()&&now-v.signal>90_000)v.status="취소";
  if(wall-lastSave>=10000){lastSave=wall;db.save();}
 }}
 private void handle(JSONObject j)throws Exception {long event=j.getLong("E");JSONObject k=j.getJSONObject("k");int i=Arrays.asList(SYMBOLS).indexOf(k.getString("s"));if(i<0)return;String tf=k.getString("i");int n=tf.equals("1h")?60:Integer.parseInt(tf.substring(0,tf.length()-1));Bar b=new Bar(k.getLong("t"),k.getDouble("o"),k.getDouble("h"),k.getDouble("l"),k.getDouble("c"),k.getDouble("v"),k.getDouble("q"));boolean closed=k.getBoolean("x");
  synchronized(db){Settings s=db.d.settings;Market m=db.market[i];long now=db.now();if(Math.abs(event-now)>s.stale*1000L||!b.valid())return;lastSocket=System.currentTimeMillis();db.received=lastSocket;m.lastRx=lastSocket;m.lastEvent=Math.max(m.lastEvent,event);if(!m.frame(n).put(b,closed))return;if(n==1){m.price=b.c;if(s.monitor[i])for(Virtual v:db.d.virtual)if(v.symbol.equals(m.sym)){if(!closed)v.open(b,now,m.fresh(now,s)&&m.ready(now));else v.closeBar(b,m.fresh(now,s));}}
   if(!s.monitor[i]||!m.ready(now)||!m.fresh(now,s))return;
   long end=now/MIN*MIN;
   if(m.lastClosedEval!=end){m.lastClosedEval=end;Eval c=evaluate(m,s,false,end,db.d.channels[i],false);m.confirmed=c;
    // First live boundary after boot/recovery establishes baseline, never replay.
    boolean contiguous=db.d.lastBoundary[i]==end-MIN;db.d.lastBoundary[i]=end;
    for(int d=0;d<2;d++){int mask=modelMask(c,d,s);int delta=mask&~db.d.masks[i][d];db.d.masks[i][d]=mask;if(contiguous&&delta!=0&&now-end<=30_000)confirm(i,d,c,delta,end,now);}
   }
   if(now-evalClock[i]>=1500){evalClock[i]=now;Eval e=evaluate(m,s,true,now,db.d.channels[i],true);m.preview=e;for(int d=0;d<2;d++)preview(i,d,e,now);exits(i,m,e);}
  }
 }
 private void preview(int i,int d,Eval e,long now){
  Settings s=db.d.settings;Watch w=db.d.watches[i][d];int score=e.score[d];int rise=score-oldScore[i][d];boolean samples=oldAt[i][d]>0&&now-oldAt[i][d]>=4*MIN;boolean momentum=samples&&rise>=s.rise;if(oldAt[i][d]==0||now-oldAt[i][d]>=5*MIN){oldAt[i][d]=now;oldScore[i][d]=score;}
  boolean macd=e.eta[d]>=s.minLead&&e.eta[d]<=15;boolean strategy=s.strategies&&(e.prep[d][0]||e.prep[d][1]||e.prep[d][2]);boolean qs=s.score&&score>=s.prepare&&score-e.score[1-d]>=s.advantage&&momentum;
  boolean candidate=macd||strategy||qs;boolean priority=!s.priority||(qs&&(macd||strategy))||(macd&&strategy);
  if(!w.active()&&candidate&&!w.previous&&now-w.lastPrep>=s.cool*MIN){
   w.start=now;w.expires=now+s.valid*MIN;w.lastPrep=now;w.price=db.market[i].price;w.stage="준비";w.score=score;w.id=++db.d.seq;
   if(s.prepareAlert&&s.notify[i]&&priority&&post("prepare","진입 준비",msg(i,d,e,modelMask(e,d,s)),i))w.posted=db.now();
   db.event(i,d,"준비",e,modelMask(e,d,s),priority?"후보":"소리알림 필터",now);db.save();
  }
  if(w.active()){if(!candidate&&!(e.eta[d]>0&&e.eta[d]<s.minLead)&&(score<w.score-2||e.score[1-d]>score+s.advantage)){cancel(i,d,e,"조건 약화",now);}else if(!w.near&&((e.eta[d]>0&&e.eta[d]<=5)||score>=s.confirm-1)){w.near=true;w.stage="임박";if(s.nearAlert&&s.notify[i]&&priority)post("near","진입 임박",msg(i,d,e,modelMask(e,d,s)),i);db.event(i,d,"임박",e,modelMask(e,d,s),"진행봉 예측",now);db.save();}}
  w.previous=candidate;
 }
 private void cancel(int i,int d,Eval e,String note,long now){Watch w=db.d.watches[i][d];db.event(i,d,"취소",e,0,note,now);if(db.d.settings.cancelAlert&&db.d.settings.notify[i])post("cancel",SYMBOLS[i]+" "+direction(d),note,i);w.reset("취소");db.save();}
 private void confirm(int i,int d,Eval e,int mask,long end,long now){Watch w=db.d.watches[i][d];Settings s=db.d.settings;boolean prepared=w.prepared(now,s.minLead);String note=prepared?"준비시간 확보":"준비시간 부족";Event record=db.event(i,d,"확정",e,mask,note,now);boolean userSignal=(s.score&&e.score[d]>=s.confirm&&(mask&63)!=0)||(s.strategies&&(mask&0xfc0)!=0);if(userSignal&&s.confirmAlert&&s.notify[i]&&now-w.lastConfirmAlert>=s.cool*MIN&&post(prepared?"confirm":"late","진입조건 확정 · "+note,msg(i,d,e,mask),i))w.lastConfirmAlert=now;
  for(int m=0;m<MODELS.length;m++)if((mask&(1<<m))!=0){boolean exists=false;for(Virtual v:db.d.virtual)if(!v.done()&&v.symbol.equals(SYMBOLS[i])&&v.model.equals(MODELS[m])&&v.lev==s.lev&&v.tp==s.tp&&v.sl==s.sl&&v.hold==s.hold&&v.margin==s.margin&&v.fee==s.fee&&v.slip==s.slip){exists=true;break;}if(!exists)db.d.virtual.add(new Virtual(record.id,SYMBOLS[i],MODELS[m],d==0?1:-1,end,s));}w.mask=mask;if(userSignal)w.reset("확정 · "+note);else if(!w.active())w.stage="확정(연구)";db.save();
 }
 private void exits(int i,Market m,Eval e){Settings s=db.d.settings;if(!s.exitAlert||!s.notify[i])return;for(Trade t:db.d.trades)if(!t.closed&&t.symbol.equals(m.sym)&&t.entry>0){double roe=100*t.dir*(m.price/t.entry-1)*t.lev;int d=t.dir>0?0:1;String why="";if(roe>=t.tp&&!t.alertTp){t.alertTp=true;why="목표 ROE";}else if(roe<=-t.sl&&!t.alertSl){t.alertSl=true;why="손절 검토";}else if(!t.alertWeak&&((s.exitMacd&&e.value[1-d][5]==1)||(s.exitRsi&&e.value[1-d][9]==1)||(s.exitDi&&e.value[1-d][12]==1)||(s.exitEma&&e.distance[d]<0)||(s.exitVolume&&e.actual[d][14]<0.5))){t.alertWeak=true;why="지표 약화";}if(!why.isEmpty()){post("exit",m.sym+" "+why,"추정 ROE "+fmt(roe)+"% · 실제 주문 없음",i);db.save();}}}
 private JSONArray array(String path)throws Exception {return new JSONArray(get(path));}
 private String get(String path)throws Exception {if(!path.startsWith("/fapi/v1/klines?")&&!path.equals("/fapi/v1/exchangeInfo")&&!path.equals("/fapi/v1/time")&&!path.startsWith("/futures/data/openInterestHist?")&&!path.startsWith("/fapi/v1/ticker/24hr?"))throw new SecurityException("public paths only");try(Response r=http.newCall(new Request.Builder().url("https://fapi.binance.com"+path).get().build()).execute()){if(!r.isSuccessful()||r.body()==null)throw new java.io.IOException("HTTP "+r.code());return r.body().string();}}
 private void repair(){try{if(repairIndex==0){JSONObject tm=new JSONObject(get("/fapi/v1/time"));long offset=tm.getLong("serverTime")-System.currentTimeMillis();JSONObject ex=new JSONObject(get("/fapi/v1/exchangeInfo"));JSONArray a=ex.getJSONArray("symbols");synchronized(db){db.serverOffset=offset;for(Market m:db.market)m.supported=false;for(int j=0;j<a.length();j++){JSONObject z=a.getJSONObject(j);int n=Arrays.asList(SYMBOLS).indexOf(z.getString("symbol"));if(n>=0)db.market[n].supported="TRADING".equals(z.optString("status"))&&"PERPETUAL".equals(z.optString("contractType"))&&"USDT".equals(z.optString("quoteAsset"));}}}
  int i=repairIndex%12;Market m=db.market[i];boolean enabled; synchronized(db){enabled=db.d.settings.monitor[i]&&m.supported;}if(enabled){
   for(int n:TF){if(!alive)return;boolean need;synchronized(db){need=!m.frame(n).ready(db.now());}if(!need)continue;int limit=n==1?1500:500;JSONArray a=array("/fapi/v1/klines?symbol="+m.sym+"&interval="+(n==60?"1h":n+"m")+"&limit="+limit);synchronized(db){long now=db.now();for(int j=0;j<a.length();j++){JSONArray k=a.getJSONArray(j);if(k.getLong(6)>=now)continue;m.frame(n).put(new Bar(k.getLong(0),k.getDouble(1),k.getDouble(2),k.getDouble(3),k.getDouble(4),k.getDouble(5),k.getDouble(7)),true);}}}
   try{JSONObject ticker=new JSONObject(get("/fapi/v1/ticker/24hr?symbol="+m.sym));synchronized(db){m.change=ticker.getDouble("priceChangePercent");}}catch(Exception ignored){}
   if(db.d.settings.enabled[19])try{JSONArray a=array("/futures/data/openInterestHist?symbol="+m.sym+"&period=5m&limit=2");if(a.length()==2){JSONObject p=a.getJSONObject(0),q=a.getJSONObject(1);double oi=100*(q.getDouble("sumOpenInterest")/p.getDouble("sumOpenInterest")-1);synchronized(db){m.oi=oi;m.oiTime=q.getLong("timestamp");}}}catch(Exception ignored){}
  }
 }catch(Exception e){synchronized(db){db.network="공개 API 수신 대기: "+e.getMessage();}}finally{repairIndex=(repairIndex+1)%12;}}
 @Override public void onDestroy(){alive=false;if(socket!=null)socket.cancel();if(clock!=null)clock.shutdownNow();if(rest!=null)rest.shutdownNow();http.dispatcher().cancelAll();synchronized(db){db.monitorActive=false;db.online=false;db.started=0;db.network="정지";db.save();}nm.cancel(HEALTH_TAG,HEALTH_ID);stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
