package com.scalper.pro;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

/** V0.8 RED. Simulated trades only; never sends exchange orders. */
public class MainActivity extends Activity {
 static final int BG=0xff0b1322, PANEL=0xff19283d, FG=0xffedf3fc, GREEN=0xff37d0a3, RED=0xfff16a82, DIM=0xff9daec6, GOLD=0xffffc45a;
 final Handler handler=new Handler(Looper.getMainLooper()); final ExecutorService worker=Executors.newSingleThreadExecutor();
 final ArrayList<Coin> market=new ArrayList<>();final HashMap<String,Coin> cache=new HashMap<>();final ArrayList<Position> held=new ArrayList<>();final ArrayList<Trade> trades=new ArrayList<>();final ArrayList<Double> equityCurve=new ArrayList<>();
 LinearLayout root,content,nav;String page="홈",symbol="BTCUSDT",overlay="EMA",message="대기",chartInterval="5m",indicator1="VOL",indicator2="MACD";boolean crossMode=true,filterRsi=false,filter15m=true,antiChase=true,filterVolume=true,trendMode=true,trendPullback=true,trendBreakout=true;int crossWindow=12;double crossVolume=1.2;boolean running=false,allowEntries=true,rsiExitEnabled=false,autoOperate=false,systemStopped=false,scanning=false,atrEnabled=false,trailingEnabled=false;long lastCrossPoll=0,lastScan=0,lastCandleScan=-1,lastEngineReset=0,cooldownUntil=0,blockedUntil=0,lastEntryMinute=-1;int leverage=2,maxPositions=4,lossStreak=0;int rsiLong=23,rsiShort=75,rsiExitLong=75,rsiExitShort=25;double perMargin=.20,totalMargin=.80,takeRoe=.02,stopRoe=.015,atrMult=2.0,trailingRoe=.008,cash=100,dayStartEquity=100,initialEquity=100;long dayStart=0;int diagTrend=0,diagRsi=0,diagEligible=0,diagEntered=0,diagAnalyzed=0;long diagTime=0;int closed=0,wins=0;double grossWins=0,grossLosses=0,maxDrawdown=0,highWater=100;boolean destroyed=false,chartLoading=false;volatile boolean foreground=true;static final String[] WATCH={"BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT","BNBUSDT","DOGEUSDT","ADAUSDT","LINKUSDT","AVAXUSDT","LTCUSDT","TRXUSDT","XLMUSDT"};long rankingHour=-1;final ArrayList<Coin> ranked=new ArrayList<>();
 static class Coin {String name,signal="관망",why="대기";double price,change,volume,rsi,ma30,ma60,slope30,slope60,atr,volumeRatio,macdHist,macdDelta;double[] close,open,high,low,rsis,volumes;long updated;int longScore,shortScore;String longChecks="",shortChecks="",blockReason="";long emaCrossTime=0;String crossStatus="",longFilterDetail="",shortFilterDetail="",strategyType="";}
 static class Position {String name,side;double entry,qty,margin,stop,take,high,low;long time,lastMarkTime;Position(String n,String s,double e,double q,double m){name=n;side=s;entry=e;qty=q;margin=m;high=e;low=e;time=System.currentTimeMillis();}}
 static class Trade {String name,side,reason;double pnl,roe,entry,exit,target,slippage;long time,entryTime;Trade(String n,String s,String r,double p,double rr,double en,double ex){name=n;side=s;reason=r;pnl=p;roe=rr;entry=en;exit=ex;time=System.currentTimeMillis();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);load();createChannel();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7);render();handler.post(loop);}
 final Runnable loop=new Runnable(){public void run(){if(destroyed)return;if(running&&!scanning&&(lastScan==0||System.currentTimeMillis()-lastScan>=60000L)){scanning=true;worker.execute(()->{try{scan();}catch(Exception e){message="네트워크: "+e.getMessage();}finally{lastScan=System.currentTimeMillis();scanning=false;handler.post(()->{if(!destroyed)render();});}});}handler.postDelayed(this,2000);}};
 String get(String path)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL("https://fapi.binance.com"+path).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setRequestProperty("User-Agent","ScalperPaperV071");try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);}return b.toString("UTF-8");}finally{c.disconnect();}}
 JSONArray candles(String s,String interval,int limit)throws Exception{return new JSONArray(get("/fapi/v1/klines?symbol="+s+"&interval="+interval+"&limit="+limit));}
 double[] closes(JSONArray a,boolean excludeLast)throws Exception{int n=a.length()-(excludeLast?1:0);double[] v=new double[n];for(int i=0;i<n;i++)v[i]=a.getJSONArray(i).getDouble(4);return v;}
 static double sma(double[] v,int end,int len){if(end<len-1)return Double.NaN;double x=0;for(int i=end-len+1;i<=end;i++)x+=v[i];return x/len;}
 static double[] rsi(double[] a){double[] r=new double[a.length];Arrays.fill(r,50);if(a.length<15)return r;double g=0,l=0;for(int i=1;i<=14;i++){double d=a[i]-a[i-1];g+=Math.max(0,d);l+=Math.max(0,-d);}g/=14;l/=14;for(int i=14;i<a.length;i++){if(i>14){double d=a[i]-a[i-1];g=(13*g+Math.max(0,d))/14;l=(13*l+Math.max(0,-d))/14;}r[i]=l==0?(g==0?50:100):100-100/(1+g/l);}return r;}
 static double[] ema(double[] a,int len){double[] r=new double[a.length];if(a.length==0)return r;r[0]=a[0];double k=2.0/(len+1);for(int i=1;i<a.length;i++)r[i]=r[i-1]+k*(a[i]-r[i-1]);return r;}
 void analyze(Coin c)throws Exception{
 JSONArray k5=candles(c.name,"5m",110),k15=candles(c.name,"15m",65);
 int n=k5.length()-1;if(n<60)throw new IOException("5m 확정봉 부족");
 double[] close=closes(k5,true),e20=ema(close,20),e50=ema(close,50),e12=ema(close,12),e26=ema(close,26);
 double[] macd=new double[n];for(int i=0;i<n;i++)macd[i]=e12[i]-e26[i];
 double[] signal=ema(macd,9),trend=closes(k15,true),t20=ema(trend,20),t50=ema(trend,50);
 double volume=0;for(int i=n-21;i<n-1;i++)volume+=k5.getJSONArray(i).getDouble(5);volume/=20;
 double ratio=volume>0?k5.getJSONArray(n-1).getDouble(5)/volume:0;
 c.close=close;c.price=close[n-1];c.change=100*(close[n-1]/close[n-2]-1);c.volumeRatio=ratio;c.macdHist=macd[n-1]-signal[n-1];c.macdDelta=c.macdHist-(macd[n-2]-signal[n-2]);c.rsi=rsi(close)[n-1];c.ma30=e20[n-1];c.ma60=e50[n-1];c.slope30=e20[n-1]-e50[n-1];c.slope60=t20[t20.length-1]-t50[t50.length-1];
 boolean up=c.slope30>0&&c.slope60>0,down=c.slope30<0&&c.slope60<0;
 boolean bull=macd[n-1]>signal[n-1]&&macd[n-1]-signal[n-1]>macd[n-2]-signal[n-2];
 boolean bear=macd[n-1]<signal[n-1]&&macd[n-1]-signal[n-1]<macd[n-2]-signal[n-2];
 boolean lv=c.rsi>=45&&c.rsi<=70,sv=c.rsi>=30&&c.rsi<=55,vol=ratio>=1.5;
 c.longScore=(up?1:0)+(bull?1:0)+(vol?1:0)+(lv?1:0);
 c.shortScore=(down?1:0)+(bear?1:0)+(vol?1:0)+(sv?1:0);
 c.longChecks="EMA "+(up?"✓":"×")+" · MACD "+(bull?"✓":"×")+" · 거래량 "+(vol?"✓":"×")+" · RSI "+(lv?"✓":"×");
 c.shortChecks="EMA "+(down?"✓":"×")+" · MACD "+(bear?"✓":"×")+" · 거래량 "+(vol?"✓":"×")+" · RSI "+(sv?"✓":"×");
 if(up&&bull&&vol&&lv)c.signal="LONG";
 else if(down&&bear&&vol&&sv)c.signal="SHORT";
 else c.signal=c.longScore>=3&&c.longScore>c.shortScore?"LONG 후보":c.shortScore>=3&&c.shortScore>c.longScore?"SHORT 후보":"조건 불일치";
 c.why="EMA "+(up?"상승":down?"하락":"불일치")+" · MACD "+(bull?"상승":bear?"하락":"중립")+" · 거래량 "+fmt(ratio)+"배 · RSI "+fmt(c.rsi);
 c.updated=System.currentTimeMillis();
 }
 // V0.82: EMA cross must precede MACD cross; only confirmed 5m bars are used.
 void crossAnalyze(Coin c)throws Exception{
  JSONArray k5=candles(c.name,"5m",130),k15=candles(c.name,"15m",65);
  int n=k5.length()-1;if(n<65)throw new IOException("5m bars missing");
  double[] x=closes(k5,true),e20=ema(x,20),e50=ema(x,50),a=ema(x,12),b=ema(x,26);
  double[] macd=new double[n];for(int i=0;i<n;i++)macd[i]=a[i]-b[i];
  double[] sig=ema(macd,9),t=closes(k15,true),t20=ema(t,20),t50=ema(t,50);
  double avg=0;for(int i=n-21;i<n-1;i++)avg+=k5.getJSONArray(i).getDouble(5);avg/=20;
  double ratio=avg>0?k5.getJSONArray(n-1).getDouble(5)/avg:0;
  double rr=rsi(x)[n-1],atr=0;for(int i=n-14;i<n;i++){JSONArray z=k5.getJSONArray(i);atr+=z.getDouble(2)-z.getDouble(3);}atr/=14;
  c.price=x[n-1];c.change=100*(x[n-1]/x[n-2]-1);c.rsi=rr;c.volumeRatio=ratio;c.atr=atr;c.ma30=e20[n-1];c.ma60=e50[n-1];c.slope30=e20[n-1]-e50[n-1];c.slope60=t20[t20.length-1]-t50[t50.length-1];c.macdHist=macd[n-1]-sig[n-1];c.macdDelta=c.macdHist-(macd[n-2]-sig[n-2]);
  int lastCross=-1,side=0;
  for(int i=1;i<n;i++){if(e20[i-1]<=e50[i-1]&&e20[i]>e50[i]){lastCross=i;side=1;}else if(e20[i-1]>=e50[i-1]&&e20[i]<e50[i]){lastCross=i;side=-1;}}
  c.signal="조건 불일치";
  int age=lastCross<0?999:n-1-lastCross;
  boolean active=age<=crossWindow;
  boolean mUp=macd[n-2]<=sig[n-2]&&macd[n-1]>sig[n-1];
  boolean mDown=macd[n-2]>=sig[n-2]&&macd[n-1]<sig[n-1];
  boolean trendOk=!filter15m||(side>0?c.slope60>0:c.slope60<0);
  boolean rsiOk=!filterRsi||(side>0?rr>=45&&rr<=70:rr>=30&&rr<=55);
  boolean volOk=!filterVolume||ratio>=crossVolume;
  // Avoid chasing a candle far from EMA20 or at an extended local extreme.
  double dist=atr>0?Math.abs(x[n-1]-e20[n-1])/atr:999;
  boolean chaseOk=!antiChase||dist<=1.5;
  boolean crossAfter=lastCross>=0&&lastCross<n-1;
  boolean macdOk=side>0?mUp:mDown;
  c.crossStatus="EMA "+(side>0?"골든":side<0?"데드":"없음")+" · 경과 "+age+"봉 / "+crossWindow+"봉 · MACD "+(macdOk?"교차":"대기")+" · 이격 "+String.format(Locale.US,"%.2f",dist)+" ATR";
  c.longFilterDetail="15분 EMA "+(!filter15m?"OFF · 제외":c.slope60>0?"✓ 상승 일치":"× 하락 불일치")+"  |  RSI "+String.format(Locale.US,"%.1f",rr)+" "+(!filterRsi?"OFF · 제외":rr>=45&&rr<=70?"✓ (45~70)":"× (45~70)")+"  |  추격 "+String.format(Locale.US,"%.2f",dist)+" ATR "+(!antiChase?"OFF · 제외":chaseOk?"✓ (≤1.50)":"× (>1.50)");
  c.shortFilterDetail="15분 EMA "+(!filter15m?"OFF · 제외":c.slope60<0?"✓ 하락 일치":"× 상승 불일치")+"  |  RSI "+String.format(Locale.US,"%.1f",rr)+" "+(!filterRsi?"OFF · 제외":rr>=30&&rr<=55?"✓ (30~55)":"× (30~55)")+"  |  추격 "+String.format(Locale.US,"%.2f",dist)+" ATR "+(!antiChase?"OFF · 제외":chaseOk?"✓ (≤1.50)":"× (>1.50)");
  c.longChecks="EMA "+(side==1&&active?"✓":"×")+" · MACD "+(side==1&&mUp?"✓":"×")+" · 거래량 "+(volOk?"✓":"×")+" · 필터 "+(trendOk&&rsiOk&&chaseOk?"✓":"×");
  c.shortChecks="EMA "+(side==-1&&active?"✓":"×")+" · MACD "+(side==-1&&mDown?"✓":"×")+" · 거래량 "+(volOk?"✓":"×")+" · 필터 "+(trendOk&&rsiOk&&chaseOk?"✓":"×");
  c.longScore=(side==1&&active?1:0)+(side==1&&mUp?1:0)+(volOk?1:0)+(trendOk&&rsiOk&&chaseOk?1:0);
  c.shortScore=(side==-1&&active?1:0)+(side==-1&&mDown?1:0)+(volOk?1:0)+(trendOk&&rsiOk&&chaseOk?1:0);
  if(active&&crossAfter&&macdOk&&volOk&&trendOk&&rsiOk&&chaseOk)c.signal=side>0?"LONG":"SHORT";
  else if(active)c.signal=side>0?"LONG 대기":"SHORT 대기";
  c.why=c.crossStatus+" · 거래량 "+fmt(ratio)+"배"+(!filterVolume?" (필터 OFF)":volOk?" (통과)":" (미충족)")+(chaseOk?"":" · 추격 차단");
  // V0.83: confirmed 5m continuation, without requiring a fresh MACD cross.
  if(trendMode && !"LONG".equals(c.signal) && !"SHORT".equals(c.signal) && n>=25){
    boolean bull=e20[n-1]>e50[n-1]&&macd[n-1]>sig[n-1]&&c.macdDelta>0;
    boolean bear=e20[n-1]<e50[n-1]&&macd[n-1]<sig[n-1]&&c.macdDelta<0;
    boolean longTrend=!filter15m||c.slope60>0,shortTrend=!filter15m||c.slope60<0;
    boolean longRsi=!filterRsi||(rr>=50&&rr<=80),shortRsi=!filterRsi||(rr>=20&&rr<=50);
    boolean longPull=trendPullback&&x[n-2]<=e20[n-2]+.35*atr&&x[n-1]>e20[n-1]&&x[n-1]>x[n-2];
    boolean shortPull=trendPullback&&x[n-2]>=e20[n-2]-.35*atr&&x[n-1]<e20[n-1]&&x[n-1]<x[n-2];
    double prevHigh=-Double.MAX_VALUE,prevLow=Double.MAX_VALUE;
    for(int z=n-11;z<n-1;z++){JSONArray bar=k5.getJSONArray(z);prevHigh=Math.max(prevHigh,bar.getDouble(2));prevLow=Math.min(prevLow,bar.getDouble(3));}
    boolean longBreak=trendBreakout&&x[n-1]>prevHigh&&x[n-2]<=prevHigh;
    boolean shortBreak=trendBreakout&&x[n-1]<prevLow&&x[n-2]>=prevLow;
    boolean longChase=!antiChase||dist<=(longBreak?2.0:1.5);
    boolean shortChase=!antiChase||dist<=(shortBreak?2.0:1.5);
    if(bull&&longTrend&&longRsi&&volOk&&longChase&&(longPull||longBreak)){
      c.signal="LONG";c.strategyType=longBreak?"추세돌파":"추세눌림목";
    }else if(bear&&shortTrend&&shortRsi&&volOk&&shortChase&&(shortPull||shortBreak)){
      c.signal="SHORT";c.strategyType=shortBreak?"추세돌파":"추세반등";
    }
    if(c.strategyType.length()>0)c.crossStatus="V0.83 "+c.strategyType+" · 5분/15분 추세 + MACD 강화 · 이격 "+String.format(Locale.US,"%.2f",dist)+" ATR";
  }
  if(c.strategyType.length()==0&&("LONG".equals(c.signal)||"SHORT".equals(c.signal)))c.strategyType="EMA→MACD 교차";
  c.updated=System.currentTimeMillis();
 }
 void scan()throws Exception{
 ArrayList<Coin> analyzed=new ArrayList<>();int failures=0;
 for(String name:WATCH){if(!foreground)return;Coin c=new Coin();c.name=name;
  try{if(crossMode)crossAnalyze(c);else analyze(c);analyzed.add(c);cache.put(name,c);}catch(Exception e){failures++;message="분석 "+analyzed.size()+"/12 · "+name+" 오류 "+e.getMessage();}
 }
 if(!foreground)return;
 market.clear();market.addAll(analyzed);refreshDay();updateHeld();if(lastEngineReset==0)lastEngineReset=System.currentTimeMillis();if(System.currentTimeMillis()-lastEngineReset>=21600000L){cache.clear();for(Coin c:analyzed)cache.put(c.name,c);lastEngineReset=System.currentTimeMillis();message="6시간 분석 엔진 캐시 재초기화";}
 int trend=0,signalCount=0,eligibleCount=0,enteredCount=0;
 boolean entryOpen=running&&!systemStopped&&allowEntries&&System.currentTimeMillis()>=cooldownUntil&&System.currentTimeMillis()>=blockedUntil;
 long candle=(System.currentTimeMillis()-15000L)/300000L-1;
 for(Coin c:analyzed){
  if(c.slope30*c.slope60>0)trend++;
  if("LONG".equals(c.signal)||"SHORT".equals(c.signal)){signalCount++;boolean duplicate=false;
   for(Position p:held)if(p.name.equals(c.name))duplicate=true;
   if(System.currentTimeMillis()<getSharedPreferences("v071",0).getLong("ban_"+c.name+"_"+c.signal,0))duplicate=true;
   if(entryOpen&&!duplicate&&held.size()<maxPositions&&candle>getSharedPreferences("v071",0).getLong("lastSignal_"+c.name+"_"+c.signal,-1)){
    eligibleCount++;int before=held.size();enter(c);if(held.size()>before){enteredCount++;getSharedPreferences("v071",0).edit().putLong("lastSignal_"+c.name+"_"+c.signal,candle).apply();}
   }
  }
 }
 diagTrend=trend;diagRsi=signalCount;diagEligible=eligibleCount;diagEntered=enteredCount;diagAnalyzed=analyzed.size();diagTime=System.currentTimeMillis();
 message="주요 12종목 분석 "+analyzed.size()+"/12 · 실패 "+failures;
 save();
 }
 long kstDayStart(long now){java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));cal.setTimeInMillis(now);cal.set(java.util.Calendar.HOUR_OF_DAY,9);cal.set(java.util.Calendar.MINUTE,0);cal.set(java.util.Calendar.SECOND,0);cal.set(java.util.Calendar.MILLISECOND,0);if(cal.getTimeInMillis()>now)cal.add(java.util.Calendar.DATE,-1);return cal.getTimeInMillis();}
 double usedMargin(){double sum=0;for(Position p:held)sum+=p.margin;return sum;}
 void refreshDay(){long start=kstDayStart(System.currentTimeMillis());if(dayStart!=start){dayStart=start;dayStartEquity=equity();blockedUntil=0;}if(dayStartEquity>0&&equity()<=dayStartEquity*.90)blockedUntil=start+86400000L;}
 void enter(Coin c){if(System.currentTimeMillis()<getSharedPreferences("v071",0).getLong("ban_"+c.name+"_"+c.signal,0))return;if(held.size()>=maxPositions)return;for(Position p:held)if(p.name.equals(c.name))return;long minute=System.currentTimeMillis()/60000;if(lastEntryMinute==minute)return;double eq=equity();double m=Math.min(eq*perMargin,Math.max(0,eq*totalMargin-usedMargin()));if(m<1||cash<=0)return;
 // Simulation: market-price proxy plus adverse slippage and taker fees.
 double livePrice=c.price;try{JSONObject ticker=new JSONObject(get("/fapi/v1/ticker/price?symbol="+c.name));livePrice=ticker.getDouble("price");if(!Double.isFinite(livePrice)||livePrice<=0)throw new IOException("bad ticker");}catch(Exception e){message="실시간 체결가 조회 실패 · 진입 보류 "+c.name;return;}
 double entry=livePrice*("LONG".equals(c.signal)?1.0002:.9998),qty=m*leverage/entry;Position p=new Position(c.name,c.signal,entry,qty,m);double dir="LONG".equals(p.side)?1:-1;
 p.take=entry*(1+dir*takeRoe/leverage);p.stop=entry*(1-dir*stopRoe/leverage);
 if(atrEnabled&&c.atr>0){double atrStop=entry-dir*atrMult*c.atr,atrTake=entry+dir*atrMult*c.atr;if(dir>0){p.stop=Math.max(p.stop,atrStop);p.take=Math.min(p.take,atrTake);}else{p.stop=Math.min(p.stop,atrStop);p.take=Math.max(p.take,atrTake);}}
 held.add(p);lastEntryMinute=minute;notifyEntry(p);save();}
 void updateHeld(){if(!foreground)return;for(Position p:new ArrayList<>(held)){Coin c=cache.get(p.name);if(c==null)continue;double mark=c.price;p.lastMarkTime=System.currentTimeMillis();p.high=Math.max(p.high,mark);p.low=Math.min(p.low,mark);double d="LONG".equals(p.side)?1:-1;if(trailingEnabled){double t=d>0?p.high*(1-trailingRoe/leverage):p.low*(1+trailingRoe/leverage);p.stop=d>0?Math.max(p.stop,t):Math.min(p.stop,t);}boolean stop=d>0?mark<=p.stop:mark>=p.stop,take=d>0?mark>=p.take:mark<=p.take;boolean rsiExit=false;
 if(rsiExitEnabled&&!stop&&!take&&System.currentTimeMillis()-p.time>=300000L){
  try{
   JSONArray bars=candles(p.name,"1m",40);double[] closes1=closes(bars,true);
   double rr=rsi(closes1)[closes1.length-1];
   double ex=mark*(d>0?.9998:1.0002);
   double net=(ex-p.entry)*p.qty*d-(p.entry+ex)*p.qty*.0005;
   rsiExit=net>0&&(d>0?rr>=rsiExitLong:rr<=rsiExitShort);
  }catch(Exception ignored){}
 }
 if(stop||take||rsiExit)exit(p,mark,stop?(trailingEnabled?"손절/추적":"손절"):take?"익절":"RSI 청산");}}
 void exit(Position p,double marketPrice,String reason){if(!held.remove(p))return;double exit=marketPrice*("LONG".equals(p.side)?.9998:1.0002),d="LONG".equals(p.side)?1:-1;double gross=(exit-p.entry)*p.qty*d,fee=(p.entry+exit)*p.qty*.0005,net=gross-fee;cash+=net;double roe=net/p.margin;Trade t=new Trade(p.name,p.side,reason,net,roe,p.entry,exit);t.entryTime=p.time;t.target=reason.contains("손절")?p.stop:reason.contains("익절")?p.take:marketPrice;t.slippage=("LONG".equals(p.side)?marketPrice-exit:exit-marketPrice)/marketPrice*100;trades.add(0,t);if(trades.size()>500)trades.remove(trades.size()-1);closed++;if(net>0){wins++;grossWins+=net;}else grossLosses+=-net;if(reason.contains("손절")){String key="ban_"+p.name+"_"+p.side;android.content.SharedPreferences sp=getSharedPreferences("v071",0);int count=sp.getInt("loss_"+p.name+"_"+p.side,0)+1;long delay=count==1?300000L:count==2?900000L:1800000L;sp.edit().putInt("loss_"+p.name+"_"+p.side,count).putLong(key,System.currentTimeMillis()+delay).commit();lossStreak++;if(lossStreak>=4){cooldownUntil=System.currentTimeMillis()+900000L;lossStreak=0;}}else {lossStreak=0;getSharedPreferences("v071",0).edit().putInt("loss_"+p.name+"_"+p.side,0).apply();}save();}
 double equity(){double eq=cash;for(Position p:held){Coin c=cache.get(p.name);if(c!=null)eq+=(c.price-p.entry)*p.qty*("LONG".equals(p.side)?1:-1);}return eq;}
 void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel("entries","모의 진입 알림",NotificationManager.IMPORTANCE_HIGH);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
 void notifyEntry(Position p){try{Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"entries"):new Notification.Builder(this);b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("V0.8 모의 "+p.side+" 진입").setContentText(p.name+" @ "+fmt(p.entry)).setAutoCancel(true);Intent open=new Intent(this,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);PendingIntent tap=PendingIntent.getActivity(this,(int)(System.currentTimeMillis()%Integer.MAX_VALUE),open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(tap);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify((int)(System.currentTimeMillis()%Integer.MAX_VALUE),b.build());}catch(Exception ignored){}}
 String fmt(double n){return String.format(Locale.US,"%.4f",n);}String pct(double n){return String.format(Locale.US,"%+.2f%%",n*100);}String stamp(long n){return new SimpleDateFormat("MM-dd HH:mm",Locale.KOREA).format(new Date(n));}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(10,10,10,10);return t;}
 void btn(LinearLayout row,String label,Runnable f){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(13);b.setText(label);b.setTextColor(FG);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(label.startsWith("●")?0xff087f70:0xff30425c);bg.setCornerRadius(18f*getResources().getDisplayMetrics().density);b.setBackground(bg);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(4,4,4,4);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,56,1f);bp.setMargins(5,5,5,5);row.addView(b,bp);b.setOnClickListener(v->f.run());}
 void title(String s){TextView t=text(s,17,GREEN);t.setBackgroundColor(PANEL);content.addView(t);}
 void render(){if(destroyed)return;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setOnApplyWindowInsetsListener((view,insets)->{int top=insets.getSystemWindowInsetTop(),bottom=insets.getSystemWindowInsetBottom();view.setPadding(0,top,0,bottom);return insets;});setContentView(root);root.requestApplyInsets();root.addView(text("SCALPER / PRO   V0.82 BLUE",25,RED));root.addView(text("실시간 Binance Futures · "+(running?"분석 중":"분석 중지")+" · "+message,11,DIM));ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=new LinearLayout(this);content.setPadding(8,2,8,2);content.setOrientation(LinearLayout.VERTICAL);scroll.setFillViewport(true);scroll.addView(content,new android.widget.ScrollView.LayoutParams(-1,-2));switch(page){case "홈":home();break;case "차트":chart();break;case "시장":scanner();break;case "기록":records();break;default:settings();}nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setBackgroundColor(PANEL);nav.setMinimumHeight(60);root.addView(nav,new LinearLayout.LayoutParams(-1,60));for(String s:new String[]{"홈","차트","시장","기록","설정"}){TextView v=text(s,12,page.equals(s)?GREEN:FG);v.setGravity(Gravity.CENTER);nav.addView(v,new LinearLayout.LayoutParams(0,60,1));v.setOnClickListener(w->{page=s;render();});}}
 void home(){title("PAPER TRADING · 계좌 현황");double eq=equity();LinearLayout accountCard=new LinearLayout(this);accountCard.setOrientation(LinearLayout.VERTICAL);accountCard.setPadding(14,16,14,16);android.graphics.drawable.GradientDrawable accountBg=new android.graphics.drawable.GradientDrawable();accountBg.setColor(PANEL);accountBg.setCornerRadius(22f*getResources().getDisplayMetrics().density);accountCard.setBackground(accountBg);content.addView(accountCard,new LinearLayout.LayoutParams(-1,-2));accountCard.addView(text(fmt(eq)+" USDT",29,FG));content.addView(text("누적 "+pct((eq-initialEquity)/initialEquity)+" · 거래 "+closed+"회 · 승률 "+(closed==0?"--":fmt(wins*100.0/closed)+"%"),13,eq>=initialEquity?GREEN:RED));content.addView(text("잔액 "+fmt(cash)+" · 보유 "+held.size()+"/"+maxPositions+" · 증거금 "+fmt(usedMargin())+" · MDD "+pct(maxDrawdown),13,DIM));content.addView(text("PF "+(grossLosses==0?"--":fmt(grossWins/grossLosses))+" · 09시 기준 "+fmt(dayStartEquity)+" · "+(running?"자동분석 실행 중":"분석 정지"),13,DIM));LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);actions.setMinimumWidth(getResources().getDisplayMetrics().widthPixels-16);content.addView(actions,new LinearLayout.LayoutParams(-1,68));btn(actions,running?"분석 중지":"시작",()->{running=!running;if(running){systemStopped=false;allowEntries=true;}else autoOperate=false;save();syncMonitor();render();});btn(actions,allowEntries?"진입 중지":"진입 재개",()->{allowEntries=!allowEntries;if(allowEntries){running=true;systemStopped=false;}save();syncMonitor();render();});content.addView(text("실시간 데이터 · "+message+" · 신규진입 "+(allowEntries?"허용":"중지"),12,DIM));content.addView(text("마지막 분석 "+(lastScan==0?"기록 없음":stamp(lastScan))+" · "+(running?"분석 실행 설정":"분석 중지 설정")+" · 백그라운드 포지션 감시 시각 "+(getSharedPreferences("v071",0).getLong("serviceHeartbeat",0)==0?"없음":stamp(getSharedPreferences("v071",0).getLong("serviceHeartbeat",0)))+"",12,DIM));
 title("진입 진단 · 최근 분석");
 content.addView(text(diagTime==0?"첫 분석 완료 후 표시됩니다.":crossMode?"분석 "+diagAnalyzed+"/12 → 5m/15m 방향 일치 "+diagTrend+"(참고) → EMA→MACD 교차·필터 충족 "+diagRsi+" → 진입 가능 "+diagEligible+" → 모의진입 "+diagEntered:"분석 "+diagAnalyzed+"/12 → 추세 일치 "+diagTrend+" → 전략 신호 "+diagRsi+" → 진입 가능 "+diagEligible+" → 모의진입 "+diagEntered,15,FG));
 content.addView(text(crossMode?("V0.83 교차·추세 병행 · 5분 EMA20/50 교차 → MACD DIF/DEA 교차 · 유효 "+crossWindow+"봉(최대 24) · 거래량 "+String.format(Locale.US,"%.2f",crossVolume)+"배 · 15분 EMA "+(filter15m?"ON":"OFF")+" · RSI "+(filterRsi?"ON":"OFF")+" · 추격차단 "+(antiChase?"ON":"OFF")+" · 거래량필터 "+(filterVolume?"ON":"OFF")):"V0.81 기존 전략 · 5m/15m EMA20·50 · MACD 방향·강화 · 거래량 1.5배 · RSI",12,DIM));
 content.addView(text(diagTime==0?"":("최근 진단 "+stamp(diagTime)+(diagRsi==0?(crossMode?" · EMA→MACD 교차 또는 선택 필터 미충족":" · EMA/MACD/거래량/RSI 동시 충족 없음"):diagEligible==0?" · 진입 제한 확인":diagEntered==0?" · 진입 처리 확인 필요":" · 모의진입 발생")),12,DIM));if(System.currentTimeMillis()<cooldownUntil||System.currentTimeMillis()<blockedUntil)content.addView(text("신규 진입 제한: "+stamp(Math.max(cooldownUntil,blockedUntil))+"까지 (분석·기록은 계속 가능)",13,RED));title("보유 포지션 · 터치 시 바이낸스 선물 차트");if(held.isEmpty())content.addView(text("보유 포지션 없음",14,DIM));for(Position p:new ArrayList<>(held)){Coin c=cache.get(p.name);double price=c==null?p.entry:c.price;TextView t=text(p.name+"  "+p.side+"  "+pct((price-p.entry)/p.entry*("LONG".equals(p.side)?leverage:-leverage))+"\n진입시각 "+stamp(p.time)+" · 보유 "+Math.max(0,(System.currentTimeMillis()-p.time)/60000L)+"분"+"\n진입 "+fmt(p.entry)+"  현재 "+fmt(price)+"\n익절 "+fmt(p.take)+"  손절 "+fmt(p.stop),14,"LONG".equals(p.side)?GREEN:RED);content.addView(t);t.setOnClickListener(v->openBinanceFutures(p.name));Button b=new Button(this);b.setText(p.name+" 개별 모의청산");content.addView(b);b.setOnClickListener(v->new AlertDialog.Builder(this).setMessage(p.name+" 포지션을 모의 시장가로 청산할까요?").setNegativeButton("취소",null).setPositiveButton("청산",(d,w)->{exit(p,price,"수동청산");render();}).show());}}
 void openBinanceFutures(String pair){
 android.net.Uri url=android.net.Uri.parse("https://www.binance.com/en/futures/"+pair);
 // Prefer the user's installed official Binance app; never silently redirect to a browser.
 try{
  Intent deep=new Intent(Intent.ACTION_VIEW,url);
  deep.setPackage("com.binance.dev");
  deep.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  startActivity(deep);
  return;
 }catch(Exception ignored){}
 // Some Binance app versions do not accept public futures URLs as deep links.
 // Open the installed app itself and explain that the chart must be selected manually.
 try{
  Intent launch=getPackageManager().getLaunchIntentForPackage("com.binance.dev");
  if(launch!=null){
   launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   startActivity(launch);
   Toast.makeText(this,"바이낸스 앱 실행됨 · "+pair+" 선물 차트를 선택하세요",Toast.LENGTH_LONG).show();
   return;
  }
 }catch(Exception ignored){}
 new AlertDialog.Builder(this).setTitle("바이낸스 앱 연결 확인")
  .setMessage("설치된 Binance 앱으로 "+pair+" 선물 차트를 직접 열지 못했습니다. 앱 설치/활성화 여부를 확인하거나 웹 차트를 여세요.")
  .setPositiveButton("웹 선물 차트",(d,w)->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,url));}
   catch(Exception e){Toast.makeText(this,"차트를 열 수 없습니다",Toast.LENGTH_LONG).show();}
  }).setNegativeButton("취소",null).show();
}
 void scanner(){title("V0.83 시장 스캐너 · 주요 코인 12종목");
 content.addView(text(crossMode?("V0.83 · 교차+추세 지속 · 유효 "+crossWindow+"봉 · 거래량 "+String.format(Locale.US,"%.2f",crossVolume)+"배 · 15분 EMA "+(filter15m?"ON":"OFF")+" · RSI "+(filterRsi?"ON":"OFF")+" · 추격차단 "+(antiChase?"ON":"OFF")):"V0.81 · 5m/15m EMA20·50 · MACD 방향·강화 · 거래량 1.5배 · RSI",12,DIM));
 for(Coin c:market){
 LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(14,12,14,12);card.setBackgroundColor(PANEL);
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,5,0,5);content.addView(card,lp);
 int color=c.change>=0?GREEN:RED;
 LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);card.addView(head,new LinearLayout.LayoutParams(-1,-2));
 TextView name=text(c.name,18,FG);head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
 TextView move=text(String.format(Locale.US,"%+.2f%% (5m)",c.change),14,color);head.addView(move);
 card.addView(text("가격 "+fmt(c.price)+" USDT   ·   "+(("LONG".equals(c.signal)||"SHORT".equals(c.signal))?c.signal+" 진입 신호 ("+c.strategyType+")":c.signal),14,"LONG".equals(c.signal)?GREEN:"SHORT".equals(c.signal)?RED:FG));
 card.addView(text("EMA 5m "+(c.slope30>0?"상승": "하락")+" / 15m "+(c.slope60>0?"상승":"하락")+"   ·   RSI "+String.format(Locale.US,"%.1f",c.rsi),12,DIM));
 if(crossMode)card.addView(text(c.crossStatus,12,GOLD));
 card.addView(text("MACD "+String.format(Locale.US,"%+.6f",c.macdHist)+" · "+(crossMode?"EMA 교차 후 DIF/DEA 교차 검사":c.macdHist>0&&c.macdDelta>0?"LONG 강화":c.macdHist<0&&c.macdDelta<0?"SHORT 강화":"방향/강도 불일치"),12,DIM));
 card.addView(text("LONG "+c.longScore+"/4  "+c.longChecks,12,c.longScore==4?GREEN:DIM));
 card.addView(text("SHORT "+c.shortScore+"/4  "+c.shortChecks,12,c.shortScore==4?RED:DIM));
 if(crossMode){card.addView(text("LONG 필터 세부 · "+c.longFilterDetail,11,DIM));card.addView(text("SHORT 필터 세부 · "+c.shortFilterDetail,11,DIM));}
 card.addView(text("진입 제한: "+(systemStopped?"시스템 정지":!running?"분석 정지":!allowEntries?"진입 중지":held.size()>=maxPositions?"최대 보유":System.currentTimeMillis()<cooldownUntil?"연속손절 휴식":System.currentTimeMillis()<blockedUntil?"일간 손실 제한":"신호 미충족 또는 중복·재진입 제한"),11,DIM));
 double requiredVol=crossMode?crossVolume:1.5;boolean volPass=crossMode&&!filterVolume||c.volumeRatio>=requiredVol;card.addView(text("거래량 "+String.format(Locale.US,"%.2f",c.volumeRatio)+"배 / 필요 "+String.format(Locale.US,"%.2f",requiredVol)+"배 "+(crossMode&&!filterVolume?"OFF · 검사 제외":volPass?"✓ 충족":"· 미충족"),12,volPass?GREEN:DIM));
 android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(200);bar.setProgress(Math.min(200,(int)(c.volumeRatio*100)));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(volPass?GREEN:GOLD));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,8);bp.setMargins(0,8,0,8);card.addView(bar,bp);
 card.addView(text("분석 "+stamp(c.updated)+" · 터치하면 바이낸스 선물 차트 열기",11,DIM));
 card.setOnClickListener(v->openBinanceFutures(c.name));
 }
 if(market.isEmpty())content.addView(text("12종목 첫 분석을 기다리는 중입니다.",14,DIM));
 }
 void chart(){title("차트 · "+symbol+" · USDT PERPETUAL");
 Button choose=new Button(this);choose.setText("종목 선택");content.addView(choose);choose.setOnClickListener(v->{ArrayList<String> names=new ArrayList<>();names.add("BTCUSDT");for(Coin coin:market)if(!names.contains(coin.name))names.add(coin.name);for(Position p:held)if(!names.contains(p.name))names.add(p.name);new AlertDialog.Builder(this).setTitle("차트 종목 선택").setItems(names.toArray(new String[0]),(d,i)->{symbol=names.get(i);loadChart();}).show();});
 LinearLayout timeRow=new LinearLayout(this);content.addView(timeRow);for(String interval:new String[]{"1m","5m","15m","30m","1h","4h"})btn(timeRow,interval.equals(chartInterval)?"●"+interval:interval,()->{chartInterval=interval;loadChart();});
 LinearLayout overRow=new LinearLayout(this);content.addView(overRow);for(String o:new String[]{"MA","EMA","BOLL","OFF"})btn(overRow,o.equals(overlay)?"●"+o:o,()->{overlay=o;render();});
 Coin c=chartCoin;if(c==null||!symbol.equals(chartSymbol)||!chartInterval.equals(chartLoadedInterval)){content.addView(text("차트 데이터 로딩 중...",14,DIM));if(!chartLoading)loadChart();return;}
 int n=c.close.length;content.addView(text(symbol+" "+chartInterval+" · O "+fmt(c.open[n-1])+" H "+fmt(c.high[n-1])+" L "+fmt(c.low[n-1])+" C "+fmt(c.close[n-1]),12,FG));
 content.addView(text("두 손가락 확대·축소 · 좌우 이동 · 터치 가격 확인",11,DIM));content.addView(new Plot(this,c,0),new LinearLayout.LayoutParams(-1,600));
 LinearLayout i1=new LinearLayout(this);content.addView(i1);for(String t:new String[]{"VOL","MACD","RSI","KDJ","OFF"})btn(i1,t.equals(indicator1)?"●"+t:t,()->{indicator1=t;render();});
 content.addView(new IndicatorPlot(this,c,indicator1),new LinearLayout.LayoutParams(-1,240));
 LinearLayout i2=new LinearLayout(this);content.addView(i2);for(String t:new String[]{"VOL","MACD","RSI","KDJ","OFF"})btn(i2,t.equals(indicator2)?"●"+t:t,()->{indicator2=t;render();});
 content.addView(new IndicatorPlot(this,c,indicator2),new LinearLayout.LayoutParams(-1,240));
 }
 Coin chartCoin=null;String chartSymbol="",chartLoadedInterval="";
 void loadChart(){if(chartLoading)return;chartLoading=true;final String requested=symbol,interval=chartInterval;chartCoin=null;worker.execute(()->{try{JSONArray a=candles(requested,interval,125);int n=a.length()-1;Coin c=new Coin();c.name=requested;c.open=new double[n];c.close=new double[n];c.high=new double[n];c.low=new double[n];c.volumes=new double[n];for(int i=0;i<n;i++){JSONArray k=a.getJSONArray(i);c.open[i]=k.getDouble(1);c.high[i]=k.getDouble(2);c.low[i]=k.getDouble(3);c.close[i]=k.getDouble(4);c.volumes[i]=k.getDouble(5);}c.rsis=rsi(c.close);chartCoin=c;chartSymbol=requested;chartLoadedInterval=interval;}catch(Exception e){message="차트 조회 실패: "+e.getMessage();}finally{chartLoading=false;handler.post(()->{if(!destroyed&&page.equals("차트"))render();});}});}
 class IndicatorPlot extends View{final Coin c;final String type;Paint p=new Paint(3);IndicatorPlot(Context ctx,Coin coin,String t){super(ctx);c=coin;type=t;setBackgroundColor(PANEL);}void drawLine(Canvas a,float x,float y,float xx,float yy,int color){p.setColor(color);p.setStrokeWidth(2);a.drawLine(x,y,xx,yy,p);}protected void onDraw(Canvas a){super.onDraw(a);if("OFF".equals(type))return;int n=c.close.length,start=Math.max(0,n-65);float w=getWidth(),h=getHeight();double[] values=new double[n],second=null,hist=null;int color=GOLD;
 if("VOL".equals(type)){values=c.volumes;color=GREEN;}else if("RSI".equals(type)){values=c.rsis;color=0xffc7a4ff;}else if("MACD".equals(type)){double[] e12=ema(c.close,12),e26=ema(c.close,26);for(int i=0;i<n;i++)values[i]=e12[i]-e26[i];second=ema(values,9);hist=new double[n];for(int i=0;i<n;i++)hist[i]=values[i]-second[i];}else{values=new double[n];second=new double[n];for(int i=0;i<n;i++){double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;for(int j=Math.max(0,i-8);j<=i;j++){lo=Math.min(lo,c.low[j]);hi=Math.max(hi,c.high[j]);}values[i]=hi==lo?50:100*(c.close[i]-lo)/(hi-lo);second[i]=i==0?values[i]:(second[i-1]*2+values[i])/3;}color=0xffc7a4ff;}
 double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;for(int i=start;i<n;i++){lo=Math.min(lo,values[i]);hi=Math.max(hi,values[i]);if(second!=null){lo=Math.min(lo,second[i]);hi=Math.max(hi,second[i]);}if(hist!=null){lo=Math.min(lo,hist[i]);hi=Math.max(hi,hist[i]);}}if("RSI".equals(type)||"KDJ".equals(type)){lo=0;hi=100;}if("MACD".equals(type)){lo=Math.min(lo,0);hi=Math.max(hi,0);}if(hi-lo<1e-9)hi=lo+1;
 p.setColor(FG);p.setTextSize(27);a.drawText(type,14,30,p);for(int i=start+1;i<n;i++){float x1=(i-1-start)*w/(n-start-1),x=(i-start)*w/(n-start-1);float y1=(float)(h-10-(values[i-1]-lo)/(hi-lo)*(h-45)),y=(float)(h-10-(values[i]-lo)/(hi-lo)*(h-45));if("VOL".equals(type)){p.setColor(c.close[i]>=c.open[i]?GREEN:RED);a.drawRect(x-3,y,x+3,h-10,p);}else drawLine(a,x1,y1,x,y,color);if(second!=null)drawLine(a,x1,(float)(h-10-(second[i-1]-lo)/(hi-lo)*(h-45)),x,(float)(h-10-(second[i]-lo)/(hi-lo)*(h-45)),RED);if(hist!=null){p.setColor(hist[i]>=0?GREEN:RED);float zero=(float)(h-10-(0-lo)/(hi-lo)*(h-45));float hy=(float)(h-10-(hist[i]-lo)/(hi-lo)*(h-45));a.drawRect(x-2,Math.min(zero,hy),x+2,Math.max(zero,hy),p);}}}}
 void records(){title("거래 기록 · 최신순");content.addView(text("청산 "+closed+"회 · 승률 "+(closed==0?"--":fmt(wins*100.0/closed)+"%")+" · 평균 이익 "+fmt(wins==0?0:grossWins/wins)+" · 평균 손실 "+fmt(closed==wins?0:grossLosses/(closed-wins)),12,FG));content.addView(text("수익계수 "+(grossLosses==0?"--":fmt(grossWins/grossLosses))+" · 최대낙폭 "+pct(maxDrawdown),12,FG));if(equityCurve.size()>1){title("평가잔고 추이");content.addView(new EquityPlot(this),new LinearLayout.LayoutParams(-1,140));}for(Trade t:trades){TextView v=text((t.entryTime==0?"진입시각 미기록":stamp(t.entryTime))+" → "+stamp(t.time)+" · "+t.name+" "+t.side+" · "+t.reason+"\n"+pct(t.roe)+" / "+fmt(t.pnl)+" USDT · 목표 "+fmt(t.target)+" / 청산 "+fmt(t.exit)+" / 슬리피지 "+fmt(t.slippage)+"%",13,t.pnl>=0?GREEN:RED);content.addView(v);}if(trades.isEmpty())content.addView(text("청산 기록 없음",13,DIM));}
 void settingNumber(String label,double val,double min,double max,double step,java.util.function.DoubleConsumer setter){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);content.addView(row,new LinearLayout.LayoutParams(-1,76));TextView v=text(label+"  "+fmt(val),13,FG);v.setGravity(Gravity.CENTER_VERTICAL);row.addView(v,new LinearLayout.LayoutParams(0,72,1));Button change=new Button(this);change.setText("변경");change.setAllCaps(false);change.setTextSize(12);change.setTextColor(FG);change.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff30425c));row.addView(change,new LinearLayout.LayoutParams(180,64));change.setOnClickListener(view->{EditText e=new EditText(this);e.setInputType(8194);e.setText(fmt(val));new AlertDialog.Builder(this).setTitle(label+" ("+fmt(min)+"~"+fmt(max)+")").setView(e).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{try{double n=Double.parseDouble(e.getText().toString());if(n<min||n>max)throw new Exception();setter.accept(n);save();render();}catch(Exception ex){Toast.makeText(this,"허용 범위를 확인하세요",Toast.LENGTH_LONG).show();}}).show();});}
 void toggleOption(String label,boolean checked,java.util.function.Consumer<Boolean> callback){Switch sw=new Switch(this);sw.setText(label);sw.setTextColor(FG);sw.setChecked(checked);content.addView(sw);sw.setOnCheckedChangeListener((v,x)->{callback.accept(x);save();render();});}
 void settings(){title("V0.83 투자설정 · 모의투자 전용");
 content.addView(text("V0.83 · EMA→MACD 교차 + 추세 지속 모의검증",16,GOLD));
 toggleOption("V0.83 교차·추세 병행 ON / 기존 V0.81 방식 OFF",crossMode,x->crossMode=x);
 toggleOption("추세 지속 진입 활성화",trendMode,x->trendMode=x);
 toggleOption("추세 지속 · EMA20 눌림목/반등",trendPullback,x->trendPullback=x);
 toggleOption("추세 지속 · 최근 10봉 고점/저점 돌파",trendBreakout,x->trendBreakout=x);
 toggleOption("15분 EMA 방향 필터",filter15m,x->filter15m=x);
 toggleOption("기존 진입 RSI 필터",filterRsi,x->filterRsi=x);
 toggleOption("추격 진입 차단 (EMA20 이격 1.5 ATR 이내)",antiChase,x->antiChase=x);
 toggleOption("신규 전략 거래량 필터 (기본 ON · 평균 대비 설정 배율)",filterVolume,x->filterVolume=x);
 content.addView(text("필터 OFF는 진입 금지가 아니라 해당 검사 제외(자동 통과)입니다. 시장 스캐너의 LONG/SHORT 필터 세부에서 각 ON/OFF와 통과·차단 사유를 확인하세요. 설정 변경 후 다음 분석 시 갱신됩니다.",12,DIM));
 settingNumber("EMA 교차 유효기간 (5분봉 수)",crossWindow,1,24,1,x->crossWindow=(int)x);
 settingNumber("신규 전략 거래량 배율",crossVolume,1,3,.1,x->crossVolume=x);
 content.addView(text("교차: EMA20/50 교차 후 MACD 교차. 추세: 5m EMA 정렬+MACD 강화+15m 추세, EMA20 눌림 후 회복 또는 최근 10봉 고점/저점 종가 돌파. 5분 확정봉·동일봉 중복진입 금지. 별도 설치·모의계좌입니다.",12,DIM));
 settingNumber("레버리지 (배)",leverage,1,5,1,x->leverage=(int)x);settingNumber("최대 종목 수",maxPositions,1,4,1,x->maxPositions=(int)x);settingNumber("종목당 증거금 (%)",perMargin*100,1,30,1,x->perMargin=x/100);settingNumber("총 증거금 (%)",totalMargin*100,1,80,1,x->totalMargin=x/100);settingNumber("익절 ROE (%)",takeRoe*100,.2,9,.1,x->takeRoe=x/100);settingNumber("손절 ROE (%)",stopRoe*100,.2,7,.1,x->stopRoe=x/100);settingNumber("트레일링 ROE (%)",trailingRoe*100,.2,4,.1,x->trailingRoe=x/100);settingNumber("ATR 배수",atrMult,.5,5,.1,x->atrMult=x);Switch rsiSwitch=new Switch(this);rsiSwitch.setText("RSI 조기 청산 (기본 OFF · 1분 확정봉 · 5분 보유 · 순수익 플러스)");rsiSwitch.setTextColor(FG);rsiSwitch.setChecked(rsiExitEnabled);content.addView(rsiSwitch);rsiSwitch.setOnCheckedChangeListener((v,x)->{rsiExitEnabled=x;save();});
 settingNumber("LONG RSI 청산 ≥",rsiExitLong,50,95,1,x->rsiExitLong=(int)x);settingNumber("SHORT RSI 청산 ≤",rsiExitShort,5,50,1,x->rsiExitShort=(int)x);Switch atr=new Switch(this);atr.setText("ATR 동적 익절·손절");atr.setTextColor(FG);atr.setChecked(atrEnabled);content.addView(atr);atr.setOnCheckedChangeListener((v,x)->{atrEnabled=x;save();});Switch tr=new Switch(this);tr.setText("트레일링 스탑");tr.setTextColor(FG);tr.setChecked(trailingEnabled);content.addView(tr);tr.setOnCheckedChangeListener((v,x)->{trailingEnabled=x;save();});content.addView(text(crossMode?("진입: 5분 EMA20/50 교차 → MACD DIF/DEA 교차 · 유효 "+crossWindow+"봉 · 거래량 "+String.format(Locale.US,"%.2f",crossVolume)+"배 · 15분 EMA "+(filter15m?"ON":"OFF")+" · RSI "+(filterRsi?"ON":"OFF")+" · 추격차단 "+(antiChase?"ON":"OFF")):"진입: 5m/15m EMA20·50 추세 일치 + 5m MACD 방향 + 거래량 1.5배 + RSI 필터(롱 45~70, 숏 30~55)",12,DIM));content.addView(text("4회 연속 손절 → 15분 휴식 · 09시 기준 평가잔고 -10% → 다음 09시까지 진입 중단",12,DIM));Switch auto=new Switch(this);auto.setText("자동운영 · 재부팅 후 재개 시도");auto.setTextColor(FG);auto.setChecked(autoOperate);content.addView(auto);auto.setOnCheckedChangeListener((v,x)->{autoOperate=x;if(x){systemStopped=false;running=true;allowEntries=true;}save();syncMonitor();render();});
 content.addView(text("6시간마다 분석 캐시 재초기화 · 모의 포지션/잔고/거래 기록 유지",12,DIM));
 Button halt=new Button(this);halt.setText(systemStopped?"시스템 정지됨 · 재개는 홈 시작 버튼":"시스템 정지 (자동 재시작 금지)");content.addView(halt);halt.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("시스템 정지").setMessage("신규 진입과 자동 분석을 중지합니다. 기존 모의 포지션 감시도 중단됩니다.").setNegativeButton("취소",null).setPositiveButton("정지",(d,w)->{systemStopped=true;autoOperate=false;running=false;allowEntries=false;save();syncMonitor();render();}).show());
 Button reset=new Button(this);reset.setText("모의계좌 초기화 (100 USDT)");content.addView(reset);reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("초기화").setMessage("포지션, 거래기록, 잔고를 초기화합니다. 계속할까요?").setNegativeButton("취소",null).setPositiveButton("초기화",(d,w)->{held.clear();trades.clear();equityCurve.clear();cash=initialEquity;closed=0;wins=0;grossWins=0;grossLosses=0;lossStreak=0;maxDrawdown=0;highWater=initialEquity;cooldownUntil=0;blockedUntil=0;dayStart=0;save();render();}).show());}
 class Plot extends View{final Coin c;final int type;final Paint p=new Paint(3);int window=60,offset=0;float downX,lastX;int selected=-1;float pinchDistance=0;Plot(Context x,Coin coin,int t){super(x);c=coin;type=t;setBackgroundColor(PANEL);}void line(Canvas a,float x,float y,float x2,float y2,int color,float sw){p.setColor(color);p.setStrokeWidth(sw);a.drawLine(x,y,x2,y2,p);}protected void onDraw(Canvas a){super.onDraw(a);int n=c.close.length,end=Math.max(1,n-offset),start=Math.max(0,end-window);float w=getWidth(),h=getHeight(),left=14,right=w-14;double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;double[] v=type==0?c.close:c.rsis;for(int i=start;i<end;i++){min=Math.min(min,v[i]);max=Math.max(max,v[i]);if(type==0){min=Math.min(min,c.low[i]);max=Math.max(max,c.high[i]);}}if(type==1){min=0;max=100;}if(max-min<1e-10)max=min+1;for(int j=1;j<4;j++)line(a,left,h*j/4,right,h*j/4,0xff32425b,1);if(type==1){line(a,left,h*.25f,right,h*.25f,RED,1);line(a,left,h*.77f,right,h*.77f,GREEN,1);}double[] ma=type==0?ema(c.close,25):null;for(int i=start;i<end;i++){float x=left+(right-left)*(i-start)/Math.max(1,end-start-1);float y=(float)(h-12-(v[i]-min)/(max-min)*(h-24));if(type==0){float yo=(float)(h-12-(c.open[i]-min)/(max-min)*(h-24)),yh=(float)(h-12-(c.high[i]-min)/(max-min)*(h-24)),yl=(float)(h-12-(c.low[i]-min)/(max-min)*(h-24));int color=c.close[i]>=c.open[i]?GREEN:RED;line(a,x,yh,x,yl,color,2);p.setColor(color);a.drawRect(x-2,Math.min(y,yo),x+2,Math.max(y,yo)+1,p);if(i>start){double prev=overlay.equals("EMA")?ma[i-1]:sma(c.close,i-1,25),curr=overlay.equals("EMA")?ma[i]:sma(c.close,i,25);if(!overlay.equals("OFF")&&!Double.isNaN(prev)&&!Double.isNaN(curr)){float py=(float)(h-12-(prev-min)/(max-min)*(h-24)),cy=(float)(h-12-(curr-min)/(max-min)*(h-24));float px=left+(right-left)*(i-1-start)/Math.max(1,end-start-1);line(a,px,py,x,cy,GOLD,2);if(overlay.equals("BOLL")&&i>=25){double sp=0,sc=0;for(int k=i-24;k<=i;k++)sc+=(c.close[k]-curr)*(c.close[k]-curr);for(int k=i-25;k<i;k++)sp+=(c.close[k]-prev)*(c.close[k]-prev);double dp=2*Math.sqrt(sp/25),dc=2*Math.sqrt(sc/25);for(int sign:new int[]{-1,1}){float bpy=(float)(h-12-(prev+sign*dp-min)/(max-min)*(h-24)),bcy=(float)(h-12-(curr+sign*dc-min)/(max-min)*(h-24));line(a,px,bpy,x,bcy,0xff8fa5ff,1);}}}}}else if(i>start){float px=left+(right-left)*(i-1-start)/Math.max(1,end-start-1),py=(float)(h-12-(v[i-1]-min)/(max-min)*(h-24));line(a,px,py,x,y,0xffbd9aff,2);}}if(selected>=start&&selected<end){float x=left+(right-left)*(selected-start)/Math.max(1,end-start-1);line(a,x,0,x,h,GOLD,1);p.setColor(FG);p.setTextSize(28);String s=type==0?"가격 "+fmt(c.close[selected])+"  "+pct((c.close[selected]/c.open[selected])-1):"RSI "+fmt(c.rsis[selected]);a.drawText(s,20,36,p);}}
 public boolean onTouchEvent(android.view.MotionEvent e){
 int action=e.getActionMasked();
 if(action==MotionEvent.ACTION_POINTER_DOWN&&e.getPointerCount()>=2){pinchDistance=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));return true;}
 if(action==MotionEvent.ACTION_MOVE&&e.getPointerCount()>=2){float d=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));if(pinchDistance>0&&Math.abs(d-pinchDistance)>18){window=Math.max(18,Math.min(c.close.length,window+(d>pinchDistance?-5:5)));offset=Math.min(offset,Math.max(0,c.close.length-window));pinchDistance=d;invalidate();}return true;}
 if(action==MotionEvent.ACTION_DOWN){downX=lastX=e.getX();pinchDistance=0;return true;}
 if(action==MotionEvent.ACTION_MOVE){float dx=e.getX()-lastX;if(Math.abs(dx)>18){int step=(int)(-dx/Math.max(8,getWidth()/(float)window));if(step!=0){offset=Math.max(0,Math.min(c.close.length-window,offset+step));lastX=e.getX();invalidate();}}return true;}
 if(action==MotionEvent.ACTION_UP){if(Math.abs(e.getX()-downX)<22){int n=c.close.length,end=Math.max(1,n-offset),start=Math.max(0,end-window);selected=Math.min(end-1,Math.max(start,start+(int)((e.getX()-14)/Math.max(1,getWidth()-28)*(end-start))));invalidate();}return true;}
 return true;
 }}

 class EquityPlot extends View{Paint p=new Paint(3);EquityPlot(Context c){super(c);setBackgroundColor(PANEL);}protected void onDraw(Canvas a){super.onDraw(a);if(equityCurve.size()<2)return;double lo=Collections.min(equityCurve),hi=Collections.max(equityCurve);if(hi-lo<.001)hi=lo+.001;for(int i=1;i<equityCurve.size();i++){float x1=getWidth()*(i-1f)/(equityCurve.size()-1),x2=getWidth()*i/(float)(equityCurve.size()-1),y1=(float)((hi-equityCurve.get(i-1))/(hi-lo)*getHeight()),y2=(float)((hi-equityCurve.get(i))/(hi-lo)*getHeight());p.setColor(GREEN);p.setStrokeWidth(3);a.drawLine(x1,y1,x2,y2,p);}}}
 void syncMonitor(){try{Intent i=new Intent(this,AnalysisService.class);
 if(running&&!systemStopped){if(!foreground)return;startForegroundService(i);}
 else stopService(i);
 }catch(Exception e){message="감시 서비스 시작 제한: "+e.getMessage();}}
 void save(){try{JSONObject j=new JSONObject();j.put("cash",cash);j.put("crossMode",crossMode);j.put("trendMode",trendMode);j.put("trendPullback",trendPullback);j.put("trendBreakout",trendBreakout);j.put("filterRsi",filterRsi);j.put("filter15m",filter15m);j.put("antiChase",antiChase);j.put("crossWindow",crossWindow);j.put("crossVolume",crossVolume);j.put("filterVolume",filterVolume);j.put("rsiLong",rsiLong);j.put("rsiShort",rsiShort);j.put("rsiExitLong",rsiExitLong);j.put("rsiExitShort",rsiExitShort);j.put("diagAnalyzed",diagAnalyzed);j.put("diagTrend",diagTrend);j.put("diagRsi",diagRsi);j.put("diagEligible",diagEligible);j.put("diagEntered",diagEntered);j.put("diagTime",diagTime);j.put("lastScan",lastScan);JSONArray snapshot=new JSONArray();for(Coin c:market){JSONObject o=new JSONObject();o.put("name",c.name);o.put("change",c.change);o.put("price",c.price);o.put("rsi",c.rsi);o.put("slope30",c.slope30);o.put("slope60",c.slope60);o.put("why",c.why);snapshot.put(o);}j.put("marketSnapshot",snapshot);j.put("running",running);j.put("autoOperate",autoOperate);j.put("systemStopped",systemStopped);j.put("rsiExitEnabled",rsiExitEnabled);j.put("lastEngineReset",lastEngineReset);j.put("allowEntries",allowEntries);j.put("leverage",leverage);j.put("maxPositions",maxPositions);j.put("perMargin",perMargin);j.put("totalMargin",totalMargin);j.put("takeRoe",takeRoe);j.put("stopRoe",stopRoe);j.put("atrEnabled",atrEnabled);j.put("trailingEnabled",trailingEnabled);j.put("atrMult",atrMult);j.put("trailingRoe",trailingRoe);j.put("dayStart",dayStart);j.put("dayStartEquity",dayStartEquity);j.put("blockedUntil",blockedUntil);j.put("cooldownUntil",cooldownUntil);j.put("lossStreak",lossStreak);j.put("closed",closed);j.put("wins",wins);j.put("grossWins",grossWins);j.put("grossLosses",grossLosses);j.put("maxDrawdown",maxDrawdown);j.put("highWater",highWater);JSONArray ps=new JSONArray();for(Position p:held){JSONObject o=new JSONObject();o.put("n",p.name);o.put("s",p.side);o.put("e",p.entry);o.put("q",p.qty);o.put("m",p.margin);o.put("stop",p.stop);o.put("take",p.take);o.put("high",p.high);o.put("low",p.low);o.put("entryTime",p.time);o.put("lastMarkTime",p.lastMarkTime);ps.put(o);}j.put("positions",ps);JSONArray ts=new JSONArray();for(Trade t:trades){JSONObject o=new JSONObject();o.put("n",t.name);o.put("s",t.side);o.put("r",t.reason);o.put("p",t.pnl);o.put("roe",t.roe);o.put("e",t.entry);o.put("x",t.exit);o.put("time",t.time);o.put("entryTime",t.entryTime);o.put("target",t.target);o.put("slippage",t.slippage);ts.put(o);}j.put("trades",ts);getSharedPreferences("v071",0).edit().putString("state",j.toString()).apply();}catch(Exception ignored){}}
 void load(){try{JSONObject j=new JSONObject(getSharedPreferences("v071",0).getString("state","{}"));cash=j.optDouble("cash",100);crossMode=j.optBoolean("crossMode",true);trendMode=j.optBoolean("trendMode",true);trendPullback=j.optBoolean("trendPullback",true);trendBreakout=j.optBoolean("trendBreakout",true);filterRsi=j.optBoolean("filterRsi",false);filter15m=j.optBoolean("filter15m",true);antiChase=j.optBoolean("antiChase",true);crossWindow=j.optInt("crossWindow",12);if(!getSharedPreferences("v071",0).getBoolean("v082_window12_migrated",false)){if(crossWindow==6)crossWindow=12;getSharedPreferences("v071",0).edit().putBoolean("v082_window12_migrated",true).apply();}crossVolume=j.optDouble("crossVolume",1.2);filterVolume=j.optBoolean("filterVolume",true);rsiLong=j.optInt("rsiLong",23);rsiShort=j.optInt("rsiShort",75);rsiExitLong=j.optInt("rsiExitLong",75);rsiExitShort=j.optInt("rsiExitShort",25);rsiExitEnabled=j.optBoolean("rsiExitEnabled",false);autoOperate=j.optBoolean("autoOperate",false);systemStopped=j.optBoolean("systemStopped",false);lastEngineReset=j.optLong("lastEngineReset",0);diagAnalyzed=j.optInt("diagAnalyzed",0);diagTrend=j.optInt("diagTrend",0);diagRsi=j.optInt("diagRsi",0);diagEligible=j.optInt("diagEligible",0);diagEntered=j.optInt("diagEntered",0);diagTime=j.optLong("diagTime",0);lastScan=j.optLong("lastScan",0);JSONArray snapshot=j.optJSONArray("marketSnapshot");if(snapshot!=null)for(int i=0;i<snapshot.length();i++){JSONObject o=snapshot.getJSONObject(i);Coin c=new Coin();c.name=o.optString("name");c.change=o.optDouble("change");c.price=o.optDouble("price");c.rsi=o.optDouble("rsi");c.slope30=o.optDouble("slope30");c.slope60=o.optDouble("slope60");c.why=o.optString("why");market.add(c);cache.put(c.name,c);}running=j.optBoolean("running",false);allowEntries=j.optBoolean("allowEntries",true);leverage=j.optInt("leverage",2);maxPositions=j.optInt("maxPositions",4);perMargin=j.optDouble("perMargin",.2);totalMargin=j.optDouble("totalMargin",.8);takeRoe=j.optDouble("takeRoe",.02);stopRoe=j.optDouble("stopRoe",.015);atrEnabled=j.optBoolean("atrEnabled",false);trailingEnabled=j.optBoolean("trailingEnabled",false);atrMult=j.optDouble("atrMult",2);trailingRoe=j.optDouble("trailingRoe",.008);dayStart=j.optLong("dayStart",0);dayStartEquity=j.optDouble("dayStartEquity",100);blockedUntil=j.optLong("blockedUntil",0);cooldownUntil=j.optLong("cooldownUntil",0);lossStreak=j.optInt("lossStreak",0);closed=j.optInt("closed",0);wins=j.optInt("wins",0);grossWins=j.optDouble("grossWins",0);grossLosses=j.optDouble("grossLosses",0);maxDrawdown=j.optDouble("maxDrawdown",0);highWater=j.optDouble("highWater",100);JSONArray ps=j.optJSONArray("positions");if(ps!=null)for(int i=0;i<ps.length();i++){JSONObject o=ps.getJSONObject(i);Position p=new Position(o.getString("n"),o.getString("s"),o.getDouble("e"),o.getDouble("q"),o.getDouble("m"));p.stop=o.getDouble("stop");p.take=o.getDouble("take");p.high=o.optDouble("high",p.entry);p.low=o.optDouble("low",p.entry);p.time=o.optLong("entryTime",p.time);p.lastMarkTime=o.optLong("lastMarkTime",0);held.add(p);}JSONArray ts=j.optJSONArray("trades");if(ts!=null)for(int i=0;i<ts.length();i++){JSONObject o=ts.getJSONObject(i);Trade t=new Trade(o.getString("n"),o.getString("s"),o.getString("r"),o.getDouble("p"),o.getDouble("roe"),o.getDouble("e"),o.getDouble("x"));t.time=o.getLong("time");t.entryTime=o.optLong("entryTime",0);t.target=o.optDouble("target",0);t.slippage=o.optDouble("slippage",0);trades.add(t);}}catch(Exception ignored){}}
 @Override protected void onPause(){foreground=false;super.onPause();save();if(running&&!systemStopped){try{Intent i=new Intent(this,AnalysisService.class);if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){message="백그라운드 시작 제한: "+e.getMessage();}}}
 @Override protected void onResume(){super.onResume();foreground=true;stopService(new Intent(this,AnalysisService.class));if(root!=null){held.clear();trades.clear();market.clear();cache.clear();load();render();}}
 @Override protected void onDestroy(){destroyed=true;handler.removeCallbacks(loop);worker.shutdownNow();super.onDestroy();}
}
