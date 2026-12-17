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

/** V0.85 BLUE. Simulated trades only; never sends exchange orders. */
public class MainActivity extends Activity {
 static final int BG=0xff0b1322, PANEL=0xff19283d, FG=0xffedf3fc, GREEN=0xff37d0a3, RED=0xfff16a82, DIM=0xff9daec6, GOLD=0xffffc45a;
 final Handler handler=new Handler(Looper.getMainLooper()); final ExecutorService worker=Executors.newSingleThreadExecutor();
 final ArrayList<Coin> market=new ArrayList<>();final HashMap<String,Coin> cache=new HashMap<>();final ArrayList<Position> held=new ArrayList<>();final ArrayList<Trade> trades=new ArrayList<>();final ArrayList<Double> equityCurve=new ArrayList<>();
 LinearLayout root,content,nav;String page="홈",symbol="BTCUSDT",overlay="EMA",message="대기",chartInterval="5m",indicator1="VOL",indicator2="MACD";boolean crossMode=true,filterRsi=true,filter15m=true,antiChase=true,filterVolume=true;int crossWindow=12;double crossVolume=1.2;boolean running=false,allowEntries=true,rsiExitEnabled=false,autoOperate=false,systemStopped=false,scanning=false,atrEnabled=false,trailingEnabled=true;long lastRiskPoll=0,lastCrossPoll=0,lastScan=0,lastCandleScan=-1,lastEngineReset=0,cooldownUntil=0,blockedUntil=0,lastEntryMinute=-1;int leverage=2,maxPositions=4,lossStreak=0;int rsiLong=23,rsiShort=75,rsiExitLong=75,rsiExitShort=25;double perMargin=.20,totalMargin=.80,takeRoe=.02,stopRoe=.015,atrMult=2.0,trailingRoe=.02,trailingActivation=.04,cash=100,dayStartEquity=100,initialEquity=100;long dayStart=0;int diagTrend=0,diagRsi=0,diagEligible=0,diagEntered=0,diagAnalyzed=0;long diagTime=0;int closed=0,wins=0;double grossWins=0,grossLosses=0,maxDrawdown=0,highWater=100;boolean destroyed=false,chartLoading=false,marketLoading=false;long marketFetched=0;String marketReadError="";volatile boolean foreground=true;static final String[] WATCH={"BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT","BNBUSDT","DOGEUSDT","ADAUSDT","LINKUSDT","AVAXUSDT","LTCUSDT","TRXUSDT","XLMUSDT"};long rankingHour=-1;final ArrayList<Coin> ranked=new ArrayList<>();
 static class Coin {String name,signal="관망",why="대기";double e5_20,e5_50,e15_20,e15_50,e7_5,e99_5,e7_15,e99_15,ma99Gap,difValue,deaValue;double diPlus,diMinus,adx,adxPrev;boolean marketOk;double price,change,volume,rsi,ma30,ma60,slope30,slope60,atr,volumeRatio,macdHist,macdDelta;double[] close,open,high,low,rsis,volumes;long updated,candleTime;int longScore,shortScore;String longChecks="",shortChecks="",blockReason="";long emaCrossTime=0;String crossStatus="",longFilterDetail="",shortFilterDetail="";}
 static class Position {String name,side;double entry,qty,margin,stop,take,high,low,peakRoe;boolean trailArmed;long lastExitBar;double prevExitDif=Double.NaN,prevExitDea=Double.NaN;long time,lastMarkTime;Position(String n,String s,double e,double q,double m){name=n;side=s;entry=e;qty=q;margin=m;high=e;low=e;time=System.currentTimeMillis();}}
 static class Trade {String origin="AUTO";String name,side,reason;double pnl,roe,entry,exit,target,slippage;long time,entryTime;Trade(String n,String s,String r,double p,double rr,double en,double ex){name=n;side=s;reason=r;pnl=p;roe=rr;entry=en;exit=ex;time=System.currentTimeMillis();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);load();createChannel();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7);render();handler.post(loop);}
 long lastUiRefresh=0;
 final Runnable loop=new Runnable(){public void run(){if(destroyed)return;
 if(foreground&&System.currentTimeMillis()-lastUiRefresh>=10000L){
 lastUiRefresh=System.currentTimeMillis();
 if(!"설정".equals(page)&&!"차트".equals(page)){held.clear();trades.clear();market.clear();cache.clear();load();if("시장".equals(page))loadReadonlyMarket();render();}
 }
 handler.postDelayed(this,2000);
 }};
 String get(String path) throws Exception {return BinanceNetwork.get(this,path,"chart");}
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
 // V0.84: confirmed 5m MACD cross with aligned 5m/15m EMA trend.
 void crossAnalyze(Coin c)throws Exception{
 JSONArray k5=candles(c.name,"5m",130),k15=candles(c.name,"15m",75);
 int n=k5.length()-1;if(n<70)throw new IOException("5m 확정봉 부족");
 double[] x=closes(k5,true),e20=ema(x,20),e50=ema(x,50),a=ema(x,12),b=ema(x,26);
 double[] dif=new double[n];for(int i=0;i<n;i++)dif[i]=a[i]-b[i];
 double[] dea=ema(dif,9),t=closes(k15,true),t20=ema(t,20),t50=ema(t,50);
 c.candleTime=k5.getJSONArray(n-1).getLong(0);c.close=x;c.price=x[n-1];c.change=100*(x[n-1]/x[n-2]-1);c.rsi=rsi(x)[n-1];
 c.ma30=e20[n-1];c.ma60=e50[n-1];c.slope30=e20[n-1]-e50[n-1];c.slope60=t20[t20.length-1]-t50[t50.length-1];
 c.macdHist=dif[n-1]-dea[n-1];c.macdDelta=c.macdHist-(dif[n-2]-dea[n-2]);
 boolean up=c.slope30>0&&c.slope60>0,down=c.slope30<0&&c.slope60<0;
 boolean gold=dif[n-2]<=dea[n-2]&&dif[n-1]>dea[n-1],dead=dif[n-2]>=dea[n-2]&&dif[n-1]<dea[n-1];
 c.signal=up&&gold?"LONG":down&&dead?"SHORT":"관망";
 c.longScore=(up?2:0)+(gold?2:0);c.shortScore=(down?2:0)+(dead?2:0);
 c.longChecks="5m EMA "+(c.slope30>0?"✓":"×")+" · 15m EMA "+(c.slope60>0?"✓":"×")+" · MACD 골든 "+(gold?"✓":"×");
 c.shortChecks="5m EMA "+(c.slope30<0?"✓":"×")+" · 15m EMA "+(c.slope60<0?"✓":"×")+" · MACD 데드 "+(dead?"✓":"×");
 c.crossStatus="MACD "+(gold?"골든":dead?"데드":"대기")+" · DIF "+fmt(dif[n-1]);
 c.longFilterDetail=c.longChecks;c.shortFilterDetail=c.shortChecks;c.why=c.crossStatus+" · EMA 5m/15m "+(up?"상승":down?"하락":"불일치");
 c.updated=System.currentTimeMillis();
 }
 void scan()throws Exception{
 ArrayList<Coin> analyzed=new ArrayList<>();int failures=0;
 for(String name:WATCH){if(!foreground)return;Coin c=new Coin();c.name=name;
  try{crossAnalyze(c);analyzed.add(c);cache.put(name,c);}catch(Exception e){failures++;message="분석 "+analyzed.size()+"/12 · "+name+" 오류 "+e.getMessage();}
 }
 if(!foreground)return;
 market.clear();market.addAll(analyzed);refreshDay();updateHeld();if(lastEngineReset==0)lastEngineReset=System.currentTimeMillis();if(System.currentTimeMillis()-lastEngineReset>=21600000L){cache.clear();for(Coin c:analyzed)cache.put(c.name,c);lastEngineReset=System.currentTimeMillis();message="6시간 분석 엔진 캐시 재초기화";}
 int trend=0,signalCount=0,eligibleCount=0,enteredCount=0;
 boolean entryOpen=running&&!systemStopped&&allowEntries&&System.currentTimeMillis()>=cooldownUntil&&System.currentTimeMillis()>=blockedUntil;
 // Confirmed exchange candle timestamp used for deduplication.
 for(Coin c:analyzed){
  if(c.slope30*c.slope60>0)trend++;
  if("LONG".equals(c.signal)||"SHORT".equals(c.signal)){signalCount++;boolean duplicate=false;
   for(Position p:held)if(p.name.equals(c.name))duplicate=true;
   if(System.currentTimeMillis()<getSharedPreferences("v071",0).getLong("ban_"+c.name+"_"+c.signal,0))duplicate=true;
   if(entryOpen&&!duplicate&&held.size()<maxPositions&&c.candleTime>getSharedPreferences("v071",0).getLong("lastSignal_"+c.name+"_"+c.signal,-1)){
    eligibleCount++;int before=held.size();enter(c);if(held.size()>before){enteredCount++;getSharedPreferences("v071",0).edit().putLong("lastSignal_"+c.name+"_"+c.signal,c.candleTime).apply();}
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
 p.take=0;p.stop=entry*(1-dir*stopRoe/leverage);
 if(atrEnabled){try{double av=atr14(candles(c.name,"5m",18));if(av>0){p.stop=dir>0?Math.max(p.stop,entry-atrMult*av):Math.min(p.stop,entry+atrMult*av);p.take=entry+dir*atrMult*2*av;}}catch(Exception ignored){}}
 held.add(p);lastEntryMinute=minute;notifyEntry(p);save();}
 double atr14(JSONArray bars)throws Exception{int n=bars.length()-1;if(n<15)return 0;double sum=0;for(int i=n-14;i<n;i++){JSONArray z=bars.getJSONArray(i);double prev=bars.getJSONArray(i-1).getDouble(4);sum+=Math.max(z.getDouble(2)-z.getDouble(3),Math.max(Math.abs(z.getDouble(2)-prev),Math.abs(z.getDouble(3)-prev)));}return sum/14;}
 double ticker(String sym)throws Exception{double v=new JSONObject(get("/fapi/v1/ticker/price?symbol="+sym)).getDouble("price");if(!Double.isFinite(v)||v<=0)throw new IOException("ticker invalid");return v;}
 String macdExit(Position p)throws Exception{
 JSONArray m1=candles(p.name,"1m",3);int last=m1.length()-2;if(last<0)return null;
 long bar=m1.getJSONArray(last).getLong(0);if(bar<=p.lastExitBar)return null;
 JSONArray m5=candles(p.name,"5m",130);int n=m5.length()-1;if(n<70)return null;
 double[] x=Arrays.copyOf(closes(m5,true),n+1);x[n]=m1.getJSONArray(last).getDouble(4);
 double[] a=ema(x,12),b=ema(x,26),dif=new double[n+1];for(int i=0;i<=n;i++)dif[i]=a[i]-b[i];double[] dea=ema(dif,9);
 boolean isLong="LONG".equals(p.side);
 boolean cross=isLong?(Double.isFinite(p.prevExitDif)&&p.prevExitDif>=p.prevExitDea&&dif[n]<dea[n]):(Double.isFinite(p.prevExitDif)&&p.prevExitDif<=p.prevExitDea&&dif[n]>dea[n]);
 boolean zero=isLong?(Double.isFinite(p.prevExitDif)&&p.prevExitDif>=0&&dif[n]<0):(Double.isFinite(p.prevExitDif)&&p.prevExitDif<=0&&dif[n]>0);
 p.lastExitBar=bar;p.prevExitDif=dif[n];p.prevExitDea=dea[n];
 if(isLong){if((cross&&dif[n]<0)||zero)return cross?"MACD 0선 아래 데드":"MACD 0선 하향";}
 else{if((cross&&dif[n]>0)||zero)return cross?"MACD 0선 위 골든":"MACD 0선 상향";}
 return null;
 }
 void updateHeld(){
 for(Position p:new ArrayList<>(held)){try{
 double mark=ticker(p.name),dir="LONG".equals(p.side)?1:-1;Coin c=cache.get(p.name);if(c!=null)c.price=mark;
 p.lastMarkTime=System.currentTimeMillis();p.high=Math.max(p.high,mark);p.low=Math.min(p.low,mark);
 double roe=dir*(mark-p.entry)/p.entry*leverage;p.peakRoe=Math.max(p.peakRoe,roe);
 if(trailingEnabled&&p.peakRoe>=trailingActivation)p.trailArmed=true;
 boolean stop=roe<=-stopRoe,trail=trailingEnabled&&p.trailArmed&&roe<=p.peakRoe-trailingRoe;
 boolean take=atrEnabled&&p.take>0&&(dir>0?mark>=p.take:mark<=p.take);
 if(stop||trail||take){exit(p,mark,stop?"비상손절":trail?"수익보호 트레일링":"ATR 익절");continue;}
 String why=macdExit(p);if(why!=null)exit(p,mark,why);
 }catch(Exception e){message="보유 감시 실패 "+p.name+" · "+e.getMessage();}}
 }
 void exit(Position p,double marketPrice,String reason){if(!held.remove(p))return;double exit=marketPrice*("LONG".equals(p.side)?.9998:1.0002),d="LONG".equals(p.side)?1:-1;double gross=(exit-p.entry)*p.qty*d,fee=(p.entry+exit)*p.qty*.0005,net=gross-fee;cash+=net;double roe=net/p.margin;Trade t=new Trade(p.name,p.side,reason,net,roe,p.entry,exit);t.entryTime=p.time;t.target=reason.contains("손절")?p.stop:reason.contains("익절")?p.take:marketPrice;t.slippage=("LONG".equals(p.side)?marketPrice-exit:exit-marketPrice)/marketPrice*100;trades.add(0,t);if(trades.size()>500)trades.remove(trades.size()-1);closed++;if(net>0){wins++;grossWins+=net;}else grossLosses+=-net;if(reason.contains("손절")){String key="ban_"+p.name+"_"+p.side;android.content.SharedPreferences sp=getSharedPreferences("v071",0);int count=sp.getInt("loss_"+p.name+"_"+p.side,0)+1;long delay=3600000L;sp.edit().putInt("loss_"+p.name+"_"+p.side,count).putLong(key,System.currentTimeMillis()+delay).commit();lossStreak++;if(lossStreak>=4){cooldownUntil=System.currentTimeMillis()+900000L;lossStreak=0;}}else {lossStreak=0;getSharedPreferences("v071",0).edit().putInt("loss_"+p.name+"_"+p.side,0).apply();}save();}
 double equity(){double eq=cash;for(Position p:held){Coin c=cache.get(p.name);if(c!=null)eq+=(c.price-p.entry)*p.qty*("LONG".equals(p.side)?1:-1);}return eq;}
 void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel("entries","모의 진입 알림",NotificationManager.IMPORTANCE_HIGH);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
 void notifyEntry(Position p){try{Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"entries"):new Notification.Builder(this);b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("V0.84 MACD 모의 "+p.side+" 진입").setContentText(p.name+" @ "+fmt(p.entry)).setAutoCancel(true);Intent open=new Intent(this,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);PendingIntent tap=PendingIntent.getActivity(this,(int)(System.currentTimeMillis()%Integer.MAX_VALUE),open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(tap);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify((int)(System.currentTimeMillis()%Integer.MAX_VALUE),b.build());}catch(Exception ignored){}}
 String fmt(double n){return String.format(Locale.US,"%.4f",n);}String pct(double n){return String.format(Locale.US,"%+.2f%%",n*100);}String stamp(long n){return new SimpleDateFormat("MM-dd HH:mm",Locale.KOREA).format(new Date(n));}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(10,10,10,10);return t;}
 void btn(LinearLayout row,String label,Runnable f){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(13);b.setText(label);b.setTextColor(FG);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(label.startsWith("●")?0xff087f70:0xff30425c);bg.setCornerRadius(18f*getResources().getDisplayMetrics().density);b.setBackground(bg);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(4,4,4,4);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,56,1f);bp.setMargins(5,5,5,5);row.addView(b,bp);b.setOnClickListener(v->f.run());}
 void title(String s){TextView t=text(s,17,GREEN);t.setBackgroundColor(PANEL);content.addView(t);}
 void render(){if(destroyed)return;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setOnApplyWindowInsetsListener((view,insets)->{int top=insets.getSystemWindowInsetTop(),bottom=insets.getSystemWindowInsetBottom();view.setPadding(0,top,0,bottom);return insets;});setContentView(root);root.requestApplyInsets();root.addView(text("SCALPER / PRO   V0.85 BLUE",25,RED));root.addView(text("모의 Binance Futures · "+(running?"분석 중":"분석 중지")+" · "+message,11,DIM));if(systemStopped)root.addView(text("■ 시스템 정지됨 · 사용자가 직접 재개해야 합니다",15,RED));ScrollView scroll=new ScrollView(this);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=new LinearLayout(this);content.setPadding(8,2,8,2);content.setOrientation(LinearLayout.VERTICAL);scroll.setFillViewport(true);scroll.addView(content,new android.widget.ScrollView.LayoutParams(-1,-2));switch(page){case "홈":home();break;case "차트":chart();break;case "시장":scanner();break;case "기록":records();break;default:settings();}nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setBackgroundColor(PANEL);nav.setMinimumHeight(60);root.addView(nav,new LinearLayout.LayoutParams(-1,60));for(String s:new String[]{"홈","차트","시장","기록","설정"}){TextView v=text(s,12,page.equals(s)?GREEN:FG);v.setGravity(Gravity.CENTER);nav.addView(v,new LinearLayout.LayoutParams(0,60,1));v.setOnClickListener(w->{page=s;render();});}}
 void networkPanel(){
 android.content.SharedPreferences p=getSharedPreferences("v071",0);
 long ok=p.getLong("engineLastOk",0);
 String err=p.getString("engineNetError","");
 String serviceErr=p.getString("serviceError","");
 int retry=p.getInt("engineRetry",0);
 android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
 android.net.NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
 String link=cap==null?"연결 없음":cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)?"모바일 연결":cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi 연결":"네트워크 연결";
 title("네트워크 연결 상태");
 content.addView(text("모바일 네트워크 · "+link,12,cap==null?RED:GREEN));
 boolean fresh=ok>0&&System.currentTimeMillis()-ok<120000;
 TextView apiStatus=text("바이낸스 API · "+(!err.isEmpty()?err:fresh?"정상":"수신 대기")+"  (상세 보기)",12,!err.isEmpty()?RED:fresh?GREEN:DIM);
 content.addView(apiStatus);
 apiStatus.setOnClickListener(v->showNetworkDiagnostics());
 LinearLayout diagActions=new LinearLayout(this);content.addView(diagActions);
 btn(diagActions,"오류 상세",()->showNetworkDiagnostics());
 btn(diagActions,"API 연결 검사 (매매 정지 유지)",()->runNetworkProbe());
 content.addView(text("자동 재접속 · "+(retry<0?"다음 분석 대기":retry>0?retry+"/2회 재시도 중":"대기"),12,retry!=0?0xffe6b85c:DIM));
 content.addView(text("마지막 정상 수신 · "+(ok==0?"없음":stamp(ok)),12,DIM));
 long started=p.getLong("engineSessionStart",0),active=p.getLong("engineActiveMillis",0),outage=p.getLong("engineOutageTotalMillis",0),lastOutage=p.getLong("engineLastOutageMillis",0);
 content.addView(text("엔진 첫 가동 · "+(started==0?"기록 없음":stamp(started))+" · 누적 실제 실행 "+(active/60000)+"분",12,DIM));
 content.addView(text("통신 장애 누적 "+(outage/60000)+"분 · 최근 복구 장애 "+(lastOutage/60000)+"분",12,DIM));
 if(!serviceErr.isEmpty())content.addView(text("분석 오류 · "+serviceErr,12,RED));
 if(!err.isEmpty()||!fresh)content.addView(text("최신 데이터 확인 전 진입 보류 · 통신 복구 대기",12,RED));
 }
 void showNetworkDiagnostics(){
 android.content.SharedPreferences p=getSharedPreferences("v071",0);
 StringBuilder b=new StringBuilder();
 for(String prefix:new String[]{"engine","chart","diag"}){
  b.append("\n[").append(prefix).append("]\n");
  b.append("상태: ").append(p.getString(prefix+"NetError","없음")).append("\n");
  b.append("상세: ").append(p.getString(prefix+"NetDetail","없음")).append("\n");
  b.append("API: ").append(p.getString(prefix+"NetEndpoint","없음")).append("\n");
  b.append("시도: ").append(p.getInt(prefix+"NetAttempt",0)).append("\n");
  long failed=p.getLong(prefix+"NetFailureTime",0),ok=p.getLong(prefix+"LastOk",0);
  b.append("마지막 오류: ").append(failed==0?"없음":stamp(failed)).append("\n");
  b.append("마지막 성공: ").append(ok==0?"없음":stamp(ok)).append("\n");
 }
 new AlertDialog.Builder(this).setTitle("네트워크 상세 진단 · #118")
  .setMessage(b.toString()).setPositiveButton("닫기",null).show();
 }
 void runNetworkProbe(){
 new AlertDialog.Builder(this).setTitle("읽기 전용 통신 검사")
  .setMessage("모의매매 엔진과 거래 기록은 변경하지 않습니다. Binance 공개 API 3개를 조회할까요?")
  .setNegativeButton("취소",null).setPositiveButton("검사", (d,w)->{
   Toast.makeText(this,"API 진단 중 · 매매 정지 유지",Toast.LENGTH_SHORT).show();
   worker.execute(()->{
    StringBuilder result=new StringBuilder();
    String[] paths={"/fapi/v1/ping","/fapi/v1/ticker/price?symbol=BTCUSDT","/fapi/v1/klines?symbol=BTCUSDT&interval=5m&limit=5"};
    for(String path:paths){
     try{
      String response=BinanceNetwork.get(this,path,"diag");
      result.append(path.split("\\?")[0]).append(": 정상 (").append(response.length()).append("자)\n");
     }catch(Exception e){
      result.append(path.split("\\?")[0]).append(": ").append(e.getClass().getSimpleName()).append("\n");
     }
    }
    handler.post(()->{if(!destroyed)new AlertDialog.Builder(this).setTitle("API 진단 결과 · 매매 정지 유지")
     .setMessage(result.toString()).setNeutralButton("오류 상세",(d2,w2)->showNetworkDiagnostics())
     .setPositiveButton("닫기",null).show();});
   });
  }).show();
 }
 void home(){networkPanel();title("PAPER TRADING · 계좌 현황");double eq=equity();LinearLayout accountCard=new LinearLayout(this);accountCard.setOrientation(LinearLayout.VERTICAL);accountCard.setPadding(14,16,14,16);android.graphics.drawable.GradientDrawable accountBg=new android.graphics.drawable.GradientDrawable();accountBg.setColor(PANEL);accountBg.setCornerRadius(22f*getResources().getDisplayMetrics().density);accountCard.setBackground(accountBg);content.addView(accountCard,new LinearLayout.LayoutParams(-1,-2));accountCard.addView(text(fmt(eq)+" USDT",29,FG));content.addView(text("누적 "+pct((eq-initialEquity)/initialEquity)+" · 거래 "+closed+"회 · 승률 "+(closed==0?"--":fmt(wins*100.0/closed)+"%"),13,eq>=initialEquity?GREEN:RED));content.addView(text("잔액 "+fmt(cash)+" · 보유 "+held.size()+"/"+maxPositions+" · 증거금 "+fmt(usedMargin())+" · MDD "+pct(maxDrawdown),13,DIM));content.addView(text("09시 기준 일 수익률 "+(dayStartEquity>0?pct((eq-dayStartEquity)/dayStartEquity):"--")+" · 당일 증감 "+fmt(eq-dayStartEquity)+" USDT",13,eq>=dayStartEquity?GREEN:RED));
 content.addView(text("PF "+(grossLosses==0?"--":fmt(grossWins/grossLosses))+" · 09시 기준 "+fmt(dayStartEquity)+" · "+(running?"자동분석 실행 중":"분석 정지"),13,DIM));LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);actions.setMinimumWidth(getResources().getDisplayMetrics().widthPixels-16);content.addView(actions,new LinearLayout.LayoutParams(-1,68));btn(actions,running?"분석 중지":"시작",()->{running=!running;if(running){systemStopped=false;allowEntries=true;}else autoOperate=false;save();syncMonitor();render();});btn(actions,allowEntries?"진입 중지":"진입 재개",()->{allowEntries=!allowEntries;if(allowEntries){running=true;systemStopped=false;}save();syncMonitor();render();});content.addView(text("실시간 데이터 · "+message+" · 신규진입 "+(allowEntries?"허용":"중지"),12,DIM));content.addView(text("마지막 분석 "+(lastScan==0?"기록 없음":stamp(lastScan))+" · "+(running?"분석 실행 설정":"분석 중지 설정")+" · 백그라운드 포지션 감시 시각 "+(getSharedPreferences("v071",0).getLong("serviceHeartbeat",0)==0?"없음":stamp(getSharedPreferences("v071",0).getLong("serviceHeartbeat",0)))+"",12,DIM));
 title("V0.85 BLUE · MACD 진입 진단");
 content.addView(text(diagTime==0?"첫 분석 완료 후 표시":("분석 "+diagAnalyzed+"/12 · EMA 방향 일치 "+diagTrend+" · MACD 교차 진입 신호 "+diagRsi+" · 진입 가능 "+diagEligible+" · 모의진입 "+diagEntered),14,FG));
 content.addView(text("5분 확정 MACD 교차 + 5분/15분 EMA20/50 방향 일치 · RSI/거래량 추가 필터 없음",12,DIM));
 content.addView(text(diagTime==0?"":"마지막 진단 "+stamp(diagTime),12,DIM));
 if(System.currentTimeMillis()<cooldownUntil||System.currentTimeMillis()<blockedUntil)content.addView(text("신규 진입 제한: "+stamp(Math.max(cooldownUntil,blockedUntil))+"까지 (분석·기록은 계속 가능)",13,RED));title("보유 포지션 · 터치 시 바이낸스 선물 차트");if(held.isEmpty())content.addView(text("보유 포지션 없음",14,DIM));for(Position p:new ArrayList<>(held)){Coin c=cache.get(p.name);double price=c==null?p.entry:c.price;TextView t=text(p.name+"  "+p.side+"  "+pct((price-p.entry)/p.entry*("LONG".equals(p.side)?leverage:-leverage))+"\n진입시각 "+stamp(p.time)+" · 보유 "+Math.max(0,(System.currentTimeMillis()-p.time)/60000L)+"분"+"\n진입 "+fmt(p.entry)+"  현재 "+fmt(price)+"\n최고 ROE "+pct(p.peakRoe)+" · 트레일링 "+(p.trailArmed?"활성":"대기")+"\n익절 "+fmt(p.take)+"  손절 "+fmt(p.stop),14,"LONG".equals(p.side)?GREEN:RED);content.addView(t);t.setOnClickListener(v->openBinanceFutures(p.name));Button b=new Button(this);b.setText(p.name+" 개별 모의청산");content.addView(b);b.setOnClickListener(v->new AlertDialog.Builder(this).setMessage(p.name+" 포지션을 모의 시장가로 청산할까요?").setNegativeButton("취소",null).setPositiveButton("청산",(d,w)->{exit(p,price,"수동청산");render();}).show());}}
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
 String slopeMark(double v){return v>0?"↗":v<0?"↘":"→";}
 String slopeLine(String tf,double a,double b){return tf+" EMA20 "+slopeMark(a)+String.format(Locale.US,"%+.3f%%",a)+" · EMA50 "+slopeMark(b)+String.format(Locale.US,"%+.3f%%",b);}
 void requestManual(Coin c,String side){
 boolean up=c.e5_20>0&&c.e5_50>0&&c.e15_20>0&&c.e15_50>0;
 boolean down=c.e5_20<0&&c.e5_50<0&&c.e15_20<0&&c.e15_50<0;
 if(!("LONG".equals(side)?up:down)){new AlertDialog.Builder(this).setMessage("5분/15분 EMA20·50 기울기 불일치").setPositiveButton("확인",null).show();return;}
 new AlertDialog.Builder(this).setTitle("V0.85 모의 수동 "+side).setMessage(c.name+" · 4개 EMA 기울기 확인 후 진입 요청\nMACD 교차·정배열은 수동진입에서 면제됩니다.\n실제 주문은 발생하지 않습니다.").setNegativeButton("취소",null).setPositiveButton("모의 진입 요청",(d,w)->{
 try{JSONObject req=new JSONObject();req.put("name",c.name);req.put("side",side);getSharedPreferences("v071",0).edit().putString("manualRequest",req.toString()).commit();message="수동진입 요청 · 서비스에서 최신 확정봉 재검증";render();}catch(Exception e){message=e.getMessage();}
 }).show();
 }

 void loadReadonlyMarket(){
  try{
   android.content.SharedPreferences pref=getSharedPreferences("v071",0);
   JSONArray a=new JSONArray(pref.getString("readonlyMarket","[]"));
   if(a.length()==0)return;
   marketFetched=pref.getLong("readonlyMarketTime",0);market.clear();
   for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Coin c=new Coin();
    c.name=o.getString("name");c.price=o.optDouble("price");c.change=o.optDouble("change");c.rsi=o.optDouble("rsi");
    c.e5_20=o.optDouble("e5_20");c.e5_50=o.optDouble("e5_50");c.e15_20=o.optDouble("e15_20");c.e15_50=o.optDouble("e15_50");
    c.slope30=o.optDouble("slope30");c.slope60=o.optDouble("slope60");c.e7_5=o.optDouble("ema7_5");c.e99_5=o.optDouble("ema99_5");c.e7_15=o.optDouble("ema7_15");c.e99_15=o.optDouble("ema99_15");
    c.ma99Gap=o.optDouble("ma99Gap");c.difValue=o.optDouble("dif");c.deaValue=o.optDouble("dea");c.macdHist=o.optDouble("macdHist");
    c.diPlus=o.optDouble("diPlus");c.diMinus=o.optDouble("diMinus");c.adx=o.optDouble("adx");c.adxPrev=o.optDouble("adxPrev");c.marketOk=o.optBoolean("marketOk");
    c.signal=o.optString("signal");c.longScore=o.optInt("longScore");c.shortScore=o.optInt("shortScore");c.why=o.optString("why");c.updated=o.optLong("updated");market.add(c);
   }
  }catch(Exception e){marketReadError=e.toString();}
 }
 void refreshReadonlyMarket(){
  if(marketLoading)return;marketLoading=true;marketReadError="";
  worker.execute(()->{
   JSONArray out=new JSONArray();String err="";AnalysisService calc=new AnalysisService();
   for(String name:WATCH){
    if(destroyed)break;
    try{
     JSONArray k5=new JSONArray(BinanceNetwork.get(this,"/fapi/v1/klines?symbol="+name+"&interval=5m&limit=130","market"));
     JSONArray k15=new JSONArray(BinanceNetwork.get(this,"/fapi/v1/klines?symbol="+name+"&interval=15m&limit=130","market"));
     double[] x=calc.closes(k5),t=calc.closes(k15);int n=x.length-1,nt=t.length-1;
     double[] a=calc.ema(x,20),bb=calc.ema(x,50),c=calc.ema(t,20),d=calc.ema(t,50),dif=calc.dif(x),sig=calc.ema(dif,9),ma=calc.ema(x,99);
     boolean up=a[n]>bb[n]&&c[nt]>d[nt],down=a[n]<bb[n]&&c[nt]<d[nt];
     boolean gold=dif[n-1]<=sig[n-1]&&dif[n]>sig[n],dead=dif[n-1]>=sig[n-1]&&dif[n]<sig[n];
     String side=up&&gold?"LONG":down&&dead?"SHORT":"관망";
     boolean ok=calc.regime(side,k5,k15,x,t,a,bb,c,d,dif,sig,System.currentTimeMillis());
     double[] di=calc.dmi(k15);JSONObject o=new JSONObject();
     o.put("name",name);o.put("price",x[n]);o.put("change",100*(x[n]/x[n-1]-1));o.put("rsi",calc.rsi14(x));
     o.put("slope30",a[n]-bb[n]);o.put("slope60",c[nt]-d[nt]);
     o.put("e5_20",100*(a[n]-a[n-1])/a[n-1]);o.put("e5_50",100*(bb[n]-bb[n-1])/bb[n-1]);
     o.put("e15_20",100*(c[nt]-c[nt-1])/c[nt-1]);o.put("e15_50",100*(d[nt]-d[nt-1])/d[nt-1]);
     o.put("ema7_5",calc.ema(x,7)[n]);o.put("ema99_5",ma[n]);o.put("ema7_15",calc.ema(t,7)[nt]);o.put("ema99_15",calc.ema(t,99)[nt]);
     o.put("ma99Gap",100*(x[n]-ma[n])/ma[n]);o.put("dif",dif[n]);o.put("dea",sig[n]);o.put("macdHist",dif[n]-sig[n]);
     o.put("diPlus",di[0]);o.put("diMinus",di[1]);o.put("adx",di[2]);o.put("adxPrev",di[3]);o.put("marketOk",ok);
     o.put("signal",side);o.put("longScore",(up?2:0)+(gold?2:0));o.put("shortScore",(down?2:0)+(dead?2:0));
     o.put("why",side.equals("관망")?"MACD 교차/EMA 배열 불일치":ok?"추세 필터 통과":"ADX·DI·EMA99·RSI·최신봉 조건 미충족");
     o.put("updated",System.currentTimeMillis());out.put(o);
    }catch(Exception e){err=name+": "+e.getClass().getSimpleName();}
   }
   String finalErr=err;
   if(out.length()>0)getSharedPreferences("v071",0).edit().putString("readonlyMarket",out.toString()).putLong("readonlyMarketTime",System.currentTimeMillis()).apply();
   handler.post(()->{marketLoading=false;marketReadError=finalErr;if(!destroyed){loadReadonlyMarket();if(page.equals("시장"))render();}});
  });
 }
 void scanner(){title("V0.85 BLUE · 시장 스캐너 (12종목)");if(marketFetched==0)loadReadonlyMarket();Button refresh=new Button(this);refresh.setText(marketLoading?"조회 진행 중 (매매 정지 유지)":"시장 새로고침 · 읽기 전용");refresh.setEnabled(!marketLoading);content.addView(refresh);refresh.setOnClickListener(v->refreshReadonlyMarket());content.addView(text("엔진과 독립 조회 · 마지막 조회 "+(marketFetched==0?"없음":stamp(marketFetched)),12,DIM));if(!marketReadError.isEmpty())content.addView(text("일부 조회 실패 "+marketReadError,12,RED));if(marketFetched==0&&!marketLoading)refreshReadonlyMarket();
 content.addView(text("자동 MACD 전략 유지 · 수동진입은 5m/15m EMA20·50 기울기 4개 일치",12,DIM));
 String result=getSharedPreferences("v071",0).getString("manualResult","");if(!result.isEmpty())content.addView(text(result,13,GOLD));
 for(Coin c:market){
 LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(14,12,14,12);card.setBackgroundColor(PANEL);
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,5,0,5);content.addView(card,lp);
 LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);card.addView(head,new LinearLayout.LayoutParams(-1,-2));
 head.addView(text(c.name,18,FG),new LinearLayout.LayoutParams(0,-2,1));
 head.addView(text(String.format(Locale.US,"%+.2f%% (5m)",c.change),13,c.change>=0?GREEN:RED));
 card.addView(text("가격 "+fmt(c.price)+" USDT · "+c.signal,13,FG));
 card.addView(text(slopeLine("5m",c.e5_20,c.e5_50),12,DIM));
 card.addView(text(slopeLine("15m",c.e15_20,c.e15_50),12,DIM));
 card.addView(text("EMA 배열 5m "+(c.slope30>0?"정배열":"역배열")+" / 15m "+(c.slope60>0?"정배열":"역배열"),11,DIM));
 card.addView(text(String.format(Locale.US,"MACD DIF %+.6f · DEA %+.6f · HIST %+.6f",c.difValue,c.deaValue,c.macdHist),12,GOLD));
 card.addView(text(String.format(Locale.US,"RSI(14) %.1f · 거래량 %.2f배 (진입 필터 제외)",c.rsi,c.volumeRatio),12,DIM));
 int l=c.longScore,sh=c.shortScore;
 card.addView(text("LONG "+l+"/4  "+(l>=4?"████":"██")+"░░ · SHORT "+sh+"/4 "+(sh>=4?"████":"██")+"░░",12,DIM));
 android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(4);bar.setProgress(Math.max(l,sh));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(l>=sh?GREEN:RED));card.addView(bar,new LinearLayout.LayoutParams(-1,8));
 boolean up=c.e5_20>0&&c.e5_50>0&&c.e15_20>0&&c.e15_50>0,down=c.e5_20<0&&c.e5_50<0&&c.e15_20<0&&c.e15_50<0;
 LinearLayout actions=new LinearLayout(this);card.addView(actions);
 Button longBtn=new Button(this);longBtn.setText("수동 LONG");longBtn.setEnabled(up&&running&&!systemStopped&&allowEntries);actions.addView(longBtn,new LinearLayout.LayoutParams(0,-2,1));longBtn.setOnClickListener(v->requestManual(c,"LONG"));
 Button shortBtn=new Button(this);shortBtn.setText("수동 SHORT");shortBtn.setEnabled(down&&running&&!systemStopped&&allowEntries);actions.addView(shortBtn,new LinearLayout.LayoutParams(0,-2,1));shortBtn.setOnClickListener(v->requestManual(c,"SHORT"));
 boolean locked=getSharedPreferences("v071",0).getBoolean("lock_"+c.name,false);
 Button lock=new Button(this);lock.setText(locked?"LOCK":"해제");actions.addView(lock,new LinearLayout.LayoutParams(0,-2,1));
 lock.setOnClickListener(v->{boolean next=!getSharedPreferences("v071",0).getBoolean("lock_"+c.name,false);getSharedPreferences("v071",0).edit().putBoolean("lock_"+c.name,next).commit();render();});
 card.addView(text("EMA7/99 · 5m "+fmt(c.e7_5)+" / "+fmt(c.e99_5)+" · 15m "+fmt(c.e7_15)+" / "+fmt(c.e99_15),11,DIM));
 card.addView(text("EMA99 이격도 "+String.format(Locale.US,"%+.2f%%",c.ma99Gap)+" · 진입 제한 적용",11,DIM));card.addView(text(String.format(Locale.US,"ADX %.1f (직전 %.1f) · +DI %.1f · -DI %.1f",c.adx,c.adxPrev,c.diPlus,c.diMinus),12,GOLD));card.addView(text("시장환경 필터 "+(c.marketOk?"통과":"보류")+" · "+c.why,12,c.marketOk?GREEN:RED));
 card.addView(text("분석 "+(c.updated>0?stamp(c.updated):"데이터 갱신 대기")+" · 차트 열기: 종목명 터치",11,DIM));
 head.setOnClickListener(v->openBinanceFutures(c.name));
 }
 if(market.isEmpty())content.addView(text("시장 데이터 수신 중 · 네트워크 상태를 확인하세요.",14,DIM));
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
 void records(){title("거래 기록 · 최신순");content.addView(text("청산 "+closed+"회 · 승률 "+(closed==0?"--":fmt(wins*100.0/closed)+"%")+" · 평균 이익 "+fmt(wins==0?0:grossWins/wins)+" · 평균 손실 "+fmt(closed==wins?0:grossLosses/(closed-wins)),12,FG));content.addView(text("수익계수 "+(grossLosses==0?"--":fmt(grossWins/grossLosses))+" · 최대낙폭 "+pct(maxDrawdown),12,FG));if(equityCurve.size()>1){title("평가잔고 추이");content.addView(new EquityPlot(this),new LinearLayout.LayoutParams(-1,140));}for(Trade t:trades){TextView v=text((t.entryTime==0?"진입시각 미기록":stamp(t.entryTime))+" → "+stamp(t.time)+" · "+t.name+" "+t.side+" ["+t.origin+"] · "+t.reason+"\n"+pct(t.roe)+" / "+fmt(t.pnl)+" USDT · 목표 "+fmt(t.target)+" / 청산 "+fmt(t.exit)+" / 슬리피지 "+fmt(t.slippage)+"%",13,t.pnl>=0?GREEN:RED);content.addView(v);}if(trades.isEmpty())content.addView(text("청산 기록 없음",13,DIM));}
 void settingNumber(String label,double val,double min,double max,double step,java.util.function.DoubleConsumer setter){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);content.addView(row,new LinearLayout.LayoutParams(-1,76));TextView v=text(label+"  "+fmt(val),13,FG);v.setGravity(Gravity.CENTER_VERTICAL);row.addView(v,new LinearLayout.LayoutParams(0,72,1));Button change=new Button(this);change.setText("변경");change.setAllCaps(false);change.setTextSize(12);change.setTextColor(FG);change.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff30425c));row.addView(change,new LinearLayout.LayoutParams(180,64));change.setOnClickListener(view->{EditText e=new EditText(this);e.setInputType(8194);e.setText(fmt(val));new AlertDialog.Builder(this).setTitle(label+" ("+fmt(min)+"~"+fmt(max)+")").setView(e).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{try{double n=Double.parseDouble(e.getText().toString());if(n<min||n>max)throw new Exception();setter.accept(n);save();render();}catch(Exception ex){Toast.makeText(this,"허용 범위를 확인하세요",Toast.LENGTH_LONG).show();}}).show();});}
 void toggleOption(String label,boolean checked,java.util.function.Consumer<Boolean> callback){Switch sw=new Switch(this);sw.setText(label);sw.setTextColor(FG);sw.setChecked(checked);content.addView(sw);sw.setOnCheckedChangeListener((v,x)->{callback.accept(x);save();render();});}
 boolean readOption(String key){try{return new JSONObject(getSharedPreferences("v071",0).getString("state","{}")).optBoolean(key,false);}catch(Exception e){return false;}}
 void setOption(String key,Object val){try{android.content.SharedPreferences p=getSharedPreferences("v071",0);JSONObject j=new JSONObject(p.getString("state","{}"));j.put(key,val);p.edit().putString("state",j.toString()).commit();}catch(Exception ignored){}}
 void settings(){title("V0.85 BLUE · 모의투자 설정");
 content.addView(text("5분 확정 MACD 교차 + 5분/15분 EMA20/50 방향 일치 진입. RSI/거래량 필터 없음.",13,FG));
 content.addView(text("포그라운드 서비스 단일 매매 엔진: 화면이 열려 있거나 다른 앱을 사용해도 같은 MACD 규칙으로 모의 감시. Android 시스템의 서비스 제한·절전·재부팅 정책에 따라 중단될 수 있습니다.",12,DIM));
 settingNumber("레버리지 (배)",leverage,1,5,1,x->leverage=(int)x);
 settingNumber("최대 종목 수",maxPositions,1,4,1,x->maxPositions=(int)x);
 settingNumber("종목당 증거금 (%)",perMargin*100,1,30,1,x->perMargin=x/100);
 settingNumber("총 증거금 (%)",totalMargin*100,1,80,1,x->totalMargin=x/100);
 settingNumber("비상 손절 ROE (%)",stopRoe*100,.2,7,.1,x->stopRoe=x/100);
 content.addView(text("선택형 고정 익절·손절 · ROE 기준 (트레일링 유지)",12,GOLD));
 Switch tpSwitch=new Switch(this);tpSwitch.setText("고정 익절 ON/OFF");tpSwitch.setTextColor(FG);tpSwitch.setChecked(readOption("fixedTpEnabled"));content.addView(tpSwitch);tpSwitch.setOnCheckedChangeListener((v,x)->setOption("fixedTpEnabled",x));
 settingNumber("고정 익절 ROE (%)",getSharedPreferences("v071",0).getFloat("uiFixedTp",2f),.1,10,.1,x->{getSharedPreferences("v071",0).edit().putFloat("uiFixedTp",(float)x).apply();setOption("fixedTpRoe",x/100);});
 Switch slSwitch=new Switch(this);slSwitch.setText("고정 손절 ON/OFF");slSwitch.setTextColor(FG);slSwitch.setChecked(readOption("fixedSlEnabled"));content.addView(slSwitch);slSwitch.setOnCheckedChangeListener((v,x)->setOption("fixedSlEnabled",x));
 settingNumber("고정 손절 ROE (%)",getSharedPreferences("v071",0).getFloat("uiFixedSl",1.5f),.1,5,.1,x->{getSharedPreferences("v071",0).edit().putFloat("uiFixedSl",(float)x).apply();setOption("fixedSlRoe",x/100);});
 Switch emaSwitch=new Switch(this);emaSwitch.setText("EMA7/20 반대교차 조기청산 ON/OFF");emaSwitch.setTextColor(FG);emaSwitch.setChecked(readOption("emaExitEnabled"));content.addView(emaSwitch);emaSwitch.setOnCheckedChangeListener((v,x)->setOption("emaExitEnabled",x));
 toggleOption("수익 보호 트레일링",trailingEnabled,x->trailingEnabled=x);
 settingNumber("트레일링 활성화 ROE (%)",trailingActivation*100,1,15,.5,x->trailingActivation=x/100);
 settingNumber("허용 반납폭 (%p)",trailingRoe*100,.5,10,.5,x->trailingRoe=x/100);
 toggleOption("ATR 동적 익절/손절 (기본 OFF)",atrEnabled,x->atrEnabled=x);
 settingNumber("ATR 손절 배수",atrMult,.5,5,.5,x->atrMult=x);
 content.addView(text("ATR ON: 진입 시 확정 5분봉 ATR(14) 기반 손절 ×배수, 익절 ×배수×2. 비상손절 한도 유지.",12,DIM));
 content.addView(text("동일 봉 중복 진입 금지 · 보유 종목 추가 진입 금지 · 연속 손절 휴식 · 일간 손실 제한",12,DIM));
 Switch auto=new Switch(this);auto.setText("자동운영 · 재부팅 후 재개 시도");auto.setTextColor(FG);auto.setChecked(autoOperate);content.addView(auto);auto.setOnCheckedChangeListener((v,x)->{autoOperate=x;if(x){systemStopped=false;running=true;allowEntries=true;}save();syncMonitor();render();});
 content.addView(text("6시간마다 분석 캐시 재초기화 · 모의 포지션/잔고/거래 기록 유지",12,DIM));
 Button halt=new Button(this);halt.setText(systemStopped?"시스템 정지됨 · 재개는 홈 시작 버튼":"시스템 정지 (자동 재시작 금지)");content.addView(halt);halt.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("시스템 정지").setMessage("신규 진입과 자동 분석을 중지합니다. 기존 모의 포지션 감시도 중단됩니다.").setNegativeButton("취소",null).setPositiveButton("정지",(d,w)->{systemStopped=true;autoOperate=false;running=false;allowEntries=false;save();syncMonitor();render();}).show());
 Button restore=new Button(this);restore.setText("기존 #97 백업 XML 복원 (테스트 앱 전용)");content.addView(restore);restore.setOnClickListener(v->startActivity(new Intent(this,RestoreActivity.class)));
 Button reset=new Button(this);reset.setText("모의계좌 초기화 (100 USDT)");content.addView(reset);reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("초기화").setMessage("포지션, 거래기록, 잔고를 초기화합니다. 계속할까요?").setNegativeButton("취소",null).setPositiveButton("초기화",(d,w)->{held.clear();trades.clear();equityCurve.clear();cash=initialEquity;closed=0;wins=0;grossWins=0;grossLosses=0;lossStreak=0;maxDrawdown=0;highWater=initialEquity;cooldownUntil=0;blockedUntil=0;dayStart=0;try{android.content.SharedPreferences pr=getSharedPreferences("v071",0);JSONObject st=new JSONObject(pr.getString("state","{}"));st.put("positions",new JSONArray());st.put("trades",new JSONArray());st.put("cash",initialEquity);st.put("closed",0);st.put("wins",0);st.put("grossWins",0);st.put("grossLosses",0);st.put("lossStreak",0);st.put("cooldownUntil",0);st.put("blockedUntil",0);st.put("dayStart",0);pr.edit().putString("state",st.toString()).commit();}catch(Exception ignored){}render();}).show());}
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

 class EquityPlot extends View{Paint p=new Paint(3);EquityPlot(Context c){super(c);setBackgroundColor(PANEL);}protected void onDraw(Canvas a){super.onDraw(a);if(equityCurve.size()<2)return;double lo=Math.min(0,Collections.min(equityCurve)-initialEquity),hi=Math.max(0,Collections.max(equityCurve)-initialEquity);if(hi-lo<.001)hi=lo+.001;for(int i=1;i<equityCurve.size();i++){float x1=getWidth()*(i-1f)/(equityCurve.size()-1),x2=getWidth()*i/(float)(equityCurve.size()-1),y1=(float)((hi-(equityCurve.get(i-1)-initialEquity))/(hi-lo)*getHeight()),y2=(float)((hi-(equityCurve.get(i)-initialEquity))/(hi-lo)*getHeight());p.setColor(GREEN);p.setStrokeWidth(3);a.drawLine(x1,y1,x2,y2,p);}p.setColor(FG);p.setTextSize(22);a.drawText(String.format(Locale.US,"%+.2f USDT",hi),6,24,p);a.drawText(String.format(Locale.US,"%+.2f USDT",lo),6,getHeight()-8,p);}}
 void syncMonitor(){try{Intent i=new Intent(this,AnalysisService.class);
 if(running&&!systemStopped){if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
 else stopService(i);
 }catch(Exception e){message="감시 서비스 시작 제한: "+e.getMessage();getSharedPreferences("v071",0).edit().putString("serviceError",message).apply();}}
 void save(){try{
 android.content.SharedPreferences pref=getSharedPreferences("v071",0);
 JSONObject j=new JSONObject(pref.getString("state","{}"));
 j.put("running",running);j.put("autoOperate",autoOperate);j.put("systemStopped",systemStopped);j.put("allowEntries",allowEntries);
 j.put("leverage",leverage);j.put("maxPositions",maxPositions);j.put("perMargin",perMargin);j.put("totalMargin",totalMargin);
 j.put("stopRoe",stopRoe);j.put("trailingEnabled",trailingEnabled);j.put("trailingActivation",trailingActivation);j.put("trailingRoe",trailingRoe);
 j.put("atrEnabled",atrEnabled);j.put("atrMult",atrMult);
 pref.edit().putString("state",j.toString()).commit();
 }catch(Exception e){message="설정 저장 실패: "+e.getMessage();}}
 void load(){try{JSONObject j=new JSONObject(getSharedPreferences("v071",0).getString("state","{}"));cash=j.optDouble("cash",100);crossMode=j.optBoolean("crossMode",true);filterRsi=j.optBoolean("filterRsi",true);filter15m=j.optBoolean("filter15m",true);antiChase=j.optBoolean("antiChase",true);crossWindow=j.optInt("crossWindow",12);if(!getSharedPreferences("v071",0).getBoolean("v082_window12_migrated",false)){if(crossWindow==6)crossWindow=12;getSharedPreferences("v071",0).edit().putBoolean("v082_window12_migrated",true).apply();}crossVolume=j.optDouble("crossVolume",1.2);filterVolume=j.optBoolean("filterVolume",true);rsiLong=j.optInt("rsiLong",23);rsiShort=j.optInt("rsiShort",75);rsiExitLong=j.optInt("rsiExitLong",75);rsiExitShort=j.optInt("rsiExitShort",25);rsiExitEnabled=j.optBoolean("rsiExitEnabled",false);autoOperate=j.optBoolean("autoOperate",false);systemStopped=j.optBoolean("systemStopped",false);lastEngineReset=j.optLong("lastEngineReset",0);diagAnalyzed=j.optInt("diagAnalyzed",0);diagTrend=j.optInt("diagTrend",0);diagRsi=j.optInt("diagRsi",0);diagEligible=j.optInt("diagEligible",0);diagEntered=j.optInt("diagEntered",0);diagTime=j.optLong("diagTime",0);lastScan=j.optLong("lastScan",0);JSONArray snapshot=j.optJSONArray("marketSnapshot");if(snapshot!=null)for(int i=0;i<snapshot.length();i++){JSONObject o=snapshot.getJSONObject(i);Coin c=new Coin();c.name=o.optString("name");c.change=o.optDouble("change");c.price=o.optDouble("price");c.rsi=o.optDouble("rsi");c.slope30=o.optDouble("slope30");c.slope60=o.optDouble("slope60");c.e5_20=o.optDouble("e5_20");c.e5_50=o.optDouble("e5_50");c.e15_20=o.optDouble("e15_20");c.e15_50=o.optDouble("e15_50");c.e7_5=o.optDouble("ema7_5");c.e99_5=o.optDouble("ema99_5");c.e7_15=o.optDouble("ema7_15");c.e99_15=o.optDouble("ema99_15");c.ma99Gap=o.optDouble("ma99Gap");c.difValue=o.optDouble("dif");c.deaValue=o.optDouble("dea");c.macdHist=o.optDouble("macdHist");c.volume=o.optDouble("volume");c.volumeRatio=o.optDouble("volumeRatio",-1);c.longScore=o.optInt("longScore");c.shortScore=o.optInt("shortScore");c.updated=o.optLong("updated",0);c.signal=o.optString("signal","관망");c.why=o.optString("why");market.add(c);cache.put(c.name,c);}running=j.optBoolean("running",false);allowEntries=j.optBoolean("allowEntries",true);leverage=j.optInt("leverage",2);maxPositions=j.optInt("maxPositions",4);perMargin=j.optDouble("perMargin",.2);totalMargin=j.optDouble("totalMargin",.8);takeRoe=j.optDouble("takeRoe",.02);stopRoe=j.optDouble("stopRoe",.015);atrEnabled=j.optBoolean("atrEnabled",false);trailingEnabled=j.optBoolean("trailingEnabled",true);atrMult=j.optDouble("atrMult",2);trailingRoe=j.optDouble("trailingRoe",.02);trailingActivation=j.optDouble("trailingActivation",.04);dayStart=j.optLong("dayStart",0);dayStartEquity=j.optDouble("dayStartEquity",100);blockedUntil=j.optLong("blockedUntil",0);cooldownUntil=j.optLong("cooldownUntil",0);lossStreak=j.optInt("lossStreak",0);closed=j.optInt("closed",0);wins=j.optInt("wins",0);grossWins=j.optDouble("grossWins",0);grossLosses=j.optDouble("grossLosses",0);maxDrawdown=j.optDouble("maxDrawdown",0);highWater=j.optDouble("highWater",100);JSONArray ps=j.optJSONArray("positions");if(ps!=null)for(int i=0;i<ps.length();i++){JSONObject o=ps.getJSONObject(i);Position p=new Position(o.getString("n"),o.getString("s"),o.getDouble("e"),o.getDouble("q"),o.getDouble("m"));p.stop=o.getDouble("stop");p.take=o.getDouble("take");p.peakRoe=o.optDouble("peakRoe",0);p.trailArmed=o.optBoolean("trailArmed",false);p.lastExitBar=o.optLong("lastExitBar",0);p.prevExitDif=o.optDouble("prevExitDif",Double.NaN);p.prevExitDea=o.optDouble("prevExitDea",Double.NaN);p.high=o.optDouble("high",p.entry);p.low=o.optDouble("low",p.entry);p.time=o.optLong("entryTime",p.time);p.lastMarkTime=o.optLong("lastMarkTime",0);held.add(p);}JSONArray ts=j.optJSONArray("trades");if(ts!=null)for(int i=0;i<ts.length();i++){JSONObject o=ts.getJSONObject(i);Trade t=new Trade(o.getString("n"),o.getString("s"),o.getString("r"),o.getDouble("p"),o.getDouble("roe"),o.getDouble("e"),o.getDouble("x"));t.time=o.getLong("time");t.entryTime=o.optLong("entryTime",0);t.origin=o.optString("origin","AUTO");t.target=o.optDouble("target",0);t.slippage=o.optDouble("slippage",0);trades.add(t);}}catch(Exception ignored){}}
 @Override protected void onPause(){foreground=false;super.onPause();if(running&&!systemStopped){try{Intent i=new Intent(this,AnalysisService.class);if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){message="백그라운드 시작 제한: "+e.getMessage();}}}
 @Override protected void onResume(){super.onResume();foreground=true;if(root!=null){held.clear();trades.clear();market.clear();cache.clear();load();if(page.equals("시장"))loadReadonlyMarket();render();}if(running&&!systemStopped)syncMonitor();}
 @Override protected void onDestroy(){destroyed=true;handler.removeCallbacks(loop);worker.shutdownNow();super.onDestroy();}
}
