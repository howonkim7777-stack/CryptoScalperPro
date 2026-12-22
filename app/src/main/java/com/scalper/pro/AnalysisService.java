package com.scalper.pro;

import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** #122 foreground service / paper ledger / risk and network monitoring, with Swing-only signals. */
public class AnalysisService extends Service {
 static final String CHANNEL="swing_blue_v09_engine",PREF=SwingMarket.PREF;
 static final String[] WATCH=SwingMarket.WATCH;
 static final Object ENGINE_LOCK=new Object();
 static final ExecutorService MANUAL=Executors.newSingleThreadExecutor(), MANUAL_CLOSE=Executors.newSingleThreadExecutor();
 final ScheduledExecutorService watchTimer=Executors.newSingleThreadScheduledExecutor();
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 final ScheduledExecutorService riskTimer=Executors.newSingleThreadScheduledExecutor(), fundingTimer=Executors.newSingleThreadScheduledExecutor();
 volatile boolean stopping=false;
 final ExecutorService readers=Executors.newFixedThreadPool(WATCH.length);
 final ScheduledExecutorService oiTimer=Executors.newSingleThreadScheduledExecutor();
 final ScheduledExecutorService uptimeTimer=Executors.newSingleThreadScheduledExecutor();
 volatile long lastCompleteScan=0;volatile boolean completeScan=false;
 long uptimeAt=0;
 @Override public void onCreate(){super.onCreate();
  startForeground(901,SwingAlerts.ongoing(this));
  SwingWatchdog.started(this);
  watchTimer.scheduleWithFixedDelay(()->{try{SwingWatchdog.check(this);SwingAlerts.drain(this);}catch(Exception ignored){}},0,2,TimeUnit.SECONDS);
  timer.scheduleWithFixedDelay(()->{synchronized(ENGINE_LOCK){if(!stopping)try{tick();}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("serviceError",e.toString()).apply();}}},0,5,TimeUnit.SECONDS);
  oiTimer.scheduleWithFixedDelay(()->{if(stopping)return;SharedPreferences p=getSharedPreferences(PREF,0);if(!Upgrade122.state(p).optBoolean("running"))return;for(String n:WATCH){if(stopping)return;try{L2Market.oi(this,n,"oi_"+n);}catch(Exception ignored){}}},10,60,TimeUnit.SECONDS);
  uptimeTimer.scheduleWithFixedDelay(()->{try{sampleUptime();}catch(Exception ignored){}},0,5,TimeUnit.SECONDS);
  fundingTimer.scheduleWithFixedDelay(()->{try{fundingTick();}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("fundingError",String.valueOf(e.getMessage())).apply();}},5,60,TimeUnit.SECONDS);
  riskTimer.scheduleWithFixedDelay(()->{if(!stopping)try{riskTick();}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("riskError",e.toString()).apply();}},0,3,TimeUnit.SECONDS);
 }
 static final class Quote {
  final double price; final long time;
  Quote(JSONObject j,long received)throws JSONException,IOException{
   price=j.getDouble("price");time=j.optLong("time",0);
   if(!Double.isFinite(price)||price<=0||!SwingRisk.quoteFresh(time,received))throw new IOException("시세 최신성/가격 오류");
  }
 }
 static Quote ticker(Context ctx,String name,String prefix)throws Exception{
  JSONObject j=new JSONObject(BinanceNetwork.get(ctx,"/fapi/v2/ticker/price?symbol="+name,prefix));
  if(!name.equals(j.optString("symbol")))throw new IOException("종목 불일치");
  return new Quote(j,System.currentTimeMillis());
 }
 static Map<String,Quote> tickers(Context ctx,String prefix)throws Exception{
  JSONArray a=new JSONArray(BinanceNetwork.get(ctx,"/fapi/v2/ticker/price",prefix));long now=System.currentTimeMillis();
  Map<String,Quote> result=new HashMap<>();
  for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j==null)continue;String n=j.optString("symbol");if(validSymbol(n))try{result.put(n,new Quote(j,now));}catch(Exception ignored){}}
  if(result.isEmpty())throw new IOException("최신 종목 시세 없음");
  return result;
 }
 static long kstDay(long now){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));c.setTimeInMillis(now);c.set(Calendar.HOUR_OF_DAY,9);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);if(c.getTimeInMillis()>now)c.add(Calendar.DATE,-1);return c.getTimeInMillis();}
 static double equity(JSONObject s,JSONArray positions){double eq=s.optDouble("cash",100);for(int i=0;i<positions.length();i++){JSONObject p=positions.optJSONObject(i);if(p!=null)eq+=p.optDouble("unrealized",0);}return eq;}
 static JSONObject getObject(JSONObject parent,String key)throws JSONException{JSONObject o=parent.optJSONObject(key);if(o==null){o=new JSONObject();parent.put(key,o);}return o;}
 static JSONArray getArray(JSONObject parent,String key)throws JSONException{JSONArray a=parent.optJSONArray(key);if(a==null){a=new JSONArray();parent.put(key,a);}return a;}
 static JSONObject held(JSONArray positions,String symbol){for(int i=0;i<positions.length();i++){JSONObject x=positions.optJSONObject(i);if(x!=null&&symbol.equals(x.optString("n")))return x;}return null;}
 static double finiteOr(double n,double fallback){return Double.isFinite(n)?n:fallback;}
 static void validatePosition(JSONObject p)throws JSONException{
  if(!SwingRisk.positive(p.optDouble("e"))||!SwingRisk.positive(p.optDouble("q"))||!SwingRisk.positive(p.optDouble("m")))throw new JSONException("보유 원장 가격/수량/증거금 오류 · 기록 보존");
 }
 static void updateMark(JSONObject p,double mark,long now)throws JSONException{
  validatePosition(p);if(!SwingRisk.positive(mark))throw new JSONException("시세 오류");
  boolean lng="LONG".equals(p.optString("s"));double entry=p.getDouble("e"),qty=p.getDouble("q"),dir=lng?1:-1;
  double roe=dir*(mark-entry)/entry*Math.max(1,p.optInt("entryLeverage",2));
  p.put("peakRoe",Math.max(finiteOr(p.optDouble("peakRoe",0),0),roe));
  p.put("high",Math.max(finiteOr(p.optDouble("high",entry),entry),mark));p.put("low",Math.min(finiteOr(p.optDouble("low",entry),entry),mark));
  p.put("lastMarkTime",now);p.put("lastLiveQuote",mark);p.put("unrealized",(mark-entry)*qty*dir);
 }
 static void close(JSONObject s,JSONArray ps,JSONObject p,double target,long time,String reason,boolean exact,SharedPreferences pref)throws JSONException{
  validatePosition(p);if(!SwingRisk.positive(target))throw new JSONException("청산 시세 오류");
  boolean lng="LONG".equals(p.optString("s"));double dir=lng?1:-1,entry=p.getDouble("e"),qty=p.getDouble("q"),margin=p.getDouble("m");
  double exit=SwingRisk.marketExit(target,lng?1:-1),fee=qty*exit*.0005,entryFee=p.optDouble("entryFee",qty*entry*.0005),funding=p.optDouble("funding",0);
  double net=(exit-entry)*qty*dir-entryFee-fee+funding;
  SwingRiskLedger.record(s,net);
  s.put("cash",s.optDouble("cash")+p.optDouble("entryFee",0)-funding);
  s.put("fees",s.optDouble("fees",0)+fee);s.put("slippageCost",s.optDouble("slippageCost",0)+Math.abs(exit-target)*qty);
  JSONObject cooldown=getObject(s,"l2Cooldown"),last=new JSONObject();last.put("time",time);last.put("strategy",p.optString("strategy","MANUAL"));cooldown.put(p.optString("n"),last);
  JSONObject t=new JSONObject();t.put("n",p.optString("n"));t.put("s",p.optString("s"));t.put("r",reason);t.put("p",net);t.put("roe",net/margin);t.put("e",entry);t.put("x",exit);t.put("time",time);t.put("entryTime",p.optLong("entryTime"));t.put("origin",p.optString("origin","AUTO"));t.put("entrySwitch",p.optBoolean("entrySwitch"));t.put("exitSwitch",reason.contains("스위칭"));t.put("target",target);t.put("slippage",.02);t.put("strategy",p.optString("strategy","MANUAL"));t.put("qty",qty);t.put("margin",margin);t.put("fees",entryFee+fee);t.put("funding",funding);t.put("fundingThrough",p.optLong("fundingThrough",p.optLong("entryTime")));t.put("state",p.optString("marketState","MANUAL"));t.put("entryIndicators",p.optJSONObject("entryIndicators"));t.put("exitMarkTime",exact?time:p.optLong("lastMarkTime",0));t.put("exitCrossAt",p.optLong("exitAt",0));
  JSONArray trades=getArray(s,"trades"),next=new JSONArray();next.put(t);for(int j=0;j<trades.length();j++)next.put(trades.get(j));s.put("trades",next);SwingAlerts.queue(s,t,false);
  for(int j=0;j<ps.length();j++)if(ps.optJSONObject(j)==p){ps.remove(j);break;}
 }
 static void dayRisk(JSONObject s,JSONArray ps,long now)throws JSONException{
  long day=kstDay(now);
  if(s.optLong("dayStart",0)!=day){s.put("dayStart",day);s.put("dayStartEquity",equity(s,ps));s.put("blockedUntil",0);}
  if(s.optBoolean("dailyGuard",true)&&s.optDouble("dayStartEquity",100)>0&&equity(s,ps)<=s.optDouble("dayStartEquity")*.9)s.put("blockedUntil",day+86400000L);
  if(!s.optBoolean("dailyGuard",true))s.put("blockedUntil",0);
 }
 void sampleUptime(){
  SharedPreferences p=getSharedPreferences(PREF,0);
  synchronized(Upgrade122.class){
   if(stopping)return;JSONObject s=Upgrade122.state(p);if(!s.optBoolean("running")||s.optBoolean("systemStopped")){uptimeAt=0;return;}
   long now=System.currentTimeMillis(),mono=android.os.SystemClock.elapsedRealtime(),delta=uptimeAt==0?0:Math.min(10000,Math.max(0,mono-uptimeAt));uptimeAt=mono;
   boolean good=completeScan&&now-lastCompleteScan<90000;
   long total=p.getLong("v122_active",0)+delta;
   long outage=p.getLong("v122_outage",0)+(good?0:delta);
   SharedPreferences.Editor e=p.edit().putLong("v122_active",total).putLong("v122_outage",Math.min(total,outage));
   if(p.getLong("engineSessionStart",0)==0)e.putLong("engineSessionStart",now);
   long start=p.getLong("v122_outageStart",0);
   if(!good){if(start==0)e.putLong("v122_outageStart",now);else if(now-start>=900000&&!Upgrade122.enabled(p,"bypass",false))e.putBoolean("networkSafetyPause",true);}
   else {if(start>0)e.putLong("v122_lastOutage",now-start).putLong("reconnectCount131",p.getLong("reconnectCount131",0)+1).remove("v122_outageStart");e.putBoolean("networkSafetyPause",false);}
   if(good&&Upgrade122.entryAllowed(p)&&"AUTO".equals(mode(s)))e.putLong("tradable131",p.getLong("tradable131",0)+delta);
   e.putLong("serviceHeartbeat",now).apply();
  }
 }
 static String mode(JSONObject s){return "MANUAL".equals(s.optString("tradeMode131"))?"MANUAL":"AUTO";}
 static boolean sameEpoch(SharedPreferences p,long e){return p.getLong("swing_epoch",0)==e;}
 static void persist(SharedPreferences p,JSONObject s)throws JSONException{
  SharedPreferences.Editor e=p.edit();JSONObject gates=s.optJSONObject("pendingRiskPrefs");
  if(gates!=null){Iterator<String> keys=gates.keys();while(keys.hasNext()){String key=keys.next();if(key.startsWith("ban_"))e.putLong(key,gates.optLong(key));else if(key.startsWith("loss_"))e.putInt(key,gates.optInt(key));}s.remove("pendingRiskPrefs");}
  JSONArray pending=s.optJSONArray("sbPendingAlerts");s.remove("sbPendingAlerts");
  try{SwingAlerts.append(p,e,pending);}catch(Exception ex){e.putString("sbAlertQueueError",ex.toString());}
  if(!e.putString("state",s.toString()).commit())throw new JSONException("원장 저장 실패");
 }
 static int direction(JSONObject p){return p==null?0:"LONG".equals(p.optString("s"))?1:-1;}
 static boolean validSymbol(String n){return Arrays.asList(WATCH).contains(n);}
 static double margin(JSONObject s,JSONArray ps){
  double eq=equity(s,ps),used=0;for(int i=0;i<ps.length();i++)used+=ps.optJSONObject(i).optDouble("m");
  double target=eq*s.optDouble("perMargin",.05);return used+target<=Math.min(eq*s.optDouble("totalMargin",.8),s.optDouble("cash",100))+1e-9?target:0;
 }
 static String entryBlock(SharedPreferences pref,JSONObject s,JSONArray ps,String name,int dir,long now,double m){
  String side=dir>0?"LONG":"SHORT";
  if(!pref.getBoolean("l2_reset_done",false)||!Upgrade122.entryAllowed(pref))return "신규진입 중지";
  if(pref.getBoolean("lock_"+name,false))return "개별 진입 중지";
  if(held(ps,name)!=null)return "동일 종목 보유";
  if(now<s.optLong("blockedUntil",0))return "일간 손실 제한";
  if(ps.length()>=s.optInt("maxPositions",4))return "최대 종목 수";
  int same=0;for(int i=0;i<ps.length();i++)if(side.equals(ps.optJSONObject(i).optString("s")))same++;
  if(same>=s.optInt("maxSame",6))return "동일 방향 종목 한도";
  if(!Upgrade122.marksFresh(ps,now))return "보유 시세 갱신 대기";
  if(!Double.isFinite(m)||m<=0)return "사용 가능 증거금 부족";
  return "";
 }
 static JSONObject newPosition(JSONObject s,String name,int dir,double entry,double target,double margin,long time,long markTime,double atr,JSONObject indicators,boolean manual,boolean switched)throws JSONException{
  int lev=Math.max(1,s.optInt("leverage",2));
  JSONObject p=new JSONObject();p.put("n",name);p.put("s",dir>0?"LONG":"SHORT");p.put("e",entry);p.put("q",margin*lev/entry);p.put("m",margin);
  p.put("entryTime",time);p.put("entryLeverage",lev);p.put("lastMarkTime",markTime);p.put("unrealized",(target-entry)*p.optDouble("q")*dir);
  p.put("origin",manual?"MANUAL":"AUTO");p.put("entrySwitch",switched);p.put("entryIndicators",indicators);
  p.put("high",entry);p.put("low",entry);p.put("peakRoe",0);p.put("trailArmed",false);p.put("atrEntry",Double.isFinite(atr)&&atr>0?atr:0);
  p.put("strategy",manual?"MANUAL":indicators.optString("strategy","J1"));p.put("marketState",indicators.optString("state","MANUAL"));
  if(!(atr>0))throw new JSONException("4시간 ATR 미수신");p.put("atrCurrent",atr);p.put("l2Stop",entry-dir*3*atr);p.put("l2Armed",false);p.put("funding",0);p.put("fundingThrough",time);double fee=p.getDouble("q")*entry*.0005;p.put("entryFee",fee);
  s.put("cash",s.optDouble("cash",100)-fee);s.put("fees",s.optDouble("fees",0)+fee);s.put("slippageCost",s.optDouble("slippageCost",0)+Math.abs(entry-target)*p.getDouble("q"));p.put("lastExit4",time);p.put("exitAt",0);setTargets(s,p);SwingAlerts.queue(s,p,true);return p;
 }
 static void setTargets(JSONObject s,JSONObject p)throws JSONException{
  int dir=direction(p);double entry=p.optDouble("e"),atr=p.optDouble("atrEntry",0),stop=p.optDouble("l2Stop",0),take=0;int lev=Math.max(1,p.optInt("entryLeverage",2));
  if(s.optBoolean("emergencyStop",false)){double z=entry*(1-dir*s.optDouble("stopRoe",.015)/lev);stop=stop==0?z:dir>0?Math.max(stop,z):Math.min(stop,z);}
  if(s.optBoolean("fixedSlEnabled",false)&&s.optDouble("fixedSlRoe",.015)>0){double z=entry*(1-dir*s.optDouble("fixedSlRoe",.015)/lev);stop=stop==0?z:dir>0?Math.max(stop,z):Math.min(stop,z);}
  if(s.optBoolean("fixedTpEnabled",false)&&s.optDouble("fixedTpRoe",.02)>0)take=entry*(1+dir*s.optDouble("fixedTpRoe",.02)/lev);
  if(atr>0&&s.optBoolean("atrSlEnabled",false)){double z=entry-dir*s.optDouble("atrSlMult",2)*atr;if(z>0)stop=stop==0?z:dir>0?Math.max(stop,z):Math.min(stop,z);}
  if(atr>0&&s.optBoolean("atrTpEnabled",false)){double z=entry+dir*s.optDouble("atrTpMult",4)*atr;if(z>0)take=take==0?z:dir>0?Math.min(take,z):Math.max(take,z);}
  p.put("stop",stop);p.put("take",take);p.put("trailArmed",p.optBoolean("l2Armed")||(s.optBoolean("trailingEnabled",false)&&p.optDouble("peakRoe")>=s.optDouble("trailingActivation",.04)));
 }
 static void recordSignal(JSONObject st,int dir,long at,String why,long now)throws JSONException{
  st.put("entryDir",dir);st.put("entryAt",dir==0?0:at);st.put("signalChangeWhy",why);st.put("signalChangeTime",now);
 }
 static void replaceSnapshot(JSONObject s,JSONObject c)throws JSONException{
  JSONArray a=getArray(s,"marketSnapshot");String name=c.optString("name");for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&name.equals(x.optString("name"))){a.put(i,c);return;}}a.put(c);
 }
 static void clearAfterManual(JSONObject s,String name,String why,long time)throws JSONException{
  JSONObject st=getObject(getObject(s,"swingSignals"),name);recordSignal(st,0,0,why,time);
  st.put("manualAt",time);
  JSONArray a=getArray(s,"marketSnapshot");for(int i=0;i<a.length();i++){JSONObject c=a.optJSONObject(i);if(c!=null&&name.equals(c.optString("name"))){c.put("entryAt",0);c.put("exitAt",0);c.put("signal","관망");c.put("why",why);c.put("marketOk",false);}}
 }
 static void updateEquity(JSONObject s,JSONArray ps,long now,boolean append)throws JSONException{
  double eq=equity(s,ps),peak=Math.max(s.optDouble("highWater",100),eq);s.put("highWater",peak);s.put("maxDrawdown",Math.max(s.optDouble("maxDrawdown",0),peak>0?(peak-eq)/peak:0));
  if(append){JSONArray curve=getArray(s,"equityCurve");curve.put(eq);if(curve.length()>300){JSONArray a=new JSONArray();for(int i=curve.length()-300;i<curve.length();i++)a.put(curve.optDouble(i));s.put("equityCurve",a);}}
  Upgrade122.asset(s,ps,now,kstDay(now),eq);
 }
 /** Separate price request; all ledger writes use the same short lock as automatic analysis. */
 static void submitManual(Context ctx,String name,int dir,long expectedEntryTime,java.util.function.Consumer<String> cb){
  Context app=ctx.getApplicationContext();SharedPreferences pref=app.getSharedPreferences(PREF,0);long epoch=pref.getLong("swing_epoch",0);
  (dir==0?MANUAL_CLOSE:MANUAL).execute(()->{
   String result;try{
    if(!validSymbol(name))throw new IOException("지원하지 않는 종목");
    double atr=0;boolean manualOiOK=false;
    if(dir!=0){
     // Keep the strategy/risk gates, but refresh held marks before testing freshness.
     JSONObject s=Upgrade122.state(pref);
     if(!mode(s).equals("MANUAL"))throw new IOException("AUTO 모드 · 수동진입 금지");
     L2Market.Data d=L2Market.read(app,name,"manual",s.optBoolean("oiEnabled",false));atr=d.decision.atr;
     if(s.optBoolean("oiEnabled",false)){long at=d.minute/(5*L2Signal.M)*5*L2Signal.M;double recent=L2Market.oiAt(d.oi,at-15*L2Signal.M),old=L2Market.oiAt(d.oi,at-75*L2Signal.M);manualOiOK=L2Signal.oiAllowed(recent,old);if(!manualOiOK)throw new IOException("OI 증가율 부족 또는 미수신");}
    }
    Map<String,Quote> quotes=dir==0?Collections.singletonMap(name,ticker(app,name,"manualClose")):tickers(app,"manual");
    synchronized(Upgrade122.class){
     if(!sameEpoch(pref,epoch))throw new IOException("계좌 초기화로 취소");JSONObject s=Upgrade122.state(pref);JSONArray ps=getArray(s,"positions");
     long t=System.currentTimeMillis();Quote quote=quotes.get(name);
     if(quote==null||!SwingRisk.quoteFresh(quote.time,t))throw new IOException(name+" 최신 시장가 미수신 · 다시 시도");
     if(dir==0){JSONObject p=held(ps,name);if(p==null||p.optLong("entryTime")!=expectedEntryTime)throw new IOException("해당 보유 포지션이 변경됨");
      double execution=quote.price;long qt=quote.time;if(p.optLong("lastMarkTime",0)>qt&&SwingRisk.quoteFresh(p.optLong("lastMarkTime",0),t)&&SwingRisk.positive(p.optDouble("lastLiveQuote"))){qt=p.optLong("lastMarkTime");execution=p.optDouble("lastLiveQuote");}
      updateMark(p,execution,qt);close(s,ps,p,execution,t,"수동청산",false,pref);clearAfterManual(s,name,"수동청산 완료",t);result=name+" 수동청산 완료";}
     else{
      if(!mode(s).equals("MANUAL"))throw new IOException("AUTO 모드 · 수동진입 금지");if(s.optBoolean("oiEnabled")&&!manualOiOK)throw new IOException("OI 필터 변경 · 재시도");
      // Refresh with the same live quote batch; a stale holding cannot hide a risk or block indefinitely.
      for(int i=ps.length()-1;i>=0;i--){JSONObject p=ps.optJSONObject(i);if(p==null)continue;Quote q=quotes.get(p.optString("n"));if(q!=null&&SwingRisk.quoteFresh(q.time,t)&&q.time>=p.optLong("lastMarkTime",0)){
       updateMark(p,q.price,q.time);setTargets(s,p);
       if(s.optBoolean("running")&&!s.optBoolean("systemStopped")){String reason=riskReason(s,p,q.price);if(!reason.isEmpty()){close(s,ps,p,q.price,t,reason,false,pref);clearAfterManual(s,p.optString("n"),reason,t);}}
      }}
      dayRisk(s,ps,t);persist(pref,s);double m=margin(s,ps);String block=!mode(s).equals("MANUAL")?"AUTO 모드 · 수동진입 금지":entryBlock(pref,s,ps,name,dir,t,m);
      if(block.isEmpty())block=cooldown(s,name,"MANUAL",t);if(!block.isEmpty())throw new IOException(block);
      double price=SwingRisk.marketEntry(quote.price,dir);JSONObject ind=new JSONObject();ind.put("targetPrice",quote.price);ind.put("entrySlippage",.02);
      ps.put(newPosition(s,name,dir,price,quote.price,m,t,quote.time,atr,ind,true,false));clearAfterManual(s,name,"수동 "+(dir>0?"LONG":"SHORT")+" 진입",t);result=name+" 수동 "+(dir>0?"LONG":"SHORT")+" 진입 완료";}
     dayRisk(s,ps,t);updateEquity(s,ps,t,true);persist(pref,s);
    }
   }catch(Exception e){result="수동 매매 실패 · "+e.getMessage();}
   SwingAlerts.drain(app);
   if(sameEpoch(pref,epoch))pref.edit().putString("manualResult",result).putLong("manualResultTime",System.currentTimeMillis()).apply();
   final String msg=result;new Handler(Looper.getMainLooper()).post(()->cb.accept(msg));
  });
 }
 static String cooldown(JSONObject s,String name,String next,long now){JSONObject map=s.optJSONObject("l2Cooldown"),last=map==null?null:map.optJSONObject(name);return last!=null&&now-last.optLong("time")<L2Signal.cooldown(last.optString("strategy"),next)?"전략별 재진입 대기":"";}
 static void updateL2Trail(JSONObject p,double mark)throws JSONException{int d=direction(p);double ep=p.optDouble("e"),atr=p.optDouble("atrEntry"),cur=p.optDouble("atrCurrent"),ext=d>0?p.optDouble("high",ep):p.optDouble("low",ep);if(!(atr>0&&cur>0))return;
  if(d*(ext-ep)>=3*atr)p.put("l2Armed",true);if(p.optBoolean("l2Armed"))p.put("l2Stop",L2Signal.trail(d,p.optDouble("l2Stop",ep-d*3*atr),ext,cur));
 }
 static String riskReason(JSONObject s,JSONObject p,double mark){
  int dir=direction(p);double entry=p.optDouble("e"),roe=dir*(mark-entry)/entry*Math.max(1,p.optInt("entryLeverage",2));
  if(p.has("l2Stop")&&L2Signal.triggered(dir,mark,p.optDouble("l2Stop")))return p.optBoolean("l2Armed")?"ATR 추적청산":"ATR 초기손절";
  if(p.optBoolean("pendingChannel"))return "4h 역방향 10봉 채널 청산 · 최신가";
  if("K1".equals(p.optString("strategy"))&&System.currentTimeMillis()-p.optLong("entryTime")>=96*L2Signal.H)return "K1 96시간 청산";
  return SwingRisk.reason(roe,p.optDouble("peakRoe",0),s.optBoolean("emergencyStop",false),s.optDouble("stopRoe",.015),
       s.optBoolean("fixedSlEnabled",false),s.optDouble("fixedSlRoe",.015),s.optBoolean("fixedTpEnabled",false),s.optDouble("fixedTpRoe",.02),
       s.optBoolean("trailingEnabled",false),s.optDouble("trailingActivation",.04),s.optDouble("trailingRoe",.02),dir,mark,entry,p.optDouble("atrEntry",0),
       s.optBoolean("atrSlEnabled",false),s.optDouble("atrSlMult",2),s.optBoolean("atrTpEnabled",false),s.optDouble("atrTpMult",4));
 }
 void riskTick()throws Exception{
  SharedPreferences pref=getSharedPreferences(PREF,0);JSONObject initial=Upgrade122.state(pref);
  if(!pref.getBoolean("l2_reset_done",false)||!initial.optBoolean("running")||initial.optBoolean("systemStopped")||stopping)return;
  long epoch=pref.getLong("swing_epoch",0);
  JSONArray initialPositions=getArray(initial,"positions");
  if(initialPositions.length()==0){pref.edit().putString("riskError","").putLong("riskLastScan",System.currentTimeMillis()).apply();return;}
  Map<String,Quote> quotes=tickers(this,"risk");StringBuilder errors=new StringBuilder();
  for(int i=0;i<initialPositions.length()&&!stopping;i++){
   JSONObject old=initialPositions.optJSONObject(i);if(old==null)continue;String name=old.optString("n");long identity=old.optLong("entryTime");
   try{
    Quote q=quotes.get(name);if(q==null)throw new IOException("최신 시세 미수신");
    synchronized(Upgrade122.class){
     if(stopping||!sameEpoch(pref,epoch))return;JSONObject s=Upgrade122.state(pref);if(!s.optBoolean("running")||s.optBoolean("systemStopped"))return;
     JSONArray ps=getArray(s,"positions");JSONObject p=held(ps,name);if(p==null||p.optLong("entryTime")!=identity)continue;
     long t=System.currentTimeMillis();if(!SwingRisk.quoteFresh(q.time,t))throw new IOException("시세 지연");
     if(p.optLong("lastMarkTime",0)>q.time)continue;
     updateMark(p,q.price,q.time);setTargets(s,p);
     double mark=q.price;String reason=riskReason(s,p,mark);
     if(name.equals(pref.getString("v122_close","")))reason="수동청산";
     if(!reason.isEmpty()){
      // First persist the valid mark. If a legacy ledger fails to close, the price is still current and the error is visible.
      persist(pref,s);
      close(s,ps,p,mark,t,reason,false,pref);clearAfterManual(s,name,reason,t);
     }
     if(reason.isEmpty()){updateL2Trail(p,mark);setTargets(s,p);}dayRisk(s,ps,t);updateEquity(s,ps,t,!reason.isEmpty());persist(pref,s);
     if(!reason.isEmpty()&&name.equals(pref.getString("v122_close","")))pref.edit().remove("v122_close").apply();
    }
   }catch(Exception e){if(errors.length()>0)errors.append(" · ");errors.append(name).append(": ").append(e.getMessage());}
  }
  pref.edit().putString("riskError",errors.toString()).putLong("riskLastScan",System.currentTimeMillis()).apply();
 }
 void tick()throws Exception{
  SharedPreferences pref=getSharedPreferences(PREF,0);JSONObject initial=Upgrade122.state(pref);
  if(!pref.getBoolean("l2_reset_done",false)||!initial.optBoolean("running")||initial.optBoolean("systemStopped")){stopSelf();return;}
  final long epoch=pref.getLong("swing_epoch",0);long now=System.currentTimeMillis();long minuteClose=now/L2Signal.M*L2Signal.M;
  if(now-minuteClose>55000)return;
  pref.edit().putLong("sbScanStart",now).apply();
  boolean oiEnabled=initial.optBoolean("oiEnabled",false);
  int analyzed=0,prepared=0,eligible=0,entered=0,trends=0;
  ArrayList<L2Market.Data> candidates=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
  Map<String,Future<L2Market.Data>> requests=new LinkedHashMap<>();
  for(String name:WATCH)requests.put(name,readers.submit(()->L2Market.read(this,name,"engine_"+name,oiEnabled)));
  // All successes are evaluated before the common minute expires. Slow symbols are
  // isolated; no historical fill and no priority inversion among same-minute successes.
  long deadline=Math.min(minuteClose+L2Signal.M-1500,now+25000);
  Map<String,L2Market.Data> ready=new LinkedHashMap<>();Map<String,String> errors=new LinkedHashMap<>();
  while(!requests.isEmpty()&&!stopping&&sameEpoch(pref,epoch)){
   Iterator<Map.Entry<String,Future<L2Market.Data>>> it=requests.entrySet().iterator();
   while(it.hasNext()){Map.Entry<String,Future<L2Market.Data>> e=it.next();if(!e.getValue().isDone())continue;
    try{L2Market.Data d=e.getValue().get();if(d.minuteClose!=minuteClose)throw new IOException("공통 확정봉 시각 변경");ready.put(e.getKey(),d);}catch(Exception ex){Throwable cause=ex.getCause()==null?ex:ex.getCause();errors.put(e.getKey(),String.valueOf(cause.getMessage()));}it.remove();}
   if(requests.isEmpty()||System.currentTimeMillis()>=deadline)break;
   Thread.sleep(40);
  }
  for(Map.Entry<String,Future<L2Market.Data>> e:requests.entrySet()){e.getValue().cancel(true);errors.put(e.getKey(),"분석 지연 · 다음 최신봉 재검증");}
  completeScan=ready.size()==WATCH.length;lastCompleteScan=System.currentTimeMillis();
  if(!sameEpoch(pref,epoch)||stopping)return;
  SharedPreferences.Editor net=pref.edit().putLong("lastScanMs131",lastCompleteScan-now).putString("engineNetError",errors.isEmpty()?"":"일부 종목 조회 실패").putString("serviceError",errors.isEmpty()?"":errors.toString());
  if(completeScan)net.putLong("engineLastOk",lastCompleteScan);net.apply();
  for(String name:WATCH){
   if(stopping||!sameEpoch(pref,epoch)||!Upgrade122.state(pref).optBoolean("running"))return;
   try{
    L2Market.Data d=ready.get(name);if(d==null){synchronized(Upgrade122.class){if(!sameEpoch(pref,epoch))return;Upgrade122.blocked(pref,name,minuteClose,errors.getOrDefault(name,"").contains("분석 지연")?"분석 지연":"통신 조회 실패");}continue;}
    synchronized(Upgrade122.class){
     if(stopping||!sameEpoch(pref,epoch))return;JSONObject s=Upgrade122.state(pref);if(!s.optBoolean("running"))return;
     JSONArray ps=getArray(s,"positions");JSONObject st=getObject(getObject(s,"swingSignals"),name),pos=held(ps,name),c=d.snapshot(name);L2Signal.Decision a=d.decision;
     if(d.display.state==L2Signal.K1)prepared++;if(d.display.state==L2Signal.J1)trends++;
     if(pos!=null){pos.put("atrCurrent",a.atr);setTargets(s,pos);int dir=direction(pos);long last=Math.max(pos.optLong("lastExit4",pos.optLong("entryTime")),pos.optLong("entryTime"));boolean adverse=false;
      for(int i=0;i<d.f.time.length;i++)if(d.f.end(i)>last&&d.f.end(i)<=d.minute&&L2Signal.breakDir(d.f.c[i],d.f.hi10[i],d.f.lo10[i])==-dir)adverse=true;
      if(adverse){pos.put("pendingChannel",true);pos.put("exitAt",a.exitAt);}
      if(pos.optBoolean("pendingChannel")){if(L2Signal.F>0&&a.exitAt==d.minute&&a.exit==-dir&&d.minuteClose==System.currentTimeMillis()/L2Signal.M*L2Signal.M){updateMark(pos,d.price,d.minuteClose);close(s,ps,pos,d.price,d.minuteClose,"4h 역방향 10봉 채널 청산",false,pref);st.put("last1",d.minute);c.put("why","채널 청산 완료");pos=null;}else c.put("why","채널 청산 대기 · 최신 시장가");}
      if(pos!=null){pos.put("lastExit4",Math.max(last,a.exitAt));c.put("why",pos.optBoolean("pendingChannel")?"채널 청산 대기":"보유 · 원래 전략 청산 감시");}
     }
     if(a.dir!=0&&d.minute>st.optLong("last1",0)&&pos==null){
      candidates.add(d);names.add(name);
     }else if(d.minute>st.optLong("last1",0))st.put("last1",d.minute);
     if(pos==null&&a.dir==0)L2Diagnostics.blocks(pref,name,c);
     replaceSnapshot(s,c);persist(pref,s);analyzed++;
    }
   }catch(Exception e){pref.edit().putString("serviceError",name+": "+e.getMessage()).apply();}
  }
  // Same-time candidate priority uses the original 4h/1h ADX; stale fills are rejected.
  ArrayList<Integer> order=new ArrayList<>();for(int i=0;i<candidates.size();i++)order.add(i);
  order.sort((i,j)->{L2Market.Data x=candidates.get(i),y=candidates.get(j);double ax=x.decision.state==1?x.decision.adx:x.h.adx[x.h.at(x.minute)],ay=y.decision.state==1?y.decision.adx:y.h.adx[y.h.at(y.minute)];return Double.compare(ay,ax);});
  synchronized(Upgrade122.class){
   if(stopping||!sameEpoch(pref,epoch))return;JSONObject s=Upgrade122.state(pref);if(!s.optBoolean("running")||s.optBoolean("systemStopped"))return;JSONArray ps=getArray(s,"positions");
   for(int index:order){L2Market.Data d=candidates.get(index);String name=names.get(index);L2Signal.Decision a=d.decision;JSONObject st=getObject(getObject(s,"swingSignals"),name),c=d.snapshot(name);if(d.minute<=st.optLong("last1",0))continue;st.put("last1",d.minute);
    long t=System.currentTimeMillis();dayRisk(s,ps,t);double m=margin(s,ps);String strategy=a.state==2?"K1":"J1";String block=!mode(s).equals("AUTO")?"MANUAL 모드 · 자동진입 금지":entryBlock(pref,s,ps,name,a.dir,t,m);
    if(d.minuteClose!=t/L2Signal.M*L2Signal.M)block="확정봉 지연 · 소급 체결 금지";else if(block.isEmpty())block=cooldown(s,name,strategy,t);
    if(block.isEmpty()&&s.optBoolean("oiEnabled",false)&&!d.oiOK)block=Double.isFinite(d.recent)&&Double.isFinite(d.old)?"OI 증가율 부족":"OI 데이터 미수신";
    if(block.isEmpty()){eligible++;c.put("strategy",strategy);c.put("entrySlippage",.02);c.put("targetPrice",d.price);if(Double.isFinite(d.recent)&&Double.isFinite(d.old)){c.put("oiRecent",d.recent);c.put("oiOld",d.old);}
     c.put("fillProcessedAt",t);ps.put(newPosition(s,name,a.dir,SwingRisk.marketEntry(d.price,a.dir),d.price,m,d.minuteClose,t,a.atr,c,false,false));c.put("why",strategy+" · 1분 확정가 모의진입");L2Diagnostics.trace(s,name,d,"filled","",t);entered++;
    }else{Upgrade122.blocked(pref,name,d.minute,block);c.put("why",block);L2Diagnostics.trace(s,name,d,"blocked",block,t);}
    replaceSnapshot(s,c);
   }
   JSONObject failures=new JSONObject();for(Map.Entry<String,String> e:errors.entrySet())failures.put(e.getKey(),e.getValue());s.put("analysisErrors131",failures);s.put("scanMs131",System.currentTimeMillis()-now);s.put("diagAnalyzed",analyzed);s.put("diagTrend",trends);s.put("diagRsi",prepared);s.put("diagEligible",eligible);s.put("diagEntered",entered);s.put("diagTime",now);s.put("lastScan",now);
   if(analyzed==WATCH.length)pref.edit().putBoolean("networkSafetyPause",false).putLong("sbScanComplete",System.currentTimeMillis()).apply();if(analyzed==0)Upgrade122.blocked(pref,"NETWORK",now/60000,"통신 조회 실패");
   updateEquity(s,ps,System.currentTimeMillis(),true);persist(pref,s);pref.edit().putLong("serviceHeartbeat",System.currentTimeMillis()).commit();
  }
 }
 /** Funding reconciliation for open and already closed positions. Each published settlement is applied once. */
 void fundingTick()throws Exception{
  SharedPreferences pref=getSharedPreferences(PREF,0);if(!pref.getBoolean("l2_reset_done",false)||stopping)return;long epoch=pref.getLong("swing_epoch",0);
  JSONObject initial=Upgrade122.state(pref);JSONArray yes=getArray(initial,"positions"),closed=getArray(initial,"trades");long now=System.currentTimeMillis();
  for(String name:WATCH){long first=Long.MAX_VALUE;for(JSONArray arr:new JSONArray[]{yes,closed})for(int i=0;i<arr.length();i++){JSONObject p=arr.optJSONObject(i);if(p!=null&&name.equals(p.optString("n"))&&p.has("fundingThrough")&&!p.optBoolean("fundingReconciled")&&p.optLong("fundingThrough")<(arr==yes?now:p.optLong("time")))first=Math.min(first,p.optLong("fundingThrough"));}if(first==Long.MAX_VALUE)continue;
   JSONArray rates=new JSONArray(BinanceNetwork.get(this,"/fapi/v1/fundingRate?symbol="+name+"&startTime="+(first+1)+"&limit=1000","funding"));
   synchronized(Upgrade122.class){if(!sameEpoch(pref,epoch)||stopping)return;JSONObject s=Upgrade122.state(pref);JSONArray ps=getArray(s,"positions"),ts=getArray(s,"trades");
    for(int j=0;j<rates.length();j++){JSONObject r=rates.getJSONObject(j);long ft=r.getLong("fundingTime");double rate=r.getDouble("fundingRate"),mark=r.optDouble("markPrice");if(ft>now||!Double.isFinite(rate)||!SwingRisk.positive(mark))continue;
     for(JSONArray arr:new JSONArray[]{ps,ts})for(int i=0;i<arr.length();i++){JSONObject p=arr.optJSONObject(i);if(p==null||!name.equals(p.optString("n"))||!p.has("fundingThrough")||ft<=p.optLong("fundingThrough")||ft<=p.optLong("entryTime")||arr==ts&&ft>p.optLong("time"))continue;
      double qty=p.optDouble(arr==ps?"q":"qty"),amount=-direction(p)*qty*mark*rate;if(!Double.isFinite(amount))continue;
      p.put("funding",p.optDouble("funding",0)+amount);p.put("fundingThrough",ft);s.put("cash",s.optDouble("cash",100)+amount);s.put("fundingTotal",s.optDouble("fundingTotal",0)+amount);
      if(arr==ts){p.put("p",p.optDouble("p",0)+amount);p.put("roe",p.optDouble("p")/p.optDouble("margin",1));}
     }
    }
    if(rates.length()<1000)for(int i=0;i<ts.length();i++){JSONObject p=ts.optJSONObject(i);if(p!=null&&name.equals(p.optString("n"))&&now-p.optLong("time")>24*L2Signal.H)p.put("fundingReconciled",true);}
    // Closed records are recalculated after late funding; never count a second close.
    int wins=0;double gw=0,gl=0;for(int i=0;i<ts.length();i++){double v=ts.getJSONObject(i).optDouble("p",0);if(v>0){wins++;gw+=v;}else gl-=v;}
    s.put("wins",wins);s.put("grossWins",gw);s.put("grossLosses",gl);persist(pref,s);
   }
  }
  pref.edit().putString("fundingError","").apply();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
 @Override public void onTimeout(int startId,int fgsType){getSharedPreferences(PREF,0).edit().putString("serviceError","Android foreground service timeout").apply();stopSelf();}
 @Override public void onDestroy(){stopping=true;watchTimer.shutdownNow();SwingWatchdog.stopped(this);SwingAlerts.drain(this);timer.shutdownNow();riskTimer.shutdownNow();fundingTimer.shutdownNow();readers.shutdownNow();oiTimer.shutdownNow();uptimeTimer.shutdownNow();getSharedPreferences(PREF,0).edit().remove("v122_lastTick").apply();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}

