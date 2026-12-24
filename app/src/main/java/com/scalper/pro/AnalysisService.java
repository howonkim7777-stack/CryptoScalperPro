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
 final ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor();
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 volatile boolean busy=false;
 long lastScan=0; int rounds124=0; final Map<String,Long> analyzed124=new HashMap<>();
 @Override public void onCreate(){super.onCreate();
 startForeground(721,TradeAlerts125.ongoing(this));
 Watchdog125.started(this);
  try{Strategy123.migrate(this,getSharedPreferences(PREF,0));Strategy123.markStartIfOff(getSharedPreferences(PREF,0));}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("serviceError",e.toString()).apply();}
 watchdog.scheduleWithFixedDelay(()->{Watchdog125.check(this);TradeAlerts125.drain(this);},0,2,TimeUnit.SECONDS);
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
 Strategy123.migrate(this,pref);
 JSONObject s=new JSONObject(pref.getString("state","{}"));
 long generation=s.optLong("sessionGeneration123"),revision=s.optLong("strategyRevision123");
 Ema2099.Config cfg=Strategy123.config(s);
 if(!s.optBoolean("running",false)||s.optBoolean("systemStopped",false)){stopSelf();return;}
 long now=System.currentTimeMillis();
 List<JSONObject> alerts125=new ArrayList<>();
 boolean riskHealthy125=true;
 pref.edit().putLong("watchProgress125",now).apply();
 // Maritime satellite antenna heading changes may interrupt connectivity for ~10 minutes.
 // Allow a 15-minute grace period before latching the entry pause.
 // Individual failed market-data requests still cannot produce new entry signals.
 long lastHealthy=pref.getLong("engineLastOk",0L);
 if(pref.getLong("engineSessionStart",0)==0)pref.edit().putLong("engineSessionStart",now).apply();
 long previousTick=pref.getLong("v122_lastTick",0);long delta=previousTick>0&&now-previousTick<180000?now-previousTick:0;
 boolean failed=!pref.getString("engineNetError","").isEmpty();
 SharedPreferences.Editor timing=pref.edit().putLong("v122_lastTick",now).putLong("v122_active",pref.getLong("v122_active",0)+delta);
 if(failed){timing.putLong("v122_outage",pref.getLong("v122_outage",0)+delta);long began=pref.getLong("v122_outageStart",0);if(began==0)timing.putLong("v122_outageStart",now).putLong("v124_outageCount",pref.getLong("v124_outageCount",0)+1);else if(now-began>=900000&&!Upgrade122.enabled(pref,"bypass",false))timing.putBoolean("networkSafetyPause",true).putLong("networkSafetyPauseTime",now);}
 else if(pref.getLong("v122_outageStart",0)>0){timing.putLong("v124_reconnectCount",pref.getLong("v124_reconnectCount",0)+1).putLong("v124_lastRecovery",now).putLong("v122_lastOutage",Math.max(0,now-pref.getLong("v122_outageStart",now))).remove("v122_outageStart").putBoolean("networkSafetyPause",false);}
 timing.apply();if(failed&&!s.optBoolean("restoreCross124",true)){Strategy123.markStartIfOff(pref);s.put("strategyStart123",Upgrade122.state(pref).optLong("strategyStart123"));}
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
 long previousMark=p.optLong("lastMarkTime",p.optLong("entryTime"));try{mark=ticker(name);}catch(Exception e){riskHealthy125=false;if(!p.has("outageStart124"))p.put("outageStart124",System.currentTimeMillis());remaining.put(p);continue;}
 long markTime=System.currentTimeMillis();
 boolean isLong="LONG".equals(p.optString("s"));double dir=isLong?1:-1,entry=p.getDouble("e"),qty=p.getDouble("q"),margin=p.getDouble("m");
 int entryLev=Math.max(1,p.optInt("entryLeverage",lev));
 JSONObject ex=p.optJSONObject("exit123");if(ex==null)ex=Strategy123.exits(s,true);
 boolean legacy=ex.optBoolean("legacy",false),fixedTp=ex.optBoolean("fixedTpEnabled",true),fixedSl=ex.optBoolean("fixedSlEnabled",true);
 double fixedTpRoe=ex.optDouble("fixedTpRoe",.06),fixedSlRoe=ex.optDouble("fixedSlRoe",.025),stopRoe=ex.optDouble("stopRoe",.025);
 boolean trailing=ex.optBoolean("trailingEnabled"),atrOn=ex.optBoolean("atrEnabled");
 double act=ex.optDouble("trailingActivation",.04),give=ex.optDouble("trailingRoe",.02);
 double roe=Ema2099.roe(isLong?1:-1,entry,mark,entryLev),peak=Math.max(p.optDouble("peakRoe",0),roe);
 boolean armed=p.optBoolean("trailArmed",false)||(trailing&&peak>=act);
 observe128(p,System.currentTimeMillis(),roe);p.put("peakRoe",peak);p.put("trailArmed",armed);p.put("high",Math.max(p.optDouble("high",entry),mark));p.put("low",Math.min(p.optDouble("low",entry),mark));p.put("lastMarkTime",System.currentTimeMillis());p.put("lastMark123",mark);
 String reason=p.optString("pendingExit123",null);double target=p.optDouble("pendingTarget123",mark);
 if(reason==null&&roe<=-stopRoe&&(!fixedSl||stopRoe<=fixedSlRoe)){reason="비상손절";target=entry*(1-dir*stopRoe/entryLev);}
 else if(reason==null&&fixedSl&&roe<=-fixedSlRoe){reason="고정 ROE 손절";target=entry*(1-dir*fixedSlRoe/entryLev);}
 else if(reason==null&&fixedTp&&roe>=fixedTpRoe){reason="고정 ROE 익절";target=entry*(1+dir*fixedTpRoe/entryLev);}
 // Backfill missed closed 1m bars; if a gap hit is found, wait for a fresh post-recovery 1m close.
 boolean gap=p.has("outageStart124")||markTime-previousMark>90000;
 if(gap&&!p.has("recovery124")){p.put("outageStart124",p.optLong("outageStart124",previousMark)).put("recovery124",markTime);}
 boolean exactClose=false;long closeBar=0;
 try{
  double hardStop=fixedSl?Math.min(stopRoe,fixedSlRoe):stopRoe;
  double tp=fixedTp?fixedTpRoe:Double.POSITIVE_INFINITY;
  List<Ema2099.Bar> bars=riskBars(name,p,markTime);
  long cursor=p.optLong("riskBar123",Math.max(0,p.optLong("entryTime")/60000*60000-60000));
  for(Ema2099.Bar b:bars){
   if(b.open<=cursor||b.open<p.optLong("entryTime"))continue;
   double bad=Ema2099.roe(isLong?1:-1,entry,isLong?b.l:b.h,entryLev),good=Ema2099.roe(isLong?1:-1,entry,isLong?b.h:b.l,entryLev);
   boolean hitSl=bad<=-hardStop,hitTp=good>=tp;
   boolean atrSL=atrOn&&p.optDouble("stop",0)>0&&(isLong?b.l<=p.optDouble("stop"):b.h>=p.optDouble("stop")),atrTP=atrOn&&p.optDouble("take",0)>0&&(isLong?b.h>=p.optDouble("take"):b.l<=p.optDouble("take"));
   if((hitSl||hitTp||atrSL||atrTP)&&!p.has("gapHit124")){
    String hit=(hitSl||atrSL)&&(hitTp||atrTP)?"장애 중 익절·손절 동시 도달(순서 불명)":hitSl?(fixedSl&&fixedSlRoe<stopRoe?"고정 ROE 손절":"비상손절"):atrSL?"ATR 손절":hitTp?"고정 ROE 익절":"ATR 익절";
    double hitTarget=hitSl?entry*(1-dir*hardStop/entryLev):atrSL?p.optDouble("stop"):hitTp?entry*(1+dir*tp/entryLev):p.optDouble("take");
    if(p.has("recovery124")&&b.end<=p.optLong("recovery124")){p.put("gapHit124",hit).put("gapHitBar124",b.end).put("gapTarget124",hitTarget);}
    else if(reason==null){reason=hit+" · 1분봉 확인";target=hitTarget;}
   }
   p.put("riskBar123",b.open);
  }
  if(p.has("gapHit124")){
   reason=null;
   Ema2099.Bar freshBar=null;for(Ema2099.Bar b:bars)if(b.end>p.optLong("recovery124")&&markTime-b.end<60000){freshBar=b;}
   if(freshBar==null){riskHealthy125=false;remaining.put(p);continue;}
   reason=p.optString("gapHit124")+" · 통신복구 청산";target=p.optDouble("gapTarget124",mark);mark=freshBar.c;closeBar=freshBar.end;exactClose=true;
  }else if(p.has("recovery124")){p.remove("outageStart124");p.remove("recovery124");}
 }catch(Exception e){riskHealthy125=false;if(p.has("recovery124")||p.has("gapHit124")){remaining.put(p);continue;}}
 if(reason==null&&trailing&&armed&&roe<=peak-give)reason="수익보호 트레일링";
 if(reason==null&&!legacy&&atrOn&&p.optDouble("stop",0)>0&&(isLong?mark<=p.optDouble("stop"):mark>=p.optDouble("stop")))reason="ATR 손절";
 if(reason==null&&atrOn&&p.optDouble("take",0)>0&&(isLong?mark>=p.optDouble("take"):mark<=p.optDouble("take")))reason="ATR 익절";
 if(reason==null&&ex.optBoolean("atrTrailExit")){double av=p.optDouble("entryAtr15",0);double best=isLong?p.optDouble("high",entry):p.optDouble("low",entry);if(av>0&&dir*(best-entry)>=2.5*av&&dir*(best-mark)>=2*av)reason="ATR 추적청산";}
 if(reason==null&&(ex.optBoolean("ema2050Exit124")||ex.optBoolean("macdZeroExit124")))try{
  JSONArray m1=candles(name,"1m",3),m15=candles(name,"15m",750);
  List<Ema2099.Bar> f=Strategy123.bars(m1,System.currentTimeMillis()),fifteen=Strategy123.bars(m15,System.currentTimeMillis());
  if(f.size()>=2){Ema2099.Bar b=f.get(f.size()-1),before=f.get(f.size()-2);
   if(b.end>p.optLong("entryTime")&&b.end>p.optLong("exitBar124")&&System.currentTimeMillis()-b.end<60000){
    double[] old=provisional15(fifteen,before),cur=provisional15(fifteen,b);
    if(ex.optBoolean("ema2050Exit124")&&Ema2099.opposite(isLong?1:-1,old[0],cur[0]))reason="EMA20/50 반대교차";
    else if(ex.optBoolean("macdZeroExit124")&&Ema2099.opposite(isLong?1:-1,old[1],cur[1]))reason="MACD 0선 이탈";
    p.put("exitBar124",b.end);if(reason!=null){mark=b.c;target=b.c;closeBar=b.end;exactClose=true;}
   }
  }
 }catch(Exception ignored){}
 if(reason==null&&ex.optBoolean("ema2099Exit")&& !ex.has("ema2050Exit124"))try{
  JSONArray b=candles(name,"15m",750);List<Ema2099.Bar> bs=Strategy123.bars(b,System.currentTimeMillis());
  if(Ema2099.contiguous(bs,Ema2099.M15,System.currentTimeMillis())){double[] cl=Ema2099.close(bs),e20=Ema2099.ema(cl,20),e99=Ema2099.ema(cl,99);int n=cl.length-1;if(dir*(e20[n-1]-e99[n-1])>=0&&dir*(e20[n]-e99[n])<0)reason="EMA20/99 반대 교차";}
 }catch(Exception ignored){}
 if(reason==null&&name.equals(pref.getString("v122_close",""))){reason="수동청산";}
 if(reason==null&&ex.optBoolean("emaExitEnabled")&&!ex.has("ema2050Exit124"))try{
 JSONArray bars=candles(name,"5m",35);if(!fresh(bars,System.currentTimeMillis(),300000))throw new IOException("오래된 5분봉");double[] xx=closes(bars),e7=ema(xx,7),e20=ema(xx,20);int z=xx.length-1;
 if(z>=1&&(isLong?(e7[z-1]>=e20[z-1]&&e7[z]<e20[z]):(e7[z-1]<=e20[z-1]&&e7[z]>e20[z])))reason="EMA7/20 반대 교차";
 }catch(Exception ignored){}
 if(reason==null&&!ex.has("macdZeroExit124")&&(ex.optBoolean("macdCrossExit")||ex.optBoolean("macdZeroExit")))try{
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
  if(exactClose&&System.currentTimeMillis()-closeBar>=60000){remaining.put(p);continue;}
  if(!exactClose&&System.currentTimeMillis()-markTime>10000)try{mark=ticker(name);markTime=System.currentTimeMillis();}catch(Exception e){riskHealthy125=false;remaining.put(p);continue;}
  p.put("lastMarkTime",markTime).put("lastMark123",mark);
  if(name.equals(pref.getString("v122_close","")))pref.edit().remove("v122_close").apply();
 }
 double funding=p.optDouble("funding123",0),estimatedExit=exactClose?mark:mark*(isLong?.9998:1.0002);
 p.put("unrealized",(estimatedExit-entry)*qty*dir-(entry+estimatedExit)*qty*.0005+funding);
 if(reason==null){remaining.put(p);continue;}
 double exit=estimatedExit,fee=(entry+exit)*qty*.0005,net=(exit-entry)*qty*dir-fee+funding;
 cash+=net;closed++;if(net>0){wins++;grossWins+=net;}else grossLosses+=-net;
 if(reason.contains("손절")){int count=pref.getInt("loss_"+name+"_"+p.optString("s"),0)+1;long delay=Math.max(3600000L,count==1?300000L:count==2?900000L:1800000L);pref.edit().putInt("loss_"+name+"_"+p.optString("s"),count).putLong("ban_"+name+"_"+p.optString("s"),now+delay).commit();lossStreak++;if(lossStreak>=4){cooldown=now+900000;lossStreak=0;}}else{lossStreak=0;pref.edit().putInt("loss_"+name+"_"+p.optString("s"),0).commit();}
 JSONObject t=new JSONObject();t.put("n",name);t.put("s",p.optString("s"));t.put("r",reason);t.put("p",net);t.put("roe",net/margin);t.put("e",entry);t.put("x",exit);t.put("time",markTime);t.put("entryTime",p.optLong("entryTime"));t.put("origin",p.optString("origin","AUTO"));t.put("target",target);t.put("strategy123",p.optString("strategy123","LEGACY"));t.put("entryDelay123",p.optLong("entryDelay123",-1));t.put("grossRoe123",Ema2099.roe(isLong?1:-1,entry,exit,entryLev));t.put("fee123",fee);t.put("funding123",funding);t.put("fundingComplete123",p.optBoolean("fundingComplete123",false));t.put("exit123",ex);t.put("slippage",exactClose?0:.02);t.put("exitSignalBar124",closeBar).put("outageStart124",p.optLong("outageStart124")).put("recovery124",p.optLong("recovery124")).put("gapHitBar124",p.optLong("gapHitBar124")).put("exitDelay124",closeBar>0?Math.max(0,markTime-closeBar):0).put("exitPriceDiff124",target>0?exit-target:0);t.put("entryIndicators",p.optJSONObject("entryIndicators"));t.put("exitMarkTime",p.optLong("lastMarkTime",0));t.put("entrySignal124",p.optLong("entrySignal124")).put("entryReceive124",p.optLong("entryReceive124")).put("entryDecision124",p.optLong("entryDecision124")).put("riskMode124",p.optString("riskMode124"));
 for(String key:new String[]{"entrySettings128","mfeRoe128","maeRoe128","excursionStart128","excursionSamples128"})if(p.has(key))t.put(key,p.get(key));if(target>0)t.put("targetPnlDiff128",(exit-target)*qty*dir);
 try{alerts125.add(TradeAlerts125.event(t,false,generation));}catch(Exception ignored){}
 JSONArray next=new JSONArray();next.put(t);for(int j=0;j<trades.length();j++)next.put(trades.get(j));trades=next;
 }
 ps=remaining;
 if(riskHealthy125)pref.edit().putLong("watchRisk125",System.currentTimeMillis()).apply();
 pref.edit().putLong("watchProgress125",System.currentTimeMillis()).apply();
 s.put("cash",cash);s.put("closed",closed);s.put("wins",wins);s.put("grossWins",grossWins);s.put("grossLosses",grossLosses);s.put("lossStreak",lossStreak);s.put("cooldownUntil",cooldown);
 long day=kstDay(now);if(s.optLong("dayStart",0)!=day&&Upgrade122.marksFresh(ps,System.currentTimeMillis())){s.put("dayStart",day);s.put("dayStartEquity",equity(s,ps));if(now>=s.optLong("blockedUntil"))s.put("blockedUntil",0);}
 if(Upgrade122.marksFresh(ps,System.currentTimeMillis())&&s.optDouble("dayStartEquity",100)>0&&equity(s,ps)<=s.optDouble("dayStartEquity")*.9)s.put("blockedUntil",day+86400000L);
 long reset=s.optLong("lastEngineReset",0);if(reset==0||now-reset>=21600000L){s.put("lastEngineReset",now);s.put("engineResetCount",s.optInt("engineResetCount",0)+1);}
 // Manual request before routine scanning; only common account constraints.
 String req=pref.getString("manualRequest","");
 if(!req.isEmpty()){pref.edit().remove("manualRequest").commit();
  try{JSONObject q=new JSONObject(req);String name=q.getString("name"),side=q.getString("side");
   if(!Strategy123.manual(s)||!entryCurrent(pref,revision,generation,true))throw new IOException("MANUAL 진입 중지");
   if(pref.getBoolean("lock_"+name,false))throw new IOException("개별 진입 금지");
   if(now<s.optLong("blockedUntil",0)||ps.length()>=s.optInt("maxPositions",4))throw new IOException("일간 제한 또는 최대 종목");
   if(!Arrays.asList(WATCH).contains(name)||!Arrays.asList("LONG","SHORT").contains(side))throw new IOException("지원 종목/방향 오류");
   double used=0;for(int i=0;i<ps.length();i++){JSONObject p=ps.getJSONObject(i);if(name.equals(p.optString("n")))throw new IOException("동일 종목 보유");used+=p.optDouble("m");}
   double eq=equity(s,ps),margin=Math.min(eq*s.optDouble("perMargin",.2),Math.min(cash-used,eq*s.optDouble("totalMargin",.8)-used));
   if(!Double.isFinite(margin)||margin<1||!Upgrade122.marksFresh(ps,System.currentTimeMillis()))throw new IOException("증거금 또는 보유 시세 부족");
   JSONObject c=find(s.optJSONArray("marketSnapshot"),name);if(c==null)c=new JSONObject().put("name",name);
   if(s.optBoolean("atrEnabled")||s.optBoolean("atrTrailExit")){try{List<Ema2099.Bar> b=Strategy123.bars(candles(name,"15m",300),System.currentTimeMillis());double[] av=Ema2099.indicators(b)[0];if(av.length>0&&Double.isFinite(av[av.length-1]))c.put("atr15",av[av.length-1]);}catch(Exception e){if(c.optDouble("atr15",0)<=0)throw new IOException("ATR 청산 계산용 시세 대기");}}
   double mark=ticker(name);if(!entryCurrent(pref,revision,generation,true)||pref.getBoolean("lock_"+name,false))throw new IOException("설정 변경 또는 진입 중지");
   JSONObject pos=newPosition(s,cfg,c,name,side,mark,margin,"MANUAL");ps.put(pos);try{alerts125.add(TradeAlerts125.event(pos,true,generation));}catch(Exception ignored){}
   pref.edit().putString("manualResult","MANUAL "+side+" "+name+" 진입 완료").putLong("manualResultTime",System.currentTimeMillis()).commit();
  }catch(Exception e){pref.edit().putString("manualResult","수동진입 거부: "+e.getMessage()).putLong("manualResultTime",System.currentTimeMillis()).commit();}
 }
 if(now-lastScan>=15000||pref.getBoolean("refresh124",false)){pref.edit().remove("refresh124").apply();
 lastScan=now;
 JSONArray snapshot=new JSONArray();int analyzed=0,signals=0,eligible=0,entered=0,trends=0;
 for(String name:priority(s,ps,now)){
 try{
 JSONArray k5=candles(name,"5m",500),k15=candles(name,"15m",750);
 long checked=System.currentTimeMillis();JSONObject c=Strategy123.snapshot(name,k5,k15,s,checked);
 String side=c.optString("signal");long bar=c.optLong("bar5"),cross=c.optLong("cross123");
 if(c.optBoolean("active123")&&c.optLong("cross123")>s.optLong("consumed123_"+name,-1))trends++;
 if(c.optLong("signal123")>0)signals++;
 if(c.optBoolean("valid123"))pref.edit().putLong("watchScan125",checked).apply();
 pref.edit().putLong("watchProgress125",checked).apply();
 boolean marketOk=Strategy123.ready(c,checked);snapshot.put(c);analyzed++;analyzed124.put(name,checked);recordCross(s,c,checked,pref);
 if(!marketOk){blockCross(s,c,c.optString("why"));continue;}if(Strategy123.manual(s))continue;if(!Ema2099.autoSymbol(cfg,name)){blockCross(s,c,"자동 관찰 전용");continue;}
 if(Upgrade122.marksFresh(ps,System.currentTimeMillis())&&equity(s,ps)<=s.optDouble("dayStartEquity",100)*.9)s.put("blockedUntil",day+86400000L);
 String block=pref.getBoolean("lock_"+name,false)?"종목 LOCK":!Upgrade122.entryAllowed(pref)?"자동진입 중지":now<cooldown?"연속손절 휴식":now<s.optLong("blockedUntil",0)?"일간 손실 제한":ps.length()>=s.optInt("maxPositions",4)?"최대 종목 수":"";
 if(!block.isEmpty()){blockCross(s,c,block);continue;}
 boolean duplicate=false;double used=0;for(int j=0;j<ps.length();j++){JSONObject p=ps.getJSONObject(j);used+=p.optDouble("m");if(name.equals(p.optString("n")))duplicate=true;}
 if(duplicate||now<pref.getLong("ban_"+name+"_"+side,0)||cross<=s.optLong("consumed123_"+name,-1)){blockCross(s,c,duplicate?"동일 종목 보유":now<pref.getLong("ban_"+name+"_"+side,0)?"손절 후 재진입 제한":"동일 교차 중복");continue;}
 double eq=equity(s,ps),margin=Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,Math.min(cash-used,eq*s.optDouble("totalMargin",.8)-used)));if(!cfg.riskA)margin=Upgrade122.directionalMargin(pref,ps,side,eq,margin);
 block=cfg.riskA?"":Upgrade122.risk(pref,ps,side,eq,margin);
 if(!block.isEmpty()||margin<1||cash<=0||!Upgrade122.marksFresh(ps,System.currentTimeMillis())){blockCross(s,c,!block.isEmpty()?block:margin<1||cash<=0?"증거금 부족":"보유 시세 최신성");continue;}
 if(!Strategy123.ready(c,System.currentTimeMillis())||!entryCurrent(pref,revision,generation,false))continue;eligible++;
 double mark=ticker(name);
 if(!Strategy123.ready(c,System.currentTimeMillis())||!entryCurrent(pref,revision,generation,false)||pref.getBoolean("lock_"+name,false))continue;
 JSONObject pos=newPosition(s,cfg,c,name,side,mark,margin,"AUTO");
 // Commit the fill and its cross identity together in the final single-writer state.
 ps.put(pos);try{alerts125.add(TradeAlerts125.event(pos,true,generation));}catch(Exception ignored){}entered++;s.put("consumed123_"+name,cross);JSONObject log=crossLog(s,c);if(log!=null)log.put("entered",System.currentTimeMillis()).put("fillPrice",pos.optDouble("e"));
 }catch(Exception e){pref.edit().putString("serviceError",name+": "+e.toString()).apply();if(!pref.getString("engineNetError","").isEmpty())break;}
 }
 if(analyzed>0&&pref.getString("engineNetError","").isEmpty())pref.edit().putBoolean("networkSafetyPause",false).apply();
 if(analyzed==0)Upgrade122.blocked(pref,"NETWORK",now/60000,"통신 조회 실패");
 JSONArray previous=s.optJSONArray("marketSnapshot");if(previous!=null){HashSet<String> present=new HashSet<>();for(int z=0;z<snapshot.length();z++)present.add(snapshot.getJSONObject(z).optString("name"));for(int z=0;z<previous.length();z++){JSONObject old=previous.optJSONObject(z);if(old!=null&&!present.contains(old.optString("name")))snapshot.put(old);}}s.put("marketSnapshot",snapshot);summarize(s,snapshot,System.currentTimeMillis());s.put("diagTime",now);s.put("lastScan",now);
 }
 double currentEq=equity(s,ps),peakEq=Math.max(s.optDouble("highWater",100),currentEq);
 s.put("highWater",peakEq);s.put("maxDrawdown",Math.max(s.optDouble("maxDrawdown",0),peakEq>0?(peakEq-currentEq)/peakEq:0));
 java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));cal.setTimeInMillis(now);if(cal.get(java.util.Calendar.HOUR_OF_DAY)<9)cal.add(java.util.Calendar.DAY_OF_MONTH,-1);
 cal.set(java.util.Calendar.HOUR_OF_DAY,9);cal.set(java.util.Calendar.MINUTE,0);cal.set(java.util.Calendar.SECOND,0);cal.set(java.util.Calendar.MILLISECOND,0);
 long session=cal.getTimeInMillis();if(s.optLong("dayStart",0)!=session&&Upgrade122.marksFresh(ps,System.currentTimeMillis())){s.put("dayStart",session);s.put("dayStartEquity",currentEq);}
 JSONArray curve=s.optJSONArray("equityCurve");if(curve==null)curve=new JSONArray();curve.put(currentEq);if(curve.length()>300){JSONArray trimmed=new JSONArray();for(int k=curve.length()-300;k<curve.length();k++)trimmed.put(curve.optDouble(k));curve=trimmed;}s.put("equityCurve",curve);
 s.put("positions",ps);s.put("trades",trades);JSONArray current=s.optJSONArray("marketSnapshot");if(current!=null)summarize(s,current,System.currentTimeMillis());Upgrade122.asset(s,ps,System.currentTimeMillis(),kstDay(System.currentTimeMillis()),currentEq);
 synchronized(Upgrade122.class){JSONObject latest=Upgrade122.state(pref);
 if(latest.optLong("sessionGeneration123")!=generation)return;
 for(String key:new String[]{"running","autoOperate","systemStopped","allowEntries","leverage","maxPositions","perMargin","totalMargin","stopRoe","trailingEnabled","trailingActivation","trailingRoe","atrEnabled","atrMult","fixedTpEnabled","fixedSlEnabled","fixedTpRoe","fixedSlRoe","emaExitEnabled"})if(latest.has(key))s.put(key,latest.get(key));
 for(String key:Strategy123.CONFIG_KEYS)if(latest.has(key))s.put(key,latest.get(key));for(String key:Strategy123.EXIT_KEYS)if(latest.has(key))s.put(key,latest.get(key));
 SharedPreferences.Editor committed=pref.edit().putString("state",s.toString()).putLong("serviceHeartbeat",System.currentTimeMillis()).putLong("watchCompleted125",System.currentTimeMillis()).putLong("watchProgress125",System.currentTimeMillis());
 try{TradeAlerts125.append(pref,committed,alerts125);}catch(Exception e){TradeAlerts125.prefs(this).edit().putString("last_error",e.toString()).apply();}
 if(!committed.commit())throw new IOException("계좌 저장 실패");}

 }
 boolean entryCurrent(SharedPreferences p,long rev,long gen,boolean manual){JSONObject s=Upgrade122.state(p);return Upgrade122.entryAllowed(p)&&Strategy123.manual(s)==manual&&s.optLong("strategyRevision123")==rev&&s.optLong("sessionGeneration123")==gen&&System.currentTimeMillis()>=s.optLong("blockedUntil",0);}
 static JSONObject find(JSONArray a,String name){if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&name.equals(x.optString("name")))return x;}return null;}
 List<String> priority(JSONObject s,JSONArray ps,long now){
  ArrayList<String> names=new ArrayList<>(Arrays.asList(WATCH));JSONArray prior=s.optJSONArray("marketSnapshot");
  names.sort(Comparator.comparingLong(n->analyzed124.getOrDefault(n,0L)));
  if(++rounds124%3==0)return new ArrayList<>(names.subList(0,Math.min(3,names.size())));
  names.sort(Comparator.comparingInt(n->{JSONObject a=find(prior,n);if(a!=null&&Strategy123.ready(a,now))return 0;if(a!=null&&a.optBoolean("active123")&&now<=a.optLong("expires123")&&a.optLong("cross123")>s.optLong("consumed123_"+n,-1))return 1;return 2;}));
  return new ArrayList<>(names.subList(0,Math.min(3,names.size())));
 }
 static JSONObject crossLog(JSONObject s,JSONObject c)throws JSONException{
  if(!c.optBoolean("valid123")||c.optLong("cross123")<=0||c.optLong("cross123")<s.optLong("testStart128",0))return null;
  JSONObject map=s.optJSONObject("crossLog124");if(map==null){map=new JSONObject();s.put("crossLog124",map);}
  String id=c.optString("name")+"_"+c.optString("signal")+"_"+c.optLong("cross123");if(c.optLong("cross123")<s.optLong("strategyStart123")&&!c.optBoolean("active123")&&!map.has(id))return null;
  JSONObject log=map.optJSONObject(id);if(log==null){log=new JSONObject().put("id",id).put("cross",c.optLong("cross123")).put("name",c.optString("name")).put("side",c.optString("signal")).put("firstSeen",c.optLong("updated")).put("reasons",new JSONObject());map.put(id,log);}return log;
 }
 static void recordCross(JSONObject s,JSONObject c,long now,SharedPreferences p)throws JSONException{
  JSONObject log=crossLog(s,c);if(log==null)return;log.put("latest",c);
  if(c.optLong("firstAdvance124")>0&&!log.has("prepared"))log.put("prepared",c.optLong("firstAdvance124"));
  if(c.optLong("firstSignal124")>0&&!log.has("qualified"))log.put("qualified",c.optLong("firstSignal124"));
  if(now>c.optLong("expires123")&&!log.has("entered"))log.put("expired",c.optLong("expires123"));
  if(c.optLong("cross123")<s.optLong("strategyStart123")&&s.optBoolean("restoreCross124",true)&&!log.has("restored"))log.put("restored",now);
  long gapStart=p.getLong("v122_outageStart",0),gapEnd=now;
  if(gapStart==0&&p.getLong("v122_lastOutage",0)>0){gapEnd=p.getLong("v124_lastRecovery",0);gapStart=gapEnd-p.getLong("v122_lastOutage",0);}
  long sig=c.optLong("firstSignal124");if(sig>0&&gapStart>0&&sig>=gapStart&&sig<=gapEnd&&!Strategy123.ready(c,now)&&!log.has("entered"))log.put("missedNetwork",sig);
 }
 static void blockCross(JSONObject s,JSONObject c,String why)throws JSONException{
  JSONObject log=crossLog(s,c);if(log==null||why.isEmpty())return;JSONObject reasons=log.optJSONObject("reasons");for(String r:why.split(" · "))if(!reasons.has(r))reasons.put(r,c.optLong("updated"));
 }
 static void summarize(JSONObject s,JSONArray snapshot,long now)throws JSONException{
  int analyzed=0,active=0,prep=0,qualified=0,longs=0,shorts=0;
  for(int i=0;i<snapshot.length();i++){JSONObject c=snapshot.optJSONObject(i);if(c==null||!c.optBoolean("valid123")||now-c.optLong("updated")>=120000)continue;analyzed++;
   if(!c.optBoolean("active123")||now>c.optLong("expires123")||c.optLong("cross123")<=s.optLong("consumed123_"+c.optString("name"),-1))continue;
   active++;if(c.optBoolean("advanceOk123")){prep++;if("LONG".equals(c.optString("signal")))longs++;else shorts++;}if(Strategy123.ready(c,now)&&c.optBoolean("autoScope128",true))qualified++;
  }
  int cross=0,ready=0,finals=0,expired=0,missed=0,networkEntered=0,networkExpired=0,networkPending=0;JSONObject counts=new JSONObject();
  JSONObject logs=s.optJSONObject("crossLog124");if(logs!=null){Iterator<String> ids=logs.keys();while(ids.hasNext()){JSONObject l=logs.optJSONObject(ids.next());if(l==null)continue;cross++;if(l.has("prepared"))ready++;if(l.has("qualified"))finals++;if(l.has("expired"))expired++;if(l.has("missedNetwork")){missed++;if(l.has("entered"))networkEntered++;else if(l.has("expired"))networkExpired++;else networkPending++;}JSONObject r=l.optJSONObject("reasons");if(r!=null){Iterator<String> keys=r.keys();while(keys.hasNext()){String k=keys.next();counts.put(k,counts.optInt(k)+1);}}}}
  int auto=0,manual=0;long day=s.optLong("dayStart");for(String k:new String[]{"positions","trades"}){JSONArray a=s.optJSONArray(k);if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&x.optLong("entryTime")>=day){if("MANUAL".equals(x.optString("origin")))manual++;else auto++;}}}
  s.put("diagAnalyzed",analyzed).put("diagTrend",active).put("diagRsi",prep).put("diagEligible",qualified).put("diagLong124",longs).put("diagShort124",shorts).put("diagEntered",auto+manual).put("stats124",new JSONObject().put("newCross",cross).put("prepared",ready).put("qualified",finals).put("expired",expired).put("missedNetwork",missed).put("networkLaterEntered128",networkEntered).put("networkExpired128",networkExpired).put("networkPending128",networkPending).put("autoToday",auto).put("manualToday",manual).put("blocked",counts));
 }
 List<Ema2099.Bar> riskBars(String name,JSONObject p,long now)throws Exception{
  long cursor=p.optLong("riskBar123",p.optLong("entryTime")/60000*60000-60000);
  // Fetch all completed missed minutes, paginated up to exchange limit.
  if(now-cursor<180000)return Strategy123.bars(candles(name,"1m",3),now);
  ArrayList<Ema2099.Bar> out=new ArrayList<>();long from=cursor+60000;
  while(from+60000<=now){JSONArray a=new JSONArray(get("/fapi/v1/klines?symbol="+name+"&interval=1m&startTime="+from+"&limit=1000"));
   List<Ema2099.Bar> part=Strategy123.bars(a,now);if(part.isEmpty())break;for(Ema2099.Bar b:part){if(b.open!=from)throw new IOException("누락 1분봉 재검증 대기");out.add(b);from=b.end;}if(part.size()<1000)break;}
  return out;
 }
 static double[] provisional15(List<Ema2099.Bar> bars,Ema2099.Bar minute){
  ArrayList<Double> x=new ArrayList<>();for(Ema2099.Bar b:bars)if(b.end<minute.end&&b.end%900000==0&&b.end<=minute.open/900000*900000)x.add(b.c);
  if(x.size()<99)return new double[]{Double.NaN,Double.NaN};double[] a=new double[x.size()+1];for(int i=0;i<x.size();i++)a[i]=x.get(i);a[a.length-1]=minute.c;int n=a.length-1;
  return new double[]{Ema2099.ema(a,20)[n]-Ema2099.ema(a,50)[n],Ema2099.ema(a,12)[n]-Ema2099.ema(a,26)[n]};
 }
 static void observe128(JSONObject p,long now,double roe)throws JSONException{
  if(!Double.isFinite(roe))return;
  if(!p.has("excursionStart128"))p.put("excursionStart128",now);
  p.put("mfeRoe128",Math.max(roe,p.optDouble("mfeRoe128",roe))).put("maeRoe128",Math.min(roe,p.optDouble("maeRoe128",roe))).put("excursionSamples128",p.optLong("excursionSamples128")+1);
 }
 JSONObject newPosition(JSONObject state,Ema2099.Config c,JSONObject info,String name,String side,double mark,double margin,String origin)throws JSONException{
  int dir="LONG".equals(side)?1:-1;double entry=mark*(1+dir*.0002),qty=margin*c.lev/entry;long now=System.currentTimeMillis();
  JSONObject p=new JSONObject();p.put("n",name).put("s",side).put("e",entry).put("q",qty).put("m",margin).put("entryTime",now).put("lastMarkTime",now).put("lastMark123",mark).put("origin",origin).put("entryLeverage",c.lev).put("entryIndicators",info).put("strategy123",c.mode).put("exit123",Strategy123.exits(state,false)).put("high",entry).put("low",entry).put("peakRoe",0).put("trailArmed",false);
  p.put("entrySignal124",info.optLong("signal123")).put("entryReceive124",info.optLong("updated")).put("entryDecision124",now).put("riskMode124",c.riskA?"A":getSharedPreferences(PREF,0).getString("v122_risk","B")).put("entrySettings128",Strategy123.effective(state));observe128(p,now,Ema2099.roe(dir,entry,mark,c.lev));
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
 @Override public void onDestroy(){timer.shutdownNow();watchdog.shutdownNow();Watchdog125.stopped(this);getSharedPreferences(PREF,0).edit().remove("v122_lastTick").apply();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}

