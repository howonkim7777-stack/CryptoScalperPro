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
 String reasons(String side,JSONArray k5,JSONArray k15,double[] x,double[] t,double[] e20,double[] e50,double[] t20,double[] t50,long now,SharedPreferences p)throws Exception{
  if(!fresh(k5,now,300000L)||!fresh(k15,now,900000L))return "데이터 최신성";
  boolean lng="LONG".equals(side);if(!lng&&!"SHORT".equals(side))return "MACD 교차/EMA 배열";
  int n=x.length-1,nt=t.length-1;double[] di=dmi(k15);ArrayList<String> r=new ArrayList<>();
  if(Upgrade122.enabled(p,"adx",true)&&di[2]<Upgrade122.num(p,"adxMin",20))r.add("ADX 강도");
  if(Upgrade122.enabled(p,"adxRise",false)&&di[2]<di[3])r.add("ADX 상승");
  if(Upgrade122.enabled(p,"di",true)&&(Math.abs(di[0]-di[1])<Upgrade122.num(p,"diMin",5)||(lng?di[0]<=di[1]:di[1]<=di[0])))r.add("DI 방향/차이");
  boolean slope=lng?(e20[n]>e20[n-1]&&e50[n]>e50[n-1]&&t20[nt]>t20[nt-1]&&t50[nt]>t50[nt-1]):(e20[n]<e20[n-1]&&e50[n]<e50[n-1]&&t20[nt]<t20[nt-1]&&t50[nt]<t50[nt-1]);
  if(Upgrade122.enabled(p,"slope",true)&&!slope)r.add("EMA 기울기");
  double av=atr(k5);if(Upgrade122.enabled(p,"gap",true)&&(av<=0||Math.abs(x[n]-ema(x,99)[n])>Upgrade122.num(p,"gapMax",3.5)*av))r.add("EMA99 이격");
  double v=rsi14(t);if(Upgrade122.enabled(p,"rsi",true)&&(!Double.isFinite(v)||(lng?(v<45||v>68):(v<32||v>55))))r.add("RSI 범위");
  return String.join(" · ",r);
 }
 double ticker(String name)throws Exception{double x=new JSONObject(get("/fapi/v1/ticker/price?symbol="+name)).getDouble("price");if(!Double.isFinite(x)||x<=0)throw new IOException("bad ticker");return x;}
 long kstDay(long now){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));c.setTimeInMillis(now);c.set(Calendar.HOUR_OF_DAY,9);c.set(Calendar.MINUTE,0);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);if(c.getTimeInMillis()>now)c.add(Calendar.DATE,-1);return c.getTimeInMillis();}
 double equity(JSONObject s,JSONArray positions){double eq=s.optDouble("cash",100);for(int i=0;i<positions.length();i++){JSONObject p=positions.optJSONObject(i);if(p!=null)eq+=p.optDouble("unrealized",0);}return eq;}
 void tick()throws Exception{
 android.content.SharedPreferences pref=getSharedPreferences(PREF,0);
 JSONObject s=new JSONObject(pref.getString("state","{}"));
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
 int lev=Math.max(1,s.optInt("leverage",2));
 boolean fixedTp=s.optBoolean("fixedTpEnabled",false),fixedSl=s.optBoolean("fixedSlEnabled",false);
 double fixedTpRoe=Math.max(.001,Math.min(.10,s.optDouble("fixedTpRoe",.02))),fixedSlRoe=Math.max(.001,Math.min(.05,s.optDouble("fixedSlRoe",.015)));
 boolean emaExit=s.optBoolean("emaExitEnabled",false);
 double stopRoe=s.optDouble("stopRoe",.015),act=s.optDouble("trailingActivation",.04),give=s.optDouble("trailingRoe",.02);
 boolean trailing=s.optBoolean("trailingEnabled",true),atrOn=s.optBoolean("atrEnabled",false);
 double cash=s.optDouble("cash",100),grossWins=s.optDouble("grossWins",0),grossLosses=s.optDouble("grossLosses",0);
 int closed=s.optInt("closed"),wins=s.optInt("wins"),lossStreak=s.optInt("lossStreak");
 long cooldown=s.optLong("cooldownUntil",0);
 JSONArray remaining=new JSONArray();
 // Live ticker risk checks and provisional 5m MACD on last confirmed 1m close.
 for(int i=0;i<ps.length();i++){
 JSONObject p=ps.getJSONObject(i);String name=p.getString("n");double mark;
 try{mark=ticker(name);}catch(Exception e){remaining.put(p);continue;}
 boolean isLong="LONG".equals(p.optString("s"));double dir=isLong?1:-1,entry=p.getDouble("e"),qty=p.getDouble("q"),margin=p.getDouble("m");
 int entryLev=Math.max(1,p.optInt("entryLeverage",lev));
 double roe=dir*(mark-entry)/entry*entryLev,peak=Math.max(p.optDouble("peakRoe",0),roe);
 boolean armed=p.optBoolean("trailArmed",false)||(trailing&&peak>=act);
 p.put("peakRoe",peak);p.put("trailArmed",armed);p.put("high",Math.max(p.optDouble("high",entry),mark));p.put("low",Math.min(p.optDouble("low",entry),mark));p.put("lastMarkTime",System.currentTimeMillis());p.put("unrealized",(mark-entry)*qty*dir);
 String reason=null;
 if(roe<=-stopRoe)reason="비상손절";
 else if(fixedSl&&roe<=-fixedSlRoe)reason="고정 ROE 손절";
 else if(fixedTp&&roe>=fixedTpRoe)reason="고정 ROE 익절";
 else if(trailing&&armed&&roe<=peak-give)reason="수익보호 트레일링";
 else if(atrOn&&p.optDouble("take",0)>0&&(isLong?mark>=p.optDouble("take"):mark<=p.optDouble("take")))reason="ATR 익절";
 if(reason==null&&name.equals(pref.getString("v122_close",""))){reason="수동청산";pref.edit().remove("v122_close").apply();}
 if(reason==null&&emaExit)try{
 JSONArray bars=candles(name,"5m",35);if(!fresh(bars,System.currentTimeMillis(),300000))throw new IOException("오래된 5분봉");double[] xx=closes(bars),e7=ema(xx,7),e20=ema(xx,20);int z=xx.length-1;
 if(z>=1&&(isLong?(e7[z-1]>=e20[z-1]&&e7[z]<e20[z]):(e7[z-1]<=e20[z-1]&&e7[z]>e20[z])))reason="EMA7/20 반대 교차";
 }catch(Exception ignored){}
 if(reason==null)try{
 JSONArray m1=candles(name,"1m",3);if(!fresh(m1,System.currentTimeMillis(),60000))throw new IOException("오래된 1분봉");int li=m1.length()-2;long bar=m1.getJSONArray(li).getLong(0);
 if(bar>p.optLong("lastExitBar",0)){
 JSONArray m5=candles(name,"5m",130);if(!fresh(m5,System.currentTimeMillis(),300000))throw new IOException("오래된 5분봉");double[] x=closes(m5);x=Arrays.copyOf(x,x.length+1);x[x.length-1]=m1.getJSONArray(li).getDouble(4);
 double[] d=dif(x),sig=ema(d,9);int n=x.length-1;
 double oldD=p.optDouble("prevExitDif",Double.NaN),oldS=p.optDouble("prevExitDea",Double.NaN);
 boolean opposite=isLong?(Double.isFinite(oldD)&&oldD>=oldS&&d[n]<sig[n]):(Double.isFinite(oldD)&&oldD<=oldS&&d[n]>sig[n]);
 boolean zero=isLong?(Double.isFinite(oldD)&&oldD>=0&&d[n]<0):(Double.isFinite(oldD)&&oldD<=0&&d[n]>0);
 if((opposite&&(isLong?d[n]<0:d[n]>0))||zero)reason=opposite?"MACD 반대 교차":"MACD 0선 이탈";
 p.put("lastExitBar",bar);p.put("prevExitDif",d[n]);p.put("prevExitDea",sig[n]);
 }
 }catch(Exception ignored){}
 if(reason==null){remaining.put(p);continue;}
 double exit=mark*(isLong?.9998:1.0002),net=(exit-entry)*qty*dir-(entry+exit)*qty*.0005;
 cash+=net;closed++;if(net>0){wins++;grossWins+=net;}else grossLosses+=-net;
 if(reason.contains("손절")){int count=pref.getInt("loss_"+name+"_"+p.optString("s"),0)+1;long delay=Math.max(3600000L,count==1?300000L:count==2?900000L:1800000L);pref.edit().putInt("loss_"+name+"_"+p.optString("s"),count).putLong("ban_"+name+"_"+p.optString("s"),now+delay).commit();lossStreak++;if(lossStreak>=4){cooldown=now+900000;lossStreak=0;}}else{lossStreak=0;pref.edit().putInt("loss_"+name+"_"+p.optString("s"),0).commit();}
 JSONObject t=new JSONObject();t.put("n",name);t.put("s",p.optString("s"));t.put("r",reason);t.put("p",net);t.put("roe",net/margin);t.put("e",entry);t.put("x",exit);t.put("time",now);t.put("entryTime",p.optLong("entryTime"));t.put("origin",p.optString("origin","AUTO"));t.put("target",mark);t.put("slippage",.02);t.put("entryIndicators",p.optJSONObject("entryIndicators"));t.put("exitMarkTime",p.optLong("lastMarkTime",0));
 JSONArray next=new JSONArray();next.put(t);for(int j=0;j<trades.length();j++)next.put(trades.get(j));trades=next;
 }
 ps=remaining;
 s.put("cash",cash);s.put("closed",closed);s.put("wins",wins);s.put("grossWins",grossWins);s.put("grossLosses",grossLosses);s.put("lossStreak",lossStreak);s.put("cooldownUntil",cooldown);
 long day=kstDay(now);if(s.optLong("dayStart",0)!=day){s.put("dayStart",day);s.put("dayStartEquity",equity(s,ps));s.put("blockedUntil",0);}
 if(s.optDouble("dayStartEquity",100)>0&&equity(s,ps)<=s.optDouble("dayStartEquity")*.9)s.put("blockedUntil",day+86400000L);
 long reset=s.optLong("lastEngineReset",0);if(reset==0||now-reset>=21600000L){s.put("lastEngineReset",now);s.put("engineResetCount",s.optInt("engineResetCount",0)+1);}
 if(now-lastScan>=60000){
 lastScan=now;
 JSONArray snapshot=new JSONArray();int analyzed=0,signals=0,eligible=0,entered=0,trends=0;
 for(String name:WATCH){
 try{
 JSONArray k5=candles(name,"5m",130),k15=candles(name,"15m",130);
 double[] x=closes(k5),t=closes(k15);int n=x.length-1,nt=t.length-1;if(n<70||nt<50)continue;
 double[] e20=ema(x,20),e50=ema(x,50),t20=ema(t,20),t50=ema(t,50),d=dif(x),sig=ema(d,9);
 boolean up=e20[n]>e50[n]&&t20[nt]>t50[nt],down=e20[n]<e50[n]&&t20[nt]<t50[nt];
 boolean gold=d[n-1]<=sig[n-1]&&d[n]>sig[n],dead=d[n-1]>=sig[n-1]&&d[n]<sig[n];
 String side=up&&gold?"LONG":down&&dead?"SHORT":"관망";
 String reasons=reasons(side,k5,k15,x,t,e20,e50,t20,t50,System.currentTimeMillis(),pref);boolean marketOk=reasons.isEmpty();if(up||down)trends++;if(!"관망".equals(side))signals++;
 long bar=k5.getJSONArray(n).getLong(0);
 JSONObject c=new JSONObject();c.put("name",name);c.put("price",x[n]);c.put("change",100*(x[n]/x[n-1]-1));c.put("rsi",rsi14(x));
 c.put("slope30",e20[n]-e50[n]);c.put("slope60",t20[nt]-t50[nt]);
 c.put("e5_20",100*(e20[n]-e20[n-1])/e20[n-1]);c.put("e5_50",100*(e50[n]-e50[n-1])/e50[n-1]);
 c.put("e15_20",100*(t20[nt]-t20[nt-1])/t20[nt-1]);c.put("e15_50",100*(t50[nt]-t50[nt-1])/t50[nt-1]);
 double[] ma99=ema(x,99),e7=ema(x,7),t7=ema(t,7),t99=ema(t,99);
 c.put("ema7_5",e7[n]);c.put("ema99_5",ma99[n]);c.put("ema7_15",t7[nt]);c.put("ema99_15",t99[nt]);c.put("ma99Gap",100*(x[n]-ma99[n])/ma99[n]);
 double[] di=dmi(k15);c.put("diPlus",di[0]);c.put("diMinus",di[1]);c.put("adx",di[2]);c.put("adxPrev",di[3]);c.put("marketOk",marketOk);
 c.put("dif",d[n]);c.put("dea",sig[n]);c.put("macdHist",d[n]-sig[n]);c.put("signal",side);c.put("updated",now);
 c.put("longScore",(up?2:0)+(gold?2:0));c.put("shortScore",(down?2:0)+(dead?2:0));
 double atr5=atr(k5);c.put("atr5",atr5);c.put("bar5",bar);c.put("bar15",k15.getJSONArray(nt).getLong(0));c.put("gapATR",Math.abs(x[n]-ma99[n])/Math.max(1e-12,atr5));c.put("rsi15",rsi14(t));c.put("why",marketOk?"필터 통과":reasons);
 try{JSONArray vol=k5;int v=vol.length()-2;double sum=0;for(int z=v-20;z<v;z++)sum+=vol.getJSONArray(z).getDouble(5);double current=vol.getJSONArray(v).getDouble(5);c.put("volume",current);c.put("volumeRatio",sum>0?current/(sum/20):0);}catch(Exception ignored){c.put("volumeRatio",-1);}
 snapshot.put(c);analyzed++;
 if(!marketOk){Upgrade122.blocked(pref,name,bar,reasons);continue;}
 String block=pref.getBoolean("lock_"+name,false)?"종목 LOCK":!Upgrade122.entryAllowed(pref)?"자동진입 중지":now<cooldown?"연속손절 휴식":now<s.optLong("blockedUntil",0)?"일간 손실 제한":ps.length()>=s.optInt("maxPositions",4)?"최대 종목 수":"";
 if(!block.isEmpty()){Upgrade122.blocked(pref,name,bar,block);continue;}
 boolean duplicate=false;double used=0;for(int j=0;j<ps.length();j++){JSONObject p=ps.getJSONObject(j);used+=p.optDouble("m");if(name.equals(p.optString("n")))duplicate=true;}
 if(duplicate||now<pref.getLong("ban_"+name+"_"+side,0)||bar<=pref.getLong("lastSignal_"+name+"_"+side,-1)){Upgrade122.blocked(pref,name,bar,duplicate?"동일 종목 보유":now<pref.getLong("ban_"+name+"_"+side,0)?"손절 후 재진입 제한":"동일 봉 중복");continue;}
 double eq=equity(s,ps),margin=Upgrade122.directionalMargin(pref,ps,side,eq,Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,eq*s.optDouble("totalMargin",.8)-used)));
 block=Upgrade122.risk(pref,ps,side,eq,margin);
 if(!block.isEmpty()||margin<1||cash<=0||!Upgrade122.marksFresh(ps,System.currentTimeMillis())){Upgrade122.blocked(pref,name,bar,!block.isEmpty()?block:margin<1||cash<=0?"증거금 부족":"보유 시세 최신성");continue;}
 if(!fresh(k5,System.currentTimeMillis(),300000)||!Upgrade122.entryAllowed(pref))continue;eligible++;
 double mark=ticker(name),entry=mark*("LONG".equals(side)?1.0002:.9998),qty=margin*lev/entry,dir="LONG".equals(side)?1:-1;
 if(!Upgrade122.entryAllowed(pref))throw new IOException("진입 중지");
 JSONObject p=new JSONObject();p.put("n",name);p.put("s",side);p.put("e",entry);p.put("q",qty);p.put("m",margin);p.put("entryTime",System.currentTimeMillis());p.put("lastMarkTime",System.currentTimeMillis());p.put("unrealized",(mark-entry)*qty*dir);p.put("origin","AUTO");p.put("entryIndicators",c);p.put("entryLeverage",lev);p.put("high",entry);p.put("low",entry);p.put("peakRoe",0);p.put("trailArmed",false);p.put("stop",entry*(1-dir*stopRoe/lev));p.put("take",0);
 if(atrOn){double av=atr(k5);if(av>0){p.put("stop",dir>0?Math.max(p.getDouble("stop"),entry-s.optDouble("atrMult",2)*av):Math.min(p.getDouble("stop"),entry+s.optDouble("atrMult",2)*av));p.put("take",entry+dir*s.optDouble("atrMult",2)*2*av);}}
 ps.put(p);entered++;pref.edit().putLong("lastSignal_"+name+"_"+side,bar).commit();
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
 JSONArray a5=candles(name,"5m",130),a15=candles(name,"15m",130);
 double[] x=closes(a5),t=closes(a15),a=ema(x,20),b=ema(x,50),c=ema(t,20),d=ema(t,50);
 int i=x.length-1,j=t.length-1;boolean wantLong="LONG".equals(side),wantShort="SHORT".equals(side);
 if(!wantLong&&!wantShort)throw new IOException("방향 오류");
 boolean match=wantLong?(a[i]>a[i-1]&&b[i]>b[i-1]&&c[j]>c[j-1]&&d[j]>d[j-1]):(a[i]<a[i-1]&&b[i]<b[i-1]&&c[j]<c[j-1]&&d[j]<d[j-1]);
 if(Upgrade122.enabled(pref,"slope",true)&&!match)throw new IOException("EMA 4개 기울기 불일치");
 String why=reasons(side,a5,a15,x,t,a,b,c,d,System.currentTimeMillis(),pref);if(!why.isEmpty())throw new IOException(why);
 if(now<pref.getLong("ban_"+name+"_"+side,0))throw new IOException("손절 후 재진입 제한");
 int sameDirection=0;for(int z=0;z<ps.length();z++)if(side.equals(ps.getJSONObject(z).optString("s")))sameDirection++;
 
 double used=0;for(int k=0;k<ps.length();k++)used+=ps.getJSONObject(k).optDouble("m");
 double eq=equity(s,ps),margin=Upgrade122.directionalMargin(pref,ps,side,eq,Math.min(eq*s.optDouble("perMargin",.2),Math.max(0,eq*s.optDouble("totalMargin",.8)-used)));String risk=Upgrade122.risk(pref,ps,side,eq,margin);if(!risk.isEmpty())throw new IOException(risk);if(margin<1||cash<=0||!Upgrade122.marksFresh(ps,System.currentTimeMillis()))throw new IOException("증거금 또는 최신 시세 부족");
 double mark=ticker(name),dir=wantLong?1:-1,entry=mark*(wantLong?1.0002:.9998),qty=margin*lev/entry;
 if(!Upgrade122.entryAllowed(pref))throw new IOException("진입 중지");
 JSONObject p=new JSONObject();p.put("n",name);p.put("s",side);p.put("e",entry);p.put("q",qty);p.put("m",margin);p.put("entryTime",System.currentTimeMillis());p.put("lastMarkTime",System.currentTimeMillis());p.put("unrealized",(mark-entry)*qty*dir);p.put("origin","MANUAL");JSONObject entryIndicators=new JSONObject();double[] mdi=dmi(a15);entryIndicators.put("diPlus",mdi[0]);entryIndicators.put("diMinus",mdi[1]);entryIndicators.put("adx",mdi[2]);entryIndicators.put("rsi15",rsi14(t));entryIndicators.put("ema99Gap",100*(x[i]-ema(x,99)[i])/ema(x,99)[i]);p.put("entryIndicators",entryIndicators);p.put("entryLeverage",lev);p.put("high",entry);p.put("low",entry);p.put("peakRoe",0);p.put("trailArmed",false);p.put("stop",entry*(1-dir*stopRoe/lev));p.put("take",0);
 if(atrOn){double av=atr(a5);if(av>0){p.put("stop",dir>0?Math.max(p.getDouble("stop"),entry-s.optDouble("atrMult",2)*av):Math.min(p.getDouble("stop"),entry+s.optDouble("atrMult",2)*av));p.put("take",entry+dir*s.optDouble("atrMult",2)*2*av);}}
 ps.put(p);pref.edit().putString("manualResult","MANUAL "+side+" "+name+" 진입 완료").putLong("manualResultTime",System.currentTimeMillis()).commit();
 }catch(Exception e){pref.edit().putString("manualResult","수동진입 거부: "+e.getMessage()).putLong("manualResultTime",System.currentTimeMillis()).commit();}
 }
 double currentEq=equity(s,ps),peakEq=Math.max(s.optDouble("highWater",100),currentEq);
 s.put("highWater",peakEq);s.put("maxDrawdown",Math.max(s.optDouble("maxDrawdown",0),peakEq>0?(peakEq-currentEq)/peakEq:0));
 java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));cal.setTimeInMillis(now);if(cal.get(java.util.Calendar.HOUR_OF_DAY)<9)cal.add(java.util.Calendar.DAY_OF_MONTH,-1);
 cal.set(java.util.Calendar.HOUR_OF_DAY,9);cal.set(java.util.Calendar.MINUTE,0);cal.set(java.util.Calendar.SECOND,0);cal.set(java.util.Calendar.MILLISECOND,0);
 long session=cal.getTimeInMillis();if(s.optLong("dayStart",0)!=session){s.put("dayStart",session);s.put("dayStartEquity",currentEq);}
 JSONArray curve=s.optJSONArray("equityCurve");if(curve==null)curve=new JSONArray();curve.put(currentEq);if(curve.length()>300){JSONArray trimmed=new JSONArray();for(int k=curve.length()-300;k<curve.length();k++)trimmed.put(curve.optDouble(k));curve=trimmed;}s.put("equityCurve",curve);
 s.put("positions",ps);s.put("trades",trades);Upgrade122.asset(s,ps,System.currentTimeMillis(),kstDay(System.currentTimeMillis()),currentEq);
 synchronized(Upgrade122.class){JSONObject latest=Upgrade122.state(pref);for(String key:new String[]{"running","autoOperate","systemStopped","allowEntries","leverage","maxPositions","perMargin","totalMargin","stopRoe","trailingEnabled","trailingActivation","trailingRoe","atrEnabled","atrMult","fixedTpEnabled","fixedSlEnabled","fixedTpRoe","fixedSlRoe","emaExitEnabled"})if(latest.has(key))s.put(key,latest.get(key));
 pref.edit().putString("state",s.toString()).putLong("serviceHeartbeat",System.currentTimeMillis()).commit();}
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
 @Override public void onTimeout(int startId,int fgsType){getSharedPreferences(PREF,0).edit().putString("serviceError","Android dataSync foreground service time limit reached").apply();stopSelf();}
 @Override public void onDestroy(){timer.shutdownNow();getSharedPreferences(PREF,0).edit().remove("v122_lastTick").apply();super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
