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
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 final ScheduledExecutorService riskTimer=Executors.newSingleThreadScheduledExecutor();
 volatile boolean stopping=false;
 @Override public void onCreate(){super.onCreate();
  NotificationChannel c=new NotificationChannel(CHANNEL,"Swing Blue 모의투자 자동운영",NotificationManager.IMPORTANCE_LOW);
  ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
  Notification.Builder b=new Notification.Builder(this,CHANNEL);
  b.setSmallIcon(com.scalper.pro.R.drawable.ic_swing_blue).setContentTitle("SWING BLUE V0.9").setContentText("EMA 교차 모의투자 감시 · 실제 주문 없음").setOngoing(true);
  Intent open=new Intent(this,MainActivity.class);PendingIntent tap=PendingIntent.getActivity(this,901,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(tap);
  startForeground(901,b.build());
  timer.scheduleWithFixedDelay(()->{synchronized(ENGINE_LOCK){if(!stopping)try{tick();}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("serviceError",e.toString()).apply();}}},0,15,TimeUnit.SECONDS);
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
  double exit=exact?target:SwingRisk.marketExit(target,lng?1:-1),net=(exit-entry)*qty*dir-(entry+exit)*qty*.0005;
  SwingRiskLedger.record(s,net);
  if(reason.contains("손절")){String name=p.optString("n"),side=p.optString("s");int count=pref.getInt("loss_"+name+"_"+side,0)+1;JSONObject gates=getObject(s,"pendingRiskPrefs");gates.put("loss_"+name+"_"+side,count);gates.put("ban_"+name+"_"+side,System.currentTimeMillis()+3600000L);
   int streak=s.optInt("lossStreak")+1;if(streak>=4){s.put("cooldownUntil",System.currentTimeMillis()+900000L);streak=0;}s.put("lossStreak",streak);
  }else{s.put("lossStreak",0);getObject(s,"pendingRiskPrefs").put("loss_"+p.optString("n")+"_"+p.optString("s"),0);}
  JSONObject t=new JSONObject();t.put("n",p.optString("n"));t.put("s",p.optString("s"));t.put("r",reason);t.put("p",net);t.put("roe",net/margin);t.put("e",entry);t.put("x",exit);t.put("time",time);t.put("entryTime",p.optLong("entryTime"));t.put("origin",p.optString("origin","AUTO"));t.put("entrySwitch",p.optBoolean("entrySwitch"));t.put("exitSwitch",reason.contains("스위칭"));t.put("target",target);t.put("slippage",exact?0:.02);t.put("entryIndicators",p.optJSONObject("entryIndicators"));t.put("exitMarkTime",exact?time:p.optLong("lastMarkTime",0));t.put("exitCrossAt",p.optLong("exitAt",0));
  JSONArray trades=getArray(s,"trades"),next=new JSONArray();next.put(t);for(int j=0;j<trades.length();j++)next.put(trades.get(j));s.put("trades",next);
  for(int j=0;j<ps.length();j++)if(ps.optJSONObject(j)==p){ps.remove(j);break;}
 }
 static void dayRisk(JSONObject s,JSONArray ps,long now)throws JSONException{
  long day=kstDay(now);
  if(s.optLong("dayStart",0)!=day){s.put("dayStart",day);s.put("dayStartEquity",equity(s,ps));s.put("blockedUntil",0);}
  if(s.optBoolean("dailyGuard",true)&&s.optDouble("dayStartEquity",100)>0&&equity(s,ps)<=s.optDouble("dayStartEquity")*.9)s.put("blockedUntil",day+86400000L);
  if(!s.optBoolean("dailyGuard",true))s.put("blockedUntil",0);
 }
 void timing(SharedPreferences pref,long now){
  if(pref.getLong("engineSessionStart",0)==0)pref.edit().putLong("engineSessionStart",now).apply();
  long last=pref.getLong("v122_lastTick",0),delta=last>0&&now-last<180000?now-last:0;
  boolean failed=!pref.getString("engineNetError","").isEmpty();
  SharedPreferences.Editor t=pref.edit().putLong("v122_lastTick",now).putLong("v122_active",pref.getLong("v122_active",0)+delta);
  if(failed){t.putLong("v122_outage",pref.getLong("v122_outage",0)+delta);long began=pref.getLong("v122_outageStart",0);if(began==0)t.putLong("v122_outageStart",now);else if(now-began>=900000&&!Upgrade122.enabled(pref,"bypass",false))t.putBoolean("networkSafetyPause",true).putLong("networkSafetyPauseTime",now);}
  else if(pref.getLong("v122_outageStart",0)>0){t.putLong("v122_lastOutage",Math.max(0,now-pref.getLong("v122_outageStart",now))).remove("v122_outageStart").putBoolean("networkSafetyPause",false);}
  t.putLong("serviceHeartbeat",now).putString("serviceError","").apply();
 }
 static boolean sameEpoch(SharedPreferences p,long e){return p.getLong("swing_epoch",0)==e;}
 static void persist(SharedPreferences p,JSONObject s)throws JSONException{
  SharedPreferences.Editor e=p.edit();JSONObject gates=s.optJSONObject("pendingRiskPrefs");
  if(gates!=null){Iterator<String> keys=gates.keys();while(keys.hasNext()){String key=keys.next();if(key.startsWith("ban_"))e.putLong(key,gates.optLong(key));else if(key.startsWith("loss_"))e.putInt(key,gates.optInt(key));}s.remove("pendingRiskPrefs");}
  if(!e.putString("state",s.toString()).commit())throw new JSONException("원장 저장 실패");
 }
 static int direction(JSONObject p){return p==null?0:"LONG".equals(p.optString("s"))?1:-1;}
 static boolean validSymbol(String n){return Arrays.asList(WATCH).contains(n);}
 static double margin(JSONObject s,JSONArray ps){
  double eq=equity(s,ps),used=0;for(int i=0;i<ps.length();i++)used+=ps.optJSONObject(i).optDouble("m");
  return Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,Math.min(eq*s.optDouble("totalMargin",.8),s.optDouble("cash",100))-used));
 }
 static String entryBlock(SharedPreferences pref,JSONObject s,JSONArray ps,String name,int dir,long now,double m){
  String side=dir>0?"LONG":"SHORT";
  if(!Upgrade122.entryAllowed(pref))return "신규진입 중지";
  if(pref.getBoolean("lock_"+name,false))return "개별 진입 중지";
  if(held(ps,name)!=null)return "동일 종목 보유";
  if(now<s.optLong("cooldownUntil",0))return "연속손절 휴식";
  if(now<s.optLong("blockedUntil",0))return "일간 손실 제한";
  if(ps.length()>=s.optInt("maxPositions",4))return "최대 종목 수";
  JSONObject gates=s.optJSONObject("pendingRiskPrefs");long ban=pref.getLong("ban_"+name+"_"+side,0);if(gates!=null)ban=Math.max(ban,gates.optLong("ban_"+name+"_"+side,0));if(now<ban)return "손절 후 재진입 제한";
  int same=0;for(int i=0;i<ps.length();i++)if(side.equals(ps.optJSONObject(i).optString("s")))same++;
  if(same>=s.optInt("maxSame",2))return "동일 방향 종목 한도";
  if(!Upgrade122.marksFresh(ps,now))return "보유 시세 갱신 대기";
  if(!Double.isFinite(m)||m<1)return "사용 가능 증거금 부족";
  return "";
 }
 static JSONObject newPosition(JSONObject s,String name,int dir,double entry,double target,double margin,long time,long markTime,double atr,JSONObject indicators,boolean manual,boolean switched)throws JSONException{
  int lev=Math.max(1,s.optInt("leverage",2));
  JSONObject p=new JSONObject();p.put("n",name);p.put("s",dir>0?"LONG":"SHORT");p.put("e",entry);p.put("q",margin*lev/entry);p.put("m",margin);
  p.put("entryTime",time);p.put("entryLeverage",lev);p.put("lastMarkTime",markTime);p.put("unrealized",(target-entry)*p.optDouble("q")*dir);
  p.put("origin",manual?"MANUAL":"AUTO");p.put("entrySwitch",switched);p.put("entryIndicators",indicators);
  p.put("high",entry);p.put("low",entry);p.put("peakRoe",0);p.put("trailArmed",false);p.put("atrEntry",Double.isFinite(atr)&&atr>0?atr:0);
  p.put("exitPeriod",99);p.put("lastExit5",time);p.put("exitAt",0);setTargets(s,p);return p;
 }
 static void setTargets(JSONObject s,JSONObject p)throws JSONException{
  int dir=direction(p);double entry=p.optDouble("e"),atr=p.optDouble("atrEntry",0),stop=0,take=0;int lev=Math.max(1,p.optInt("entryLeverage",2));
  if(s.optBoolean("emergencyStop",false))stop=entry*(1-dir*s.optDouble("stopRoe",.015)/lev);
  if(s.optBoolean("fixedSlEnabled",false)&&s.optDouble("fixedSlRoe",.015)>0){double z=entry*(1-dir*s.optDouble("fixedSlRoe",.015)/lev);stop=stop==0?z:dir>0?Math.max(stop,z):Math.min(stop,z);}
  if(s.optBoolean("fixedTpEnabled",false)&&s.optDouble("fixedTpRoe",.02)>0)take=entry*(1+dir*s.optDouble("fixedTpRoe",.02)/lev);
  if(atr>0&&s.optBoolean("atrSlEnabled",false)){double z=entry-dir*s.optDouble("atrSlMult",2)*atr;if(z>0)stop=stop==0?z:dir>0?Math.max(stop,z):Math.min(stop,z);}
  if(atr>0&&s.optBoolean("atrTpEnabled",false)){double z=entry+dir*s.optDouble("atrTpMult",4)*atr;if(z>0)take=take==0?z:dir>0?Math.min(take,z):Math.max(take,z);}
  p.put("stop",stop);p.put("take",take);p.put("trailArmed",s.optBoolean("trailingEnabled",false)&&p.optDouble("peakRoe")>=s.optDouble("trailingActivation",.04));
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
    double atr=0;
    if(dir!=0){
     // Keep the strategy/risk gates, but refresh held marks before testing freshness.
     JSONObject s=Upgrade122.state(pref);
     if(s.optBoolean("atrTpEnabled",false)||s.optBoolean("atrSlEnabled",false))atr=SwingMarket.read(app,name,"manual").atr;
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
      // Refresh with the same live quote batch; a stale holding cannot hide a risk or block indefinitely.
      for(int i=ps.length()-1;i>=0;i--){JSONObject p=ps.optJSONObject(i);if(p==null)continue;Quote q=quotes.get(p.optString("n"));if(q!=null&&SwingRisk.quoteFresh(q.time,t)&&q.time>=p.optLong("lastMarkTime",0)){
       updateMark(p,q.price,q.time);setTargets(s,p);
       if(s.optBoolean("running")&&!s.optBoolean("systemStopped")){String reason=riskReason(s,p,q.price);if(!reason.isEmpty()){close(s,ps,p,q.price,t,reason,false,pref);clearAfterManual(s,p.optString("n"),reason,t);}}
      }}
      dayRisk(s,ps,t);persist(pref,s);double m=margin(s,ps);String block=entryBlock(pref,s,ps,name,dir,t,m);
      if(!block.isEmpty())throw new IOException(block);
      double price=SwingRisk.marketEntry(quote.price,dir);JSONObject ind=new JSONObject();ind.put("targetPrice",quote.price);ind.put("entrySlippage",.02);
      ps.put(newPosition(s,name,dir,price,quote.price,m,t,quote.time,atr,ind,true,false));clearAfterManual(s,name,"수동 "+(dir>0?"LONG":"SHORT")+" 진입",t);result=name+" 수동 "+(dir>0?"LONG":"SHORT")+" 진입 완료";}
     dayRisk(s,ps,t);updateEquity(s,ps,t,true);persist(pref,s);
    }
   }catch(Exception e){result="수동 매매 실패 · "+e.getMessage();}
   pref.edit().putString("manualResult",result).putLong("manualResultTime",System.currentTimeMillis()).apply();
   final String msg=result;new Handler(Looper.getMainLooper()).post(()->cb.accept(msg));
  });
 }
 static String riskReason(JSONObject s,JSONObject p,double mark){
  int dir=direction(p);double entry=p.optDouble("e"),roe=dir*(mark-entry)/entry*Math.max(1,p.optInt("entryLeverage",2));
  return SwingRisk.reason(roe,p.optDouble("peakRoe",0),s.optBoolean("emergencyStop",false),s.optDouble("stopRoe",.015),
       s.optBoolean("fixedSlEnabled",false),s.optDouble("fixedSlRoe",.015),s.optBoolean("fixedTpEnabled",false),s.optDouble("fixedTpRoe",.02),
       s.optBoolean("trailingEnabled",false),s.optDouble("trailingActivation",.04),s.optDouble("trailingRoe",.02),dir,mark,entry,p.optDouble("atrEntry",0),
       s.optBoolean("atrSlEnabled",false),s.optDouble("atrSlMult",2),s.optBoolean("atrTpEnabled",false),s.optDouble("atrTpMult",4));
 }
 void riskTick()throws Exception{
  SharedPreferences pref=getSharedPreferences(PREF,0);JSONObject initial=Upgrade122.state(pref);
  if(!initial.optBoolean("running")||initial.optBoolean("systemStopped")||stopping)return;
  long epoch=pref.getLong("swing_epoch",0);
  JSONArray initialPositions=getArray(initial,"positions");
  if(initialPositions.length()==0){pref.edit().putString("riskError","").apply();return;}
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
     dayRisk(s,ps,t);updateEquity(s,ps,t,!reason.isEmpty());persist(pref,s);
     if(!reason.isEmpty()&&name.equals(pref.getString("v122_close","")))pref.edit().remove("v122_close").apply();
    }
   }catch(Exception e){if(errors.length()>0)errors.append(" · ");errors.append(name).append(": ").append(e.getMessage());}
  }
  pref.edit().putString("riskError",errors.toString()).putLong("riskLastScan",System.currentTimeMillis()).apply();
 }
 void tick()throws Exception{
  SharedPreferences pref=getSharedPreferences(PREF,0);JSONObject initial=Upgrade122.state(pref);
  if(!initial.optBoolean("running",false)||initial.optBoolean("systemStopped",false)){stopSelf();return;}
  final long epoch=pref.getLong("swing_epoch",0);long now=System.currentTimeMillis();timing(pref,now);
  // EMA analysis is independent of protective market-price polling.
  int analyzed=0,prepared=0,eligible=0,entered=0,trends=0;
  for(String name:WATCH){
   if(stopping||!Upgrade122.state(pref).optBoolean("running"))break;
   try{
    JSONObject previous=Upgrade122.state(pref);JSONObject oldSignal=getObject(getObject(previous,"swingSignals"),name);long recover=oldSignal.optLong("last5",0);
    JSONObject beforePos=held(getArray(previous,"positions"),name);if(beforePos!=null&&beforePos.optInt("exitPeriod",99)!=99){long entry=beforePos.optLong("entryTime",0);if(entry>0)recover=recover>0?Math.min(recover,entry):entry;}
    SwingMarket.Data d=SwingMarket.read(this,name,"engine",recover);long t=System.currentTimeMillis();
    synchronized(Upgrade122.class){
     if(stopping||!sameEpoch(pref,epoch))return;JSONObject s=Upgrade122.state(pref);if(!s.optBoolean("running"))return;
     JSONArray ps=getArray(s,"positions");JSONObject st=getObject(getObject(s,"swingSignals"),name),pos=held(ps,name),c=d.snapshot(name,pref);
     long latest5=d.barClose(d.n),last5=st.optLong("last5",latest5-SwingSignal.M5);int positionDir=direction(pos);
     int pending=st.optInt("entryDir",0);long pendingAt=st.optLong("entryAt",0);
     if(pos!=null&&pos.optInt("exitPeriod",99)!=99){long et=pos.optLong("entryTime",0);last5=Math.min(last5,et);pending=0;pendingAt=0;pos.put("exitPeriod",99);pos.put("exitAt",0);}
     long manualAt=st.optLong("manualAt",0);
     for(int i=1;i<=d.n;i++)if(d.barClose(i)>last5&&d.barClose(i)>manualAt&&(pos==null||d.barClose(i)>pos.optLong("entryTime",0))){
      int cross=d.entryCross(i);if(cross!=0){pending=SwingRisk.pendingForCross(cross,positionDir);pendingAt=pending==0?0:d.barClose(i);recordSignal(st,pending,pendingAt,pending==0?"기존 방향 재교차 · 반대 준비 해제":(pending>0?"골든크로스":"데드크로스"),d.barClose(i));}
     }
     st.put("last5",Math.max(last5,latest5));st.put("entryDir",pending);st.put("entryAt",pendingAt);
     boolean newMinute=d.minute>st.optLong("last1",0);
     boolean nowFresh=SwingSignal.latest(d.minute,t,SwingSignal.M1)&&SwingSignal.latest(d.times[d.n],t,SwingSignal.M5)&&SwingSignal.latest(d.minute,System.currentTimeMillis(),SwingSignal.M1);
     if(newMinute&&nowFresh)st.put("last1",d.minute);
     boolean hit=SwingSignal.hit(d.low,d.high,d.price,d.emaRef(),SwingMarket.limit(pref,name),true);
     boolean qualified=nowFresh&&newMinute&&SwingSignal.afterCross(d.minute,pendingAt)&&hit;
     boolean exitReady=positionDir!=0&&pending==-positionDir;
     if(pos!=null){pos.put("exitPeriod",99);pos.put("lastExit5",latest5);pos.put("exitAt",exitReady?pendingAt:0);
      if(pos.optDouble("atrEntry",0)<=0&&d.atr>0){pos.put("atrEntry",d.atr);pos.put("atrReferenceTime",latest5);}setTargets(s,pos);}
     c.put("entryAt",pendingAt);c.put("exitAt",exitReady?pendingAt:0);c.put("signal",pending==1?"LONG":pending==-1?"SHORT":"관망");c.put("marketOk",pending!=0&&hit);
     if(pending!=0)prepared++;if(!"중립".equals(c.optString("regime")))trends++;
     c.put("why",pos!=null?(exitReady?"청산·반대 진입 준비 · EMA20 이격 대기":"보유 · 반대 교차 대기"):pending!=0?"EMA20 이격률 대기":"새 EMA20/99 교차 대기");
     boolean switched=false;
     if(exitReady&&qualified){
      // Close first; all risk gates are rechecked with freed margin before reversing.
      // The close remains valid even when new entry is blocked.
      close(s,ps,pos,d.price,d.minuteClose,"EMA20/99 반대교차 · 이격률",true,pref);pos=null;dayRisk(s,ps,t);switched=true;c.put("exitAt",0);c.put("why","반대 교차 모의청산");
     }
     if(pos==null&&pending!=0){
      dayRisk(s,ps,t);double m=margin(s,ps);String block=entryBlock(pref,s,ps,name,pending,t,m);
      if(qualified&&!block.isEmpty()){Upgrade122.blocked(pref,name,d.minute,block);c.put("why",(switched?"청산 완료 · ":"")+block);}
      else if(!block.isEmpty())c.put("why",block);
      if(qualified&&block.isEmpty()&&Upgrade122.entryAllowed(pref)){
       eligible++;
       ps.put(newPosition(s,name,pending,d.price,d.price,m,d.minuteClose,d.minuteClose,d.atr,new JSONObject(c.toString()),false,switched));
       if(switched){JSONArray trades=getArray(s,"trades");JSONObject trade=trades.optJSONObject(0);if(trade!=null&&name.equals(trade.optString("n"))&&trade.optLong("time")==d.minuteClose){trade.put("r","EMA20/99 스위칭 청산");trade.put("exitSwitch",true);}}
       recordSignal(st,0,0,switched?"스위칭 완료":"자동 진입 완료",d.minuteClose);c.put("signal","관망");c.put("entryAt",0);c.put("marketOk",false);c.put("why",switched?"동일 확정가 스위칭 완료":"1분 확정가 모의진입");entered++;
      }
     }
     c.put("signalChangeWhy",st.optString("signalChangeWhy",""));c.put("signalChangeTime",st.optLong("signalChangeTime",0));replaceSnapshot(s,c);persist(pref,s);analyzed++;
    }
   }catch(Exception e){pref.edit().putString("serviceError",name+": "+e.getMessage()).apply();if(!pref.getString("engineNetError","").isEmpty())break;}
  }
  if(analyzed>0&&pref.getString("engineNetError","").isEmpty())pref.edit().putBoolean("networkSafetyPause",false).apply();
  if(analyzed==0)Upgrade122.blocked(pref,"NETWORK",now/60000,"통신 조회 실패");
  synchronized(Upgrade122.class){
   if(!sameEpoch(pref,epoch))return;JSONObject s=Upgrade122.state(pref);JSONArray ps=getArray(s,"positions");
   s.put("diagAnalyzed",analyzed);s.put("diagTrend",trends);s.put("diagRsi",prepared);s.put("diagEligible",eligible);s.put("diagEntered",entered);s.put("diagTime",now);s.put("lastScan",now);
   long reset=s.optLong("lastEngineReset",0);if(reset==0||now-reset>=21600000L){s.put("lastEngineReset",now);s.put("engineResetCount",s.optInt("engineResetCount",0)+1);}
   updateEquity(s,ps,System.currentTimeMillis(),true);persist(pref,s);pref.edit().putLong("serviceHeartbeat",System.currentTimeMillis()).commit();
  }
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
 @Override public void onTimeout(int startId,int fgsType){getSharedPreferences(PREF,0).edit().putString("serviceError","Android dataSync foreground service time limit reached").apply();stopSelf();}
 @Override public void onDestroy(){stopping=true;timer.shutdownNow();riskTimer.shutdownNow();getSharedPreferences(PREF,0).edit().remove("v122_lastTick").apply();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
