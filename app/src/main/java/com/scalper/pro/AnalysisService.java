package com.scalper.pro;
import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** V0.84 single-writer paper-trading engine, active in foreground service. */
public class AnalysisService extends Service {
 static final String CHANNEL="v085_blue_engine",PREF="v071";
 static final String[] WATCH={"BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT","BNBUSDT","DOGEUSDT","ADAUSDT","LINKUSDT","AVAXUSDT","LTCUSDT","TRXUSDT","XLMUSDT"};
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 volatile boolean busy=false;
 long lastScan=0;
 @Override public void onCreate(){super.onCreate();
 if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"V0.85 BLUE 모의투자 자동운영",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}
 Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
 b.setSmallIcon(android.R.drawable.ic_popup_sync).setContentTitle("SCALPER PRO V0.85 BLUE").setContentText("모의투자 자동 진입·청산 감시 · 실제 주문 없음").setOngoing(true);
 Intent open=new Intent(this,MainActivity.class);PendingIntent tap=PendingIntent.getActivity(this,721,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(tap);
 startForeground(721,b.build());
 timer.scheduleWithFixedDelay(()->{if(!busy){busy=true;try{tick();}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("serviceError",e.toString()).apply();}finally{busy=false;}}},0,15,TimeUnit.SECONDS);
 }
 String get(String url) throws Exception {return BinanceNetwork.get(this,url,"engine");}
 JSONArray candles(String name,String tf,int count)throws Exception{return BinanceNetwork.klines(this,name,tf,count,"engine");}
 double[] closes(JSONArray a)throws Exception{double[] x=new double[a.length()-1];for(int i=0;i<x.length;i++)x[i]=a.getJSONArray(i).getDouble(4);return x;}
 double[] ema(double[] x,int n){double[] y=new double[x.length];if(x.length==0)return y;y[0]=x[0];double k=2.0/(n+1);for(int i=1;i<x.length;i++)y[i]=y[i-1]+k*(x[i]-y[i-1]);return y;}
 double rsi14(double[] x){if(x.length<16)return Double.NaN;double gain=0,loss=0;for(int i=1;i<=14;i++){double d=x[i]-x[i-1];gain+=Math.max(0,d);loss+=Math.max(0,-d);}gain/=14;loss/=14;for(int i=15;i<x.length;i++){double d=x[i]-x[i-1];gain=(gain*13+Math.max(0,d))/14;loss=(loss*13+Math.max(0,-d))/14;}return loss==0?(gain==0?50:100):100-100/(1+gain/loss);}
 double[] dif(double[] x){double[] a=ema(x,12),b=ema(x,26),d=new double[x.length];for(int i=0;i<x.length;i++)d[i]=a[i]-b[i];return d;}
 double atr(JSONArray k)throws Exception{int n=k.length()-1;if(n<15)return 0;double sum=0;for(int i=n-14;i<n;i++){JSONArray z=k.getJSONArray(i);double prev=k.getJSONArray(i-1).getDouble(4);sum+=Math.max(z.getDouble(2)-z.getDouble(3),Math.max(Math.abs(z.getDouble(2)-prev),Math.abs(z.getDouble(3)-prev)));}return sum/14;}
 // Wilder directional movement: +DI, -DI and ADX on CONFIRMED 15m candles.
 double[] dmi(JSONArray k)throws Exception{
  int end=k.length()-2;if(end<30)return new double[]{0,0,0,0};
  double tr=0,pdm=0,mdm=0,adx=0,prevDx=0;
  double[] dx=new double[end+1];double[] plus=new double[end+1],minus=new double[end+1];
  for(int i=1;i<=end;i++){
   JSONArray z=k.getJSONArray(i),old=k.getJSONArray(i-1);
   double h=z.getDouble(2),l=z.getDouble(3),ph=old.getDouble(2),pl=old.getDouble(3),pc=old.getDouble(4);
   double up=h-ph,dn=pl-l,pt=up>dn&&up>0?up:0,mt=dn>up&&dn>0?dn:0;
   double range=Math.max(h-l,Math.max(Math.abs(h-pc),Math.abs(l-pc)));
   if(i<=14){tr+=range;pdm+=pt;mdm+=mt;}else{tr=tr-tr/14+range;pdm=pdm-pdm/14+pt;mdm=mdm-mdm/14+mt;}
   if(i>=14){plus[i]=tr>0?100*pdm/tr:0;minus[i]=tr>0?100*mdm/tr:0;
    dx[i]=plus[i]+minus[i]>0?100*Math.abs(plus[i]-minus[i])/(plus[i]+minus[i]):0;
    if(i==27){for(int j=14;j<=27;j++)adx+=dx[j];adx/=14;}
    else if(i>27){prevDx=adx;adx=(adx*13+dx[i])/14;}
   }
  }
  return new double[]{plus[end],minus[end],adx,prevDx};
 }
 boolean fresh(JSONArray k,long now,long interval)throws Exception{
  if(k.length()<2)return false;
  JSONArray confirmed=k.getJSONArray(k.length()-2);
  long open=confirmed.getLong(0);
  return open<=now && now-open>=interval && now-open<=interval*2+45000L;
 }
 double ticker(String name)throws Exception{JSONObject q=new JSONObject(get("/fapi/v1/ticker/price?symbol="+name));double x=q.getDouble("price");long time=q.optLong("time",0);if(!Double.isFinite(x)||x<=0||(time>0&&Math.abs(System.currentTimeMillis()-time)>30000))throw new IOException("시세 최신성 오류");return x;}
 long kstDay(long now){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));c.setTimeInMillis(now);c.set(Calendar.HOUR_OF_DAY,9);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);if(c.getTimeInMillis()>now)c.add(Calendar.DATE,-1);return c.getTimeInMillis();}
 double equity(JSONObject s,JSONArray positions){double eq=s.optDouble("cash",100);for(int i=0;i<positions.length();i++){JSONObject p=positions.optJSONObject(i);if(p!=null)eq+=p.optDouble("unrealized",0);}return eq;}
 void tick()throws Exception{
 android.content.SharedPreferences pref=getSharedPreferences(PREF,0);
 Strategy123.migrate(pref);
 JSONObject s=new JSONObject(pref.getString("state","{}"));
 long generation=s.optLong("sessionGeneration123"),revision=s.optLong("strategyRevision123");
 Ema2099.Config cfg=Strategy123.config(s);
 if(!s.optBoolean("running",false)||s.optBoolean("systemStopped",false)){stopSelf();return;}
 long now=System.currentTimeMillis();
 // Maritime satellite antenna heading changes may interrupt connectivity for ~10 minutes.
 // Allow a 15-minute grace period before latching the entry pause.
 // Individual failed market-data requests still cannot produce new entry signals.
 long lastHealthy=pref.getLong("engineLastOk",0L);
 if(pref.getLong("engineSessionStart",0)==0)pref.edit().putLong("engineSessionStart",now).apply();
 long previousTick=pref.getLong("v122_lastTick",0);long delta=previousTick>0&&now-previousTick<180000?now-previousTick:0;
 boolean failed=!pref.getString("engineNetError","").isEmpty();
 SharedPreferences.Editor timing=pref.edit().putLong("v122_lastTick",now).putLong("v122_active",pref.getLong("v122_active",0)+delta);
 if(failed){timing.putLong("v122_outage",pref.getLong("v122_outage",0)+delta);long began=pref.getLong("v122_outageStart",0);if(began==0)timing.putLong("v122_outageStart",now);else if(now-began>=900000&&!Upgrade122.enabled(pref,"bypass",false))timing.putBoolean("networkSafetyPause",true).putLong("networkSafetyPauseTime",now);}
 else if(pref.getLong("v122_outageStart",0)>0){timing.putLong("v122_lastOutage",Math.max(0,now-pref.getLong("v122_outageStart",now))).remove("v122_outageStart").putBoolean("networkSafetyPause",false);}
 timing.apply();
 pref.edit().putLong("serviceHeartbeat",now).putString("serviceError","").apply();
 JSONArray ps=s.optJSONArray("positions");if(ps==null)ps=new JSONArray();
 JSONArray trades=s.optJSONArray("trades");if(trades==null)trades=new JSONArray();
 int lev=cfg.lev;
 double cash=s.optDouble("cash",100),grossWins=s.optDouble("grossWins",0),grossLosses=s.optDouble("grossLosses",0);
 int closed=s.optInt("closed"),wins=s.optInt("wins"),lossStreak=s.optInt("lossStreak");
 long cooldown=s.optLong("cooldownUntil",0);
 JSONArray remaining=new JSONArray();
 // Live ticker risk checks and provisional 5m MACD on last confirmed 1m close.
 for(int i=0;i<ps.length();i++){
 JSONObject p=ps.getJSONObject(i);String name=p.getString("n");double mark;
 try{mark=ticker(name);}catch(Exception e){remaining.put(p);continue;}
 long markTime=System.currentTimeMillis();
 boolean isLong="LONG".equals(p.optString("s"));double dir=isLong?1:-1,entry=p.getDouble("e"),qty=p.getDouble("q"),margin=p.getDouble("m");
 int entryLev=Math.max(1,p.optInt("entryLeverage",lev));
 JSONObject ex=p.optJSONObject("exit123");if(ex==null)ex=Strategy123.exits(s,true);
 boolean legacy=ex.optBoolean("legacy",false),fixedTp=ex.optBoolean("fixedTpEnabled",true),fixedSl=ex.optBoolean("fixedSlEnabled",true);
 double fixedTpRoe=ex.optDouble("fixedTpRoe",.06),fixedSlRoe=ex.optDouble("fixedSlRoe",.025),stopRoe=ex.optDouble("stopRoe",.025);
 boolean emaExit=ex.optBoolean("emaExitEnabled"),trailing=ex.optBoolean("trailingEnabled"),atrOn=ex.optBoolean("atrEnabled");
 double act=ex.optDouble("trailingActivation",.04),give=ex.optDouble("trailingRoe",.02);
 double roe=Ema2099.roe(isLong?1:-1,entry,mark,entryLev),peak=Math.max(p.optDouble("peakRoe",0),roe);
 boolean armed=p.optBoolean("trailArmed",false)||(trailing&&peak>=act);
 p.put("peakRoe",peak);p.put("trailArmed",armed);p.put("high",Math.max(p.optDouble("high",entry),mark));p.put("low",Math.min(p.optDouble("low",entry),mark));p.put("lastMarkTime",System.currentTimeMillis());p.put("lastMark123",mark);
 String reason=p.optString("pendingExit123",null);double target=p.optDouble("pendingTarget123",mark);
 if(reason==null&&(legacy||!fixedSl)&&roe<=-stopRoe){reason="비상손절";target=entry*(1-dir*stopRoe/entryLev);}
 else if(reason==null&&fixedSl&&roe<=-fixedSlRoe){reason="고정 ROE 손절";target=entry*(1-dir*fixedSlRoe/entryLev);}
 else if(reason==null&&fixedTp&&roe>=fixedTpRoe){reason="고정 ROE 익절";target=entry*(1+dir*fixedTpRoe/entryLev);}
 // Confirmed 1m risk checks supplement ticker polling; never backfill at a stale price.
 if(!legacy&&reason==null&&fixedSl&&fixedTp)try{
  JSONArray m1=candles(name,"1m",3);long lastChecked=p.optLong("riskBar123",-1);
  for(Ema2099.Bar b:Strategy123.bars(m1,System.currentTimeMillis())){
   if(b.open<p.optLong("entryTime")||b.open<=lastChecked)continue;
   int hit=Ema2099.touched(isLong?1:-1,entry,entryLev,fixedTpRoe,fixedSlRoe,b.h,b.l);p.put("riskBar123",b.open);
   if(hit!=0){reason=hit<0?"고정 ROE 손절 · 1분봉 확인":"고정 ROE 익절 · 1분봉 확인";target=entry*(1+dir*(hit<0?-fixedSlRoe:fixedTpRoe)/entryLev);break;}
  }
 }catch(Exception ignored){}
 if(reason==null&&trailing&&armed&&roe<=peak-give)reason="수익보호 트레일링";
 if(reason==null&&!legacy&&atrOn&&p.optDouble("stop",0)>0&&(isLong?mark<=p.optDouble("stop"):mark>=p.optDouble("stop")))reason="ATR 손절";
 if(reason==null&&atrOn&&p.optDouble("take",0)>0&&(isLong?mark>=p.optDouble("take"):mark<=p.optDouble("take")))reason="ATR 익절";
 if(reason==null&&ex.optBoolean("atrTrailExit")){double av=p.optDouble("entryAtr15",0);double best=isLong?p.optDouble("high",entry):p.optDouble("low",entry);if(av>0&&dir*(best-entry)>=2.5*av&&dir*(best-mark)>=2*av)reason="ATR 추적청산";}
 if(reason==null&&ex.optBoolean("ema2099Exit"))try{
  JSONArray b=candles(name,"15m",750);List<Ema2099.Bar> bs=Strategy123.bars(b,System.currentTimeMillis());
  if(Ema2099.contiguous(bs,Ema2099.M15,System.currentTimeMillis())){double[] cl=Ema2099.close(bs),e20=Ema2099.ema(cl,20),e99=Ema2099.ema(cl,99);int n=cl.length-1;if(dir*(e20[n-1]-e99[n-1])>=0&&dir*(e20[n]-e99[n])<0)reason="EMA20/99 반대 교차";}
 }catch(Exception ignored){}
 if(reason==null&&name.equals(pref.getString("v122_close",""))){reason="수동청산";}
 if(reason==null&&emaExit)try{
 JSONArray bars=candles(name,"5m",35);if(!fresh(bars,System.currentTimeMillis(),300000))throw new IOException("오래된 5분봉");double[] xx=closes(bars),e7=ema(xx,7),e20=ema(xx,20);int z=xx.length-1;
 if(z>=1&&(isLong?(e7[z-1]>=e20[z-1]&&e7[z]<e20[z]):(e7[z-1]<=e20[z-1]&&e7[z]>e20[z])))reason="EMA7/20 반대 교차";
 }catch(Exception ignored){}
 if(reason==null&&(ex.optBoolean("macdCrossExit")||ex.optBoolean("macdZeroExit")))try{
 JSONArray m1=candles(name,"1m",3);if(!fresh(m1,System.currentTimeMillis(),60000))throw new IOException("오래된 1분봉");int li=m1.length()-2;long bar=m1.getJSONArray(li).getLong(0);
 if(bar>p.optLong("lastExitBar",0)){
 JSONArray m5=candles(name,"5m",130);if(!fresh(m5,System.currentTimeMillis(),300000))throw new IOException("오래된 5분봉");double[] x=closes(m5);x=Arrays.copyOf(x,x.length+1);x[x.length-1]=m1.getJSONArray(li).getDouble(4);
 double[] d=dif(x),sig=ema(d,9);int n=x.length-1;
 double oldD=p.optDouble("prevExitDif",Double.NaN),oldS=p.optDouble("prevExitDea",Double.NaN);
 boolean opposite=isLong?(Double.isFinite(oldD)&&oldD>=oldS&&d[n]<sig[n]):(Double.isFinite(oldD)&&oldD<=oldS&&d[n]>sig[n]);
 boolean zero=isLong?(Double.isFinite(oldD)&&oldD>=0&&d[n]<0):(Double.isFinite(oldD)&&oldD<=0&&d[n]>0);
 if(ex.optBoolean("macdCrossExit")&&opposite&&(isLong?d[n]<0:d[n]>0))reason="MACD 반대 교차";else if(ex.optBoolean("macdZeroExit")&&zero)reason="MACD 0선 이탈";
 p.put("lastExitBar",bar);p.put("prevExitDif",d[n]);p.put("prevExitDea",sig[n]);
 }
 }catch(Exception ignored){}
 // Funding is a credit/debit, not part of the gross ROE trigger.
 if(!legacy)refreshFunding(p,reason!=null);
 if(reason!=null){
  p.put("pendingExit123",reason).put("pendingTarget123",target);
  if(System.currentTimeMillis()-markTime>10000)try{mark=ticker(name);markTime=System.currentTimeMillis();}catch(Exception e){remaining.put(p);continue;}
  p.put("lastMarkTime",markTime).put("lastMark123",mark);
  if(name.equals(pref.getString("v122_close","")))pref.edit().remove("v122_close").apply();
 }
 double funding=p.optDouble("funding123",0),estimatedExit=mark*(isLong?.9998:1.0002);
 p.put("unrealized",(estimatedExit-entry)*qty*dir-(entry+estimatedExit)*qty*.0005+funding);
 if(reason==null){remaining.put(p);continue;}
 double exit=estimatedExit,fee=(entry+exit)*qty*.0005,net=(exit-entry)*qty*dir-fee+funding;
 cash+=net;closed++;if(net>0){wins++;grossWins+=net;}else grossLosses+=-net;
 if(reason.contains("손절")){int count=pref.getInt("loss_"+name+"_"+p.optString("s"),0)+1;long delay=Math.max(3600000L,count==1?300000L:count==2?900000L:1800000L);pref.edit().putInt("loss_"+name+"_"+p.optString("s"),count).putLong("ban_"+name+"_"+p.optString("s"),now+delay).commit();lossStreak++;if(lossStreak>=4){cooldown=now+900000;lossStreak=0;}}else{lossStreak=0;pref.edit().putInt("loss_"+name+"_"+p.optString("s"),0).commit();}
 JSONObject t=new JSONObject();t.put("n",name);t.put("s",p.optString("s"));t.put("r",reason);t.put("p",net);t.put("roe",net/margin);t.put("e",entry);t.put("x",exit);t.put("time",markTime);t.put("entryTime",p.optLong("entryTime"));t.put("origin",p.optString("origin","AUTO"));t.put("target",target);t.put("strategy123",p.optString("strategy123","LEGACY"));t.put("entryDelay123",p.optLong("entryDelay123",-1));t.put("grossRoe123",Ema2099.roe(isLong?1:-1,entry,exit,entryLev));t.put("fee123",fee);t.put("funding123",funding);t.put("fundingComplete123",p.optBoolean("fundingComplete123",false));t.put("exit123",ex);t.put("slippage",.02);t.put("entryIndicators",p.optJSONObject("entryIndicators"));t.put("exitMarkTime",p.optLong("lastMarkTime",0));
 JSONArray next=new JSONArray();next.put(t);for(int j=0;j<trades.length();j++)next.put(trades.get(j));trades=next;
 }
 ps=remaining;
 s.put("cash",cash);s.put("closed",closed);s.put("wins",wins);s.put("grossWins",grossWins);s.put("grossLosses",grossLosses);s.put("lossStreak",lossStreak);s.put("cooldownUntil",cooldown);
 long day=kstDay(now);if(s.optLong("dayStart",0)!=day){s.put("dayStart",day);s.put("dayStartEquity",equity(s,ps));s.put("blockedUntil",0);}
 if(s.optDouble("dayStartEquity",100)>0&&equity(s,ps)<=s.optDouble("dayStartEquity")*.9)s.put("blockedUntil",day+86400000L);
 long reset=s.optLong("lastEngineReset",0);if(reset==0||now-reset>=21600000L){s.put("lastEngineReset",now);s.put("engineResetCount",s.optInt("engineResetCount",0)+1);}
 if(now-lastScan>=30000){
 lastScan=now;
 JSONArray snapshot=new JSONArray();int analyzed=0,signals=0,eligible=0,entered=0,trends=0;
 for(String name:WATCH){
 try{
 JSONArray k5=candles(name,"5m",500),k15=candles(name,"15m",750);
 long checked=System.currentTimeMillis();JSONObject c=Strategy123.snapshot(name,k5,k15,s,checked);
 String side=c.optString("signal");long bar=c.optLong("bar5"),cross=c.optLong("cross123");
 if(c.optBoolean("active123"))trends++;
 if(c.optLong("signal123")>0)signals++;
 boolean marketOk=Strategy123.ready(c,checked);snapshot.put(c);analyzed++;
 if(!marketOk){Upgrade122.blocked(pref,name,bar,c.optString("why"));continue;}
 String block=pref.getBoolean("lock_"+name,false)?"종목 LOCK":!Upgrade122.entryAllowed(pref)?"자동진입 중지":now<cooldown?"연속손절 휴식":now<s.optLong("blockedUntil",0)?"일간 손실 제한":ps.length()>=s.optInt("maxPositions",4)?"최대 종목 수":"";
 if(!block.isEmpty()){Upgrade122.blocked(pref,name,bar,block);continue;}
 boolean duplicate=false;double used=0;for(int j=0;j<ps.length();j++){JSONObject p=ps.getJSONObject(j);used+=p.optDouble("m");if(name.equals(p.optString("n")))duplicate=true;}
 if(duplicate||now<pref.getLong("ban_"+name+"_"+side,0)||cross<=s.optLong("consumed123_"+name,-1)){Upgrade122.blocked(pref,name,bar,duplicate?"동일 종목 보유":now<pref.getLong("ban_"+name+"_"+side,0)?"손절 후 재진입 제한":"동일 교차 중복");continue;}
 double eq=equity(s,ps),margin=Upgrade122.directionalMargin(pref,ps,side,eq,Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,eq*s.optDouble("totalMargin",.8)-used)));
 block=Upgrade122.risk(pref,ps,side,eq,margin);
 if(!block.isEmpty()||margin<1||cash<=0||!Upgrade122.marksFresh(ps,System.currentTimeMillis())){Upgrade122.blocked(pref,name,bar,!block.isEmpty()?block:margin<1||cash<=0?"증거금 부족":"보유 시세 최신성");continue;}
 if(!Strategy123.ready(c,System.currentTimeMillis())||!entryCurrent(pref,revision,generation))continue;eligible++;
 double mark=ticker(name);
 if(!Strategy123.ready(c,System.currentTimeMillis())||!entryCurrent(pref,revision,generation))continue;
 JSONObject pos=newPosition(s,cfg,c,name,side,mark,margin,"AUTO");
 // Commit the fill and its cross identity together in the final single-writer state.
 ps.put(pos);entered++;s.put("consumed123_"+name,cross);
 }catch(Exception e){pref.edit().putString("serviceError",name+": "+e.toString()).apply();if(!pref.getString("engineNetError","").isEmpty())break;}
 }
 if(analyzed>0&&pref.getString("engineNetError","").isEmpty())pref.edit().putBoolean("networkSafetyPause",false).apply();
 if(analyzed==0)Upgrade122.blocked(pref,"NETWORK",now/60000,"통신 조회 실패");
 JSONArray previous=s.optJSONArray("marketSnapshot");if(previous!=null){HashSet<String> present=new HashSet<>();for(int z=0;z<snapshot.length();z++)present.add(snapshot.getJSONObject(z).optString("name"));for(int z=0;z<previous.length();z++){JSONObject old=previous.optJSONObject(z);if(old!=null&&!present.contains(old.optString("name")))snapshot.put(old);}}s.put("marketSnapshot",snapshot);s.put("diagAnalyzed",analyzed);s.put("diagTrend",trends);s.put("diagRsi",signals);s.put("diagEligible",eligible);s.put("diagEntered",entered);s.put("diagTime",now);s.put("lastScan",now);
 }
 // Consume explicit manual-entry requests on the same single-writer engine thread.
 String req=pref.getString("manualRequest","");
 if(!req.isEmpty()){pref.edit().remove("manualRequest").commit();
 try{JSONObject q=new JSONObject(req);String name=q.getString("name"),side=q.getString("side");
 if(!Upgrade122.entryAllowed(pref))throw new IOException("자동운영/진입 중지");
 if(pref.getBoolean("lock_"+name,false))throw new IOException("개별 LOCK 진입 금지");
 if(now<cooldown||now<s.optLong("blockedUntil",0)||ps.length()>=s.optInt("maxPositions",4))throw new IOException("위험 제한");
 for(int i=0;i<ps.length();i++)if(name.equals(ps.getJSONObject(i).optString("n")))throw new IOException("동일 종목 보유");
 boolean valid=false;for(String v:WATCH)if(v.equals(name))valid=true;if(!valid)throw new IOException("지원하지 않는 종목");
 JSONArray a5=candles(name,"5m",500),a15=candles(name,"15m",750);
 JSONObject c=Strategy123.snapshot(name,a5,a15,s,System.currentTimeMillis());
 boolean wantLong="LONG".equals(side),wantShort="SHORT".equals(side);
 if(!wantLong&&!wantShort)throw new IOException("방향 오류");
 if(!c.optBoolean("valid123"))throw new IOException("확정봉 최신성");
 if(cfg.slopeOn&&(!c.has("slope123")||(wantLong?1:-1)*c.optDouble("slope123")<cfg.slope))throw new IOException("EMA99 기울기");
 if(cfg.adxOn&&(!c.has("adx")||c.optDouble("adx")<cfg.adx))throw new IOException("ADX 강도");
 if(now<pref.getLong("ban_"+name+"_"+side,0))throw new IOException("손절 후 재진입 제한");
 int sameDirection=0;for(int z=0;z<ps.length();z++)if(side.equals(ps.getJSONObject(z).optString("s")))sameDirection++;
 
 double used=0;for(int k=0;k<ps.length();k++)used+=ps.getJSONObject(k).optDouble("m");
 double eq=equity(s,ps),margin=Upgrade122.directionalMargin(pref,ps,side,eq,Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,eq*s.optDouble("totalMargin",.8)-used)));String risk=Upgrade122.risk(pref,ps,side,eq,margin);if(!risk.isEmpty())throw new IOException(risk);if(margin<1||cash<=0||!Upgrade122.marksFresh(ps,System.currentTimeMillis()))throw new IOException("증거금 또는 최신 시세 부족");
 if(!entryCurrent(pref,revision,generation))throw new IOException("설정 변경 또는 진입 중지");
 double mark=ticker(name);
 if(!entryCurrent(pref,revision,generation))throw new IOException("설정 변경 또는 진입 중지");
 JSONObject pos=newPosition(s,cfg,c,name,side,mark,margin,"MANUAL");
 ps.put(pos);pref.edit().putString("manualResult","MANUAL "+side+" "+name+" 진입 완료").putLong("manualResultTime",System.currentTimeMillis()).commit();
 }catch(Exception e){pref.edit().putString("manualResult","수동진입 거부: "+e.getMessage()).putLong("manualResultTime",System.currentTimeMillis()).commit();}
 }
 double currentEq=equity(s,ps),peakEq=Math.max(s.optDouble("highWater",100),currentEq);
 s.put("highWater",peakEq);s.put("maxDrawdown",Math.max(s.optDouble("maxDrawdown",0),peakEq>0?(peakEq-currentEq)/peakEq:0));
 java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));cal.setTimeInMillis(now);if(cal.get(java.util.Calendar.HOUR_OF_DAY)<9)cal.add(java.util.Calendar.DAY_OF_MONTH,-1);
 cal.set(java.util.Calendar.HOUR_OF_DAY,9);cal.set(java.util.Calendar.MINUTE,0);cal.set(java.util.Calendar.SECOND,0);cal.set(java.util.Calendar.MILLISECOND,0);
 long session=cal.getTimeInMillis();if(s.optLong("dayStart",0)!=session){s.put("dayStart",session);s.put("dayStartEquity",currentEq);}
 JSONArray curve=s.optJSONArray("equityCurve");if(curve==null)curve=new JSONArray();curve.put(currentEq);if(curve.length()>300){JSONArray trimmed=new JSONArray();for(int k=curve.length()-300;k<curve.length();k++)trimmed.put(curve.optDouble(k));curve=trimmed;}s.put("equityCurve",curve);
 s.put("positions",ps);s.put("trades",trades);Upgrade122.asset(s,ps,System.currentTimeMillis(),kstDay(System.currentTimeMillis()),currentEq);
 synchronized(Upgrade122.class){JSONObject latest=Upgrade122.state(pref);
 if(latest.optLong("sessionGeneration123")!=generation)return;
 for(String key:new String[]{"running","autoOperate","systemStopped","allowEntries","leverage","maxPositions","perMargin","totalMargin","stopRoe","trailingEnabled","trailingActivation","trailingRoe","atrEnabled","atrMult","fixedTpEnabled","fixedSlEnabled","fixedTpRoe","fixedSlRoe","emaExitEnabled"})if(latest.has(key))s.put(key,latest.get(key));
 for(String key:Strategy123.CONFIG_KEYS)if(latest.has(key))s.put(key,latest.get(key));
 pref.edit().putString("state",s.toString()).putLong("serviceHeartbeat",System.currentTimeMillis()).commit();}

 }
 boolean entryCurrent(SharedPreferences p,long rev,long gen){JSONObject s=Upgrade122.state(p);return Upgrade122.entryAllowed(p)&&s.optLong("strategyRevision123")==rev&&s.optLong("sessionGeneration123")==gen;}
 JSONObject newPosition(JSONObject state,Ema2099.Config c,JSONObject info,String name,String side,double mark,double margin,String origin)throws JSONException{
  int dir="LONG".equals(side)?1:-1;double entry=mark*(1+dir*.0002),qty=margin*c.lev/entry;long now=System.currentTimeMillis();
  JSONObject p=new JSONObject();p.put("n",name).put("s",side).put("e",entry).put("q",qty).put("m",margin).put("entryTime",now).put("lastMarkTime",now).put("lastMark123",mark).put("origin",origin).put("entryLeverage",c.lev).put("entryIndicators",info).put("strategy123",c.mode).put("exit123",Strategy123.exits(state,false)).put("high",entry).put("low",entry).put("peakRoe",0).put("trailArmed",false);
  p.put("unrealized",(mark*(1-dir*.0002)-entry)*qty*dir-(entry+mark*(1-dir*.0002))*qty*.0005).put("stop",entry*(1-dir*c.sl/c.lev)).put("take",entry*(1+dir*c.tp/c.lev)).put("entryAtr15",info.optDouble("atr15",0)).put("entryDelay123","AUTO".equals(origin)&&info.optLong("cross123")>0?now-info.optLong("cross123"):-1).put("funding123",0).put("fundingComplete123",true).put("fundingTime123",now);
  if(state.optBoolean("atrEnabled",false)){double av=info.optDouble("atr15",0),mult=state.optDouble("atrMult",2);if(av>0)p.put("stop",entry-dir*mult*av).put("take",entry+dir*mult*2*av);}
  return p;
 }
 void refreshFunding(JSONObject p,boolean exiting){
  long now=System.currentTimeMillis(),last=p.optLong("fundingCheck123",0);if(!exiting&&now-last<900000)return;
  // Independent diagnostics prefix: funding retrieval must not disable ticker safety checks.
  try{
   JSONArray f=new JSONArray(BinanceNetwork.get(this,"/fapi/v1/fundingRate?symbol="+p.getString("n")+"&startTime="+(p.optLong("fundingTime123",p.optLong("entryTime"))+1)+"&limit=1000","funding"));
   double pnl=p.optDouble("funding123",0),qty=p.getDouble("q"),dir="LONG".equals(p.optString("s"))?1:-1;long cursor=p.optLong("fundingTime123",p.optLong("entryTime"));
   for(int i=0;i<f.length();i++){JSONObject x=f.getJSONObject(i);long t=x.getLong("fundingTime");if(t>cursor&&t<=now){pnl-=dir*qty*x.getDouble("markPrice")*x.getDouble("fundingRate");cursor=t;}}
   p.put("funding123",pnl).put("fundingTime123",cursor).put("fundingCheck123",now).put("fundingComplete123",f.length()<1000);
  }catch(Exception e){try{p.put("fundingComplete123",false).put("fundingCheck123",now);}catch(Exception ignored){}}
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
 @Override public void onTimeout(int startId,int fgsType){getSharedPreferences(PREF,0).edit().putString("serviceError","Android dataSync foreground service time limit reached").apply();stopSelf();}
 @Override public void onDestroy(){timer.shutdownNow();getSharedPreferences(PREF,0).edit().remove("v122_lastTick").apply();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
