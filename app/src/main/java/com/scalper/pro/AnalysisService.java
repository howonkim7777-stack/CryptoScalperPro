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
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 volatile boolean stopping=false;
 @Override public void onCreate(){super.onCreate();
  NotificationChannel c=new NotificationChannel(CHANNEL,"Swing Blue 모의투자 자동운영",NotificationManager.IMPORTANCE_LOW);
  ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
  Notification.Builder b=new Notification.Builder(this,CHANNEL);
  b.setSmallIcon(com.scalper.pro.R.drawable.ic_swing_blue).setContentTitle("SWING BLUE V0.9").setContentText("EMA 교차 모의투자 감시 · 실제 주문 없음").setOngoing(true);
  Intent open=new Intent(this,MainActivity.class);PendingIntent tap=PendingIntent.getActivity(this,901,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(tap);
  startForeground(901,b.build());
  timer.scheduleWithFixedDelay(()->{synchronized(ENGINE_LOCK){if(!stopping)try{tick();}catch(Exception e){getSharedPreferences(PREF,0).edit().putString("serviceError",e.toString()).apply();}}},0,15,TimeUnit.SECONDS);
 }
 double ticker(String name)throws Exception{double x=new JSONObject(BinanceNetwork.get(this,"/fapi/v1/ticker/price?symbol="+name,"engine")).getDouble("price");if(!Double.isFinite(x)||x<=0)throw new IOException("bad ticker");return x;}
 long kstDay(long now){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));c.setTimeInMillis(now);c.set(Calendar.HOUR_OF_DAY,9);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);if(c.getTimeInMillis()>now)c.add(Calendar.DATE,-1);return c.getTimeInMillis();}
 double equity(JSONObject s,JSONArray positions){double eq=s.optDouble("cash",100);for(int i=0;i<positions.length();i++){JSONObject p=positions.optJSONObject(i);if(p!=null)eq+=p.optDouble("unrealized",0);}return eq;}
 JSONObject getObject(JSONObject parent,String key)throws JSONException{JSONObject o=parent.optJSONObject(key);if(o==null){o=new JSONObject();parent.put(key,o);}return o;}
 JSONArray getArray(JSONObject parent,String key)throws JSONException{JSONArray a=parent.optJSONArray(key);if(a==null){a=new JSONArray();parent.put(key,a);}return a;}
 JSONObject held(JSONArray positions,String symbol){for(int i=0;i<positions.length();i++){JSONObject x=positions.optJSONObject(i);if(x!=null&&symbol.equals(x.optString("n")))return x;}return null;}
 void updateMark(JSONObject p,double mark,long now)throws JSONException{
  boolean lng="LONG".equals(p.optString("s"));double entry=p.getDouble("e"),qty=p.getDouble("q"),dir=lng?1:-1;
  double roe=dir*(mark-entry)/entry*Math.max(1,p.optInt("entryLeverage",2));
  p.put("peakRoe",Math.max(p.optDouble("peakRoe",0),roe));
  p.put("high",Math.max(p.optDouble("high",entry),mark));p.put("low",Math.min(p.optDouble("low",entry),mark));
  p.put("lastMarkTime",now);p.put("unrealized",(mark-entry)*qty*dir);
 }
 void close(JSONObject s,JSONArray ps,JSONObject p,double target,long time,String reason,boolean exact,SharedPreferences pref)throws JSONException{
  boolean lng="LONG".equals(p.optString("s"));double dir=lng?1:-1,entry=p.getDouble("e"),qty=p.getDouble("q"),margin=p.getDouble("m");
  double exit=exact?target:target*(lng?.9998:1.0002),net=(exit-entry)*qty*dir-(entry+exit)*qty*.0005;
  s.put("cash",s.optDouble("cash",100)+net);s.put("closed",s.optInt("closed")+1);
  if(net>0){s.put("wins",s.optInt("wins")+1);s.put("grossWins",s.optDouble("grossWins")+net);}else s.put("grossLosses",s.optDouble("grossLosses")+(-net));
  if(reason.contains("손절")){String name=p.optString("n"),side=p.optString("s");int count=pref.getInt("loss_"+name+"_"+side,0)+1;pref.edit().putInt("loss_"+name+"_"+side,count).putLong("ban_"+name+"_"+side,System.currentTimeMillis()+3600000L).commit();
   int streak=s.optInt("lossStreak")+1;if(streak>=4){s.put("cooldownUntil",System.currentTimeMillis()+900000L);streak=0;}s.put("lossStreak",streak);
  }else{s.put("lossStreak",0);pref.edit().putInt("loss_"+p.optString("n")+"_"+p.optString("s"),0).apply();}
  JSONObject t=new JSONObject();t.put("n",p.optString("n"));t.put("s",p.optString("s"));t.put("r",reason);t.put("p",net);t.put("roe",net/margin);t.put("e",entry);t.put("x",exit);t.put("time",time);t.put("entryTime",p.optLong("entryTime"));t.put("origin",p.optString("origin","AUTO"));t.put("target",target);t.put("slippage",exact?0:.02);t.put("entryIndicators",p.optJSONObject("entryIndicators"));t.put("exitMarkTime",p.optLong("lastMarkTime",0));t.put("exitCrossAt",p.optLong("exitAt",0));
  JSONArray trades=getArray(s,"trades"),next=new JSONArray();next.put(t);for(int j=0;j<trades.length();j++)next.put(trades.get(j));s.put("trades",next);
  for(int j=0;j<ps.length();j++)if(ps.optJSONObject(j)==p){ps.remove(j);break;}
 }
 void dayRisk(JSONObject s,JSONArray ps,long now)throws JSONException{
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
 void tick()throws Exception{
  SharedPreferences pref=getSharedPreferences(PREF,0);
  JSONObject s=Upgrade122.state(pref);
  if(!s.optBoolean("running",false)||s.optBoolean("systemStopped",false)){stopSelf();return;}
  final long epoch=pref.getLong("swing_epoch",0);
  long now=System.currentTimeMillis();timing(pref,now);
  JSONArray ps=getArray(s,"positions");
  JSONObject signals=getObject(s,"swingSignals");
  JSONArray old=s.optJSONArray("marketSnapshot"),snapshot=new JSONArray();
  int analyzed=0,prepared=0,eligible=0,entered=0,trends=0;
  // #122 live mark updates remain independent of strategy exits; manual/optional stop use live prices.
  for(int i=ps.length()-1;i>=0&&!stopping;i--){
   JSONObject p=ps.getJSONObject(i);String name=p.getString("n");
   try{double mark=ticker(name);long markTime=System.currentTimeMillis();updateMark(p,mark,markTime);
    double dir="LONG".equals(p.optString("s"))?1:-1;
    double roe=dir*(mark-p.getDouble("e"))/p.getDouble("e")*p.optInt("entryLeverage",2);
    String reason=null;
    if(s.optBoolean("emergencyStop",false)&&roe<=-s.optDouble("stopRoe",.015))reason="비상손절";
    if(name.equals(pref.getString("v122_close",""))){reason="수동청산";pref.edit().remove("v122_close").apply();}
    if(reason!=null){close(s,ps,p,mark,markTime,reason,false,pref);getObject(signals,name).put("entryDir",0);}
   }catch(Exception e){pref.edit().putString("serviceError",name+": "+e.getMessage()).apply();}
  }
  dayRisk(s,ps,now);
  for(String name:WATCH){
   if(stopping||!Upgrade122.state(pref).optBoolean("running"))break;
   try{
    SwingMarket.Data d=SwingMarket.read(this,name,"engine");long t=System.currentTimeMillis();
    JSONObject st=getObject(signals,name),pos=held(ps,name),c=d.snapshot(name,pref);
    int positionDir=pos==null?0:"LONG".equals(pos.optString("s"))?1:-1;
    long latest5=d.barClose(d.n),last5=st.optLong("last5",latest5-SwingSignal.M5);
    int pending=st.optInt("entryDir",0);long pendingAt=st.optLong("entryAt",0);
    // Never create a fresh entry from an older missed cross after a long outage.
    if(latest5-last5>SwingSignal.M5){pending=0;pendingAt=0;last5=latest5-SwingSignal.M5;}
    for(int i=1;i<=d.n;i++)if(d.barClose(i)>last5){
     int cross=d.entryCross(i);
     if(cross!=0){pending=cross==positionDir?0:cross;pendingAt=cross==positionDir?0:d.barClose(i);}
    }
    st.put("last5",latest5);st.put("entryDir",pending);st.put("entryAt",pendingAt);
    long oldMinute=st.optLong("last1",0);boolean newMinute=d.minute>oldMinute;
    if(newMinute)st.put("last1",d.minute);
    boolean hit=SwingSignal.hit(d.low,d.high,d.price,d.emaRef(),SwingMarket.limit(pref,name),SwingMarket.touch(pref));
    boolean nowFresh=SwingSignal.latest(d.minute,t,SwingSignal.M1)&&SwingSignal.latest(d.times[d.n],t,SwingSignal.M5);
    boolean exited=false;
    if(pos!=null){
     int exitPeriod=pos.optInt("exitPeriod",SwingMarket.exitPeriod(pref));
     long exitAt=pos.optLong("exitAt",0),lastExit=pos.optLong("lastExit5",pos.optLong("entryTime",0));
     // Recover any opposite cross since entry after disconnection, but never fill an old minute.
     for(int i=1;i<=d.n;i++)if(d.barClose(i)>lastExit&&d.exitCross(i,exitPeriod)==-positionDir&&exitAt==0)exitAt=d.barClose(i);
     pos.put("lastExit5",Math.max(lastExit,latest5));pos.put("exitAt",exitAt);
     if(exitAt>0&&newMinute&&nowFresh&&SwingSignal.afterCross(d.minute,exitAt)&&hit){
      close(s,ps,pos,d.price,d.minuteClose,"EMA20/"+exitPeriod+" 반대교차 · 이격률",true,pref);
      c.put("why","반대 교차 모의청산");exited=true;pos=null;dayRisk(s,ps,t);
     }else if(exitAt>0)c.put("why","청산 준비 · EMA20 이격 대기");
     else c.put("why","보유 · 반대 교차 대기");
     c.put("exitAt",exitAt);
    }
    c.put("entryAt",pendingAt);c.put("signal",pending==1?"LONG":pending==-1?"SHORT":"관망");c.put("marketOk",pending!=0&&hit);
    if(pending!=0)prepared++;if(!"중립".equals(c.optString("regime")))trends++;
    if(pos==null&&!exited){
     if(pending!=0){
      String side=pending==1?"LONG":"SHORT";
      boolean qualified=nowFresh&&newMinute&&SwingSignal.afterCross(d.minute,pendingAt)&&hit;
      String block=!Upgrade122.entryAllowed(pref)?"신규진입 중지":pref.getBoolean("lock_"+name,false)?"개별 진입 중지":t<s.optLong("cooldownUntil",0)?"연속손절 휴식":t<s.optLong("blockedUntil",0)?"일간 손실 제한":ps.length()>=s.optInt("maxPositions",4)?"최대 종목 수":t<pref.getLong("ban_"+name+"_"+side,0)?"손절 후 재진입 제한":"";
      double eq=equity(s,ps),used=0;int same=0;for(int j=0;j<ps.length();j++){JSONObject pp=ps.getJSONObject(j);used+=pp.optDouble("m");if(side.equals(pp.optString("s")))same++;}
      double margin=Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,Math.min(eq*s.optDouble("totalMargin",.8),s.optDouble("cash",100))-used));
      if(block.isEmpty()&&same>=s.optInt("maxSame",2))block="동일 방향 종목 한도";
      if(block.isEmpty()&&(margin<1||!Upgrade122.marksFresh(ps,t)))block="증거금 또는 보유 시세 최신성";
      if(qualified&&!block.isEmpty())Upgrade122.blocked(pref,name,d.minute,block);
      c.put("why",!block.isEmpty()?block:qualified?"조건 충족":"EMA20 이격률 대기");
      if(qualified&&block.isEmpty()&&!stopping&&Upgrade122.entryAllowed(pref)&&SwingSignal.latest(d.minute,System.currentTimeMillis(),SwingSignal.M1)){
       eligible++;int lev=Math.max(1,s.optInt("leverage",2));double entry=d.price;
       JSONObject p=new JSONObject();p.put("n",name);p.put("s",side);p.put("e",entry);p.put("q",margin*lev/entry);p.put("m",margin);
       p.put("entryTime",d.minuteClose);p.put("entryLeverage",lev);p.put("lastMarkTime",t);p.put("unrealized",0);p.put("origin","AUTO");
       p.put("entryIndicators",new JSONObject(c.toString()));p.put("high",entry);p.put("low",entry);p.put("peakRoe",0);p.put("trailArmed",false);
       p.put("stop",s.optBoolean("emergencyStop",false)?entry*(1-pending*s.optDouble("stopRoe",.015)/lev):0);p.put("take",0);
       p.put("exitPeriod",SwingMarket.exitPeriod(pref));p.put("lastExit5",d.minuteClose);p.put("exitAt",0);
       ps.put(p);st.put("entryDir",0);st.put("entryAt",0);c.put("signal","관망");c.put("entryAt",0);c.put("why","1분 확정가 모의진입");entered++;
      }
     }
    }
    snapshot.put(c);analyzed++;
   }catch(Exception e){pref.edit().putString("serviceError",name+": "+e.getMessage()).apply();if(!pref.getString("engineNetError","").isEmpty())break;}
  }
  if(analyzed>0&&pref.getString("engineNetError","").isEmpty())pref.edit().putBoolean("networkSafetyPause",false).apply();
  if(analyzed==0)Upgrade122.blocked(pref,"NETWORK",now/60000,"통신 조회 실패");
  if(old!=null){HashSet<String> present=new HashSet<>();for(int z=0;z<snapshot.length();z++)present.add(snapshot.getJSONObject(z).optString("name"));for(int z=0;z<old.length();z++){JSONObject x=old.optJSONObject(z);if(x!=null&&!present.contains(x.optString("name")))snapshot.put(x);}}
  s.put("marketSnapshot",snapshot);s.put("diagAnalyzed",analyzed);s.put("diagTrend",trends);s.put("diagRsi",prepared);s.put("diagEligible",eligible);s.put("diagEntered",entered);s.put("diagTime",now);s.put("lastScan",now);
  long reset=s.optLong("lastEngineReset",0);if(reset==0||now-reset>=21600000L){s.put("lastEngineReset",now);s.put("engineResetCount",s.optInt("engineResetCount",0)+1);}
  double currentEq=equity(s,ps),peakEq=Math.max(s.optDouble("highWater",100),currentEq);s.put("highWater",peakEq);s.put("maxDrawdown",Math.max(s.optDouble("maxDrawdown",0),peakEq>0?(peakEq-currentEq)/peakEq:0));
  JSONArray curve=getArray(s,"equityCurve");curve.put(currentEq);if(curve.length()>300){JSONArray trimmed=new JSONArray();for(int k=curve.length()-300;k<curve.length();k++)trimmed.put(curve.optDouble(k));s.put("equityCurve",trimmed);}
  Upgrade122.asset(s,ps,System.currentTimeMillis(),kstDay(System.currentTimeMillis()),currentEq);
  synchronized(Upgrade122.class){if(pref.getLong("swing_epoch",0)!=epoch)return;
   JSONObject latest=Upgrade122.state(pref);for(String key:new String[]{"running","autoOperate","systemStopped","allowEntries","leverage","maxPositions","maxSame","perMargin","totalMargin","stopRoe","emergencyStop","dailyGuard"})if(latest.has(key))s.put(key,latest.get(key));
   pref.edit().putString("state",s.toString()).putLong("serviceHeartbeat",System.currentTimeMillis()).commit();
  }
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
 @Override public void onTimeout(int startId,int fgsType){getSharedPreferences(PREF,0).edit().putString("serviceError","Android dataSync foreground service time limit reached").apply();stopSelf();}
 @Override public void onDestroy(){stopping=true;timer.shutdownNow();getSharedPreferences(PREF,0).edit().remove("v122_lastTick").apply();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
