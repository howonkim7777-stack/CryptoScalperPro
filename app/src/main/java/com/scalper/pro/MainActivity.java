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

/** Swing Blue V0.9. Simulated trades only; never sends exchange orders. */
public class MainActivity extends Activity {
 static final int BG=0xff0b1322, PANEL=0xff19283d, FG=0xffedf3fc, GREEN=0xff35f58b, RED=0xffff5268, DIM=0xff9daec6, GOLD=0xffffc45a;
 final Handler handler=new Handler(Looper.getMainLooper()); final ExecutorService worker=Executors.newSingleThreadExecutor();
 final ArrayList<Coin> market=new ArrayList<>();final HashMap<String,Coin> cache=new HashMap<>();final ArrayList<Position> held=new ArrayList<>();final ArrayList<Trade> trades=new ArrayList<>();final ArrayList<Double> equityCurve=new ArrayList<>();
 LinearLayout root,content,nav;ScrollView activeScroll;String renderedPage="";final Map<String,Integer> scrollPositions=new HashMap<>();long lastTouch=0;int assetDays=7;String homeInterval="5m",homeInd1="MACD",homeInd2="ADX";String page="홈",symbol="BTCUSDT",overlay="EMA",message="대기",chartInterval="5m",indicator1="VOL",indicator2="MACD";boolean crossMode=true,filterRsi=true,filter15m=true,antiChase=true,filterVolume=true;int crossWindow=12;double crossVolume=1.2;boolean running=false,allowEntries=true,rsiExitEnabled=false,autoOperate=false,systemStopped=false,scanning=false,atrEnabled=false,trailingEnabled=true;long lastRiskPoll=0,lastCrossPoll=0,lastScan=0,lastCandleScan=-1,lastEngineReset=0,cooldownUntil=0,blockedUntil=0,lastEntryMinute=-1;int leverage=2,maxPositions=4,lossStreak=0;int rsiLong=23,rsiShort=75,rsiExitLong=75,rsiExitShort=25;double perMargin=.05,totalMargin=.80,takeRoe=.02,stopRoe=.015,atrMult=2.0,trailingRoe=.02,trailingActivation=.04,cash=100,dayStartEquity=100,initialEquity=100;long dayStart=0;int diagTrend=0,diagRsi=0,diagEligible=0,diagEntered=0,diagAnalyzed=0;long diagTime=0;int closed=0,wins=0;double grossWins=0,grossLosses=0,maxDrawdown=0,highWater=100;boolean destroyed=false,chartLoading=false,marketLoading=false;long marketFetched=0;String marketReadError="";volatile boolean foreground=true;static final String[] WATCH=SwingMarket.WATCH;long rankingHour=-1;final ArrayList<Coin> ranked=new ArrayList<>();
 static class Coin {String name,signal="관망",why="대기";double e5_20,e5_50,e15_20,e15_50,e7_5,e99_5,e7_15,e99_15,ma99Gap,difValue,deaValue;double diPlus,diMinus,adx,adxPrev,gapATR,rsi15,atr5;long bar5,bar15;long[] times;boolean marketOk;double price,change,volume,rsi,ma30,ma60,slope30,slope60,atr,volumeRatio,macdHist,macdDelta;double[] close,open,high,low,rsis,volumes;long updated,candleTime;int longScore,shortScore;String longChecks="",shortChecks="",blockReason="";long emaCrossTime=0;String crossStatus="",longFilterDetail="",shortFilterDetail="";}
 static class Position {String name,side,strategy="MANUAL";double funding;double entry,qty,margin,stop,take,high,low,peakRoe,unrealized;int entryLev=2;boolean trailArmed;long lastExitBar;double prevExitDif=Double.NaN,prevExitDea=Double.NaN;long time,lastMarkTime,exitAt;int exitPeriod=90;Position(String n,String s,double e,double q,double m){name=n;side=s;entry=e;qty=q;margin=m;high=e;low=e;time=System.currentTimeMillis();}}
 static class Trade {boolean entrySwitch,exitSwitch;String origin="AUTO",strategy="MANUAL",marketState="";double fees,funding;String name,side,reason;double pnl,roe,entry,exit,target,slippage;long time,entryTime;Trade(String n,String s,String r,double p,double rr,double en,double ex){name=n;side=s;reason=r;pnl=p;roe=rr;entry=en;exit=ex;time=System.currentTimeMillis();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);load();createChannel();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7);render();handler.post(loop);if(!L2Reset.ready(getSharedPreferences(SwingMarket.PREF,0)))handler.post(()->resetConfirm(true));}
 long lastUiRefresh=0;String lastUiState="";
 final Runnable loop=new Runnable(){public void run(){if(destroyed)return;
 if(foreground&&System.currentTimeMillis()-lastUiRefresh>=10000L&&System.currentTimeMillis()-lastTouch>3000){
 lastUiRefresh=System.currentTimeMillis();
 if(!"설정".equals(page)){String snapshot=getSharedPreferences(SwingMarket.PREF,0).getString("state","{}");boolean changed=!snapshot.equals(lastUiState);lastUiState=snapshot;if(changed||"홈".equals(page)||"시장".equals(page)){held.clear();trades.clear();market.clear();cache.clear();load();if("시장".equals(page))loadReadonlyMarket();render();}else if("차트".equals(page)){String key=symbol+":"+chartInterval;long fetched=chartFetched.getOrDefault(key,0L);if(System.currentTimeMillis()/BinanceNetwork.interval(chartInterval)>fetched/BinanceNetwork.interval(chartInterval))requestChart(symbol,chartInterval);}}
 }
 handler.postDelayed(this,2000);
 }};
 String get(String path) throws Exception {return BinanceNetwork.get(this,path,"chart");}
 JSONArray candles(String s,String interval,int limit)throws Exception{return BinanceNetwork.klines(this,s,interval,limit,"chart");}
 double[] closes(JSONArray a,boolean excludeLast)throws Exception{int n=a.length()-(excludeLast?1:0);double[] v=new double[n];for(int i=0;i<n;i++)v[i]=a.getJSONArray(i).getDouble(4);return v;}
 static double sma(double[] v,int end,int len){if(end<len-1)return Double.NaN;double x=0;for(int i=end-len+1;i<=end;i++)x+=v[i];return x/len;}
 static double[] rsi(double[] a){double[] r=new double[a.length];Arrays.fill(r,50);if(a.length<15)return r;double g=0,l=0;for(int i=1;i<=14;i++){double d=a[i]-a[i-1];g+=Math.max(0,d);l+=Math.max(0,-d);}g/=14;l/=14;for(int i=14;i<a.length;i++){if(i>14){double d=a[i]-a[i-1];g=(13*g+Math.max(0,d))/14;l=(13*l+Math.max(0,-d))/14;}r[i]=l==0?(g==0?50:100):100-100/(1+g/l);}return r;}
 static double[] ema(double[] a,int len){double[] r=new double[a.length];if(a.length==0)return r;r[0]=a[0];double k=2.0/(len+1);for(int i=1;i<a.length;i++)r[i]=r[i-1]+k*(a[i]-r[i-1]);return r;}
 long kstDayStart(long now){java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));cal.setTimeInMillis(now);cal.set(java.util.Calendar.HOUR_OF_DAY,9);cal.set(java.util.Calendar.MINUTE,0);cal.set(java.util.Calendar.SECOND,0);cal.set(java.util.Calendar.MILLISECOND,0);if(cal.getTimeInMillis()>now)cal.add(java.util.Calendar.DATE,-1);return cal.getTimeInMillis();}
 double usedMargin(){double sum=0;for(Position p:held)sum+=p.margin;return sum;}
 double equity(){double eq=cash;for(Position p:held)eq+=p.unrealized;return eq;}
 void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel("entries","모의 진입 알림",NotificationManager.IMPORTANCE_HIGH);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
 String fmt(double n){return String.format(Locale.US,"%.4f",n);}
 String decimal2(double n){return Double.isFinite(n)?String.format(Locale.US,"%.2f",n):"--";}
 String shortNum(double n){java.text.DecimalFormat f=new java.text.DecimalFormat("0.##",java.text.DecimalFormatSymbols.getInstance(Locale.US));return f.format(n);}
 String winRate(){return closed==0?"--":decimal2(wins*100.0/closed)+"%";}
 String mdd(){return decimal2(Math.abs(maxDrawdown)*100)+"%";}
 String pf(){return grossLosses>0?decimal2(grossWins/grossLosses):grossWins>0?"∞":"--";}
 String kstStamp(long n,String pattern){SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.KOREA);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));return f.format(new Date(n));}
 JSONObject todayDaily(JSONObject s){JSONObject rows=s.optJSONObject("daily122");return rows==null?null:rows.optJSONObject(String.valueOf(kstDayStart(System.currentTimeMillis())));}
 boolean dailyValid(JSONObject r){return r!=null&&Double.isFinite(r.optDouble("base",Double.NaN))&&r.optDouble("base",0)>0&&Double.isFinite(r.optDouble("last",Double.NaN));}
 String todayDailyLine(JSONObject r){if(!dailyValid(r))return "09시 기준 미수신 · 당일 증감 비교 제외";double base=r.optDouble("base"),last=r.optDouble("last");return "09시 "+fmt(base)+" → "+fmt(last)+" · "+pct((last-base)/base)+" ("+String.format(Locale.US,"%+.4f",last-base)+" USDT)";}
 int dailyColor(JSONObject r){return !dailyValid(r)?DIM:r.optDouble("last")>=r.optDouble("base")?GREEN:RED;}
String pct(double n){return String.format(Locale.US,"%+.2f%%",n*100);}String stamp(long n){SimpleDateFormat f=new SimpleDateFormat("MM-dd HH:mm",Locale.KOREA);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));return f.format(new Date(n));}
 TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(10,10,10,10);return t;}
 TextView compact(String s,int size,int color){TextView v=text(s,size,color);v.setPadding(dp(4),dp(2),dp(4),dp(2));return v;}
 Button makeButton(String label,int color,int size,Runnable f){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(size);b.setText(label);b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff7b8799,color}));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(label.startsWith("●")?0xff1b63a3:0xff30425c);bg.setCornerRadius(dp(9));b.setBackground(bg);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(3),0,dp(3),0);b.setGravity(Gravity.CENTER);b.setOnClickListener(v->f.run());return b;}
 int buttonColor(String label){if(label.equals("시작")||label.equals("진입금지")||label.equals("진입 재개"))return RED;if(label.equals("분석 중지")||label.equals("진입허용")||label.equals("진입 중지"))return GREEN;return FG;}
 Button btn(LinearLayout row,String label,Runnable f){return rowButton(row,label,buttonColor(label),13,40,3,f);}
 Button smallBtn(LinearLayout row,String label,Runnable f){return rowButton(row,label,buttonColor(label),11,30,2,f);}
 Button rowButton(LinearLayout row,String label,int color,int size,int height,int margin,Runnable f){Button b=makeButton(label,color,size,f);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(height),1f);bp.setMargins(dp(margin),dp(margin),dp(margin),dp(margin));row.addView(b,bp);return b;}
 void disabledButton(Button b,boolean enabled){b.setEnabled(enabled);b.setAlpha(enabled?1f:.48f);}
 void title(String s){TextView t=text(s,17,0xff77baff);t.setBackgroundColor(PANEL);content.addView(t);}
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 @Override public boolean dispatchTouchEvent(MotionEvent e){lastTouch=System.currentTimeMillis();return super.dispatchTouchEvent(e);}
 void render(){if(destroyed)return;if(activeScroll!=null)scrollPositions.put(renderedPage,activeScroll.getScrollY());renderedPage=page;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setOnApplyWindowInsetsListener((view,insets)->{int top=insets.getSystemWindowInsetTop(),bottom=insets.getSystemWindowInsetBottom();view.setPadding(0,top,0,bottom);return insets;});setContentView(root);root.requestApplyInsets();root.addView(text("SWING BLUE   V0.9",25,0xff48a6ff));root.addView(text("모의 Binance Futures · "+(running?"분석 중":"분석 중지")+" · "+message,11,DIM));if(systemStopped)root.addView(text("■ 시스템 정지됨 · 사용자가 직접 재개해야 합니다",15,RED));ScrollView scroll=new ScrollView(this);activeScroll=scroll;root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=new LinearLayout(this);content.setPadding(8,2,8,2);content.setOrientation(LinearLayout.VERTICAL);scroll.setFillViewport(true);scroll.addView(content,new android.widget.ScrollView.LayoutParams(-1,-2));switch(page){case "홈":home();break;case "차트":chart();break;case "시장":scanner();break;case "기록":records();break;case "관리":assets();break;default:settings();}nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setBackgroundColor(PANEL);nav.setMinimumHeight(60);root.addView(nav,new LinearLayout.LayoutParams(-1,60));for(String s:new String[]{"홈","차트","시장","기록","관리","설정"}){TextView v=text(s,12,page.equals(s)?0xff48a6ff:FG);v.setGravity(Gravity.CENTER);nav.addView(v,new LinearLayout.LayoutParams(0,60,1));v.setOnClickListener(w->{page=s;render();});}int restore=scrollPositions.getOrDefault(page,0);scroll.post(()->{if(activeScroll==scroll)scroll.scrollTo(0,restore);});}
 void networkPanel(){
 android.content.SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);
 long ok=p.getLong("engineLastOk",0);
 String err=p.getString("engineNetError","");
 String serviceErr=p.getString("serviceError","");
 int retry=p.getInt("engineRetry",0);
 android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
 android.net.NetworkCapabilities cap=cm.getNetworkCapabilities(cm.getActiveNetwork());
 String link=cap==null?"연결 없음":cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)?"모바일 연결":cap.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi 연결":"네트워크 연결";
 title("네트워크 연결 상태");
 Switch bypass=new Switch(this);bypass.setText("해상 BYPASS · 자동 재접속 유지");bypass.setTextColor(FG);bypass.setChecked(Upgrade122.enabled(p,"bypass",false));content.addView(bypass);bypass.setOnCheckedChangeListener((v,on)->{p.edit().putBoolean(Upgrade122.P+"bypass",on).apply();if(on)p.edit().putBoolean("networkSafetyPause",false).apply();render();});
 content.addView(text("ON: 통신 중지만 우회 · 미수신 데이터 진입 금지 · 직접 중지 유지",11,DIM));
 if(p.getBoolean("networkSafetyPause",false))content.addView(text("통신 안전 일시정지 · 정상 수신 후 복구",12,RED));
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
 long started=p.getLong("engineSessionStart",0),active=p.getLong("v122_active",0),outage=p.getLong("v122_outage",0),lastOutage=p.getLong("v122_lastOutage",0);
 content.addView(text("엔진 첫 가동 · "+(started==0?"기록 없음":stamp(started))+" · 누적 실제 실행 "+(active/60000)+"분",12,DIM));
 content.addView(text("통신 장애 누적 "+(outage/60000)+"분 · 최근 장애 "+(lastOutage/60000)+"분",12,DIM));
 if(!serviceErr.isEmpty())content.addView(text("분석 오류 · "+serviceErr,12,RED));
 String riskErr=p.getString("riskError","");long riskScan=p.getLong("riskLastScan",0);
 boolean riskFresh=riskScan>0&&System.currentTimeMillis()-riskScan<15000&&riskErr.isEmpty();
 if(running&&!held.isEmpty())content.addView(text("보호청산 감시 · "+(riskFresh?"정상 · 3초 주기":"지연/오류 · 최신 시세 대기")+(riskScan>0?" · "+stamp(riskScan):""),12,riskFresh?GREEN:RED));
 if(!riskErr.isEmpty())content.addView(text("보호청산 오류 · "+riskErr,12,RED));
 if(!err.isEmpty()||!fresh)content.addView(text("최신 데이터 확인 전 진입 보류 · 통신 복구 대기",12,RED));
 }
 void showNetworkDiagnostics(){
 android.content.SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);
 StringBuilder b=new StringBuilder();
 for(String prefix:new String[]{"engine","risk","chart","diag","manual","manualClose"}){
  b.append("\n[").append(prefix).append("]\n");
  b.append("상태: ").append(p.getString(prefix+"NetError","없음")).append("\n");
  b.append("상세: ").append(p.getString(prefix+"NetDetail","없음")).append("\n");
  b.append("API: ").append(p.getString(prefix+"NetEndpoint","없음")).append("\n");
  b.append("시도: ").append(p.getInt(prefix+"NetAttempt",0)).append("\n");
  long failed=p.getLong(prefix+"NetFailureTime",0),ok=p.getLong(prefix+"LastOk",0);
  b.append("마지막 오류: ").append(failed==0?"없음":stamp(failed)).append("\n");
  b.append("마지막 성공: ").append(ok==0?"없음":stamp(ok)).append("\n");
 }
 new AlertDialog.Builder(this).setTitle("네트워크 상세 진단 · Swing Blue")
  .setMessage(b.toString()).setPositiveButton("닫기",null).show();
 }
 void runNetworkProbe(){
 new AlertDialog.Builder(this).setTitle("읽기 전용 통신 검사")
  .setMessage("모의매매 엔진과 거래 기록은 변경하지 않습니다. Binance 공개 API 3개를 조회할까요?")
  .setNegativeButton("취소",null).setPositiveButton("검사", (d,w)->{
   Toast.makeText(this,"API 진단 중 · 매매 정지 유지",Toast.LENGTH_SHORT).show();
   worker.execute(()->{
    StringBuilder result=new StringBuilder();
    String[] paths={"/fapi/v1/ping","/fapi/v2/ticker/price?symbol=BTCUSDT","/fapi/v1/klines?symbol=BTCUSDT&interval=5m&limit=5"};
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
 void home(){title("모의계좌 · USDT");double eq=equity();SharedPreferences pref=getSharedPreferences(SwingMarket.PREF,0);JSONObject daily=todayDaily(Upgrade122.state(pref));
  LinearLayout account=new LinearLayout(this);account.setOrientation(LinearLayout.VERTICAL);account.setPadding(dp(8),dp(5),dp(8),dp(5));android.graphics.drawable.GradientDrawable accountBg=new android.graphics.drawable.GradientDrawable();accountBg.setColor(PANEL);accountBg.setCornerRadius(dp(12));account.setBackground(accountBg);content.addView(account);
  account.addView(text(fmt(eq)+" USDT",28,FG));account.addView(compact("누적 "+pct((eq-initialEquity)/initialEquity)+" · 거래 "+closed+"회 · 승률 "+winRate(),14,eq>=initialEquity?GREEN:RED));
  account.addView(compact("잔액 "+fmt(cash)+" · 보유 "+held.size()+"/"+maxPositions+" · 증거금 "+fmt(usedMargin()),12,DIM));account.addView(compact("PF "+pf()+" · MDD "+mdd(),12,DIM));account.addView(compact(todayDailyLine(daily),12,dailyColor(daily)));
  LinearLayout actions=new LinearLayout(this);content.addView(actions);
  btn(actions,running?"분석 중지":"시작",()->{running=!running;if(running){systemStopped=false;allowEntries=true;pref.edit().putBoolean("networkSafetyPause",false).apply();}else{autoOperate=false;allowEntries=false;pref.edit().remove("v122_lastTick").apply();}save();syncMonitor();render();});
  boolean can=running&&!systemStopped&&allowEntries;
  btn(actions,can?"진입 중지":"진입 재개",()->{allowEntries=!can;if(allowEntries){running=true;systemStopped=false;}save();syncMonitor();render();});
  long lastOk=pref.getLong("engineLastOk",0),now=System.currentTimeMillis();boolean netOk=lastOk>0&&now-lastOk<120000&&pref.getString("engineNetError","").isEmpty();
  boolean gate=Upgrade122.entryAllowed(pref);content.addView(compact("데이터 "+(!running?"분석 정지":netOk?"수신 정상":"수신 대기/지연")+" · 신규진입 "+(gate?"허용":"불가"),13,gate&&netOk?GREEN:RED));
  title("L2 시장 자동전환");JSONObject btc=marketCoin("BTCUSDT");content.addView(compact("BTC · "+(btc==null||now-btc.optLong("updated")>90000?"수신 대기/지연":btc.optString("state")+" · ADX "+decimal2(btc.optDouble("adx"))),15,0xff77baff));
  content.addView(compact("분석 "+diagAnalyzed+"/6 · 진입 준비 "+diagRsi+" · 최근 진입 "+diagEntered+" · "+(diagTime==0?"대기":stamp(diagTime)),12,FG));
  content.addView(compact("K1 준비 "+diagRsi+" · J1 추세 "+diagTrend+" · 진입 금지 "+Math.max(0,diagAnalyzed-diagRsi-diagTrend)+" · 미수신 "+(6-diagAnalyzed),12,DIM));
  if(now<cooldownUntil||now<blockedUntil)content.addView(compact("신규 진입 제한: "+stamp(Math.max(cooldownUntil,blockedUntil))+"까지",12,RED));
  title("보유 포지션 · 터치 시 바이낸스");if(held.isEmpty())content.addView(compact("보유 포지션 없음",13,DIM));
  for(Position x:new ArrayList<>(held)){double price=x.qty==0?x.entry:x.entry+x.unrealized/x.qty*("LONG".equals(x.side)?1:-1);
   TextView view=text(x.name+"  "+x.side+" ["+x.strategy+"]  "+pct((price-x.entry)/x.entry*("LONG".equals(x.side)?x.entryLev:-x.entryLev))+"\n진입 "+fmt(x.entry)+"  현재 "+fmt(price)+"\n"+stamp(x.time)+" · "+Math.max(0,(now-x.time)/60000)+"분 보유 · PNL "+fmt(x.unrealized)+" USDT",14,"LONG".equals(x.side)?GREEN:RED);content.addView(view);view.setOnClickListener(v->openBinanceFutures(x.name));
   long age=Math.max(0,(now-x.lastMarkTime)/1000);boolean quoteOk=SwingRisk.quoteFresh(x.lastMarkTime,now);
   content.addView(compact(x.lastMarkTime<=0?"시세 미수신":"시세 "+age+"초 전"+(quoteOk?"":" · 지연/청산 시세 재수신 대기"),11,quoteOk?DIM:RED));
   if(x.exitAt>0)content.addView(compact("채널 청산 대기 · "+stamp(x.exitAt),12,GOLD));
   if(x.stop>0||x.take>0||x.trailArmed)content.addView(compact("익절 "+(x.take>0?fmt(x.take):"--")+" · 손절 "+(x.stop>0?fmt(x.stop):"--")+" · 펀딩 "+fmt(x.funding)+" · 최고 ROE "+pct(x.peakRoe)+(x.trailArmed?" · 트레일링 활성":""),11,DIM));
   LinearLayout row=new LinearLayout(this);content.addView(row);smallBtn(row,"모의 수동청산",()->new AlertDialog.Builder(this).setMessage(x.name+" 포지션을 모의 시장가로 청산할까요?").setNegativeButton("취소",null).setPositiveButton("청산",(d,w)->{submitManual(x.name,0,x.time);}).show());
  }
  manualStatus();networkPanel();
 }
 final Set<String> manualBusy=new HashSet<>();
 void manualStatus(){SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);long t=p.getLong("manualResultTime",0);if(t>0&&System.currentTimeMillis()-t<120000)content.addView(compact(p.getString("manualResult","")+" · "+stamp(t),12,p.getString("manualResult","").contains("실패")?RED:GREEN));}
 void submitManual(String name,int dir,long expected){
  if(!manualBusy.add(name)){Toast.makeText(this,"이미 요청 처리 중",Toast.LENGTH_SHORT).show();return;}
  Toast.makeText(this,name+" 최신 시장가 조회 중",Toast.LENGTH_SHORT).show();
  AnalysisService.submitManual(this,name,dir,expected,result->{manualBusy.remove(name);if(!destroyed){Toast.makeText(this,result,Toast.LENGTH_LONG).show();load();render();}});
 }
 void confirmManual(String name,int dir){new AlertDialog.Builder(this).setTitle(name+" · 수동 "+(dir>0?"LONG":"SHORT")).setMessage("L2 자동신호 및 OI 필터를 우회하여 최신 시장가로 모의진입합니다. 기존 위험·증거금 제한은 유지합니다. 실제 주문은 없습니다.").setNegativeButton("취소",null).setPositiveButton("모의진입",(d,w)->submitManual(name,dir,0)).show();}
 JSONObject marketCoin(String name){JSONArray a=Upgrade122.state(getSharedPreferences(SwingMarket.PREF,0)).optJSONArray("marketSnapshot");if(a!=null)for(int i=0;i<a.length();i++){JSONObject c=a.optJSONObject(i);if(c!=null&&name.equals(c.optString("name")))return c;}return null;}
 String bandPrice(double x){if(!Double.isFinite(x)||x<=0)return "--";return String.format(Locale.US,x>=10000?"%.2f":x>=1?"%.4f":"%.6f",x);}
 double[] activeBand(String name){JSONObject c=marketCoin(name);if(c==null||"진입 금지".equals(c.optString("state")))return null;double lo=c.optDouble("lower"),hi=c.optDouble("upper");return Double.isFinite(lo)&&Double.isFinite(hi)&&lo>0&&hi>=lo?new double[]{lo,hi}:null;}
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
 boolean emergencyStop=false,dailyGuard=true;int maxSame=2;
 JSONArray readonly=new JSONArray();long lastReadAttempt=0;
 void loadReadonlyMarket(){
  if(running)return;
  SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);
  try{readonly=new JSONArray(p.getString("readonlyMarket","[]"));marketFetched=p.getLong("readonlyMarketTime",0);}catch(Exception ignored){}
 }
 void refreshReadonlyMarket(){
  if(marketLoading||running)return;marketLoading=true;lastReadAttempt=System.currentTimeMillis();marketReadError="";
  worker.execute(()->{
   JSONArray out=new JSONArray();String err="";
   for(String name:WATCH){
    if(destroyed||!foreground||Upgrade122.state(getSharedPreferences(SwingMarket.PREF,0)).optBoolean("running"))break;
    try{L2Market.Data d=L2Market.read(this,name,"market");JSONObject c=d.snapshot(name);c.put("why","분석 중지 · 읽기 전용");out.put(c);}catch(Exception e){err=name+" · "+e.getMessage();}
   }
   if(out.length()>0)getSharedPreferences(SwingMarket.PREF,0).edit().putString("readonlyMarket",out.toString()).putLong("readonlyMarketTime",System.currentTimeMillis()).apply();
   String error=err;handler.post(()->{marketLoading=false;marketReadError=error;if(!destroyed&&!running){loadReadonlyMarket();if(page.equals("시장"))render();}});
  });
 }
 String gapFmt(double d){return Double.isFinite(d)?String.format(Locale.US,"%.4f",d).replaceAll("0+$","").replaceAll("[.]$",""):"--";}
 String dirText(int d){return d>0?"↑":d<0?"↓":"―";}
 class MiniSeries extends View{final JSONArray a;final boolean adx;final Paint pen=new Paint(3);MiniSeries(Context c,JSONArray a,boolean adx){super(c);this.a=a;this.adx=adx;setBackgroundColor(PANEL);}protected void onDraw(Canvas c){int n=a.length();if(n<2)return;double lo=adx?0:Double.POSITIVE_INFINITY,hi=adx?100:Double.NEGATIVE_INFINITY;for(int i=0;i<n;i++){double v=val(i);if(Double.isFinite(v)){lo=Math.min(lo,v);hi=Math.max(hi,v);}}if(!(hi>lo))return;pen.setStrokeWidth(dp(2));pen.setColor(adx?GOLD:0xff48a6ff);if(adx){pen.setColor(0xff53657a);float y=getHeight()*.8f;c.drawLine(0,y,getWidth(),y,pen);pen.setColor(GOLD);}for(int i=1;i<n;i++){double a0=val(i-1),a1=val(i);if(Double.isFinite(a0)&&Double.isFinite(a1))c.drawLine(getWidth()*(i-1f)/(n-1),(float)(getHeight()*(hi-a0)/(hi-lo)),getWidth()*i/(float)(n-1),(float)(getHeight()*(hi-a1)/(hi-lo)),pen);}}double val(int i){return adx?a.optDouble(i):a.optJSONObject(i)==null?Double.NaN:a.optJSONObject(i).optDouble("v");}}
 void scanner(){
  title("시장 · 6종목");SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);JSONObject st=Upgrade122.state(p);
  if(running)marketFetched=st.optLong("diagTime");else loadReadonlyMarket();
  LinearLayout controls=new LinearLayout(this);content.addView(controls);btn(controls,"새로고침",()->{if(running){render();Toast.makeText(this,"엔진 자동 갱신 중",Toast.LENGTH_SHORT).show();}else refreshReadonlyMarket();});
  long now=System.currentTimeMillis();content.addView(compact((running?"엔진 실시간 감시":"읽기 전용")+" · "+(marketFetched==0?"수신 대기":stamp(marketFetched))+(marketLoading?" · 조회 중":""),11,DIM));
  if(!running&&!marketLoading&&now-lastReadAttempt>120000&&(marketFetched==0||now-marketFetched>120000))refreshReadonlyMarket();
  if(!marketReadError.isEmpty()&&!running)content.addView(compact(marketReadError,11,RED));
  JSONArray data=running?st.optJSONArray("marketSnapshot"):readonly;Map<String,JSONObject> byName=new HashMap<>();
  if(data!=null)for(int i=0;i<data.length();i++){JSONObject o=data.optJSONObject(i);if(o!=null)byName.put(o.optString("name"),o);}
  for(String name:WATCH){
   JSONObject c=byName.get(name);boolean locked=p.getBoolean("lock_"+name,false);
   LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(PANEL);bg.setCornerRadius(dp(10));card.setBackground(bg);
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(3),0,dp(5));content.addView(card,lp);
   LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);card.addView(top);
   TextView nameView=compact(name.replace("USDT","")+" / USDT",17,FG);top.addView(nameView,new LinearLayout.LayoutParams(0,-2,1));nameView.setOnClickListener(v->openBinanceFutures(name));top.setOnClickListener(v->openBinanceFutures(name));
   boolean fresh=c!=null&&now-c.optLong("updated",0)<90000&&now>=c.optLong("updated",0);String price=c==null?"--":fmt(c.optDouble("price"));
   TextView priceView=compact(price,16,fresh?FG:DIM);top.addView(priceView);priceView.setOnClickListener(v->openBinanceFutures(name));
   if(c==null){card.addView(compact("데이터 수신 대기",12,DIM));}else{
    String signal=c.optString("signal","관망");String status=fresh?c.optString("why","관망"):"오래된 데이터 · 체결 불가";
    card.addView(compact((fresh&&!signal.equals("관망")?signal+" 준비 · ":"")+status,13,!fresh?RED:signal.equals("LONG")?GREEN:signal.equals("SHORT")?RED:DIM));
    card.addView(compact(c.optString("state","수신 대기")+" · 4h "+dirText(c.optInt("d4"))+" / 1h "+dirText(c.optInt("d1"))+" / 15m "+dirText(c.optInt("d15")),13,GOLD));
    card.addView(compact("4h ATR 비율 "+decimal2(c.optDouble("atrRatio")*100)+"% · ADX "+decimal2(c.optDouble("adx"))+" · OI "+(c.has("oiPct")?String.format(Locale.US,"%+.3f%%",c.optDouble("oiPct")):"미수신"),12,FG));
    if(c.optJSONArray("adxSeries")!=null)card.addView(new MiniSeries(this,c.optJSONArray("adxSeries"),true),new LinearLayout.LayoutParams(-1,dp(40)));
    long until=c.optLong("prepUntil");if(until>now)card.addView(compact("K1 준비 유효 "+Math.max(0,(until-now)/60000)+"분 · "+stamp(until)+"까지",11,GOLD));
    if(!"진입 금지".equals(c.optString("state")))card.addView(compact("돌파 LONG > "+bandPrice(c.optDouble("upper"))+" / SHORT < "+bandPrice(c.optDouble("lower")),12,DIM));
   }
   LinearLayout actions=new LinearLayout(this);card.addView(actions);rowButton(actions,locked?"진입\n재개":"진입\n중지",locked?RED:GREEN,11,44,2,()->{p.edit().putBoolean("lock_"+name,!locked).apply();render();});
   Button ml=rowButton(actions,"Manual\nLong",GREEN,11,44,2,()->confirmManual(name,1));Button ms=rowButton(actions,"Manual\nShort",RED,11,44,2,()->confirmManual(name,-1));
   boolean available=!locked&&Upgrade122.entryAllowed(p)&&!manualBusy.contains(name);for(Position x:held)if(name.equals(x.name))available=false;disabledButton(ml,available);disabledButton(ms,available);
  }
  manualStatus();
 }
 final Map<String,Coin> chartData=new HashMap<>();final Map<String,Long> chartFetched=new HashMap<>();final Map<String,int[]> chartWindow=new HashMap<>();final Set<String> chartWait=new HashSet<>();final ExecutorService chartWorker=Executors.newSingleThreadExecutor();String chartError="";
 void chart(){title("차트 · "+symbol);LinearLayout row=new LinearLayout(this);content.addView(row);smallBtn(row,"종목 선택",()->new AlertDialog.Builder(this).setItems(WATCH,(d,i)->{symbol=WATCH[i];render();}).show());chartPanel(symbol,false);}
 void chartPanel(String pair,boolean home){String tf=home?homeInterval:chartInterval;String key=pair+":"+tf;LinearLayout timeRow=new LinearLayout(this);content.addView(timeRow);for(String t:new String[]{"1m","5m","15m","1h","4h","1d"})smallBtn(timeRow,t.equals(tf)?"●"+t:t,()->{if(home)homeInterval=t;else chartInterval=t;render();});
 LinearLayout legend=new LinearLayout(this);content.addView(legend);legend.addView(compact("EMA20",11,0xff48a6ff));legend.addView(compact("EMA50",11,0xffbd80ff));legend.addView(compact("EMA99",11,0xffffda4a));smallBtn(legend,"최신",()->{chartWindow.remove(key);render();});
 Coin c=chartData.get(key);long fetched=chartFetched.getOrDefault(key,0L);if(c==null||System.currentTimeMillis()/BinanceNetwork.interval(tf)>fetched/BinanceNetwork.interval(tf))requestChart(pair,tf);
 if(c==null){content.addView(compact("차트 데이터 수신 대기 "+chartError,12,DIM));return;}
 content.addView(compact("확정봉 "+stamp(c.times[c.times.length-1])+" · "+fmt(c.close[c.close.length-1])+(System.currentTimeMillis()-fetched>BinanceNetwork.interval(tf)+60000?" · 갱신 대기":""),11,DIM));
 double[] band=activeBand(pair);if(band!=null)content.addView(compact("돌파 기준 "+bandPrice(band[0])+" / "+bandPrice(band[1]),12,GOLD));
 int[] window=chartWindow.computeIfAbsent(key,k->new int[]{60,0});content.addView(new Chart122(this,c,window,"PRICE"),new LinearLayout.LayoutParams(-1,dp(home?145:245)));
 for(int i=0;i<2;i++){final int slot=i;String type=home?(i==0?homeInd1:homeInd2):(i==0?indicator1:indicator2);LinearLayout row=new LinearLayout(this);content.addView(row);smallBtn(row,"보조 "+(i+1)+" · "+type,()->{String[] names={"MACD","ADX","RSI","ATR","OI","VOL","OFF"};new AlertDialog.Builder(this).setTitle("보조지표 선택").setItems(names,(d,j)->{if(home){if(slot==0)homeInd1=names[j];else homeInd2=names[j];}else{if(slot==0)indicator1=names[j];else indicator2=names[j];}render();}).show();});if(type.equals("OI")){JSONObject snap=marketCoin(pair);JSONArray series=snap==null?null:snap.optJSONArray("oiSeries");if(series!=null&&series.length()>1){content.addView(compact("OI 수량 · 5분 표본 (독립 시간축)",11,DIM));content.addView(new MiniSeries(this,series,false),new LinearLayout.LayoutParams(-1,dp(90)));}else content.addView(compact("OI 데이터 수신 대기 · 시장 감시 실행",11,DIM));}else if(!type.equals("OFF"))content.addView(new Chart122(this,c,window,type),new LinearLayout.LayoutParams(-1,dp(home?66:100)));}
 }
 void requestChart(String pair,String tf){String key=pair+":"+tf;if(!foreground||System.currentTimeMillis()<getSharedPreferences(SwingMarket.PREF,0).getLong("chartBackoffUntil",0)||!chartWait.add(key))return;chartWorker.execute(()->{Coin c=null;String err="";try{JSONArray a=candles(pair,tf,SwingMarket.WARMUP);int n=a.length()-1;c=new Coin();c.name=pair;c.open=new double[n];c.close=new double[n];c.high=new double[n];c.low=new double[n];c.volumes=new double[n];c.times=new long[n];for(int i=0;i<n;i++){JSONArray k=a.getJSONArray(i);c.times[i]=k.getLong(0);c.open[i]=k.getDouble(1);c.high[i]=k.getDouble(2);c.low[i]=k.getDouble(3);c.close[i]=k.getDouble(4);c.volumes[i]=k.getDouble(5);}c.rsis=rsi(c.close);}catch(Exception e){err=e.getClass().getSimpleName();}final Coin res=c;final String message=err;handler.post(()->{chartWait.remove(key);chartError=message;if(res!=null){chartData.put(key,res);chartFetched.put(key,System.currentTimeMillis());if(!destroyed&&foreground&&(page.equals("홈")||page.equals("차트"))&&System.currentTimeMillis()-lastTouch>1000)render();}});});}
 class Chart122 extends View{
 final Coin c;final int[] w;final String kind;final Paint p=new Paint(3);float down,last,pinch;final double[][] lines;final int[] colors={0xff48a6ff,0xffbd80ff,0xffffda4a,0xff55dfcb};
 Chart122(Context ctx,Coin c,int[] window,String kind){super(ctx);this.c=c;this.w=window;this.kind=kind;setBackgroundColor(PANEL);int n=c.close.length;
 if(kind.equals("PRICE"))lines=new double[][]{ema(c.close,20),ema(c.close,50),ema(c.close,99)};
 else if(kind.equals("MACD")){double[] a=ema(c.close,12),b=ema(c.close,26);for(int i=0;i<n;i++)a[i]-=b[i];lines=new double[][]{a,ema(a,9)};}
 else if(kind.equals("RSI"))lines=new double[][]{c.rsis};else if(kind.equals("VOL"))lines=new double[][]{c.volumes};
 else if(kind.equals("ADX")){double[] plus=new double[n],minus=new double[n],adx=new double[n],dx=new double[n];double tr=0,pos=0,neg=0,sm=0;for(int i=1;i<n;i++){double u=c.high[i]-c.high[i-1],d=c.low[i-1]-c.low[i],r=Math.max(c.high[i]-c.low[i],Math.max(Math.abs(c.high[i]-c.close[i-1]),Math.abs(c.low[i]-c.close[i-1])));double pu=u>d&&u>0?u:0,md=d>u&&d>0?d:0;if(i<=14){tr+=r;pos+=pu;neg+=md;}else{tr=tr-tr/14+r;pos=pos-pos/14+pu;neg=neg-neg/14+md;}if(i>=14){plus[i]=tr==0?0:100*pos/tr;minus[i]=tr==0?0:100*neg/tr;double z=plus[i]+minus[i];dx[i]=z==0?0:100*Math.abs(plus[i]-minus[i])/z;if(i==27){for(int j=14;j<=27;j++)sm+=dx[j];sm/=14;}else if(i>27)sm=(sm*13+dx[i])/14;adx[i]=sm;}}lines=new double[][]{adx,plus,minus};}
 else{double[] a=new double[n],m=ema(c.close,20);for(int i=0;i<n;i++){double sum=0;int k=Math.max(1,i-13);for(int j=k;j<=i;j++)sum+=Math.max(c.high[j]-c.low[j],Math.max(Math.abs(c.high[j]-c.close[j-1]),Math.abs(c.low[j]-c.close[j-1])));a[i]=kind.equals("GAP")?100*(c.close[i]-m[i])/m[i]:sum/Math.max(1,i-k+1);}lines=new double[][]{a};}}
 float y(double v,double lo,double hi,float top,float bottom){return (float)(bottom-(v-lo)/(hi-lo)*(bottom-top));}
 void line(Canvas a,float x,float y,float xx,float yy,int color){p.setColor(color);p.setStrokeWidth(dp(1));a.drawLine(x,y,xx,yy,p);}
 void rightText(Canvas a,String txt,float x,float y,int color){p.setColor(color);p.setTextAlign(Paint.Align.RIGHT);a.drawText(txt,x,y,p);p.setTextAlign(Paint.Align.LEFT);}
 String axisValue(double v){if(Math.abs(v)>=10000)return String.format(Locale.US,"%.0f",v);if(Math.abs(v)>=100)return String.format(Locale.US,"%.1f",v);if(Math.abs(v)>=1)return String.format(Locale.US,"%.2f",v);return String.format(Locale.US,"%.4f",v);}
 protected void onDraw(Canvas a){
  int n=c.close.length;if(n<2||getWidth()<dp(90))return;int end=Math.max(1,n-w[1]),start=Math.max(0,end-w[0]),count=end-start,center=(start+end-1)/2;
  float width=getWidth(),h=getHeight(),left=dp(5),right=width-dp(55),top=dp(19),bottom=h-dp(18),step=(right-left)/Math.max(1,count);
  boolean price=kind.equals("PRICE"),macd=kind.equals("MACD"),vol=kind.equals("VOL");if(bottom<=top)return;
  double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
  for(int i=start;i<end;i++){if(price){lo=Math.min(lo,c.low[i]);hi=Math.max(hi,c.high[i]);}for(double[] z:lines){lo=Math.min(lo,z[i]);hi=Math.max(hi,z[i]);}if(macd){double hist=lines[0][i]-lines[1][i];lo=Math.min(lo,hist);hi=Math.max(hi,hist);}}
  double[] band=price&&w[1]==0?activeBand(c.name):null;if(band!=null){lo=Math.min(lo,band[0]);hi=Math.max(hi,band[1]);}
  if(price&&w[1]==0){for(Position z:held)if(z.name.equals(c.name)&&z.stop>0){lo=Math.min(lo,z.stop);hi=Math.max(hi,z.stop);}}
  if(kind.equals("RSI")||kind.equals("ADX")){lo=0;hi=100;}else if(vol){lo=0;}else if(macd){lo=Math.min(lo,0);hi=Math.max(hi,0);}if(hi-lo<1e-10){double pad=Math.max(.0001,Math.abs(lo)*.001);lo-=vol?0:pad;hi+=pad;}if(price){double pad=(hi-lo)*.05;lo-=pad;hi+=pad;}
  float lastY=price?y(c.close[end-1],lo,hi,top,bottom):0;p.setTextSize(dp(9));for(int j=0;j<=3;j++){float yy=top+(bottom-top)*j/3f;line(a,left,yy,right,yy,0xff30425c);if(price&&Math.abs(yy-lastY)>dp(12))rightText(a,axisValue(hi-(hi-lo)*j/3.0),width-dp(3),Math.max(top,Math.min(bottom,yy+dp(3))),DIM);}
  line(a,right,top,right,bottom,0xff30425c);line(a,left,bottom,right,bottom,0xff30425c);
  if(band!=null){float upper=y(band[1],lo,hi,top,bottom),lower=y(band[0],lo,hi,top,bottom);p.setColor(0x2535f58b);a.drawRect(left,upper,right,lower,p);line(a,left,upper,right,upper,GOLD);line(a,left,lower,right,lower,GOLD);if(lower-upper>dp(12)){rightText(a,axisValue(band[1]),width-dp(2),Math.max(top,upper-2),GOLD);rightText(a,axisValue(band[0]),width-dp(2),Math.min(bottom,lower+dp(9)),GOLD);}}
  if(price){if(w[1]==0)for(Position z:held)if(z.name.equals(c.name)&&z.stop>0){float yy=y(z.stop,lo,hi,top,bottom);line(a,left,yy,right,yy,RED);rightText(a,axisValue(z.stop),width-dp(3),yy,RED);}
   for(Trade t:trades)if(t.name.equals(c.name)){markTrade(a,t.entryTime,t.entry,lo,hi,top,bottom,start,end,left,step,GREEN,"E");markTrade(a,t.time,t.exit,lo,hi,top,bottom,start,end,left,step,RED,"X");}
   for(Position z:held)if(z.name.equals(c.name))markTrade(a,z.time,z.entry,lo,hi,top,bottom,start,end,left,step,GREEN,"E");}
  float zero=y(0,lo,hi,top,bottom);
  if(macd){line(a,left,zero,right,zero,0xffa1b1c7);rightText(a,"0",width-dp(4),Math.max(top,Math.min(bottom,zero+dp(3))),DIM);}
  for(int i=start;i<end;i++){float x=left+(i-start+.5f)*step;int candleColor=c.close[i]>=c.open[i]?GREEN:RED;
   if(price){line(a,x,y(c.high[i],lo,hi,top,bottom),x,y(c.low[i],lo,hi,top,bottom),candleColor);p.setColor(candleColor);float o=y(c.open[i],lo,hi,top,bottom),cl=y(c.close[i],lo,hi,top,bottom);a.drawRect(x-step*.32f,Math.min(o,cl),x+step*.32f,Math.max(o,cl)+1,p);}
   if(vol){p.setColor(candleColor);float v=y(lines[0][i],lo,hi,top,bottom);a.drawRect(x-step*.32f,v,x+step*.32f,bottom,p);}
   if(macd){double hist=lines[0][i]-lines[1][i];float yy=y(hist,lo,hi,top,bottom);p.setColor(hist>=0?0xaa35f58b:0xaaff5268);a.drawRect(x-step*.31f,Math.min(zero,yy),x+step*.31f,Math.max(zero,yy)+.5f,p);}
  }
  if(!vol)for(int i=start+1;i<end;i++){float x=left+(i-start+.5f)*step;for(int k=0;k<lines.length;k++)line(a,x-step,y(lines[k][i-1],lo,hi,top,bottom),x,y(lines[k][i],lo,hi,top,bottom),kind.equals("ADX")?new int[]{GOLD,GREEN,RED}[k]:colors[k]);}
  float cursor=left+(center-start+.5f)*step;line(a,cursor,top,cursor,bottom,GOLD);p.setTextSize(dp(9));p.setColor(FG);
  String label=price?stamp(c.times[center])+"  C "+fmt(c.close[center]):macd?"DIF "+axisValue(lines[0][center])+"  DEA "+axisValue(lines[1][center])+"  HIST "+axisValue(lines[0][center]-lines[1][center]):kind.equals("ADX")?String.format(Locale.US,"ADX %.1f  +DI %.1f  -DI %.1f",lines[0][center],lines[1][center],lines[2][center]):kind+" "+(vol?String.format(Locale.US,"%,.0f",lines[0][center]):fmt(lines[0][center]));
  a.drawText(label,left,dp(12),p);
  if(price){String last=axisValue(c.close[end-1]);float yy=y(c.close[end-1],lo,hi,top,bottom);p.setColor(c.close[end-1]>=c.open[end-1]?GREEN:RED);a.drawCircle(right+dp(2),yy,dp(2),p);rightText(a,last,width-dp(3),Math.max(top+dp(7),Math.min(bottom,yy+dp(3))),c.close[end-1]>=c.open[end-1]?GREEN:RED);}
  String pattern=c.times[end-1]-c.times[start]>=86400000L?"MM-dd HH:mm":"HH:mm";p.setColor(DIM);p.setTextSize(dp(9));float baseline=h-dp(4);
  // Same x-coordinate system for each indicator and the price chart.
  a.drawText(kstStamp(c.times[start],pattern),left,baseline,p);
  String mid=kstStamp(c.times[center],pattern);p.setTextAlign(Paint.Align.CENTER);a.drawText(mid,cursor,baseline,p);p.setTextAlign(Paint.Align.RIGHT);a.drawText(kstStamp(c.times[end-1],pattern),right,baseline,p);p.setTextAlign(Paint.Align.LEFT);
 }
 void markTrade(Canvas a,long time,double value,double lo,double hi,float top,float bottom,int start,int end,float left,float step,int color,String label){if(value<lo||value>hi||time<c.times[start])return;int i=Arrays.binarySearch(c.times,time);if(i<0)i=-i-2;if(i<start||i>=end)return;if(i==c.times.length-1&&time>=c.times[i]+(c.times[i]-c.times[i-1]))return;float x=left+(i-start+.5f)*step,yy=y(value,lo,hi,top,bottom);p.setColor(color);p.setTextSize(dp(9));a.drawCircle(x,yy,dp(3),p);a.drawText(label,x+3,yy-4,p);}
 @Override public boolean performClick(){super.performClick();return true;}
 @Override public boolean onTouchEvent(MotionEvent e){if(!kind.equals("PRICE"))return false;int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){down=last=e.getX();pinch=0;getParent().requestDisallowInterceptTouchEvent(true);return true;}if(action==MotionEvent.ACTION_POINTER_DOWN&&e.getPointerCount()>1){pinch=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));return true;}if(action==MotionEvent.ACTION_MOVE){if(e.getPointerCount()>1){float d=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));if(Math.abs(d-pinch)>dp(12)){w[0]=Math.max(18,Math.min(c.close.length,w[0]+(d>pinch?-5:5)));pinch=d;}}else{int jump=(int)((e.getX()-last)/Math.max(3,(getWidth()-dp(60))/(float)w[0]));if(jump!=0){w[1]=Math.max(0,Math.min(c.close.length-w[0],w[1]+jump));last=e.getX();}}invalidate();return true;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);w[1]=Math.max(0,Math.min(c.close.length-w[0],w[1]));performClick();handler.post(()->{if(!destroyed)render();});return true;}return true;}
 }
 void assets(){title("관리(자산) · USDT");JSONObject s=Upgrade122.state(getSharedPreferences(SwingMarket.PREF,0));double eq=equity();content.addView(text(fmt(eq)+" USDT",26,eq>=initialEquity?GREEN:RED));content.addView(compact("잔액 "+fmt(cash)+" · 미실현 "+fmt(eq-cash)+" · 실현 "+fmt(cash-initialEquity),13,FG));content.addView(compact("승률 "+winRate()+" · PF "+pf()+" · MDD "+mdd(),12,FG));
 LinearLayout range=new LinearLayout(this);content.addView(range);for(int d:new int[]{1,7,30,90,0})btn(range,(assetDays==d?"●":"")+(d==0?"전체":d+"일"),()->{assetDays=d;render();});JSONArray a=s.optJSONArray("asset122");ArrayList<double[]> points=new ArrayList<>();long cutoff=assetDays==0?0:System.currentTimeMillis()-assetDays*86400000L;if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&x.optLong("time")>=cutoff&&x.optBoolean("fresh"))points.add(new double[]{x.optLong("time"),x.optDouble("equity")});}if(points.size()>1)content.addView(new AssetPlot(this,points),new LinearLayout.LayoutParams(-1,dp(180)));else content.addView(compact("설치 후 5분 단위 정상 평가자산 축적 중",12,DIM));
 title("매일 09시 기준 · KST");JSONObject current=todayDaily(s);content.addView(compact(todayDailyLine(current),12,dailyColor(current)));JSONObject daily=s.optJSONObject("daily122");if(daily!=null){ArrayList<String> keys=new ArrayList<>();daily.keys().forEachRemaining(keys::add);Collections.sort(keys,Collections.reverseOrder());for(String k:keys){JSONObject r=daily.optJSONObject(k);if(r==null||r.optLong("day")==kstDayStart(System.currentTimeMillis()))continue;content.addView(compact(stamp(r.optLong("day"))+" · "+todayDailyLine(r),11,dailyColor(r)));}}
 title("거래별 통계 · 보존 기록 기준");for(int group=0;group<4;group++){Map<String,double[]> totals=new TreeMap<>();for(Trade t:trades){String key=group==0?t.side:group==1?t.name:group==2?t.reason:t.origin;double[] v=totals.computeIfAbsent(key,k->new double[3]);v[0]++;v[1]+=t.pnl;v[2]+=t.pnl>0?1:0;}for(Map.Entry<String,double[]> e:totals.entrySet()){double[] v=e.getValue();content.addView(compact(e.getKey()+" · "+(int)v[0]+"회 · "+fmt(100*v[2]/v[0])+"% · "+fmt(v[1]),12,v[1]>=0?GREEN:RED));}}
 title("진입 차단 원인 · 종목/확정봉별");SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);TreeMap<String,Long> blocks=new TreeMap<>();for(Map.Entry<String,?> e:p.getAll().entrySet())if(e.getKey().startsWith(Upgrade122.P+"block_")&&e.getValue() instanceof Long)blocks.put(e.getKey().substring((Upgrade122.P+"block_").length()),(Long)e.getValue());for(Map.Entry<String,Long> b:blocks.entrySet())content.addView(compact(b.getKey()+" · "+b.getValue()+"회",12,DIM));
 strategyStats();title("운영 상태");content.addView(compact("실제 가동 "+p.getLong("v122_active",0)/60000+"분 · 통신 장애 "+p.getLong("v122_outage",0)/60000+"분 · 매매 미발생 원인은 위 통계 참조",12,DIM));LinearLayout ex=new LinearLayout(this);content.addView(ex);btn(ex,"전체 JSON",()->export122(false));btn(ex,"자산 CSV",()->export122(true));}
 class AssetPlot extends View{
 final List<double[]> points;final Paint p=new Paint(3);AssetPlot(Context c,List<double[]> a){super(c);points=a;setBackgroundColor(PANEL);}
 double niceStep(double v){double base=Math.pow(10,Math.floor(Math.log10(v))),m=v/base;return base*(m<=1?1:m<=2?2:m<=2.5?2.5:m<=5?5:10);}
 protected void onDraw(Canvas c){if(points.size()<2)return;double min=Double.MAX_VALUE,max=-Double.MAX_VALUE;for(double[] x:points){min=Math.min(min,x[1]);max=Math.max(max,x[1]);}double pad=Math.max((max-min)*.1,Math.max(.05,Math.abs(max)*.001));double step=niceStep((max-min+2*pad)/4),lo=Math.floor((min-pad)/step)*step,hi=Math.ceil((max+pad)/step)*step;
  double t0=points.get(0)[0],t1=points.get(points.size()-1)[0];float left=dp(8),right=getWidth()-dp(58),top=dp(17),bottom=getHeight()-dp(25);if(right<=left||bottom<=top)return;
  p.setTextSize(dp(9));for(double value=lo;value<=hi+step*.001;value+=step){float yy=(float)(top+(hi-value)/(hi-lo)*(bottom-top));p.setColor(0xff30425c);p.setStrokeWidth(dp(1));c.drawLine(left,yy,right,yy,p);p.setColor(DIM);p.setTextAlign(Paint.Align.RIGHT);c.drawText(String.format(Locale.US,step<.01?"%.4f":"%.2f",value),getWidth()-dp(3),Math.max(top,Math.min(bottom,yy+dp(3))),p);p.setTextAlign(Paint.Align.LEFT);}
  for(int i=1;i<points.size();i++){double[] a=points.get(i-1),b=points.get(i);float x=left+(float)((a[0]-t0)/Math.max(1,t1-t0)*(right-left)),xx=left+(float)((b[0]-t0)/Math.max(1,t1-t0)*(right-left)),y=(float)(top+(hi-a[1])/(hi-lo)*(bottom-top)),yy=(float)(top+(hi-b[1])/(hi-lo)*(bottom-top));p.setColor(b[1]>=a[1]?GREEN:RED);p.setStrokeWidth(dp(2));if(b[0]-a[0]<900000)c.drawLine(x,y,xx,yy,p);else{c.drawCircle(x,y,dp(2),p);c.drawCircle(xx,yy,dp(2),p);}if(i==points.size()-1)c.drawCircle(xx,yy,dp(2),p);}
  p.setColor(DIM);p.setTextSize(dp(9));String pattern="MM-dd HH:mm";float baseline=getHeight()-dp(8);c.drawText(kstStamp((long)t0,pattern),left,baseline,p);p.setTextAlign(Paint.Align.CENTER);c.drawText(kstStamp((long)((t0+t1)/2),pattern),(left+right)/2,baseline,p);p.setTextAlign(Paint.Align.RIGHT);c.drawText(kstStamp((long)t1,pattern),right,baseline,p);p.setTextAlign(Paint.Align.LEFT);p.setColor(FG);c.drawText("USDT · KST · "+kstStamp((long)t0,"MM-dd")+"~"+kstStamp((long)t1,"MM-dd"),left,dp(12),p);
 }
 }
 String exportPayload="";void export122(boolean csv){SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);JSONObject s=Upgrade122.state(p);try{if(csv){StringBuilder b=new StringBuilder("timestamp_ms,equity_usdt,cash_usdt,fresh\n");JSONArray a=s.optJSONArray("asset122");if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);b.append(x.optLong("time")).append(',').append(x.optDouble("equity")).append(',').append(x.optDouble("cash")).append(',').append(x.optBoolean("fresh")).append('\n');}exportPayload=b.toString();}else{JSONObject out=new JSONObject();out.put("version","Swing Blue V0.9 #"+BuildConfig.BUILD_NUMBER);out.put("exportTime",System.currentTimeMillis());JSONObject safe=new JSONObject();for(String k:new String[]{"cash","positions","trades","closed","wins","grossWins","grossLosses","highWater","maxDrawdown","asset122","daily122","marketSnapshot","leverage","perMargin","totalMargin","maxPositions","stopRoe","trailingRoe","trailingActivation","fixedTpEnabled","fixedSlEnabled","emaExitEnabled","fixedSlRoe","fixedTpRoe","atrEnabled","atrMult","atrTpEnabled","atrSlEnabled","atrTpMult","atrSlMult","trailingEnabled","dayStart","dayStartEquity","swingSignals","l2Cooldown","oiEnabled","fees","slippageCost","fundingTotal","maxSame","dailyGuard","emergencyStop","equityCurve"})if(s.has(k))safe.put(k,s.get(k));out.put("state",safe);JSONObject config=new JSONObject();for(Map.Entry<String,?> e:p.getAll().entrySet())if(e.getKey().startsWith("swing_")||e.getKey().startsWith("v122_")||e.getKey().startsWith("lock_")||e.getKey().startsWith("engineNet")||e.getKey().equals("engineLastOk"))config.put(e.getKey(),e.getValue());out.put("diagnostics",config);exportPayload=out.toString(2);}Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(csv?"text/csv":"application/json");i.putExtra(Intent.EXTRA_TITLE,"SwingBlue_V09_"+System.currentTimeMillis()+(csv?".csv":".json"));startActivityForResult(i,122);}catch(Exception e){Toast.makeText(this,"내보내기 실패",Toast.LENGTH_SHORT).show();}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==122&&result==RESULT_OK&&data!=null&&data.getData()!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("파일 열기 실패");out.write(exportPayload.getBytes(java.nio.charset.StandardCharsets.UTF_8));Toast.makeText(this,"저장 완료 · 퀀트 대화에 이 파일을 첨부하세요",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,"내보내기 실패",Toast.LENGTH_SHORT).show();}}}
 void strategyStats(){JSONObject s=Upgrade122.state(getSharedPreferences(SwingMarket.PREF,0));title("전략별 순손익");for(String k:new String[]{"K1","J1","MANUAL"}){int n=0,w=0;double sum=0;for(Trade t:trades)if(k.equals(t.strategy)){n++;if(t.pnl>0)w++;sum+=t.pnl;}content.addView(compact(k+" · "+n+"회 · 승률 "+(n>0?decimal2(w*100.0/n)+"%":"--")+" · 손익 "+fmt(sum)+" USDT",12,sum<0?RED:FG));}
  title("종목별 성과");for(String pair:WATCH){int n=0,w=0;double sum=0;for(Trade t:trades)if(pair.equals(t.name)){n++;if(t.pnl>0)w++;sum+=t.pnl;}content.addView(compact(pair+" · "+n+"회 · "+(n>0?decimal2(w*100.0/n)+"%":"--")+" · "+fmt(sum),11,sum<0?RED:DIM));}
  content.addView(compact("총 수수료 "+fmt(s.optDouble("fees",0))+" · 슬리피지 비용 "+fmt(s.optDouble("slippageCost",0))+" · 펀딩 "+fmt(s.optDouble("fundingTotal",0)),12,DIM));String err=getSharedPreferences(SwingMarket.PREF,0).getString("fundingError","");if(!err.isEmpty())content.addView(compact("펀딩 정산 재조회 · "+err,11,RED));}
 void records(){title("거래 기록 · 최신순");strategyStats();LinearLayout ex=new LinearLayout(this);content.addView(ex);btn(ex,"전체 기록 퀀트 내보내기",()->export122(false));content.addView(text("청산 "+closed+"회 · 승률 "+winRate()+" · 평균 이익 "+fmt(wins==0?0:grossWins/wins)+" · 평균 손실 "+fmt(closed==wins?0:grossLosses/(closed-wins)),12,FG));content.addView(text("수익계수 "+pf()+" · 최대낙폭 "+mdd(),12,FG));if(equityCurve.size()>1){title("평가잔고 추이");content.addView(new EquityPlot(this),new LinearLayout.LayoutParams(-1,140));}for(Trade t:trades){TextView v=text((t.entryTime==0?"진입시각 미기록":stamp(t.entryTime))+" → "+stamp(t.time)+" · "+t.name+" "+t.side+" ["+t.origin+" · "+t.strategy+"] · "+t.reason+"\n"+pct(t.roe)+" / "+fmt(t.pnl)+" USDT · 목표 "+fmt(t.target)+" / 청산 "+fmt(t.exit)+" / 슬리피지 "+fmt(t.slippage)+"% · 수수료 "+fmt(t.fees)+" · 펀딩 "+fmt(t.funding),13,t.pnl>=0?GREEN:RED);content.addView(v);}if(trades.isEmpty())content.addView(text("청산 기록 없음",13,DIM));}
 void settingNumber(String label,double val,double min,double max,double step,java.util.function.DoubleConsumer setter){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(48));content.addView(row,new LinearLayout.LayoutParams(-1,-2));TextView v=compact(label+"  "+shortNum(val),13,FG);v.setGravity(Gravity.CENTER_VERTICAL);row.addView(v,new LinearLayout.LayoutParams(0,-2,1));Button change=makeButton("변경",FG,12,()->{EditText e=new EditText(this);e.setInputType(8194);e.setText(shortNum(val));new AlertDialog.Builder(this).setTitle(label+" ("+shortNum(min)+"~"+shortNum(max)+")").setView(e).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{try{double n=Double.parseDouble(e.getText().toString());if(!Double.isFinite(n)||n<min||n>max)throw new Exception();setter.accept(n);save();render();}catch(Exception ex){Toast.makeText(this,"허용 범위를 확인하세요",Toast.LENGTH_LONG).show();}}).show();});LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(67),dp(36));bp.setMargins(dp(4),dp(3),dp(3),dp(3));row.addView(change,bp);}
 void toggleOption(String label,boolean checked,java.util.function.Consumer<Boolean> callback){Switch sw=new Switch(this);sw.setText(label);sw.setTextColor(FG);sw.setChecked(checked);content.addView(sw);sw.setOnCheckedChangeListener((v,x)->{callback.accept(x);save();render();});}
 boolean readOption(String key){try{return new JSONObject(getSharedPreferences(SwingMarket.PREF,0).getString("state","{}")).optBoolean(key,false);}catch(Exception e){return false;}}
 double optionNum(String key,double fallback){return Upgrade122.state(getSharedPreferences(SwingMarket.PREF,0)).optDouble(key,fallback);}
 void setOption(String key,Object val){synchronized(Upgrade122.class){try{android.content.SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);JSONObject j=new JSONObject(p.getString("state","{}"));j.put(key,val);p.edit().putString("state",j.toString()).commit();}catch(Exception ignored){}}}
 void settings(){
  SharedPreferences pref=getSharedPreferences(SwingMarket.PREF,0);
  title("L2 자동전환 전략");
  content.addView(compact("K1 준비 우선 · J1 추세 · 횡보 신규진입 금지",14,FG));
  content.addView(compact("4h ATR 3배 손절 · +3ATR 활성 · 3ATR 추적 · 역 10봉 채널 청산",12,DIM));
  toggleOption("OI1 필터 (1시간 OI +0.2% 이상)",readOption("oiEnabled"),x->setOption("oiEnabled",x));
  content.addView(compact("모의 수수료 0.05% / 슬리피지 0.02% 편도 · 펀딩 반영",11,DIM));
  title("모의투자 · 증거금");
  settingNumber("레버리지 (배)",leverage,1,5,1,x->leverage=(int)x);
  settingNumber("최대 동시 종목",maxPositions,1,6,1,x->maxPositions=(int)x);
  settingNumber("같은 방향 최대 종목",maxSame,1,6,1,x->maxSame=(int)x);
  settingNumber("종목당 증거금 (%)",perMargin*100,1,30,1,x->perMargin=x/100);
  settingNumber("총 증거금 (%)",totalMargin*100,1,100,1,x->totalMargin=x/100);
  toggleOption("일간 평가손실 10% 신규진입 제한",dailyGuard,x->dailyGuard=x);
  toggleOption("비상손절 (기본 OFF)",emergencyStop,x->emergencyStop=x);
  if(emergencyStop)settingNumber("비상손절 ROE (%)",stopRoe*100,.2,20,.1,x->stopRoe=x/100);
  title("고정 익절 · 손절");
  toggleOption("고정 익절 ON/OFF",readOption("fixedTpEnabled"),x->setOption("fixedTpEnabled",x));
  settingNumber("고정 익절 ROE (%)",optionNum("fixedTpRoe",.02)*100,0,50,.1,x->setOption("fixedTpRoe",x/100));
  toggleOption("고정 손절 ON/OFF",readOption("fixedSlEnabled"),x->setOption("fixedSlEnabled",x));
  settingNumber("고정 손절 ROE (%)",optionNum("fixedSlRoe",.015)*100,0,50,.1,x->setOption("fixedSlRoe",x/100));
  content.addView(compact("0%는 해당 고정 조건 미사용 · 기본 OFF",11,DIM));
  title("수익보호 트레일링");
  toggleOption("수익보호 트레일링",readOption("trailingEnabled"),x->setOption("trailingEnabled",x));
  settingNumber("활성화 ROE (%)",optionNum("trailingActivation",.04)*100,1,50,.5,x->setOption("trailingActivation",x/100));
  settingNumber("허용 반납폭 (%p)",optionNum("trailingRoe",.02)*100,.5,50,.5,x->setOption("trailingRoe",x/100));
  title("엔진 운영");
  toggleOption("해상 네트워크 BYPASS",Upgrade122.enabled(pref,"bypass",true),x->pref.edit().putBoolean("v122_bypass",x).apply());
  toggleOption("자동운영 · 재부팅 후 재개 안내",autoOperate,x->{autoOperate=x;if(x){running=true;systemStopped=false;allowEntries=true;}save();syncMonitor();});
  Button halt=new Button(this);halt.setText(systemStopped?"시스템 정지됨":"시스템 정지");content.addView(halt);
  halt.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("시스템 정지").setMessage("신규진입과 보유 포지션 감시를 모두 중지합니다.").setNegativeButton("취소",null).setPositiveButton("정지",(d,w)->{systemStopped=true;autoOperate=false;running=false;allowEntries=false;save();syncMonitor();render();}).show());
  Button reset=new Button(this);reset.setText("모의계좌 초기화 (100 USDT)");reset.setEnabled(!running||!L2Reset.ready(pref));content.addView(reset);reset.setOnClickListener(v->resetConfirm(false));
  if(pref.contains("l2_backup")){LinearLayout row=new LinearLayout(this);content.addView(row);btn(row,"초기화 전 백업 내보내기",()->exportOldBackup());}
  title("정보");content.addView(compact("Swing Blue V0.9 · 실제 주문 없음 · 독립 모의계좌 #"+BuildConfig.BUILD_NUMBER,11,DIM));
 }
 class EquityPlot extends View{Paint p=new Paint(3);EquityPlot(Context c){super(c);setBackgroundColor(PANEL);}protected void onDraw(Canvas a){super.onDraw(a);if(equityCurve.size()<2)return;double lo=Math.min(0,Collections.min(equityCurve)-initialEquity),hi=Math.max(0,Collections.max(equityCurve)-initialEquity);if(hi-lo<.001)hi=lo+.001;for(int i=1;i<equityCurve.size();i++){float x1=getWidth()*(i-1f)/(equityCurve.size()-1),x2=getWidth()*i/(float)(equityCurve.size()-1),y1=(float)((hi-(equityCurve.get(i-1)-initialEquity))/(hi-lo)*getHeight()),y2=(float)((hi-(equityCurve.get(i)-initialEquity))/(hi-lo)*getHeight());p.setColor(GREEN);p.setStrokeWidth(3);a.drawLine(x1,y1,x2,y2,p);}p.setColor(FG);p.setTextSize(22);a.drawText(String.format(Locale.US,"%+.2f USDT",hi),6,24,p);a.drawText(String.format(Locale.US,"%+.2f USDT",lo),6,getHeight()-8,p);}}
 void resetConfirm(boolean first){SharedPreferences pref=getSharedPreferences(SwingMarket.PREF,0);if(first&&L2Reset.ready(pref))return;new AlertDialog.Builder(this).setTitle(first?"L2 업그레이드 · 신규 테스트":"Swing Blue 모의계좌 초기화").setMessage("기존 기록을 앱 내부 JSON으로 백업하고 모의계좌를 100 USDT로 초기화합니다. 다른 앱에는 영향이 없습니다. 취소 시 신규 매매는 시작하지 않습니다.").setNegativeButton("나중에",null).setPositiveButton("백업 후 초기화",(d,w)->{try{stopService(new Intent(this,AnalysisService.class));L2Reset.reset(this,pref);running=false;held.clear();trades.clear();market.clear();cache.clear();equityCurve.clear();load();render();Toast.makeText(this,"백업 및 초기화 완료 · 시작 버튼으로 검증",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,"초기화 실패: "+e.getMessage(),Toast.LENGTH_LONG).show();}}).show();}
 void exportOldBackup(){try{SharedPreferences p=getSharedPreferences(SwingMarket.PREF,0);File f=new File(new File(getFilesDir(),"l2_backups"),p.getString("l2_backup",""));try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);exportPayload=out.toString("UTF-8");}Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,f.getName());startActivityForResult(i,122);}catch(Exception e){Toast.makeText(this,"백업 읽기 실패",Toast.LENGTH_SHORT).show();}}
 void syncMonitor(){try{Intent i=new Intent(this,AnalysisService.class);
 if(L2Reset.ready(getSharedPreferences(SwingMarket.PREF,0))&&running&&!systemStopped){if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
 else stopService(i);
 }catch(Exception e){message="감시 서비스 시작 제한: "+e.getMessage();getSharedPreferences(SwingMarket.PREF,0).edit().putString("serviceError",message).apply();}}
 void save(){if(!L2Reset.ready(getSharedPreferences(SwingMarket.PREF,0))){running=false;allowEntries=false;resetConfirm(true);return;}synchronized(Upgrade122.class){try{
  SharedPreferences pref=getSharedPreferences(SwingMarket.PREF,0);JSONObject j=Upgrade122.state(pref);
  j.put("running",running);j.put("autoOperate",autoOperate);j.put("systemStopped",systemStopped);j.put("allowEntries",allowEntries);
  j.put("leverage",leverage);j.put("maxPositions",maxPositions);j.put("maxSame",maxSame);j.put("perMargin",perMargin);j.put("totalMargin",totalMargin);
  j.put("stopRoe",stopRoe);j.put("emergencyStop",emergencyStop);j.put("dailyGuard",dailyGuard);
  pref.edit().putString("state",j.toString()).commit();
 }catch(Exception e){message="설정 저장 실패: "+e.getMessage();}}}
 void load(){try{
  JSONObject j=Upgrade122.state(getSharedPreferences(SwingMarket.PREF,0));cash=j.optDouble("cash",100);running=j.optBoolean("running",false);autoOperate=j.optBoolean("autoOperate",false);systemStopped=j.optBoolean("systemStopped",false);allowEntries=j.optBoolean("allowEntries",false);if(!L2Reset.ready(getSharedPreferences(SwingMarket.PREF,0))){running=false;allowEntries=false;autoOperate=false;}
  leverage=j.optInt("leverage",2);maxPositions=j.optInt("maxPositions",4);maxSame=j.optInt("maxSame",6);perMargin=j.optDouble("perMargin",.05);totalMargin=j.optDouble("totalMargin",.8);stopRoe=j.optDouble("stopRoe",.015);emergencyStop=j.optBoolean("emergencyStop",false);dailyGuard=j.optBoolean("dailyGuard",true);
  diagAnalyzed=j.optInt("diagAnalyzed",0);diagTrend=j.optInt("diagTrend",0);diagRsi=j.optInt("diagRsi",0);diagEligible=j.optInt("diagEligible",0);diagEntered=j.optInt("diagEntered",0);diagTime=j.optLong("diagTime",0);lastScan=j.optLong("lastScan",0);
  blockedUntil=j.optLong("blockedUntil",0);cooldownUntil=j.optLong("cooldownUntil",0);closed=j.optInt("closed",0);wins=j.optInt("wins",0);grossWins=j.optDouble("grossWins",0);grossLosses=j.optDouble("grossLosses",0);maxDrawdown=j.optDouble("maxDrawdown",0);highWater=j.optDouble("highWater",100);
  held.clear();trades.clear();equityCurve.clear();
  JSONArray ps=j.optJSONArray("positions");if(ps!=null)for(int i=0;i<ps.length();i++){JSONObject o=ps.getJSONObject(i);Position x=new Position(o.getString("n"),o.getString("s"),o.getDouble("e"),o.getDouble("q"),o.getDouble("m"));x.stop=o.optDouble("stop",0);x.take=o.optDouble("take",0);x.peakRoe=o.optDouble("peakRoe",0);x.time=o.optLong("entryTime");x.lastMarkTime=o.optLong("lastMarkTime");x.unrealized=o.optDouble("unrealized",0);x.entryLev=o.optInt("entryLeverage",leverage);x.exitAt=o.optLong("exitAt",0);x.strategy=o.optString("strategy","LEGACY");x.funding=o.optDouble("funding",0);x.exitPeriod=99;x.trailArmed=o.optBoolean("trailArmed",false);held.add(x);}
  JSONArray ts=j.optJSONArray("trades");if(ts!=null)for(int i=0;i<ts.length();i++){JSONObject o=ts.getJSONObject(i);Trade t=new Trade(o.getString("n"),o.getString("s"),o.getString("r"),o.getDouble("p"),o.getDouble("roe"),o.getDouble("e"),o.getDouble("x"));t.time=o.getLong("time");t.entryTime=o.optLong("entryTime",0);t.origin=o.optString("origin","AUTO");t.strategy=o.optString("strategy","LEGACY");t.marketState=o.optString("state","");t.fees=o.optDouble("fees",0);t.funding=o.optDouble("funding",0);t.entrySwitch=o.optBoolean("entrySwitch",false);t.exitSwitch=o.optBoolean("exitSwitch",false);t.target=o.optDouble("target",0);t.slippage=o.optDouble("slippage",0);trades.add(t);}
  JSONArray curve=j.optJSONArray("equityCurve");if(curve!=null)for(int i=0;i<curve.length();i++){double value=curve.optDouble(i);if(Double.isFinite(value))equityCurve.add(value);}
 }catch(Exception e){message="기록 읽기 실패: "+e.getMessage();}}
 @Override protected void onPause(){foreground=false;super.onPause();if(L2Reset.ready(getSharedPreferences(SwingMarket.PREF,0))&&running&&!systemStopped){try{Intent i=new Intent(this,AnalysisService.class);if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){message="백그라운드 시작 제한: "+e.getMessage();}}}
 @Override protected void onResume(){super.onResume();foreground=true;if(root!=null){held.clear();trades.clear();market.clear();cache.clear();load();if(page.equals("시장"))loadReadonlyMarket();render();}if(running&&!systemStopped)syncMonitor();}
 @Override protected void onDestroy(){destroyed=true;handler.removeCallbacks(loop);worker.shutdownNow();chartWorker.shutdownNow();super.onDestroy();}
}

