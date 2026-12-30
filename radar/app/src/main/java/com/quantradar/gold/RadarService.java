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
 private final long[][] oldAt=new long[12][2];private final int[][] oldScore=new int[12][2];private final long[] evalClock=new long[12];private int repairIndex;private final long[] receivedEvent=new long[12],receivedWall=new long[12],hourLiveEnd=new long[12],immediateView=new long[12],nextRepair=new long[12],nextTicker=new long[12],nextOI=new long[12];
 private long nextMeta;private int metaBackoff=15;private final int[] repairBackoff=new int[12];
 private Data indexedData;private int indexedSize;private int subscribedTarget;private final long[] reactionUntil=new long[12];private Data eventData;private int eventIndexed;private final long[][] qAt=new long[12][2];private final int[][] qOld=new int[12][2];private String lastBlock="";
 @SuppressWarnings("unchecked") private final ArrayList<Virtual>[] tracking=new ArrayList[12];
 private void syncVirtual(long now){if(indexedData!=db.d||indexedSize>db.d.virtual.size()){indexedData=db.d;indexedSize=0;for(int i=0;i<12;i++)tracking[i]=new ArrayList<>();}while(indexedSize<db.d.virtual.size()){Virtual v=db.d.virtual.get(indexedSize++);int i=Arrays.asList(SYMBOLS).indexOf(v.symbol);if(i>=0&&Power106.track(v,now))tracking[i].add(v);}}

 private void updateTargets(long now){
  syncVirtual(now);if(eventData!=db.d||eventIndexed>db.d.events.size()){eventData=db.d;eventIndexed=0;Arrays.fill(reactionUntil,0);}
  while(eventIndexed<db.d.events.size()){Event e=db.d.events.get(eventIndexed++);int i=Arrays.asList(SYMBOLS).indexOf(e.symbol);if(i>=0)reactionUntil[i]=Math.max(reactionUntil[i],e.time+121*MIN);}
  Arrays.fill(db.exitTrack,false);if(db.d.upgrade.exitTracking&&db.d.settings.exitAlert)for(Trade t:db.d.trades)if(!t.closed){int i=Arrays.asList(SYMBOLS).indexOf(t.symbol);if(i>=0)db.exitTrack[i]=true;}
  for(int i=0;i<12;i++){tracking[i].removeIf(v->!Power106.track(v,now));db.studyTrack[i]=!tracking[i].isEmpty()||reactionUntil[i]>now;db.d.upgrade.monitor(i,db.d.settings.monitor[i]);}
 }
 private int desired(){return Power107.mask(db.d.settings.monitor,db.exitTrack,db.studyTrack);}
 private void adjustConnection(long wall,int want){
  if(want!=subscribedTarget){int added=want&~subscribedTarget;subscribedTarget=want;WebSocket w=socket;socket=null;if(w!=null)w.cancel();db.subscribedMask=0;nextConnect=wall;backoff=1;for(int i=0;i<12;i++)if((added&(1<<i))!=0){db.market[i].lastEvent=0;db.d.lastBoundary[i]=0;db.market[i].lastClosedEval=0;nextRepair[i]=0;}}
  if(want==0)return;
  if(socket!=null&&lastSocket>0&&wall-lastSocket>db.d.settings.stale*1000L){WebSocket w=socket;w.cancel();lost(w);}
  if(socket==null&&wall>=nextConnect&&(db.d.settings.bypass||db.d.settings.reconnect||db.reconnects==0||db.subscribedMask==0&&backoff==1)){db.reconnects++;lastSocket=wall;connect();}
 }
 public static void channels(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  // Existing signal channel IDs and user-selected sounds remain intact.
  for(int i=1;i<CHANNELS.length;i++){NotificationChannel ch=new NotificationChannel(CHANNELS[i],LABELS[i],i==5?NotificationManager.IMPORTANCE_LOW:NotificationManager.IMPORTANCE_HIGH);ch.setShowBadge(true);n.createNotificationChannel(ch);}
  NotificationChannel monitor=new NotificationChannel(QUIET_MONITOR,"정상 감시 (무음)",NotificationManager.IMPORTANCE_LOW);
  monitor.setSound(null,null);monitor.enableVibration(false);monitor.enableLights(false);monitor.setShowBadge(false);monitor.setDescription("백그라운드 감시 유지용 · 소리 없음");n.createNotificationChannel(monitor);
  NotificationChannel common=new NotificationChannel(COMMON_SIGNAL,"레이더 공통 신호 알림음",NotificationManager.IMPORTANCE_HIGH);
  common.setDescription("준비·임박·확정·준비시간 부족·취소·청산 검토 공통 소리");n.createNotificationChannel(common);
  String[] types={"prepare","near","confirm","late"};
  for(String a:new String[]{"A","B","C","D","Q"})for(String phase:types)n.createNotificationChannel(new NotificationChannel("qr105_"+a+"_"+phase,a+" · "+phase,NotificationManager.IMPORTANCE_HIGH));
  n.createNotificationChannel(new NotificationChannel("qr105_D_immediate","D 즉시 · 회복 미확인",NotificationManager.IMPORTANCE_HIGH));
  n.createNotificationChannel(new NotificationChannel("qr107_price","가격 변동",NotificationManager.IMPORTANCE_HIGH));n.createNotificationChannel(new NotificationChannel("qr107_ema","3m EMA 교차 선행",NotificationManager.IMPORTANCE_HIGH));n.createNotificationChannel(new NotificationChannel("qr107_b","B EMA20 근접",NotificationManager.IMPORTANCE_HIGH));n.createNotificationChannel(new NotificationChannel("qr107_q","Q4+ 선행",NotificationManager.IMPORTANCE_HIGH));n.createNotificationChannel(new NotificationChannel("qr107_d","D 3m 선행",NotificationManager.IMPORTANCE_HIGH));n.createNotificationChannel(new NotificationChannel("qr105_T8","T8 추세전환 확정",NotificationManager.IMPORTANCE_HIGH));
  n.createNotificationChannel(new NotificationChannel("qr105_T8_watch","T8 준비/임박",NotificationManager.IMPORTANCE_HIGH));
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
  if(!alive){alive=true;startedElapsed=SystemClock.elapsedRealtime();health.reset();faultNotified=false;synchronized(db){db.monitorActive=true;db.started=System.currentTimeMillis();Arrays.fill(db.d.lastBoundary,0);for(Market m:db.market){m.lastClosedEval=0;m.lastEvent=0;}db.network="접속 중";db.packets=db.previews=db.confirmedEvals=db.dChecks=db.restCalls=db.diskWrites=0;db.cpuStart=android.os.Process.getElapsedCpuTime();}clock=Executors.newSingleThreadScheduledExecutor();rest=Executors.newSingleThreadScheduledExecutor();clock.scheduleWithFixedDelay(()->safe(this::tick),0,5,TimeUnit.SECONDS);rest.scheduleWithFixedDelay(()->safe(this::repair),0,4,TimeUnit.SECONDS);}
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
  else {b.setAutoCancel(true);if(title.contains("LONG"))b.setColor(0xff43ec9e);else if(title.contains("SHORT"))b.setColor(0xffff6475);}
  return b.build();
 }
 private boolean post(String key,String title,String body,int i){
  lastBlock="";boolean safety="fault".equals(key)||"restore".equals(key)||"exit".equals(key);Power107.Guard guard=db.d.upgrade.guard;
  if(!safety){long wall=System.currentTimeMillis();lastBlock=guard.block(wall,false);if(lastBlock.isEmpty()&&!db.d.ledger.permitted(Ledger108.channelGroup(key),wall))lastBlock="알림 통합 차단/집중모드";if(!lastBlock.isEmpty()){guard.blocked++;db.dirty=true;return false;}}

  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
  NotificationChannel ch=nm.getNotificationChannel(key);if(!nm.areNotificationsEnabled()||ch==null||ch.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
  boolean isHealth="fault".equals(key)||"restore".equals(key);
  String actual=!isHealth&&!key.startsWith("qr105_")&&!key.startsWith("qr107_")&&commonSound(this)?COMMON_SIGNAL:key;
  NotificationChannel chosen=nm.getNotificationChannel(actual);if(chosen==null||chosen.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
  try{Notification n=notification(actual,title,body,i,false);
   if(isHealth){nm.cancel(HEALTH_TAG,HEALTH_ID);nm.notify(HEALTH_TAG,HEALTH_ID,n);}
   else nm.notify("radar-signal",(int)(System.nanoTime()&0x7fffffff),n);
   if(!safety){guard.alerts++;guard.lastAlert=System.currentTimeMillis();db.dirty=true;db.save();}return true;
  }catch(Exception e){return false;}
 }
 private static String fmt(double a){return Double.isFinite(a)?String.format(Locale.US,"%.5f",a):"N/A";}
 private String msg(int i,int d,Eval e,int mask){return SYMBOLS[i]+" "+direction(d)+" | "+MainActivity.time(db.now())+" | "+fmt(db.market[i].price)+" | "+e.score[d]+"/"+e.available[d]+" "+models(mask)+" | 교차 예상 "+fmt(e.eta[d])+"분 | 이격 "+fmt(e.distance[d])+" ATR";}
 private String trendText(int i){StringBuilder b=new StringBuilder();for(int t:Trend105.PERIODS){Trend105.Reading r=Trend105.latest(db.market[i],t,db.now(),db.d.settings);b.append(Trend105.tf(t)).append(" ").append(r==null?"N/A":Trend105.label(r.trend)+" ADX "+fmt(r.adx)).append(" · ");}return b.toString();}
 private String risk(Eval e,int d){return (e.distance[d]>2?"추격 위험 · ":"")+(finite(e.actual[d][9])&&(d==0?e.actual[d][9]>70:e.actual[d][9]<30)?"RSI 과열 · ":"");}
 private String conditions(Eval e,int d,int mask){StringBuilder b=new StringBuilder();for(int j=0;j<NAMES.length;j++)if(e.value[d][j]==1)b.append(NAMES[j]).append("=").append(fmt(e.actual[d][j])).append(" [").append(db.d.settings.threshold[j]).append("]; ");for(int f=0;f<4;f++)if((mask&(1<<Strategy103.INDEPENDENT[f]|1<<Strategy103.STRONG[f]))!=0)for(Strategy103.Condition c:e.related[d][f])if(c.state!=1)b.append("다음 ").append(c.name).append(" ").append(fmt(c.value)).append(" [").append(c.criterion).append("]; ");return b.toString();}
 private String channelFor(int mask,String phase){if(!db.d.settings.radar.strategyChannels)return phase;for(int f=0;f<4;f++)if((mask&((1<<Strategy103.INDEPENDENT[f])|(1<<Strategy103.STRONG[f])))!=0)return "qr105_"+"ABCD".charAt(f)+"_"+phase;return "qr105_Q_"+phase;}
 private void stampEvent(Event ev,int i,long sentAt){ev.exchangeEvent=receivedEvent[i];ev.receiveTime=receivedWall[i];ev.evaluationTime=ev.time;ev.notifyApiTime=sentAt;ev.trendSnapshot=trendText(i);}
 private void updateTrend(int i,long now,boolean liveClosed){
  Settings s=db.d.settings;Market m=db.market[i];if(!s.radar.on||!s.monitor[i]||!m.frame(60).ready(now))return;
  Trend105.State state=db.d.trends[i];if(state.last>=m.frame(60).last()+60*MIN)return;Frame f=m.frame(60).closedFrame();Frame h=s.radar.fourHour?m.frame(240).closedFrame():null;
  long old=state.last;boolean dirty=false;
  for(int k=99;k<=f.i;k++){long end=f.b.get(k).t+60*MIN;if(end<=state.last)continue;Trend105.Reading r=Trend105.read(f,k,s.radar);if(r==null)continue;
   boolean higher=false;int hi=h==null?-1:h.i;while(hi>=0&&h.b.get(hi).t+240*MIN>end)hi--;if(hi>99){Trend105.Reading x=Trend105.read(h,hi,s.radar),y=Trend105.read(h,hi-1,s.radar);higher=x!=null&&y!=null&&x.direction==r.direction&&y.direction==r.direction;}
   int n=state.accept(end,r.direction,s.radar,higher);dirty=true;
   if(n>0&&old>0){Trend105.Change c=new Trend105.Change();c.id=++db.d.seq;c.time=now;c.bar=end;c.symbol=m.sym;c.direction=r.direction;c.count=n;c.target=s.radar.bars;
    boolean current=liveClosed&&end==hourLiveEnd[i]&&k==f.i&&now>=end&&now-end<=30_000;
    if(current&&s.notify[i]){boolean finalStage=n==s.radar.bars;boolean enabled=finalStage?s.radar.notify:n>=Math.max(1,(s.radar.bars*3+3)/4)?s.radar.near:s.radar.prepare;if(enabled)c.sent=post(finalStage?"qr105_T8":"qr105_T8_watch","[T8] "+m.sym+" "+Trend105.direction(r.direction)+" "+n+"/"+s.radar.bars,MainActivity.time(end)+" 확정봉 · "+(finalStage?"추세전환 확정":"전환 감시")+" · 미래 지속 보장 없음",i);}
    db.d.trendEvents.add(c);
   }
  }if(dirty)db.save();
 }
 private void event107(int i,int d,int model,String name,String stage,Power107.Episode ep,Eval e,String note,long now,boolean eligible,String channel,boolean simulate){
  // Record actual preparation and confirmation separately; no sound for confirmation.
  boolean sent=false;lastBlock="";if(eligible&&channel!=null){sent=post(channel,"["+name+"] "+SYMBOLS[i]+" "+direction(d)+" · "+stage,MainActivity.time(now)+" · "+fmt(db.market[i].price)+" · "+note+" · 관찰용",i);if(sent&&ep!=null)ep.posted=db.now();}
  Watch w=new Watch();w.id=ep==null?0:ep.id;w.start=ep==null?0:ep.start;w.posted=ep==null?0:ep.posted;w.version=db.d.settings.configVersion;w.prepReason=note;
  Event ev=db.modelEvent(i,d,model,stage,w,e,note,now,eligible,sent,eligible?(sent?"발송 API 성공":lastBlock.isEmpty()?"권한/채널 실패":lastBlock):"화면/연구 전용",ep==null?0:ep.id);ev.models=name;ev.eta=ep==null?Double.NaN:ep.eta;ev.minLeadSeconds=name.startsWith("EMA")?900:name.startsWith("B")?0:300;stampEvent(ev,i,sent?db.now():0);
  if(simulate){boolean exists=false;for(Virtual v:tracking[i])if(!v.done()&&v.model.equals(name)&&v.dir==(d==0?1:-1)&&v.configVersion==db.d.settings.configVersion)exists=true;if(!exists)db.d.virtual.add(new Virtual(ev.id,SYMBOLS[i],name,d==0?1:-1,(now/MIN+1)*MIN,db.d.settings));}
  db.save();
 }
 private boolean sound107(int i){return db.d.settings.notify[i]&&db.d.settings.prepareAlert;}
 private void expire107(int i,int d,int model,String name,Power107.Episode ep,long now,String why){if(ep.phase!=1)return;event107(i,d,model,name,"취소/만료",ep,db.market[i].preview,why,now,false,null,false);ep.end(3,now,db.d.upgrade.rearmMinutes*MIN,why);db.save();}
 private void immediateD(int i,Market m,long event,long now,boolean closed){
  Settings s=db.d.settings;Power107.Config c=db.d.upgrade;if(!s.monitor[i]||!s.strategies||!s.profiles[3].on||!s.radar.immediate||!m.supported||!m.frame(3).ready(now)||stale(now,event,s.stale))return;
  Series series=m.frame(3);if(!series.attached()&&(!closed||now-series.last()-3*MIN>30_000))return;
  Strategy103.Profile p=s.profiles[3];Strategy103.DSeries ds=series.dSeries(p,true),history=series.dSeries(p,false);int at=ds.n-1;if(!ds.ready(at,p))return;db.dChecks++;
  Eval e=new Eval(now,true);for(int d=0;d<2;d++){Strategy103.applyD(e,series.progressFrame(),p,ds,d);for(int k=0;k<e.required[d][3].size();k++){Strategy103.Condition x=e.required[d][3].get(k);e.required[d][3].set(k,new Strategy103.Condition(x.name.replace("1m","3m"),x.criterion,x.value,x.state==1));}e.related[d][3].clear();e.related[d][3].addAll(e.required[d][3]);}m.immediate=e;
  for(int d=0;d<2;d++){Power107.Episode ep=c.episodes[i][d][Power107.D];double gap=Power107.maxDeficit(ds,d,p),eta=Power107.dEta(ds,history,d,p,c,now);ep.eta=eta;e.dEta[d]=eta;boolean actual=ds.setup(at,d,p);db.d.immediate[i][d].active=actual;
   if(ep.phase==1&&now>ep.expires)expire107(i,d,12,"D 3m",ep,now,"준비 유효시간 만료");
   if(ep.phase!=0&&ep.phase!=1&&now>=ep.rearmAt&&gap>c.dNear*1.5){ep.reset();db.dirty=true;}
   String detail="3m DIF/ATR "+fmt(e.dDif)+" · RSI "+fmt(e.dRsi)+" · EMA99 이격 "+fmt(e.dDist)+" ATR · ETA "+fmt(eta)+"분";
   if(actual&&(ep.phase==0||ep.phase==1)){if(ep.phase==0){ep.id=++db.d.seq;ep.start=0;ep.posted=0;}event107(i,d,12,"D 3m","조건 충족",ep,e,detail+" · "+(ep.lead(now)>=300?"준비시간 확보":"준비시간 부족"),now,false,null,true);ep.end(2,now,c.rearmMinutes*MIN,"3조건 충족");db.save();}
   else if(!actual&&ep.ready(now)&&Power107.in(eta,c.dMin,c.dMax)){ep.prepare(++db.d.seq,now,p.valid*MIN,eta,s.configVersion);event107(i,d,12,"D 3m","준비 예상",ep,e,detail,now,sound107(i)&&s.radar.immediateAlert,"qr107_d",false);}
   else if(ep.phase==1&&gap>2*c.dNear)expire107(i,d,12,"D 3m",ep,now,"동시조건 접근 해소");
  }
 }
 private void price107(int i,Market m,long now){Power107.Config c=db.d.upgrade;if(!c.priceOn||!c.priceEnabled[i])return;double before=c.reference[i];double change=Power107.price(c,i,m.price,now);if(before==0){db.save();return;}if(finite(change))event107(i,change>=0?0:1,0,"가격변동","변동",null,m.preview,"기준 "+fmt(before)+" → "+fmt(m.price)+" · "+fmt(change)+"% · 새 기준 갱신",now,c.priceSound&&db.d.settings.notify[i],"qr107_price",false);}
 private void ema107(int i,Market m,long now){
  Power107.Config c=db.d.upgrade;if(!c.emaOn||!m.frame(3).ready(now))return;Frame f=m.frame(3).closedFrame(),live=m.frame(3).progressFrame();if(f.i<99||live.i<99)return;long end=f.b.get(f.i).t+3*MIN;
  ArrayList<String> notes=new ArrayList<>();ArrayList<Power107.Episode> batch=new ArrayList<>();ArrayList<Integer> dirs=new ArrayList<>();
  for(int d=0;d<2;d++)for(int k=0;k<3;k++){if(!c.pairs[k])continue;Power107.Episode ep=c.episodes[i][d][Power107.EMA+k];String name=Power107.PAIRS[k];double eta=Power107.emaEta(f,live,k,d,c.emaBars,now);ep.eta=eta;boolean actual=Power107.emaCross(f,k,d),fresh=end<=now&&now-end<=30_000;
   if(ep.phase==1&&now>ep.expires)expire107(i,d,0,name,ep,now,"예상시간 만료");
   if(ep.phase>=2&&now>=ep.rearmAt&&(d==0?1:-1)*Power107.emaGap(live,k,live.i)<0&&Math.abs(Power107.emaGap(live,k,live.i))>live.atr[live.i]*.05){ep.reset();db.dirty=true;}
   if(end>ep.lastClosed){ep.lastClosed=end;db.dirty=true;if(actual&&fresh){if(ep.phase==0){ep.id=++db.d.seq;ep.start=ep.posted=0;}if(ep.phase<2){event107(i,d,0,"EMA "+name,"교차 확인",ep,m.preview,ep.lead(now)>=900?"15분 이상 준비":"준비시간 부족",now,false,null,false);ep.end(2,now,c.rearmMinutes*MIN,"교차 확인");db.save();}}}
   if(ep.phase==1&&!finite(eta)&&(d==0?1:-1)*Power107.emaGap(live,k,live.i)<0&&Math.abs(Power107.emaGap(live,k,live.i))>live.atr[live.i]*.5)expire107(i,d,0,name,ep,now,"수렴 조건 약화");
   if(ep.ready(now)&&Power107.in(eta,c.emaMin,c.emaMax)){ep.prepare(++db.d.seq,now,(long)((c.emaMax+6)*MIN),eta,db.d.settings.configVersion);batch.add(ep);notes.add(name+" "+fmt(eta)+"분");dirs.add(d);}
  }
  for(int d=0;d<2;d++){StringBuilder note=new StringBuilder();for(int j=0;j<batch.size();j++)if(dirs.get(j)==d)note.append(notes.get(j)).append(" · ");if(note.length()==0)continue;boolean first=true;long posted=0;for(int j=0;j<batch.size();j++)if(dirs.get(j)==d){Power107.Episode ep=batch.get(j);event107(i,d,0,"EMA "+notes.get(j).split(" ")[0],"준비 예상",ep,m.preview,note.toString(),now,first&&c.emaSound&&sound107(i),"qr107_ema",false);if(first)posted=ep.posted;else ep.posted=posted;first=false;}db.save();}
 }
 private void b107(int i,Market m,long now){
  Settings s=db.d.settings;Power107.Config c=db.d.upgrade;if(!s.strategies||!s.profiles[1].on||!m.frame(5).ready(now)||!m.frame(15).ready(now))return;Frame top=m.frame(15).closedFrame(),f=m.frame(5).progressFrame();Strategy103.Profile p=s.profiles[1];
  for(int d=0;d<2;d++){Power107.Episode ep=c.episodes[i][d][Power107.B];double dist=Power107.bDistance(f,m.price,d),peak=Power107.bPeak(m.frame(5).closedFrame(),d,c.bLookback),near=c.bLegacyPreset?c.bLegacy:c.bNear;boolean trend=Power107.bTrend(top,f,m.price,d,p.slopeBars,s.radar.bAdx);double prior=ep.lastDistance;ep.lastDistance=dist;ep.peak=peak;boolean b1=Strategy103.enabled(s,7),b2=Strategy103.enabled(s,10)&&m.preview!=null&&Strategy103.scoreOK(m.preview,d,10,s);
   if(!trend){ep.armed=false;if(ep.phase==1)expire107(i,d,7,"B 근접",ep,now,"추세 이탈");continue;}
   if(dist>=c.bExcursion&&now>=ep.rearmAt){if(ep.phase!=0)ep.reset();if(!ep.armed){ep.armed=true;db.dirty=true;}}
   if(ep.phase==1&&now>ep.expires)expire107(i,d,7,"B 근접",ep,now,"눌림목 유효시간 만료");
   if(!ep.armed&&ep.phase==0&&peak>=c.bExcursion&&dist>near)ep.armed=true;
   if(ep.ready(now)&&ep.armed&&peak>=c.bExcursion&&dist>=0&&dist<=near&&finite(prior)&&prior>near&&dist<prior&&(b1||b2)){ep.armed=false;ep.prepare(++db.d.seq,now,p.valid*MIN,Double.NaN,s.configVersion);event107(i,d,b1?7:10,b1&&b2?"B1/B2 근접":b1?"B1 근접":"B2 근접","준비",ep,m.preview,"5m EMA20 실제 이격 "+fmt(dist)+" ATR · 이전 이격 "+fmt(peak)+" ATR · 사용자 반등 관찰",now,sound107(i)&&p.prepare&&((b1&&s.modelAlerts[7])||(b2&&s.modelAlerts[10])),"qr107_b",false);}
   if(ep.phase==1&&m.preview!=null&&m.preview.time>=ep.start&&m.preview.strategy[d][1]){event107(i,d,7,"B 근접","회복 참고",ep,m.preview,"기존 회복식 충족 · 화면만",now,false,null,false);ep.end(2,now,c.rearmMinutes*MIN,"회복 참고");db.save();}
  }
 }
 private void q107(int i,int d,Eval e,long now){Settings s=db.d.settings;Power107.Config c=db.d.upgrade;int k=Ledger108.qTarget(s,db.d.ledger);if(k<0)return;Power107.Episode ep=c.episodes[i][d][Power107.Q];int score=e.score[d],target=Strategy103.limit(s,k);if(e.available[d]<target)return;
  if(qAt[i][d]==0){qAt[i][d]=now;qOld[i][d]=score;}
  boolean momentum=score-e.score[1-d]>=s.advantage&&(finite(e.eta[d])||e.score[d]-qOld[i][d]>=s.rise);double eta=Power107.qEta(score,target,qOld[i][d],now-qAt[i][d],momentum,c);ep.eta=eta;
  if(now-qAt[i][d]>=5*MIN){qAt[i][d]=now;qOld[i][d]=score;}
  if(ep.phase==1&&now>ep.expires)expire107(i,d,k,"Q"+(k+1),ep,now,"예상 만료");
  if(ep.phase>=2&&now>=ep.rearmAt&&score<target-c.qNear){ep.reset();db.dirty=true;}
  if(score>=target&&(ep.phase==0||ep.phase==1)){if(ep.phase==0){ep.id=++db.d.seq;ep.start=ep.posted=0;}event107(i,d,k,"Q"+(k+1)+"+","충족",ep,e,"공통 "+score+"/"+e.available[d]+" · "+(ep.lead(now)>=300?"준비시간 확보":"준비시간 부족"),now,false,null,false);ep.end(2,now,c.rearmMinutes*MIN,"충족");db.save();}
  else if(ep.ready(now)&&Power107.in(eta,c.qMin,c.qMax)&&score<target){ep.prepare(++db.d.seq,now,s.valid*MIN,eta,s.configVersion);event107(i,d,k,"Q"+(k+1)+"+","준비 예상",ep,e,"현재 "+score+"/"+e.available[d]+" · 목표 "+target+" · ETA "+fmt(eta)+"분",now,sound107(i)&&s.modelAlerts[k]&&!s.radar.qMute,"qr107_q",false);}
  else if(ep.phase==1&&score<target-c.qNear-1)expire107(i,d,k,"Q"+(k+1)+"+",ep,now,"충족도 약화");
 }
 private void reaction(int i,Bar b){Market m=db.market[i];long end=b.t+MIN;int[] times={1,3,5,15,30,60,120};for(int j=db.d.events.size()-1;j>=0;j--){Event e=db.d.events.get(j);if(end-e.time>121*MIN)break;if(!m.sym.equals(e.symbol)||e.price<=0||!finite(e.price)||b.t<(e.time/MIN+1)*MIN||b.t<=e.reactionLast)continue;
   if(e.reactionLast==0&&b.t!=(e.time/MIN+1)*MIN||e.reactionLast>0&&b.t!=e.reactionLast+MIN){e.reactionLast=Long.MAX_VALUE;continue;}e.reactionLast=b.t;int z=e.dir==0?1:-1;e.reactionMfe=Math.max(e.reactionMfe,100*z*((z>0?b.h:b.l)/e.price-1));e.reactionMae=Math.min(e.reactionMae,100*z*((z>0?b.l:b.h)/e.price-1));for(int k=0;k<times.length;k++)if(end>=(e.time/MIN+1+times[k])*MIN&&(e.reactionMask&(1<<k))==0){e.reaction[k]=100*z*(b.c/e.price-1);e.reactionMask|=1<<k;}}
 }
 private void connect(){if(!alive)return;StringBuilder streams=new StringBuilder();for(int i=0;i<12;i++)if((subscribedTarget&(1<<i))!=0){if(streams.length()>0)streams.append('/');streams.append(SYMBOLS[i].toLowerCase(Locale.US)).append("@kline_1m");}if(streams.length()==0)return;
  socket=http.newWebSocket(new Request.Builder().url("wss://fstream.binance.com/market/stream?streams="+streams).build(),new WebSocketListener(){
   @Override public void onOpen(WebSocket w,Response r){if(!alive||w!=socket)return;synchronized(db){lastSocket=System.currentTimeMillis();backoff=1;db.subscribedMask=subscribedTarget;db.network="시세 연결 · 누락봉 확인";}}
   @Override public void onMessage(WebSocket w,String txt){if(!alive||w!=socket)return;try{handle(new JSONObject(txt).getJSONObject("data"));}catch(Exception ignored){}}
   @Override public void onClosing(WebSocket w,int c,String r){w.close(c,r);lost(w);}
   @Override public void onFailure(WebSocket w,Throwable t,Response r){lost(w);}
   @Override public void onClosed(WebSocket w,int c,String r){lost(w);}
  });
 }
 private void lost(WebSocket w){synchronized(db){if(socket!=w)return;socket=null;db.subscribedMask=0;db.online=false;Arrays.fill(db.d.lastBoundary,0);db.network="재연결 대기";nextConnect=System.currentTimeMillis()+backoff*1000L;backoff=Math.min(60,backoff*2);}}
 private void tick(){long wall=System.currentTimeMillis();synchronized(db){if(!alive)return;Settings s=db.d.settings;if(!s.running){stopSelf();return;}long oldDay=db.d.upgrade.guard.currentDay;boolean oldObs=db.d.upgrade.guard.observation;db.updateGuard(wall);if(oldDay!=db.d.upgrade.guard.currentDay||oldObs!=db.d.upgrade.guard.observation)db.save();updateTargets(db.now());adjustConnection(wall,desired());
  long now=db.now();for(int i=0;i<12;i++)if(!s.monitor[i]){for(int d=0;d<2;d++)for(int k=0;k<MODELS.length;k++)if(watch(i,d,k).active())cancel103(i,d,k,db.market[i].preview,"감시 OFF",now);}int ready=0,needed=0;for(int i=0;i<12;i++)if(s.monitor[i]){needed++;Market m=db.market[i];if(m.fresh(now,s)&&m.ready(now))ready++;for(int d=0;d<2;d++)for(int k=0;k<MODELS.length;k++){Watch w=db.d.modelWatches[i][d][k];if(w.active()&&now>w.expires+15_000)cancel103(i,d,k,m.preview,"유효시간 만료",now);else if(w.active()&&(!Strategy103.enabled(s,k)||w.version!=s.configVersion))cancel103(i,d,k,m.preview,"설정 변경",now);}}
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
  syncVirtual(now);for(ArrayList<Virtual> list:tracking){for(Virtual v:list)if(v.entryTime==0&&!v.done()&&now-v.signal>90_000){v.status="취소";db.dirty=true;}list.removeIf(v->!Power106.track(v,now));}
  if(db.dirty&&wall-lastSave>=30000){lastSave=wall;db.save();}
 }}
 private void handle(JSONObject j)throws Exception {long event=j.getLong("E");JSONObject k=j.getJSONObject("k");int i=Arrays.asList(SYMBOLS).indexOf(k.getString("s"));if(i<0||!"1m".equals(k.getString("i")))return;Bar b=new Bar(k.getLong("t"),k.getDouble("o"),k.getDouble("h"),k.getDouble("l"),k.getDouble("c"),k.getDouble("v"),k.getDouble("q"));boolean closed=k.getBoolean("x");
  synchronized(db){Settings s=db.d.settings;Market m=db.market[i];long now=db.now();if(!alive||(desired()&(1<<i))==0||Math.abs(event-now)>s.stale*1000L||!b.valid()||event<m.frame(1).lastEvent)return;
   lastSocket=System.currentTimeMillis();db.received=lastSocket;db.packets++;m.lastRx=lastSocket;
   if(!m.frame(1).put(b,closed))return;m.lastEvent=event;m.frame(1).lastEvent=event;receivedEvent[i]=event;receivedWall[i]=now;m.price=b.c;
   int higher=s.monitor[i]||db.exitTrack[i]?m.aggregator.update(m,b,closed,event):0;if((higher&(1<<4))!=0)hourLiveEnd[i]=b.t+MIN;
   if(s.monitor[i]&&m.frame(60).last()+60*MIN>db.d.trends[i].last)updateTrend(i,now,hourLiveEnd[i]==m.frame(60).last()+60*MIN);
   syncVirtual(now);boolean fresh=m.fresh(now,s),ready1=m.frame(1).ready(now);
   // Only active/recent virtual records: never scan the full archived history per live packet.
   for(Virtual v:tracking[i]){if(!closed){if(v.entryTime==0&&!v.done()){long before=v.entryTime;boolean was=v.done();v.open(b,now,fresh&&ready1);if(v.entryTime!=before||was!=v.done())db.dirty=true;}}else if(b.t<v.entryTime+120*MIN||v.entryTime==0){v.closeBar(b,fresh);db.dirty=true;}}
   if(closed&&(s.monitor[i]||db.studyTrack[i])){reaction(i,b);db.dirty=true;}
   if(s.monitor[i]&&fresh){price107(i,m,now);ema107(i,m,now);b107(i,m,now);}
   if(!s.monitor[i]&&db.exitTrack[i]&&fresh&&m.ready(now)&&now-evalClock[i]>=2500){evalClock[i]=now;exits(i,m,evaluate(m,s,true,now,db.d.channels[i],false));}
   immediateD(i,m,event,now,closed);
   if(!s.monitor[i]||!m.ready(now)||!fresh)return;
   long end=now/MIN*MIN;
   if(m.lastClosedEval!=end){m.lastClosedEval=end;Eval c=evaluate(m,s,false,end,db.d.channels[i],false);m.confirmed=c;db.confirmedEvals++;db.dirty=true;
    boolean contiguous=db.d.lastBoundary[i]==end-MIN&&db.d.evaluatedVersion[i]==s.configVersion;db.d.lastBoundary[i]=end;db.d.evaluatedVersion[i]=s.configVersion;
    for(int d=0;d<2;d++){int mask=modelMask(c,d,s);int delta=mask&~db.d.masks[i][d];db.d.masks[i][d]=mask;
     if(contiguous&&now-end<=30_000){delta&=~((1<<12)|(1<<13));if(delta!=0)confirm103(i,d,c,delta,end,now);}else{for(int model:new int[]{12,13})db.d.modelWatches[i][d][model].previous=c.prep[d][3];}
    }
   }
   int interval=db.uiVisible||s.radar.fastPreview?Power106.FRONT_PREVIEW_MS:Power106.BACK_PREVIEW_MS;
   if(now-evalClock[i]>=interval){evalClock[i]=now;Eval e=evaluate(m,s,true,now,db.d.channels[i],true);m.preview=e;db.previews++;for(int d=0;d<2;d++){q107(i,d,e,now);preview103(i,d,e,now);}exits(i,m,e);}
  }
 }
 private Watch watch(int i,int d,int k){return db.d.modelWatches[i][d][k];}
 private static int mask(List<Integer> a){int m=0;for(int k:a)m|=1<<k;return m;}
 private String policy(int i,int k,String stage,boolean priority,int score){
  Settings s=db.d.settings;int f=Strategy103.family(k);if(k<6||f==1||f==3)return "QR107 별도 준비 레이더 · 연구 무음";if(!s.notify[i]||!s.modelAlerts[k])return "종목/모델 알림 OFF";if(!db.d.ledger.groups[Ledger108.group(k)])return "전략 소리 OFF";
  if(stage.equals("준비")&&!s.prepareAlert||stage.equals("임박")&&!s.nearAlert||stage.equals("확정")&&!s.confirmAlert)return "알림 유형 OFF";
  if(f>=0){Strategy103.Profile p=s.profiles[f];if(stage.equals("준비")&&!p.prepare||stage.equals("임박")&&!p.near||stage.equals("확정")&&!p.confirm)return "전략 알림 OFF";}
  if(!priority&& !stage.equals("확정"))return "복합 알림 필터";
  if(k>=12&&!s.radar.legacySound)return "D 회복 연구 전용";
  if(k<6&&s.radar.qMute)return "Q 연구 전용";
  if(k<6&&stage.equals("확정")&&score<s.confirm)return "Q 확정 알림점수 미달";
  return "";
 }
 private void begin(int i,int d,int k,Eval e,long boundary,long now){
  Watch w=watch(i,d,k);Settings s=db.d.settings;int f=Strategy103.family(k);w.muted108=!db.d.ledger.permitted(Ledger108.group(k),System.currentTimeMillis())||!db.d.upgrade.guard.block(System.currentTimeMillis(),false).isEmpty();w.start=now;w.bar=boundary;w.expires=(boundary>0?boundary:now)+(f<0?s.valid:s.profiles[f].valid)*MIN;w.lastPrep=now;w.posted=0;w.near=false;w.stage="준비";w.price=db.market[i].price;w.score=e.score[d];w.prepScore=e.score[d];w.prepAvailable=e.available[d];w.id=++db.d.seq;w.version=s.configVersion;w.prepDif=e.dDif;w.prepRsi=e.dRsi;w.prepDistance=e.dDist;w.prepAtr=e.dAtr;StringBuilder b=new StringBuilder("공통 "+e.score[d]+"/"+e.available[d]);if(f>=0){for(Strategy103.Condition c:e.required[d][f])b.append("; ").append(c.name).append("=").append(c.value).append(" 기준 ").append(c.criterion);if(f==3)b.append("; DIF=").append(e.dRaw).append("; DEA=").append(e.dDea).append("; Hist=").append(e.dHist).append("; ATR=").append(e.dAtr).append("; EMA=").append(e.dEma).append("; 가격=").append(w.price);}
  if(f==2&&s.radar.ce&&e.ce[d])b.append("; CE 조기 수렴 연구");w.prepReason=b.toString();
 }
 private void sendBatch(int i,int d,Eval e,List<Integer> items,String stage,long now,boolean priority,long end){
  if(items.isEmpty())return;Settings s=db.d.settings;int phase=stage.equals("준비")?0:stage.equals("임박")?1:2;
  ArrayList<Integer> elig=new ArrayList<>();String[] reasons=new String[MODELS.length];for(int k:items){reasons[k]=policy(i,k,stage,Strategy103.family(k)==3||priority,e.score[d]);if(reasons[k].isEmpty()&&watch(i,d,k).muted108)reasons[k]="기회 시작 시 알림 차단";if(reasons[k].isEmpty())elig.add(k);}
  lastBlock="";boolean target=!elig.isEmpty();long prior=db.d.alertTimes[i][d][phase];boolean cooldown=prior>0&&now-prior<s.cool*MIN;long group=++db.d.seq;boolean sent=false;long sentAt=0;
  if(target&&!cooldown){
   String key=phase==0?"prepare":phase==1?"near":"confirm";boolean allLead=true;
   StringBuilder details=new StringBuilder();for(int k:elig){Watch w=watch(i,d,k);if(phase==2){boolean lead=w.prepared(now,s.minLead);allLead&=lead;details.append(" ").append(MODELS[k]).append(":").append(w.posted>0?(now-w.posted)/1000+"초":"미발송");}}
   if(phase==2&&!allLead)key="late";String title=phase==0?"진입 준비":phase==1?"진입 임박":allLead?"진입 확정 · 준비시간 확보":"진입 확정 · 일부 준비시간 부족";
   sent=post(channelFor(mask(elig),key),"["+models(mask(elig))+"] "+SYMBOLS[i]+" "+direction(d)+" · "+title,msg(i,d,e,mask(elig))+details+" · "+risk(e,d)+trendText(i)+" | 진입시각 예측 불가 · "+conditions(e,d,mask(elig)),i);if(sent){sentAt=db.now();db.d.alertTimes[i][d][phase]=now;}
  }
  for(int k:items){Watch w=watch(i,d,k);boolean eligible=elig.contains(k),ok=eligible&&sent;
   if(phase==0&&ok)w.posted=sentAt;if(!db.d.ledger.permitted(Ledger108.group(k),System.currentTimeMillis()))w.muted108=true;
   String reason=eligible?(cooldown?"반복 제한":ok?"발송 API 성공":lastBlock.isEmpty()?"권한/채널/발송 실패":lastBlock):reasons[k];
   String note=phase==2?(w.prepared(now,s.minLead)?"준비시간 확보":"준비시간 부족"):phase==0?"준비조건 충족":"진행봉 수렴";
   Event ev=db.modelEvent(i,d,k,stage,w,e,note,now,eligible,ok,reason,group);if(ok)ev.notifyTime=sentAt;stampEvent(ev,i,ok?sentAt:0);
   if(phase==2){
    // Simulation profiles are separate from real orders, and retain settings version.
    boolean exists=false;for(Virtual v:db.d.virtual)if(!v.done()&&v.symbol.equals(SYMBOLS[i])&&v.model.equals(MODELS[k])&&v.configVersion==s.configVersion&&v.lev==s.lev&&v.tp==s.tp&&v.sl==s.sl&&v.hold==s.hold&&v.margin==s.margin&&v.fee==s.fee&&v.slip==s.slip){exists=true;break;}
    if(!exists)db.d.virtual.add(new Virtual(ev.id,SYMBOLS[i],MODELS[k],d==0?1:-1,end,s));w.lastTime=now;w.lastStage="확정 · "+note;w.reset("감시");
   }
  }
  db.save();
 }
 private int closedD(int i,int d,Eval e,long end,long now){
  Settings s=db.d.settings;ArrayList<Integer> ready=new ArrayList<>(),prep=new ArrayList<>();for(int k:new int[]{12,13}){
   Watch w=watch(i,d,k);boolean setup=e.prep[d][3];
   if(w.active()&&(w.version!=s.configVersion||!Strategy103.enabled(s,k)))cancel103(i,d,k,e,"설정 변경",now);
   if(!Strategy103.enabled(s,k)){w.previous=setup;continue;}
   if(w.active()&&end>w.expires)cancel103(i,d,k,e,"유효시간 만료",now);
   if(Strategy103.dConfirm(w,end,e.dCross[d])){if(Strategy103.scoreOK(e,d,k,s))ready.add(k);else cancel103(i,d,k,e,"교차 발생 · 강화점수 미달",now);}
   if(!ready.contains(k)&&!w.active()&&setup&&!w.previous){begin(i,d,k,e,end,now);prep.add(k);}
   w.previous=setup;
  }
  sendBatch(i,d,e,prep,"준비",now,true,end);return mask(ready);
 }
 private void preview103(int i,int d,Eval e,long now){
  Settings s=db.d.settings;int score=e.score[d];int rise=score-oldScore[i][d];boolean samples=oldAt[i][d]>0&&now-oldAt[i][d]>=4*MIN;boolean momentum=samples&&rise>=s.rise;if(oldAt[i][d]==0||now-oldAt[i][d]>=5*MIN){oldAt[i][d]=now;oldScore[i][d]=score;}
  boolean macd=e.eta[d]>=s.minLead&&e.eta[d]<=15;boolean strategy=s.strategies&&(e.prep[d][0]||e.prep[d][1]||e.prep[d][2]);boolean qs=s.score&&score>=s.prepare&&score-e.score[1-d]>=s.advantage&&momentum;boolean priority=!s.priority||(qs&&(macd||strategy))||(macd&&strategy);
  ArrayList<Integer> prep=new ArrayList<>(),near=new ArrayList<>();
  for(int k=0;k<MODELS.length;k++){int f=Strategy103.family(k);Watch w=watch(i,d,k);boolean enabled=Strategy103.enabled(s,k);
   if(w.active()&&(!enabled||w.version!=s.configVersion)){cancel103(i,d,k,e,"설정 변경",now);}
   if(f==1||f==3||f<0)continue;
   boolean candidate=enabled&&(f<0?(qs||macd)&&score<Strategy103.limit(s,k):e.prep[d][f]);
   if(enabled&&!w.active()&&candidate&&!w.previous){begin(i,d,k,e,0,now);prep.add(k);}
   if(w.active()){
    if(!candidate&&f<0&&!(e.eta[d]>0&&e.eta[d]<s.minLead)&&score<w.score-2)cancel103(i,d,k,e,"조건 약화",now);
    else if(!w.near&&now-w.start>=30_000&&((e.eta[d]>0&&e.eta[d]<=5)||(f<0?score>=Strategy103.limit(s,k)-1:e.strategy[d][f]))){w.near=true;w.stage="임박";near.add(k);}
   }
   if(w.previous!=candidate)db.dirty=true;w.previous=candidate;
  }
  if(!prep.isEmpty()&&!near.isEmpty()){for(int k:near){Watch w=watch(i,d,k);w.near=false;w.stage="준비";}near.clear();}sendBatch(i,d,e,prep,"준비",now,priority,0);sendBatch(i,d,e,near,"임박",now,priority,0);
 }
 private void cancel103(int i,int d,int k,Eval e,String note,long now){Watch w=watch(i,d,k);if(!w.active())return;boolean eligible=db.d.settings.monitor[i]&&k>=6&&Strategy103.family(k)!=1&&Strategy103.family(k)!=3&&w.posted>0&&db.d.settings.cancelAlert&&db.d.settings.notify[i]&&db.d.settings.modelAlerts[k]&&!w.muted108&&db.d.ledger.permitted(Ledger108.group(k),System.currentTimeMillis())&&(k<12||db.d.settings.radar.legacySound);boolean sent=false;long prior=db.d.alertTimes[i][d][3];if(eligible&&(prior==0||now-prior>=db.d.settings.cool*MIN)){sent=post("cancel",SYMBOLS[i]+" "+direction(d)+" "+MODELS[k],note,i);if(sent)db.d.alertTimes[i][d][3]=now;}Event ev=db.modelEvent(i,d,k,note.contains("만료")?"만료":"취소",w,e,note,now,eligible,sent,eligible?(sent?"발송":"반복 제한/채널"):"연구 상태",0);stampEvent(ev,i,sent?db.now():0);w.lastStage=note;w.lastTime=now;w.reset("감시");db.save();}
 private void confirm103(int i,int d,Eval e,int mask,long end,long now){ArrayList<Integer>a=new ArrayList<>();for(int k=0;k<MODELS.length;k++)if((mask&(1<<k))!=0)a.add(k);sendBatch(i,d,e,a,"확정",now,true,end);}
 private void exits(int i,Market m,Eval e){Settings s=db.d.settings;if(!s.exitAlert||!s.notify[i])return;for(Trade t:db.d.trades)if(!t.closed&&t.symbol.equals(m.sym)&&t.entry>0){double roe=100*t.dir*(m.price/t.entry-1)*t.lev;int d=t.dir>0?0:1;String why="";if(t.peakPrice<=0)t.peakPrice=t.entry;if(t.dir>0)t.peakPrice=Math.max(t.peakPrice,m.price);else t.peakPrice=Math.min(t.peakPrice,m.price);Frame f=m.frame(5).closedFrame();double atr=f.now(f.atr);if(roe>=t.tp&&!t.alertTp){t.alertTp=true;why="목표 ROE";}else if(roe<=-t.sl&&!t.alertSl){t.alertSl=true;why="손절 검토";}else if(s.exitTrail&&!t.alertTrail&&finite(atr)&&atr>0&&t.dir*(t.peakPrice-t.entry)>0&&t.dir*(t.peakPrice-m.price)>=s.trailAtr*atr){t.alertTrail=true;why="ATR 트레일링 검토";}else if(!t.alertWeak&&((s.exitMacd&&e.value[1-d][5]==1)||(s.exitRsi&&e.value[1-d][9]==1)||(s.exitDi&&e.value[1-d][12]==1)||(s.exitEma&&e.distance[d]<0)||(s.exitVolume&&e.actual[d][14]<0.5))){t.alertWeak=true;why="지표 약화";}if(!why.isEmpty()){post("exit",m.sym+" "+why,"추정 ROE "+fmt(roe)+"% · 실제 주문 없음",i);db.save();}}}
 private JSONArray array(String path)throws Exception {return new JSONArray(get(path));}
 private String get(String path)throws Exception {if(!path.startsWith("/fapi/v1/klines?")&&!path.equals("/fapi/v1/exchangeInfo")&&!path.equals("/fapi/v1/time")&&!path.startsWith("/futures/data/openInterestHist?")&&!path.startsWith("/fapi/v1/ticker/24hr?"))throw new SecurityException("public paths only");synchronized(db){db.restCalls++;}try(Response r=http.newCall(new Request.Builder().url("https://fapi.binance.com"+path).get().build()).execute()){if(!r.isSuccessful()||r.body()==null)throw new java.io.IOException("HTTP "+r.code());return r.body().string();}}
 private void repair(){
  long wall=System.currentTimeMillis();
  if(desired()==0)return;
  if(wall>=nextMeta){try{JSONObject tm=new JSONObject(get("/fapi/v1/time"));long offset=tm.getLong("serverTime")-System.currentTimeMillis();JSONObject ex=new JSONObject(get("/fapi/v1/exchangeInfo"));JSONArray a=ex.getJSONArray("symbols");synchronized(db){db.serverOffset=offset;for(Market m:db.market)m.supported=false;for(int j=0;j<a.length();j++){JSONObject z=a.getJSONObject(j);int n=Arrays.asList(SYMBOLS).indexOf(z.getString("symbol"));if(n>=0)db.market[n].supported="TRADING".equals(z.optString("status"))&&"PERPETUAL".equals(z.optString("contractType"))&&"USDT".equals(z.optString("quoteAsset"));}}nextMeta=wall+30*MIN;metaBackoff=15;}catch(Exception e){nextMeta=wall+metaBackoff*1000L;metaBackoff=Math.min(120,metaBackoff*2);}}
  int i=repairIndex%12;repairIndex=(repairIndex+1)%12;if(!alive||wall<nextRepair[i])return;
  Market m=db.market[i];boolean enabled; synchronized(db){syncVirtual(db.now());enabled=m.supported&&(desired()&(1<<i))!=0;if(!enabled||m.lastRx<=0||wall-m.lastRx>db.d.settings.stale*1000L)return;}
  try{
   for(int n:TF){if(!alive||(desired()&(1<<i))==0)return;if(!db.d.settings.monitor[i]&&!db.exitTrack[i]&&n!=1)continue;boolean need;int limit;synchronized(db){long now=db.now();if(n>1)Power106.Aggregator.repairHigher(m,now);Series f=m.frame(n);need=!f.ready(now);if(need&&f.size()>=120&&f.contiguous()&&now%(n*MIN)<3000&&f.last()==now/(n*MIN)*(n*MIN)-2*n*MIN)need=false;limit=f.repairLimit(now);}
    if(!need)continue;JSONArray a=array("/fapi/v1/klines?symbol="+m.sym+"&interval="+Trend105.tf(n)+"&limit="+limit);
    // Parse outside the shared engine/UI lock.
    ArrayList<Bar> bars=new ArrayList<>(a.length());long snapshot=db.now();for(int j=0;j<a.length();j++){JSONArray k=a.getJSONArray(j);if(k.getLong(6)>=snapshot)continue;bars.add(new Bar(k.getLong(0),k.getDouble(1),k.getDouble(2),k.getDouble(3),k.getDouble(4),k.getDouble(5),k.getDouble(7)));}
    synchronized(db){long now=db.now();m.frame(n).installRepair(bars);Power106.Aggregator.repairHigher(m,now);Bar live=m.frame(1).live;if(live!=null)m.aggregator.update(m,live,false,m.frame(1).lastEvent);if(n==60)updateTrend(i,now,false);}
   }
   if(db.d.settings.monitor[i]&&wall>=nextTicker[i]){nextTicker[i]=wall+5*MIN;try{JSONObject ticker=new JSONObject(get("/fapi/v1/ticker/24hr?symbol="+m.sym));synchronized(db){m.change=ticker.getDouble("priceChangePercent");}}catch(Exception ignored){}}
   if(db.d.settings.monitor[i]&&db.d.settings.enabled[19]&&wall>=nextOI[i]){nextOI[i]=wall+5*MIN;try{JSONArray a=array("/futures/data/openInterestHist?symbol="+m.sym+"&period=5m&limit=2");if(a.length()==2){JSONObject p=a.getJSONObject(0),q=a.getJSONObject(1);double oi=100*(q.getDouble("sumOpenInterest")/p.getDouble("sumOpenInterest")-1);synchronized(db){m.oi=oi;m.oiTime=q.getLong("timestamp");}}}catch(Exception ignored){}}
   repairBackoff[i]=0;nextRepair[i]=wall+4000;
  }catch(Exception e){repairBackoff[i]=repairBackoff[i]==0?8:Math.min(120,repairBackoff[i]*2);nextRepair[i]=wall+repairBackoff[i]*1000L;synchronized(db){db.network="공개 API 수신 대기: "+e.getMessage();}}
 }
 @Override public void onDestroy(){alive=false;if(socket!=null)socket.cancel();if(clock!=null)clock.shutdownNow();if(rest!=null)rest.shutdownNow();http.dispatcher().cancelAll();synchronized(db){db.monitorActive=false;db.subscribedMask=0;db.online=false;db.started=0;db.network="정지";db.save();}nm.cancel(HEALTH_TAG,HEALTH_ID);stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
