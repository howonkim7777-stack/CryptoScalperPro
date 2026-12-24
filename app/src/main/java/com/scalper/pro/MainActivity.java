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
 static final int BG=0xff061525, PANEL=0xff0d2841, FG=0xffedf3fc, GREEN=0xff35f58b, RED=0xffff5268, DIM=0xff9daec6, GOLD=0xffffc45a, BLUE=0xff56b5ff;
 final Handler handler=new Handler(Looper.getMainLooper()); final ExecutorService worker=Executors.newSingleThreadExecutor();
 final ArrayList<Coin> market=new ArrayList<>();final HashMap<String,Coin> cache=new HashMap<>();final ArrayList<Position> held=new ArrayList<>();final ArrayList<Trade> trades=new ArrayList<>();final ArrayList<Double> equityCurve=new ArrayList<>();
 LinearLayout root,content,nav;ScrollView activeScroll;String renderedPage="";final Map<String,Integer> scrollPositions=new HashMap<>();long lastTouch=0;int assetDays=7;String homeInterval="15m",homeInd1="MACD",homeInd2="ADX";String page="홈",symbol="BTCUSDT",overlay="EMA",message="대기",chartInterval="5m",indicator1="VOL",indicator2="MACD";boolean crossMode=true,filterRsi=true,filter15m=true,antiChase=true,filterVolume=true;int crossWindow=12;double crossVolume=1.2;boolean running=false,allowEntries=true,rsiExitEnabled=false,autoOperate=false,systemStopped=false,scanning=false,atrEnabled=false,trailingEnabled=true;long lastRiskPoll=0,lastCrossPoll=0,lastScan=0,lastCandleScan=-1,lastEngineReset=0,cooldownUntil=0,blockedUntil=0,lastEntryMinute=-1;int leverage=2,maxPositions=4,lossStreak=0;int rsiLong=23,rsiShort=75,rsiExitLong=75,rsiExitShort=25;double perMargin=.20,totalMargin=.80,takeRoe=.02,stopRoe=.015,atrMult=2.0,trailingRoe=.02,trailingActivation=.04,cash=100,dayStartEquity=100,initialEquity=100;long dayStart=0;int diagTrend=0,diagRsi=0,diagEligible=0,diagEntered=0,diagAnalyzed=0;long diagTime=0;int closed=0,wins=0;double grossWins=0,grossLosses=0,maxDrawdown=0,highWater=100;boolean destroyed=false,chartLoading=false,marketLoading=false;long marketFetched=0;String marketReadError="";volatile boolean foreground=true;static final String[] WATCH={"BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT","BNBUSDT","DOGEUSDT","ADAUSDT","LINKUSDT","AVAXUSDT","LTCUSDT","TRXUSDT","XLMUSDT"};long rankingHour=-1;final ArrayList<Coin> ranked=new ArrayList<>();
 static class Coin {JSONObject v123=new JSONObject();String name,signal="관망",why="대기";double e5_20,e5_50,e15_20,e15_50,e7_5,e99_5,e7_15,e99_15,ma99Gap,difValue,deaValue;double diPlus,diMinus,adx,adxPrev,gapATR,rsi15,atr5;long bar5,bar15;long[] times;boolean marketOk;double price,change,volume,rsi,ma30,ma60,slope30,slope60,atr,volumeRatio,macdHist,macdDelta;double[] close,open,high,low,rsis,volumes;long updated,candleTime;int longScore,shortScore;String longChecks="",shortChecks="",blockReason="";long emaCrossTime=0;String crossStatus="",longFilterDetail="",shortFilterDetail="";}
 static class Position {String strategy="LEGACY";double mark=0,grossRoe=0;String name,side;double entry,qty,margin,stop,take,high,low,peakRoe,unrealized;int entryLev=2;boolean trailArmed;long lastExitBar;double prevExitDif=Double.NaN,prevExitDea=Double.NaN;long time,lastMarkTime;Position(String n,String s,double e,double q,double m){name=n;side=s;entry=e;qty=q;margin=m;high=e;low=e;time=System.currentTimeMillis();}}
 static class Trade {String origin="AUTO",strategy="LEGACY";long entryDelay=-1;double grossRoe=Double.NaN,funding=Double.NaN;String name,side,reason;double pnl,roe,entry,exit,target,slippage;long time,entryTime;Trade(String n,String s,String r,double p,double rr,double en,double ex){name=n;side=s;reason=r;pnl=p;roe=rr;entry=en;exit=ex;time=System.currentTimeMillis();}}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);try{Strategy123.migrate(this,getSharedPreferences("v071",0));}catch(Exception e){message="설정 이전 실패: "+e.getMessage();}load();createChannel();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7);render();handler.post(loop);}
 long lastUiRefresh=0;String lastUiState="";
 final Runnable loop=new Runnable(){public void run(){if(destroyed)return;
 if(foreground&&System.currentTimeMillis()-lastUiRefresh>=10000L&&System.currentTimeMillis()-lastTouch>3000){
 lastUiRefresh=System.currentTimeMillis();
 if(!"설정".equals(page)){String snapshot=getSharedPreferences("v071",0).getString("state","{}");boolean changed=!snapshot.equals(lastUiState);lastUiState=snapshot;if(changed||"홈".equals(page)||"시장".equals(page)){held.clear();trades.clear();market.clear();cache.clear();load();if("시장".equals(page))loadReadonlyMarket();render();}else if("차트".equals(page)){String key=symbol+":"+chartInterval;long fetched=chartFetched.getOrDefault(key,0L);if(System.currentTimeMillis()/BinanceNetwork.interval(chartInterval)>fetched/BinanceNetwork.interval(chartInterval))requestChart(symbol,chartInterval);}}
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
 void createChannel(){TradeAlerts125.channels(this);}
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
 Button makeButton(String label,int color,int size,Runnable f){Button b=new Button(this);b.setAllCaps(false);b.setTextSize(size);b.setText(label);b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff7b8799,color}));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(label.startsWith("●")?0xff087f70:0xff30425c);bg.setCornerRadius(dp(9));b.setBackground(bg);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(3),0,dp(3),0);b.setGravity(Gravity.CENTER);b.setOnClickListener(v->f.run());return b;}
 int buttonColor(String label){if(label.equals("시작")||label.equals("진입금지")||label.equals("진입 재개"))return RED;if(label.equals("분석 중지")||label.equals("진입허용")||label.equals("진입 중지"))return GREEN;return FG;}
 Button btn(LinearLayout row,String label,Runnable f){return rowButton(row,label,buttonColor(label),13,40,3,f);}
 Button smallBtn(LinearLayout row,String label,Runnable f){return rowButton(row,label,buttonColor(label),11,30,2,f);}
 Button rowButton(LinearLayout row,String label,int color,int size,int height,int margin,Runnable f){Button b=makeButton(label,color,size,f);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,dp(height),1f);bp.setMargins(dp(margin),dp(margin),dp(margin),dp(margin));row.addView(b,bp);return b;}
 void disabledButton(Button b,boolean enabled){b.setEnabled(enabled);b.setAlpha(enabled?1f:.48f);}
 android.graphics.drawable.GradientDrawable frame125(int color,int stroke){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(11));d.setStroke(dp(1),stroke);return d;}
 void title(String s){TextView t=text(s,15,BLUE);t.setTypeface(null,Typeface.BOLD);t.setBackground(frame125(0xff102c46,0xff225e91));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(3));content.addView(t,lp);}
 void stat125(LinearLayout row,String label,String value,int color){LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);cell.setBackground(frame125(0xff13314b,0xff28608c));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(cell,lp);TextView a=compact(label,10,DIM),b=compact(value,16,color);b.setTypeface(null,Typeface.BOLD);cell.addView(a);cell.addView(b);}
 void meter125(LinearLayout c,String name,double value,double target,boolean pass,boolean fresh){if(!Double.isFinite(value)||!Double.isFinite(target)||target<=0)return;LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);c.addView(r);r.addView(compact(name,10,DIM),new LinearLayout.LayoutParams(dp(66),-2));ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress((int)Math.min(100,Math.max(0,100*value/target)));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(!fresh?DIM:pass?GREEN:RED));r.addView(bar,new LinearLayout.LayoutParams(0,dp(8),1));r.addView(compact(String.format(Locale.US,"%.2f/%.2f",value,target),10,FG));}
 
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 @Override public boolean dispatchTouchEvent(MotionEvent e){lastTouch=System.currentTimeMillis();return super.dispatchTouchEvent(e);}
 void render(){if(destroyed)return;if(activeScroll!=null)scrollPositions.put(renderedPage,activeScroll.getScrollY());renderedPage=page;root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setOnApplyWindowInsetsListener((view,insets)->{int top=insets.getSystemWindowInsetTop(),bottom=insets.getSystemWindowInsetBottom();view.setPadding(0,top,0,bottom);return insets;});setContentView(root);root.requestApplyInsets();LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setPadding(dp(5),0,dp(5),0);root.addView(brand);ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_sp128_launcher);brand.addView(logo,new LinearLayout.LayoutParams(dp(36),dp(36)));TextView heading=text("SCALPER PRO   #128",21,BLUE);heading.setTypeface(null,Typeface.BOLD);brand.addView(heading,new LinearLayout.LayoutParams(0,-2,1));TextView badge=compact("모의매매",11,FG);badge.setBackground(frame125(0xff07559b,BLUE));brand.addView(badge);String health=Watchdog125.status(this);root.addView(text("PAPER TRADING · "+(!running?"사용자 중지":health),12,!running?DIM:QuietHealth.color(TradeAlerts125.prefs(this),GREEN,RED,GOLD)));if(systemStopped)root.addView(text("■ 시스템 정지됨 · 사용자가 직접 재개해야 합니다",15,RED));ScrollView scroll=new ScrollView(this);activeScroll=scroll;root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));content=new LinearLayout(this);content.setPadding(8,2,8,2);content.setOrientation(LinearLayout.VERTICAL);scroll.setFillViewport(true);scroll.addView(content,new android.widget.ScrollView.LayoutParams(-1,-2));switch(page){case "홈":home();break;case "차트":chart();break;case "시장":scanner();break;case "기록":records();break;case "관리":assets();break;default:settings();}nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setBackgroundColor(PANEL);nav.setMinimumHeight(dp(48));root.addView(nav,new LinearLayout.LayoutParams(-1,dp(48)));for(String s:new String[]{"홈","차트","시장","기록","관리","설정"}){TextView v=text((s.equals("홈")?"⌂":s.equals("차트")?"▥":s.equals("시장")?"◎":s.equals("기록")?"▤":s.equals("관리")?"◈":"⚙")+"\n"+s,12,page.equals(s)?FG:DIM);v.setGravity(Gravity.CENTER);if(page.equals(s))v.setBackground(frame125(0xff095daa,BLUE));nav.addView(v,new LinearLayout.LayoutParams(0,dp(48),1));v.setOnClickListener(w->{page=s;render();});}int restore=scrollPositions.getOrDefault(page,0);scroll.post(()->{if(activeScroll==scroll)scroll.scrollTo(0,restore);});}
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
 content.addView(text("정상 통신 "+Math.max(0,active-outage)/60000+"분 · 장애 "+outage/60000+"분 · 가동률 "+(active>0?decimal2(100.0*Math.max(0,active-outage)/active):"--")+"%",12,DIM));content.addView(text("장애 "+p.getLong("v124_outageCount",0)+"회 · 복구 "+p.getLong("v124_reconnectCount",0)+"회 · 최근 장애 "+lastOutage/60000+"분",11,DIM));content.addView(text("기존 버전 가동 "+p.getLong("engineActiveMillis",0)/60000+"분 · 장애 "+p.getLong("engineOutageTotalMillis",0)/60000+"분 (별도 보존)",11,DIM));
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
 new AlertDialog.Builder(this).setTitle("네트워크 상세 진단 · #128")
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
 void home(){title("PAPER TRADING · 계좌 현황");double eq=equity();SharedPreferences pref=getSharedPreferences("v071",0);JSONObject daily=todayDaily(Upgrade122.state(pref));
 LinearLayout accountCard=new LinearLayout(this);accountCard.setOrientation(LinearLayout.VERTICAL);accountCard.setPadding(dp(8),dp(5),dp(8),dp(5));accountCard.setBackground(frame125(0xff0c2943,0xff318ad0));content.addView(accountCard,new LinearLayout.LayoutParams(-1,-2));
 LinearLayout balance=new LinearLayout(this);balance.setGravity(Gravity.CENTER_VERTICAL);accountCard.addView(balance);
 LinearLayout amount=new LinearLayout(this);amount.setOrientation(LinearLayout.VERTICAL);balance.addView(amount,new LinearLayout.LayoutParams(0,-2,1));
 amount.addView(compact("총평가자산 (모의) · USDT",12,DIM));TextView big=compact(decimal2(eq),32,FG);big.setTypeface(null,Typeface.BOLD);amount.addView(big);
 amount.addView(compact(pct((eq-initialEquity)/initialEquity)+" ("+String.format(Locale.US,"%+.2f",eq-initialEquity)+")",14,eq>=initialEquity?GREEN:RED));
 if(equityCurve.size()>1)balance.addView(new Spark125(this),new LinearLayout.LayoutParams(0,dp(82),1));
 LinearLayout stats=new LinearLayout(this);accountCard.addView(stats);stat125(stats,"거래",String.valueOf(closed),FG);stat125(stats,"승률",winRate(),GREEN);stat125(stats,"MDD",mdd(),FG);stat125(stats,"PF",pf(),FG);
 accountCard.addView(compact("실현 "+fmt(cash-initialEquity)+" · 잔액 "+fmt(cash)+" · 보유 "+held.size()+"/"+maxPositions+" · 증거금 "+fmt(usedMargin()),12,DIM));
 accountCard.addView(compact(todayDailyLine(daily),12,dailyColor(daily)));
 if(!running&&Upgrade122.state(pref).has("testStart128")&&closed==0&&held.isEmpty())accountCard.addView(compact("R1 새 모의테스트 · 시작 버튼을 누르세요",12,GREEN));
 LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);content.addView(actions,new LinearLayout.LayoutParams(-1,-2));
 btn(actions,running?"분석 중지":"시작",()->{running=!running;if(running){systemStopped=false;allowEntries=true;pref.edit().putBoolean("networkSafetyPause",false).apply();}else{autoOperate=false;pref.edit().remove("v122_lastTick").apply();}save();syncMonitor();render();});
 btn(actions,allowEntries?"진입 중지":"진입 재개",()->{allowEntries=!allowEntries;if(allowEntries){running=true;systemStopped=false;}save();syncMonitor();render();});
 LinearLayout stateCard=new LinearLayout(this);stateCard.setOrientation(LinearLayout.VERTICAL);stateCard.setBackground(frame125(PANEL,0xff225e91));stateCard.setPadding(dp(5),dp(4),dp(5),dp(4));content.addView(stateCard,new LinearLayout.LayoutParams(-1,-2));
 long heartbeat=pref.getLong("serviceHeartbeat",0),lastOk=pref.getLong("engineLastOk",0),now=System.currentTimeMillis();boolean netOk=lastOk>0&&now-lastOk<120000&&pref.getString("engineNetError","").isEmpty();
 boolean can=Upgrade122.entryAllowed(pref);boolean manualMode=Strategy123.manual(Upgrade122.state(pref));String healthLabel=Watchdog125.status(this);String gate=!running||systemStopped||!allowEntries?"중지":!can?"통신 일시정지":manualMode?"수동 모드":"자동 모드";
 stateCard.addView(compact("실시간 데이터 "+(!running?"분석 정지":netOk?"최근 수신 정상 (감시 상태 별도)":"수신 대기/지연")+" · 신규진입 "+gate,12,netOk&&can?GREEN:DIM));
 stateCard.addView(compact("BYPASS "+(Upgrade122.enabled(pref,"bypass",false)?"ON":"OFF")+" · "+Watchdog125.status(this),12,QuietHealth.color(TradeAlerts125.prefs(this),GREEN,RED,GOLD)));
 stateCard.addView(compact("마지막 분석 "+(lastScan==0?"기록 없음":stamp(lastScan))+" · 감시 "+(heartbeat==0?"없음":stamp(heartbeat)),11,DIM));
 title("EMA20/99 진입 현황");JSONObject hs=Upgrade122.state(pref);JSONObject stat=hs.optJSONObject("stats124");if(stat==null)stat=new JSONObject();
 content.addView(compact(Strategy123.effectiveLabel(hs)+" · "+hs.optString("entryMode124","AUTO")+(Strategy123.manual(hs)?" · 자동 신규진입 OFF":" · 자동 신규진입 모드"),12,GREEN));
 LinearLayout summary=new LinearLayout(this);content.addView(summary);stat125(summary,"분석",diagAnalyzed+"/12",BLUE);stat125(summary,"LONG 준비",String.valueOf(hs.optInt("diagLong124")),GREEN);stat125(summary,"SHORT 준비",String.valueOf(hs.optInt("diagShort124")),RED);stat125(summary,"유효교차",String.valueOf(diagTrend),FG);
 LinearLayout summary2=new LinearLayout(this);content.addView(summary2);for(String x:new String[]{"최종충족\n"+diagEligible,"장애연관\n"+stat.optInt("missedNetwork"),"오늘 진입\n"+diagEntered})summary2.addView(compact(x,14,FG),new LinearLayout.LayoutParams(0,-2,1));
 content.addView(compact("장애연관: 이후 진입 "+stat.optInt("networkLaterEntered128")+" · 만료 "+stat.optInt("networkExpired128")+" · 미확정 "+stat.optInt("networkPending128"),11,DIM));
 content.addView(compact("LONG 준비 "+hs.optInt("diagLong124")+" · SHORT 준비 "+hs.optInt("diagShort124")+" | AUTO "+stat.optInt("autoToday")+" / 수동 "+stat.optInt("manualToday"),12,GREEN));
 LinearLayout preview=new LinearLayout(this);preview.setOrientation(LinearLayout.VERTICAL);preview.setBackground(frame125(PANEL,0xff225e91));preview.setPadding(dp(5),dp(3),dp(5),dp(3));content.addView(preview);
 preview.addView(compact("MARKET SCANNER · "+(Strategy123.config(hs).coreOnly?"12 감시 / 6 자동":"12 감시 / 12 자동"),12,BLUE));JSONArray snaps=hs.optJSONArray("marketSnapshot");
 if(snaps==null||snaps.length()==0)preview.addView(compact("확정봉 수신 대기",12,DIM));
 else{for(int i=0;i<Math.min(5,snaps.length());i++){JSONObject coin=snaps.optJSONObject(i);if(coin==null)continue;boolean current=coin.optBoolean("valid123")&&now-coin.optLong("updated")<120000;String side=coin.optString("signal","관망");LinearLayout row125=new LinearLayout(this);preview.addView(row125);row125.addView(compact(coin.optString("name"),12,FG),new LinearLayout.LayoutParams(0,-2,2));row125.addView(compact(current?side:"대기",12,!current?DIM:side.equals("LONG")?GREEN:side.equals("SHORT")?RED:DIM),new LinearLayout.LayoutParams(0,-2,1));row125.addView(compact("ADX "+(current?decimal2(coin.optDouble("adx",Double.NaN)):"--"),11,DIM),new LinearLayout.LayoutParams(0,-2,1));row125.setOnClickListener(v->{page="시장";render();});}}
 Button marketMore=makeButton("시장 전체 보기",BLUE,11,()->{page="시장";render();});preview.addView(marketMore,new LinearLayout.LayoutParams(-1,dp(30)));
 content.addView(compact("시장 분석 "+(running?"가동":"중지")+" · 서비스 "+(running&&heartbeat>0&&now-heartbeat<120000?"감시":"대기")+" · 포지션 청산 "+(running?"감시":"중지"),12,running?GREEN:DIM));
 content.addView(text(diagTime==0?"":"마지막 진단 "+stamp(diagTime),12,DIM));
 if((!Strategy123.manual(hs)&&System.currentTimeMillis()<cooldownUntil)||System.currentTimeMillis()<blockedUntil)content.addView(text("신규 진입 제한: "+stamp(Strategy123.manual(hs)?blockedUntil:Math.max(cooldownUntil,blockedUntil))+"까지 (분석·기록은 계속 가능)",13,RED));title("보유 포지션 · 터치 시 바이낸스 선물 차트");if(held.isEmpty())content.addView(text("보유 포지션 없음",14,DIM));for(Position p:new ArrayList<>(held)){Coin c=cache.get(p.name);double price=p.mark>0?p.mark:p.qty==0?p.entry:p.entry+p.unrealized/p.qty*("LONG".equals(p.side)?1:-1);TextView t=text(p.name+"  "+p.side+" ["+p.strategy+"]  "+pct((price-p.entry)/p.entry*("LONG".equals(p.side)?p.entryLev:-p.entryLev))+" · 순 "+pct(p.margin>0?p.unrealized/p.margin:0)+"\n진입시각 "+stamp(p.time)+" · 보유 "+Math.max(0,(System.currentTimeMillis()-p.time)/60000L)+"분"+"\n진입 "+fmt(p.entry)+"  현재 "+fmt(price)+"\n최고 ROE "+pct(p.peakRoe)+" · 트레일링 "+(p.trailArmed?"활성":"대기")+"\n익절 "+fmt(p.take)+"  손절 "+fmt(p.stop),14,"LONG".equals(p.side)?GREEN:RED);content.addView(t);t.setOnClickListener(v->openBinanceFutures(p.name));Button b=new Button(this);b.setText(p.name+" 개별 모의청산");content.addView(b);b.setOnClickListener(v->new AlertDialog.Builder(this).setMessage(p.name+" 포지션을 모의 시장가로 청산할까요?").setNegativeButton("취소",null).setPositiveButton("청산",(d,w)->{if(!running){Toast.makeText(this,"먼저 분석을 시작하세요",Toast.LENGTH_SHORT).show();return;}getSharedPreferences("v071",0).edit().putString("v122_close",p.name).apply();Toast.makeText(this,"최신 가격으로 청산 요청",Toast.LENGTH_SHORT).show();render();}).show());}homeChart();networkPanel();}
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
 SharedPreferences p=getSharedPreferences("v071",0);String block=manualBlock(c,side,p,Upgrade122.state(p),System.currentTimeMillis());
 if(!block.isEmpty()){Toast.makeText(this,block,Toast.LENGTH_SHORT).show();return;}
 new AlertDialog.Builder(this).setTitle("모의 수동 "+side).setMessage(c.name+" · "+side+" · "+leverage+"배\n예상 증거금 최대 "+fmt(equity()*perMargin)+" USDT (가용 한도 내)\n모든 전략 필터 면제 · 계좌 제한 유지\n실제 주문은 발생하지 않습니다.").setNegativeButton("취소",null).setPositiveButton("모의 진입 요청",(d,w)->{
  String latest=manualBlock(c,side,p,Upgrade122.state(p),System.currentTimeMillis());if(!latest.isEmpty()){Toast.makeText(this,latest,Toast.LENGTH_SHORT).show();return;}
  try{JSONObject req=new JSONObject();req.put("name",c.name);req.put("side",side);p.edit().remove("manualResult").remove("manualResultTime").putString("manualRequest",req.toString()).commit();Toast.makeText(this,"수동진입 요청 · 엔진에서 재검증",Toast.LENGTH_SHORT).show();render();}catch(Exception e){message=e.getMessage();}
 }).show();
 }
 void loadReadonlyMarket(){
  try{
   android.content.SharedPreferences pref=getSharedPreferences("v071",0);
   if(running){marketFetched=diagTime;return;}JSONArray a=new JSONArray(pref.getString("readonlyMarket","[]"));
   if(a.length()==0)return;
   marketFetched=pref.getLong("readonlyMarketTime",0);market.clear();
   for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Coin c=new Coin();c.v123=o;
    c.name=o.getString("name");c.price=o.optDouble("price");c.change=o.optDouble("change");c.rsi=o.optDouble("rsi");
    c.e5_20=o.optDouble("e5_20");c.e5_50=o.optDouble("e5_50");c.e15_20=o.optDouble("e15_20");c.e15_50=o.optDouble("e15_50");
    c.slope30=o.optDouble("slope30");c.slope60=o.optDouble("slope60");c.e7_5=o.optDouble("ema7_5");c.e99_5=o.optDouble("ema99_5");c.e7_15=o.optDouble("ema7_15");c.e99_15=o.optDouble("ema99_15");
    c.ma99Gap=o.optDouble("ma99Gap");c.gapATR=o.optDouble("gapATR",Double.NaN);c.atr5=o.optDouble("atr5",Double.NaN);c.bar5=o.optLong("bar5",0);c.bar15=o.optLong("bar15",0);c.rsi15=o.optDouble("rsi15",0);c.diPlus=o.optDouble("diPlus",0);c.diMinus=o.optDouble("diMinus",0);c.adx=o.optDouble("adx",0);c.adxPrev=o.optDouble("adxPrev",0);c.marketOk=o.optBoolean("marketOk");c.difValue=o.optDouble("dif");c.deaValue=o.optDouble("dea");c.macdHist=o.optDouble("macdHist");
    c.diPlus=o.optDouble("diPlus");c.diMinus=o.optDouble("diMinus");c.adx=o.optDouble("adx");c.adxPrev=o.optDouble("adxPrev");c.marketOk=o.optBoolean("marketOk");
    c.signal=o.optString("signal");c.longScore=o.optInt("longScore");c.shortScore=o.optInt("shortScore");c.why=o.optString("why");c.updated=o.optLong("updated");market.add(c);
   }
  }catch(Exception e){marketReadError=e.toString();}
 }
 long lastReadAttempt=0;
 void refreshReadonlyMarket(){
  if(marketLoading||running)return;lastReadAttempt=System.currentTimeMillis();marketLoading=true;marketReadError="";
  worker.execute(()->{
   JSONArray out=new JSONArray();String err="";
   for(String name:WATCH){
    if(destroyed||!foreground||Upgrade122.state(getSharedPreferences("v071",0)).optBoolean("running"))break;
    try{
     JSONArray k5=BinanceNetwork.klines(this,name,"5m",500,"market");
     JSONArray k15=BinanceNetwork.klines(this,name,"15m",750,"market");
     JSONObject st=Upgrade122.state(getSharedPreferences("v071",0));
     JSONObject o=Strategy123.snapshot(name,k5,k15,st,System.currentTimeMillis());out.put(o);
    }catch(Exception e){err=name+": "+e.getClass().getSimpleName();}
   }
   String finalErr=err;
   if(out.length()>0)getSharedPreferences("v071",0).edit().putString("readonlyMarket",out.toString()).putLong("readonlyMarketTime",System.currentTimeMillis()).apply();
   handler.post(()->{marketLoading=false;marketReadError=finalErr;if(!destroyed){loadReadonlyMarket();if(page.equals("시장"))render();}});
  });
 }
 boolean barsFresh(Coin c,long now){return c.v123.optBoolean("valid123")&&c.updated>0&&now>=c.updated&&now-c.updated<120000&&c.bar5>0&&now-c.bar5>=300000&&now-c.bar5<600000&&c.bar15>0&&now-c.bar15>=900000&&now-c.bar15<1800000;}
 String manualBlock(Coin c,String side,SharedPreferences p,JSONObject st,long now){return entryBlock(c,side,p,st,now,true);}
 String entryBlock(Coin c,String side,SharedPreferences p,JSONObject st,long now,boolean manual){
  if(manual!=Strategy123.manual(st))return manual?"AUTO 모드":"MANUAL 모드";
  if(!manual&&!barsFresh(c,now))return "최신 확정봉 대기";
  if(!st.optBoolean("running")||st.optBoolean("systemStopped")||!st.optBoolean("allowEntries",true))return "자동운영/진입 중지";
  if(p.getBoolean("networkSafetyPause",false)&&!Upgrade122.enabled(p,"bypass",false))return "통신 안전 정지";
  if(!manual&&!p.getString("engineNetError","").isEmpty())return "통신 복구 대기";
  if(p.getBoolean("lock_"+c.name,false))return "종목 진입금지";
  if(now<st.optLong("blockedUntil",0))return "일간 10% 제한 · "+stamp(st.optLong("blockedUntil"));
  if(!manual&&now<st.optLong("cooldownUntil",0))return "연속손절 휴식";
  if(manual&&!p.getString("manualRequest","").isEmpty())return "수동 요청 처리 중";
  JSONArray ps=st.optJSONArray("positions");if(ps==null)ps=new JSONArray();
  if(ps.length()>=st.optInt("maxPositions",4))return "최대 보유 종목";
  double used=0,eq=st.optDouble("cash",100);
  for(int i=0;i<ps.length();i++){JSONObject pos=ps.optJSONObject(i);if(pos==null)continue;if(c.name.equals(pos.optString("n")))return "이미 보유 중";used+=pos.optDouble("m",0);eq+=pos.optDouble("unrealized",0);}
  if(!manual&&now<p.getLong("ban_"+c.name+"_"+side,0))return "손절 후 재진입 제한";
  if(!Upgrade122.marksFresh(ps,now))return "보유 시세 확인 대기";
  Ema2099.Config cfg=Strategy123.config(st);
  if(!manual&&c.v123.optLong("revision123",-1)!=st.optLong("strategyRevision123"))return "설정 변경 후 갱신 대기";
  if(!manual&&!Ema2099.autoSymbol(cfg,c.name))return "자동 관찰 전용";
  if(!manual&&cfg.slopeOn&&Ema2099.slopeType("LONG".equals(side)?1:-1,c.v123.optDouble("slope123",Double.NaN),c.v123.optDouble("prevSlope124",Double.NaN),cfg.slope,cfg.weak,cfg.weakOn)==0)return "EMA99 기울기";
  if(!manual&&cfg.adxOn&&(!c.v123.has("adx")||c.v123.optDouble("adx")<cfg.adx))return "ADX 강도";
  double margin=Math.min(eq*st.optDouble("perMargin",.2),Math.max(0,Math.min(st.optDouble("cash",100)-used,eq*st.optDouble("totalMargin",.8)-used)));
  if(!manual&&!cfg.riskA)margin=Upgrade122.directionalMargin(p,ps,side,eq,margin);
  String risk=manual||cfg.riskA?"":Upgrade122.risk(p,ps,side,eq,margin);if(!risk.isEmpty())return risk;if(margin<1||st.optDouble("cash",100)<=0)return "증거금 부족";
  return "";
 }
 void checkLine(LinearLayout card,JSONObject o,boolean fresh,String[] labels,String[] keys){
  android.text.SpannableStringBuilder str=new android.text.SpannableStringBuilder();
  for(int i=0;i<keys.length;i++){boolean off=(keys[i].equals("slopeOk123")&&!o.optBoolean("slopeOn123",true))||(keys[i].equals("adxOk123")&&!o.optBoolean("adxOn123",true));boolean pass=o.optBoolean(keys[i]);int from=str.length();str.append(labels[i]).append(off?" OFF":!fresh?" ?":pass?" ✓":" ×").append("  ");str.setSpan(new android.text.style.ForegroundColorSpan(off||!fresh?DIM:pass?GREEN:RED),from,str.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
  TextView v=compact("",11,FG);v.setText(str);card.addView(v);
 }
 void scanner(){title("시장 · 12종목");SharedPreferences p=getSharedPreferences("v071",0);JSONObject st=Upgrade122.state(p);Ema2099.Config currentCfg=Strategy123.config(st);if(running)marketFetched=diagTime;else if(marketFetched==0)loadReadonlyMarket();
 LinearLayout controls=new LinearLayout(this);content.addView(controls);btn(controls,"필터",()->filterDialog());btn(controls,Strategy123.manual(st)?"MANUAL":"AUTO",()->{try{Strategy123.mode(p,!Strategy123.manual(Upgrade122.state(p)));render();}catch(Exception e){Toast.makeText(this,"모드 변경 실패",Toast.LENGTH_SHORT).show();}});btn(controls,"새로고침",()->{if(running){p.edit().putBoolean("refresh124",true).apply();Toast.makeText(this,"엔진 우선 갱신 요청",Toast.LENGTH_SHORT).show();}else refreshReadonlyMarket();});
 long now=System.currentTimeMillis(),age=now-marketFetched;content.addView(compact((running?"엔진 공유":"읽기 전용")+" · "+(marketFetched==0?"미수신":stamp(marketFetched))+(age>120000?" · 오래된 데이터":""),11,age>120000?RED:GREEN));
 if(!running&&!marketLoading&&age>120000&&now-lastReadAttempt>120000)refreshReadonlyMarket();
 String result=p.getString("manualResult","");long resultTime=p.getLong("manualResultTime",0);if(!p.getString("manualRequest","").isEmpty())content.addView(compact("수동 요청 처리 중 · 최신 체결시세 확인",11,GOLD));if(!result.isEmpty()&&resultTime>0&&now-resultTime>=0&&now-resultTime<60000){LinearLayout notice=new LinearLayout(this);notice.setGravity(Gravity.CENTER_VERTICAL);content.addView(notice);TextView info=compact(result,11,GOLD);notice.addView(info,new LinearLayout.LayoutParams(0,-2,1));Button dismiss=makeButton("닫기",FG,11,()->{p.edit().remove("manualResult").remove("manualResultTime").apply();render();});notice.addView(dismiss,new LinearLayout.LayoutParams(dp(54),dp(30)));}
 content.addView(compact("✓ 충족 · × 미충족 · OFF 미적용 · MANUAL 전략필터 면제",10,DIM));
 Map<String,Coin> byName=new HashMap<>();for(Coin c:market)byName.put(c.name,c);
 for(String name:WATCH){Coin c=byName.get(name);LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(PANEL);bg.setCornerRadius(dp(10));card.setBackground(frame125(PANEL,0xff225e91));card.setPadding(dp(8),dp(4),dp(8),dp(4));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(3),0,dp(3));content.addView(card,lp);
 if(c==null){c=new Coin();c.name=name;}final Coin chosen=c;
 boolean locked=p.getBoolean("lock_"+name,false),fresh=barsFresh(c,now);TextView head=compact(name+(Ema2099.autoSymbol(currentCfg,name)?" · AUTO 대상":" · 관찰 전용")+" · "+fmt(c.price)+"  "+String.format(Locale.US,"%+.2f%%",c.change),14,c.change>=0?GREEN:RED);card.addView(head);head.setOnClickListener(v->openBinanceFutures(name));
 JSONObject o=c.v123;long cross=o.optLong("cross123"),expiry=o.optLong("expires123");double elapsed=cross>0?Math.max(0,now-cross)/60000.0:0;
 card.addView(compact(c.signal+" · "+(cross>0?stamp(cross)+" / "+String.format(Locale.US,"%.0f분 경과 · %.0f분 남음",elapsed,Math.max(0,expiry-now)/60000.0):"교차 대기")+" · 수신 "+(c.updated>0?kstStamp(c.updated,"HH:mm:ss"):"없음"),11,fresh?FG:DIM));
 int slopeType=o.optInt("slopeType124");int direction="LONG".equals(c.signal)?1:-1;double sl=o.optDouble("slope123",Double.NaN),prev=o.optDouble("prevSlope124",Double.NaN);
 LinearLayout metrics=new LinearLayout(this);card.addView(metrics);
 metrics.addView(compact("EMA99 "+String.format(Locale.US,"%+.3f",sl)+" "+(direction*sl>direction*prev?"↗강화":"약화")+"\n"+(o.optBoolean("slopeOn123",true)?slopeType==3?"A+B ✓":slopeType==1?"A ✓":slopeType==2?"B ✓":"×":"OFF")+" / "+o.optDouble("targetSlope123",.15)+(currentCfg.weakOn?"·"+o.optDouble("weakSlope124",.05):" · B OFF"),12,!fresh||!o.optBoolean("slopeOn123",true)?DIM:slopeType>0?GREEN:RED),new LinearLayout.LayoutParams(0,-2,1));
 metrics.addView(compact("ADX "+String.format(Locale.US,"%.1f / %.1f",o.optDouble("adx",Double.NaN),o.optDouble("targetAdx123",20))+"\n"+(!o.optBoolean("adxOn123",true)?"OFF":o.optBoolean("adxOk123")?"충족 ✓":"미충족 ×"),12,!fresh||!o.optBoolean("adxOn123",true)?DIM:o.optBoolean("adxOk123")?GREEN:RED),new LinearLayout.LayoutParams(0,-2,1));
 LinearLayout pull=new LinearLayout(this);card.addView(pull);
 pull.addView(compact(String.format(Locale.US,"ATR %.2f / %.2f %s",o.optDouble("depth123",0),o.optDouble("targetDepth123",0),o.optBoolean("atrDepthOk124")?"✓":"×"),11,!fresh?DIM:o.optBoolean("atrDepthOk124")?GREEN:RED),new LinearLayout.LayoutParams(0,-2,1));
 pull.addView(compact(String.format(Locale.US,"EMA20 %.2f / %.2f %s",o.optDouble("approachDistance124",Double.NaN),o.optDouble("targetApproach124",.25),!currentCfg.approachOn?"OFF":o.optBoolean("approachOk124")?"✓":"×"),11,!fresh||!currentCfg.approachOn?DIM:o.optBoolean("approachOk124")?GREEN:RED),new LinearLayout.LayoutParams(0,-2,1));
 meter125(card,"ATR 이동",o.optDouble("advance123",0),.5,o.optBoolean("advanceOk123"),fresh);meter125(card,"ATR 되돌림",o.optDouble("depth123",0),o.optDouble("targetDepth123",0),o.optBoolean("atrDepthOk124"),fresh);
 checkLine(card,o,fresh,new String[]{"이동 "+String.format(Locale.US,"%.2f/0.50",o.optDouble("advance123",0)),currentCfg.approachOn?"되돌림 OR":"ATR 되돌림",currentCfg.strictRecovery?"방향+EMA20 회복":"방향 회복"},new String[]{"advanceOk123","depthOk123","recovered123"});
 String lb=manualBlock(c,"LONG",p,st,now),sb=manualBlock(c,"SHORT",p,st,now);boolean l=lb.isEmpty(),sh=sb.isEmpty();
 String autoBlock=!Ema2099.autoSymbol(currentCfg,name)?"자동 관찰 전용":!Strategy123.ready(o,now)?o.optString("why","교차 대기"):entryBlock(c,c.signal,p,st,now,false);
 if(autoBlock.isEmpty()&&st.optLong("consumed123_"+name,-1)>=cross)autoBlock="동일 교차 중복";
 card.addView(compact(Strategy123.manual(st)?(l||sh?"MANUAL · 진입 가능":"MANUAL · "+lb):!fresh?"AUTO · 최신 확정봉 대기":autoBlock.isEmpty()?"AUTO · 진입 조건 충족":"AUTO · "+autoBlock,11,Strategy123.manual(st)?l||sh?GREEN:DIM:fresh&&autoBlock.isEmpty()?GREEN:RED));
 LinearLayout actions=new LinearLayout(this);card.addView(actions);rowButton(actions,locked?"진입금지":"진입허용",locked?RED:GREEN,11,36,3,()->{p.edit().putBoolean("lock_"+name,!locked).apply();render();});
 Button longBtn=rowButton(actions,"LONG",GREEN,12,36,3,()->requestManual(chosen,"LONG"));disabledButton(longBtn,l);
 Button shortBtn=rowButton(actions,"SHORT",RED,12,36,3,()->requestManual(chosen,"SHORT"));disabledButton(shortBtn,sh);
 }
 }
 TextView compact(String s,int size,int color){TextView v=text(s,size,color);v.setPadding(dp(4),dp(2),dp(4),dp(2));return v;}
 void filterDialog(){SharedPreferences p=getSharedPreferences("v071",0);Ema2099.Config c=Strategy123.config(Upgrade122.state(p));boolean[] values={c.slopeOn,c.adxOn,c.weakOn,c.approachOn,c.strictRecovery,c.coreOnly};boolean[] before=values.clone();
 new AlertDialog.Builder(this).setTitle("진입 필터 선택 · 변경 시 사용자 지정").setMultiChoiceItems(new String[]{"EMA99 기울기","ADX 최소","기울기 B + 강화","EMA20 접근 OR","회복 EMA20 위치 조건","자동 대상 6종목 제한"},values,(d,i,on)->values[i]=on).setNegativeButton("취소",null).setPositiveButton("적용",(d,w)->{String[] keys={"slopeOn123","adxOn123","weakOn128","approachOn128","strictRecovery128","coreOnly128"};for(int j=0;j<keys.length;j++)if(before[j]!=values[j])setOption(keys[j],values[j]);render();}).show();}
 final Map<String,Coin> chartData=new HashMap<>();final Map<String,Long> chartFetched=new HashMap<>();final Map<String,int[]> chartWindow=new HashMap<>();final Set<String> chartWait=new HashSet<>();final ExecutorService chartWorker=Executors.newSingleThreadExecutor();String chartError="";
 void homeChart(){title("BTCUSDT · 비트코인 선물");chartPanel("BTCUSDT",true);}
 void chart(){title("차트 · "+symbol);LinearLayout row=new LinearLayout(this);content.addView(row);smallBtn(row,"종목 선택",()->new AlertDialog.Builder(this).setItems(WATCH,(d,i)->{symbol=WATCH[i];render();}).show());chartPanel(symbol,false);}
 void chartPanel(String pair,boolean home){String tf=home?homeInterval:chartInterval;String key=pair+":"+tf;LinearLayout timeRow=new LinearLayout(this);content.addView(timeRow);for(String t:new String[]{"1m","5m","15m","1h","4h","1d"})smallBtn(timeRow,t.equals(tf)?"●"+t:t,()->{if(home)homeInterval=t;else chartInterval=t;render();});
 LinearLayout legend=new LinearLayout(this);content.addView(legend);legend.addView(compact("EMA20",11,0xff48a6ff));legend.addView(compact("EMA50",11,0xffbd80ff));legend.addView(compact("EMA99",11,0xffffda4a));smallBtn(legend,"최신",()->{chartWindow.remove(key);render();});
 Coin c=chartData.get(key);long fetched=chartFetched.getOrDefault(key,0L);if(c==null||System.currentTimeMillis()/BinanceNetwork.interval(tf)>fetched/BinanceNetwork.interval(tf))requestChart(pair,tf);
 LinearLayout picks=new LinearLayout(this);content.addView(picks);for(int i=0;i<2;i++){final int slot=i;String type=home?(i==0?homeInd1:homeInd2):(i==0?indicator1:indicator2);smallBtn(picks,"보조 "+(i+1)+" · "+type,()->{String[] names={"MACD","ADX","RSI","ATR","GAP","VOL","OFF"};new AlertDialog.Builder(this).setTitle("보조지표 선택").setItems(names,(d,k)->{if(home){if(slot==0)homeInd1=names[k];else homeInd2=names[k];}else{if(slot==0)indicator1=names[k];else indicator2=names[k];}render();}).show();});}
 if(c==null){content.addView(compact("차트 데이터 수신 대기 "+chartError,12,DIM));return;}
 content.addView(compact("확정봉 "+stamp(c.times[c.times.length-1])+" · "+fmt(c.close[c.close.length-1])+(System.currentTimeMillis()-fetched>BinanceNetwork.interval(tf)+60000?" · 갱신 대기":""),11,DIM));
 int[] window=chartWindow.computeIfAbsent(key,k->new int[]{60,0});content.addView(new Chart122(this,c,window,"PRICE"),new LinearLayout.LayoutParams(-1,dp(home?145:245)));
 content.addView(new Chart122(this,c,window,"VOL"),new LinearLayout.LayoutParams(-1,dp(home?48:64)));
 for(int i=0;i<2;i++){String type=home?(i==0?homeInd1:homeInd2):(i==0?indicator1:indicator2);if(!type.equals("OFF"))content.addView(new Chart122(this,c,window,type),new LinearLayout.LayoutParams(-1,dp(home?66:100)));}
 }
 void requestChart(String pair,String tf){String key=pair+":"+tf;if(!foreground||System.currentTimeMillis()<getSharedPreferences("v071",0).getLong("chartBackoffUntil",0)||!chartWait.add(key))return;chartWorker.execute(()->{Coin c=null;String err="";try{JSONArray a=candles(pair,tf,130);int n=a.length()-1;c=new Coin();c.name=pair;c.open=new double[n];c.close=new double[n];c.high=new double[n];c.low=new double[n];c.volumes=new double[n];c.times=new long[n];for(int i=0;i<n;i++){JSONArray k=a.getJSONArray(i);c.times[i]=k.getLong(0);c.open[i]=k.getDouble(1);c.high[i]=k.getDouble(2);c.low[i]=k.getDouble(3);c.close[i]=k.getDouble(4);c.volumes[i]=k.getDouble(5);}c.rsis=rsi(c.close);}catch(Exception e){err=e.getClass().getSimpleName();}final Coin res=c;final String message=err;handler.post(()->{chartWait.remove(key);chartError=message;if(res!=null){chartData.put(key,res);chartFetched.put(key,System.currentTimeMillis());if(!destroyed&&foreground&&(page.equals("홈")||page.equals("차트"))&&System.currentTimeMillis()-lastTouch>1000)render();}});});}
 class Chart122 extends View{
 final Coin c;final int[] w;final String kind;final Paint p=new Paint(3);float down,last,pinch,downY;boolean horizontal;final double[][] lines;final int[] colors={0xff48a6ff,0xffbd80ff,0xffffda4a};
 Chart122(Context ctx,Coin c,int[] window,String kind){super(ctx);this.c=c;this.w=window;this.kind=kind;setBackgroundColor(PANEL);int n=c.close.length;
 if(kind.equals("PRICE"))lines=new double[][]{ema(c.close,20),ema(c.close,50),ema(c.close,99)};
 else if(kind.equals("MACD")){double[] a=ema(c.close,12),b=ema(c.close,26);for(int i=0;i<n;i++)a[i]-=b[i];lines=new double[][]{a,ema(a,9)};}
 else if(kind.equals("RSI"))lines=new double[][]{c.rsis};else if(kind.equals("VOL"))lines=new double[][]{c.volumes};
 else if(kind.equals("ADX")){double[] plus=new double[n],minus=new double[n],adx=new double[n],dx=new double[n];double tr=0,pos=0,neg=0,sm=0;for(int i=1;i<n;i++){double u=c.high[i]-c.high[i-1],d=c.low[i-1]-c.low[i],r=Math.max(c.high[i]-c.low[i],Math.max(Math.abs(c.high[i]-c.close[i-1]),Math.abs(c.low[i]-c.close[i-1])));double pu=u>d&&u>0?u:0,md=d>u&&d>0?d:0;if(i<=14){tr+=r;pos+=pu;neg+=md;}else{tr=tr-tr/14+r;pos=pos-pos/14+pu;neg=neg-neg/14+md;}if(i>=14){plus[i]=tr==0?0:100*pos/tr;minus[i]=tr==0?0:100*neg/tr;double z=plus[i]+minus[i];dx[i]=z==0?0:100*Math.abs(plus[i]-minus[i])/z;if(i==27){for(int j=14;j<=27;j++)sm+=dx[j];sm/=14;}else if(i>27)sm=(sm*13+dx[i])/14;adx[i]=sm;}}lines=new double[][]{adx,plus,minus};}
 else{double[] a=new double[n],m=ema(c.close,99);for(int i=0;i<n;i++){double sum=0;int k=Math.max(1,i-13);for(int j=k;j<=i;j++)sum+=Math.max(c.high[j]-c.low[j],Math.max(Math.abs(c.high[j]-c.close[j-1]),Math.abs(c.low[j]-c.close[j-1])));a[i]=kind.equals("GAP")?100*(c.close[i]-m[i])/m[i]:sum/Math.max(1,i-k+1);}lines=new double[][]{a};}}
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
  if(kind.equals("RSI")||kind.equals("ADX")){lo=0;hi=100;}else if(vol){lo=0;}else if(macd){lo=Math.min(lo,0);hi=Math.max(hi,0);}if(hi-lo<1e-10){double pad=Math.max(.0001,Math.abs(lo)*.001);lo-=vol?0:pad;hi+=pad;}if(price){double pad=(hi-lo)*.05;lo-=pad;hi+=pad;}
  float lastY=price?y(c.close[end-1],lo,hi,top,bottom):0;p.setTextSize(dp(9));for(int j=0;j<=3;j++){float yy=top+(bottom-top)*j/3f;line(a,left,yy,right,yy,0xff30425c);if(price&&Math.abs(yy-lastY)>dp(12))rightText(a,axisValue(hi-(hi-lo)*j/3.0),width-dp(3),Math.max(top,Math.min(bottom,yy+dp(3))),DIM);}
  line(a,right,top,right,bottom,0xff30425c);line(a,left,bottom,right,bottom,0xff30425c);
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
 @Override public boolean performClick(){super.performClick();return true;}
 @Override public boolean onTouchEvent(MotionEvent e){if(!kind.equals("PRICE"))return false;int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){down=last=e.getX();downY=e.getY();pinch=0;horizontal=false;return true;}if(action==MotionEvent.ACTION_POINTER_DOWN&&e.getPointerCount()>1){horizontal=true;getParent().requestDisallowInterceptTouchEvent(true);pinch=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));return true;}if(action==MotionEvent.ACTION_MOVE){if(!horizontal&&e.getPointerCount()==1){if(Math.abs(e.getY()-downY)>dp(8)&&Math.abs(e.getY()-downY)>Math.abs(e.getX()-down))return false;if(Math.abs(e.getX()-down)>dp(8)){horizontal=true;getParent().requestDisallowInterceptTouchEvent(true);}}if(e.getPointerCount()>1){float d=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));if(Math.abs(d-pinch)>dp(12)){w[0]=Math.max(18,Math.min(c.close.length,w[0]+(d>pinch?-5:5)));pinch=d;}}else{int jump=(int)((e.getX()-last)/Math.max(3,(getWidth()-dp(60))/(float)w[0]));if(jump!=0){w[1]=Math.max(0,Math.min(c.close.length-w[0],w[1]+jump));last=e.getX();}}invalidate();return true;}if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);w[1]=Math.max(0,Math.min(c.close.length-w[0],w[1]));performClick();handler.post(()->{if(!destroyed)render();});return true;}return true;}
 }
 void riskSettings(){SharedPreferences p=getSharedPreferences("v071",0);title("동일 방향 위험관리");String mode=Strategy123.config(Upgrade122.state(p)).riskA?"A":p.getString(Upgrade122.P+"risk","B");LinearLayout row=new LinearLayout(this);content.addView(row);btn(row,"현재 "+mode+" · 선택",()->{String[] names={"A · 고정 제한 없음","B · 같은 방향 종목수","C · 증거금 차등 20/20/15/10%","D · 수익 보호 진입"};new AlertDialog.Builder(this).setTitle("위험관리 방식").setItems(names,(d,i)->{setOption("riskA128",false);p.edit().putString(Upgrade122.P+"risk",String.valueOf("ABCD".charAt(i))).apply();render();}).show();});
 if("B".equals(mode))settingNumber("B 동일 방향 최대 종목",Upgrade122.num(p,"maxSame",2),1,4,1,x->p.edit().putFloat(Upgrade122.P+"maxSame",(float)x).apply());
 if("D".equals(mode)){settingNumber("D 수익 보호 시작 순번",Upgrade122.num(p,"gateNth",3),2,4,1,x->p.edit().putFloat(Upgrade122.P+"gateNth",(float)x).apply());
 LinearLayout gates=new LinearLayout(this);content.addView(gates);btn(gates,"D "+p.getString(Upgrade122.P+"gate","합산 수익"),()->{String[] g={"합산 수익","모두 수익","트레일링 하나","트레일링 모두"};new AlertDialog.Builder(this).setItems(g,(d,i)->{p.edit().putString(Upgrade122.P+"gate",g[i]).apply();render();}).show();});
 toggleOption("D 증거금 차등(C)도 적용",Upgrade122.enabled(p,"gateCap",false),v->p.edit().putBoolean(Upgrade122.P+"gateCap",v).apply());}
 }
 void assets(){title("관리(자산) · USDT");JSONObject s=Upgrade122.state(getSharedPreferences("v071",0));double eq=equity();content.addView(text(fmt(eq)+" USDT",26,eq>=initialEquity?GREEN:RED));content.addView(compact("잔액 "+fmt(cash)+" · 미실현 "+fmt(eq-cash)+" · 실현 "+fmt(cash-initialEquity),13,FG));content.addView(compact("승률 "+winRate()+" · PF "+pf()+" · MDD "+mdd(),12,FG));
 LinearLayout range=new LinearLayout(this);content.addView(range);for(int d:new int[]{1,7,30,90,0})btn(range,(assetDays==d?"●":"")+(d==0?"전체":d+"일"),()->{assetDays=d;render();});JSONArray a=s.optJSONArray("asset122");ArrayList<double[]> points=new ArrayList<>();long cutoff=assetDays==0?0:System.currentTimeMillis()-assetDays*86400000L;if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&x.optLong("time")>=cutoff&&x.optBoolean("fresh"))points.add(new double[]{x.optLong("time"),x.optDouble("equity")});}if(points.size()>1)content.addView(new AssetPlot(this,points),new LinearLayout.LayoutParams(-1,dp(180)));else content.addView(compact("설치 후 5분 단위 정상 평가자산 축적 중",12,DIM));
 title("매일 09시 기준 · KST");JSONObject current=todayDaily(s);content.addView(compact(todayDailyLine(current),12,dailyColor(current)));JSONObject daily=s.optJSONObject("daily122");if(daily!=null){ArrayList<String> keys=new ArrayList<>();daily.keys().forEachRemaining(keys::add);Collections.sort(keys,Collections.reverseOrder());for(String k:keys){JSONObject r=daily.optJSONObject(k);if(r==null||r.optLong("day")==kstDayStart(System.currentTimeMillis()))continue;content.addView(compact(stamp(r.optLong("day"))+" · "+todayDailyLine(r),11,dailyColor(r)));}}
 title("거래별 통계 · 보존 기록 기준");for(int group=0;group<4;group++){Map<String,double[]> totals=new TreeMap<>();for(Trade t:trades){String key=group==0?t.side:group==1?t.name:group==2?t.reason:t.origin;double[] v=totals.computeIfAbsent(key,k->new double[3]);v[0]++;v[1]+=t.pnl;v[2]+=t.pnl>0?1:0;}for(Map.Entry<String,double[]> e:totals.entrySet()){double[] v=e.getValue();content.addView(compact(e.getKey()+" · "+(int)v[0]+"회 · "+fmt(100*v[2]/v[0])+"% · "+fmt(v[1]),12,v[1]>=0?GREEN:RED));}}
 title("전략별 성과");Map<String,double[]> modes=new TreeMap<>();for(Trade t:trades){double[] v=modes.computeIfAbsent(t.strategy,k->new double[8]);v[0]++;v[1]+=t.pnl;v[2]+=t.pnl>0?1:0;v[3]+=Math.max(0,t.pnl);v[4]+=Math.max(0,-t.pnl);v[5]+=t.entryTime>0?Math.max(0,t.time-t.entryTime):0;if(t.entryDelay>=0){v[6]+=t.entryDelay;v[7]++;}}
 for(Map.Entry<String,double[]> m:modes.entrySet()){double[] v=m.getValue();content.addView(compact(Strategy123.label(m.getKey())+" · "+(int)v[0]+"회 · "+decimal2(100*v[2]/v[0])+"% · "+fmt(v[1])+" USDT · 평균 이익 "+(v[2]>0?fmt(v[3]/v[2]):"--")+" · 평균 손실 "+(v[0]>v[2]?fmt(v[4]/(v[0]-v[2])):"--")+" · PF "+(v[4]>0?decimal2(v[3]/v[4]):"--")+" · 평균 보유 "+decimal2(v[5]/v[0]/3600000)+"h · 평균 대기 "+(v[7]>0?decimal2(v[6]/v[7]/60000)+"분":"--"),12,v[1]>=0?GREEN:RED));}
 title("교차 신호별 진입 통계");content.addView(compact("장애연관 = 장애 중 최초 신호 확인 기록; 실제 미체결 원인으로 확정하지 않음",11,DIM));SharedPreferences p=getSharedPreferences("v071",0);JSONObject stats=s.optJSONObject("stats124");if(stats!=null){JSONObject logs=s.optJSONObject("crossLog124");int linked=0,enteredLater=0,expiredLinked=0; if(logs!=null){Iterator<String> it=logs.keys();while(it.hasNext()){JSONObject l=logs.optJSONObject(it.next());if(l!=null&&l.has("missedNetwork")){linked++;if(l.has("entered"))enteredLater++;else if(l.has("expired"))expiredLinked++;}}}content.addView(compact("장애연관 "+linked+" · 이후 진입 "+enteredLater+" · 만료 "+expiredLinked+" · 미확정 "+(linked-enteredLater-expiredLinked),12,DIM));content.addView(compact("신규 "+stats.optInt("newCross")+" · 준비 "+stats.optInt("prepared")+" · 최종 "+stats.optInt("qualified")+" · 만료 "+stats.optInt("expired")+" · 장애연관 "+stats.optInt("missedNetwork"),13,FG));content.addView(compact("오늘 자동 "+stats.optInt("autoToday")+" · 수동 "+stats.optInt("manualToday"),12,GREEN));JSONObject blocks=stats.optJSONObject("blocked");if(blocks!=null){Iterator<String> keys=blocks.keys();while(keys.hasNext()){String k=keys.next();content.addView(compact(k+" · "+blocks.optInt(k)+"회",12,DIM));}}}else content.addView(compact("신호 기록 대기",12,DIM));
 title("운영 상태");content.addView(compact("실제 가동 "+p.getLong("v122_active",0)/60000+"분 · 통신 장애 "+p.getLong("v122_outage",0)/60000+"분 · 매매 미발생 원인은 위 통계 참조",12,DIM));LinearLayout ex=new LinearLayout(this);content.addView(ex);btn(ex,"전체 JSON",()->export122(false));btn(ex,"자산 CSV",()->export122(true));}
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
 String exportPayload="";void export122(boolean csv){SharedPreferences p=getSharedPreferences("v071",0);JSONObject s=Upgrade122.state(p);try{if(csv){StringBuilder b=new StringBuilder("timestamp_ms,equity_usdt,cash_usdt,fresh\n");JSONArray a=s.optJSONArray("asset122");if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);b.append(x.optLong("time")).append(',').append(x.optDouble("equity")).append(',').append(x.optDouble("cash")).append(',').append(x.optBoolean("fresh")).append('\n');}exportPayload=b.toString();}else{JSONObject out=new JSONObject();out.put("version","#128");out.put("exportTime",System.currentTimeMillis());JSONObject safe=new JSONObject();for(String k:new String[]{"cash","positions","trades","closed","wins","grossWins","grossLosses","highWater","maxDrawdown","asset122","daily122","marketSnapshot","crossLog124","stats124","strategyHistory124","blockedUntil","leverage","perMargin","totalMargin","maxPositions","stopRoe","trailingRoe","trailingActivation","fixedTpEnabled","fixedSlEnabled","emaExitEnabled","fixedSlRoe","fixedTpRoe","atrEnabled","atrMult","trailingEnabled","dayStart","dayStartEquity"})if(s.has(k))safe.put(k,s.get(k));for(String k:Strategy123.CONFIG_KEYS)if(s.has(k))safe.put(k,s.get(k));for(String k:Strategy123.EXIT_KEYS)if(s.has(k))safe.put(k,s.get(k));out.put("state",safe);JSONObject config=new JSONObject();for(Map.Entry<String,?> e:p.getAll().entrySet())if((e.getKey().startsWith("v122_")||e.getKey().startsWith("v124_"))||e.getKey().startsWith("lock_")||e.getKey().startsWith("engineNet")||e.getKey().equals("engineLastOk"))config.put(e.getKey(),e.getValue());out.put("diagnostics",config);exportPayload=out.toString(2);}Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(csv?"text/csv":"application/json");i.putExtra(Intent.EXTRA_TITLE,"Scalper128_"+System.currentTimeMillis()+(csv?".csv":".json"));startActivityForResult(i,122);}catch(Exception e){Toast.makeText(this,"내보내기 실패",Toast.LENGTH_SHORT).show();}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==122&&result==RESULT_OK&&data!=null&&data.getData()!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("파일 열기 실패");out.write(exportPayload.getBytes(java.nio.charset.StandardCharsets.UTF_8));Toast.makeText(this,"저장 완료 · 퀀트 대화에 이 파일을 첨부하세요",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,"내보내기 실패",Toast.LENGTH_SHORT).show();}}}
 void records(){title("거래 기록 · 최신순");LinearLayout ex=new LinearLayout(this);content.addView(ex);btn(ex,"전체 기록 퀀트 내보내기",()->export122(false));content.addView(text("청산 "+closed+"회 · 승률 "+winRate()+" · 평균 이익 "+fmt(wins==0?0:grossWins/wins)+" · 평균 손실 "+fmt(closed==wins?0:grossLosses/(closed-wins)),12,FG));content.addView(text("수익계수 "+pf()+" · 최대낙폭 "+mdd(),12,FG));if(equityCurve.size()>1){title("평가잔고 추이");content.addView(new EquityPlot(this),new LinearLayout.LayoutParams(-1,140));}for(Trade t:trades){TextView v=text((t.entryTime==0?"진입시각 미기록":stamp(t.entryTime))+" → "+stamp(t.time)+" · "+t.name+" "+t.side+" ["+t.origin+" / "+t.strategy+"] · "+t.reason+"\n"+pct(t.roe)+" / "+fmt(t.pnl)+" USDT · 목표 "+fmt(t.target)+" / 청산 "+fmt(t.exit)+" / 슬리피지 "+fmt(t.slippage)+"%",13,t.pnl>=0?GREEN:RED);content.addView(v);}if(trades.isEmpty())content.addView(text("청산 기록 없음",13,DIM));}
 void settingNumber(String label,double val,double min,double max,double step,java.util.function.DoubleConsumer setter){double ref=Double.NaN;int dir=0;switch(label){case "레버리지 (배)":ref=2;dir=0;break;case "기울기 A":ref=0.30;dir=1;break;case "기울기 B + 강화":ref=0.05;dir=1;break;case "EMA20 접근 ATR":ref=0.25;dir=-1;break;case "되돌림 ATR 배수":ref=1.25;dir=1;break;case "진입 유효시간 (분)":ref=240;dir=-1;break;case "ADX 최소":ref=25;dir=1;break;case "고정 익절 ROE (%)":ref=5;dir=0;break;case "고정 손절 ROE (%)":ref=3;dir=0;break;case "비상손절 ROE (%)":ref=3;dir=0;break;case "트레일링 활성화 ROE (%)":ref=4;dir=0;break;case "허용 반납폭 (%p)":ref=2;dir=0;break;case "ATR 손절 배수":ref=2;dir=0;break;case "최대 종목 수":ref=3;dir=0;break;case "종목당 증거금 (%)":ref=10;dir=0;break;case "총 증거금 (%)":ref=40;dir=0;break;}QuantSettingsUi.add(this,content,label,val,min,max,step,ref,dir,BLUE,n->{setter.accept(n);save();render();});}
 void toggleOption(String label,boolean checked,java.util.function.Consumer<Boolean> callback){Switch sw=new Switch(this);sw.setText(label);sw.setTextColor(FG);sw.setChecked(checked);content.addView(sw);sw.setOnCheckedChangeListener((v,x)->{callback.accept(x);save();render();});}
 boolean readOption(String key){try{return new JSONObject(getSharedPreferences("v071",0).getString("state","{}")).optBoolean(key,false);}catch(Exception e){return false;}}
 void setOption(String key,Object val){try{Strategy123.custom(getSharedPreferences("v071",0),key,val);JSONObject st=Upgrade122.state(getSharedPreferences("v071",0));leverage=st.optInt("leverage",2);maxPositions=st.optInt("maxPositions",4);perMargin=st.optDouble("perMargin",.20);totalMargin=st.optDouble("totalMargin",.80);stopRoe=st.optDouble("stopRoe",.025);trailingEnabled=st.optBoolean("trailingEnabled");trailingActivation=st.optDouble("trailingActivation",.04);trailingRoe=st.optDouble("trailingRoe",.02);atrEnabled=st.optBoolean("atrEnabled");atrMult=st.optDouble("atrMult",2);}catch(Exception e){Toast.makeText(this,"설정 저장 실패",Toast.LENGTH_SHORT).show();}}
 void selectStrategy(String mode){try{Strategy123.select(getSharedPreferences("v071",0),mode);held.clear();trades.clear();market.clear();cache.clear();load();render();}catch(Exception e){Toast.makeText(this,"전략 저장 실패",Toast.LENGTH_SHORT).show();}}
 void modeToggle(String label,String key,boolean checked){Switch sw=new Switch(this);sw.setText(label);sw.setTextColor(FG);sw.setChecked(checked);content.addView(sw);sw.setOnCheckedChangeListener((v,x)->{setOption(key,x);render();});}
 void settings(){QuantSettingsUi.guide(this,content,BLUE,new String[][]{{"R1 기본 전략","15분 EMA20/99 교차, 0.5 ATR 진행, 교차 ATR 기준 1.25 되돌림, 기울기 A 절댓값 0.30 이상, ADX 25 이상, 240분 유효. 5분봉 방향과 EMA20 위치 모두 충족. B 기울기와 EMA20 접근 OR은 OFF. 6종목 자동진입, 12종목 분석. 2배, 고정 익절 ROE 5%, 손절·독립 비상손절 3%, 종목당 10%, 총 40%, 최대 3개. 나머지 선택 청산 OFF. 연구 후보이며 미래 수익 보장 없음."},{"진입 순서 (사용자 지정의 완화 옵션)","15분봉 EMA20/99 교차 확정 → 교차 ATR의 0.5배 방향 진행 → ATR 되돌림 또는 5분 EMA20 접근 → 기울기 A 또는 B + 강화 → ADX → 확정 5분봉 방향 회복 → 최신 정상 시세와 계좌 제약 확인. 교차당 1회, 유효시간 이내만 자동 진입."},{"기울기 A/B","15분 EMA99 현재값−4봉 전 EMA99를 ATR14로 나눈 값. LONG은 +, SHORT는 − 방향. A 절댓값 기준 또는 B 기준과 직전 확정봉 대비 방향 강화. R1 A 0.30, B OFF (기존 기본 B 0.05). 숫자를 높이면 강화; 통과 횟수가 줄 수 있으나 승률을 보장하지 않습니다."},{"되돌림·접근·회복","ATR 되돌림은 교차 당시 15분 ATR 기준, 깊이 숫자가 클수록 강화. EMA20 접근은 확정 5분봉 고저가가 EMA20 ± 5분 ATR14×허용 배수에 닿는 조건, 작을수록 강화. 기존 접근 0.25. R1 되돌림 1.25, ADX 25, 유효시간 240분, EMA20 접근 OR OFF. 기존 완화 회복은 방향만, R1은 방향 및 EMA20 위치를 함께 확인합니다."},{"AUTO / MANUAL","AUTO만 자동 신규진입. MANUAL은 사용자가 방향을 선택합니다. 진입허용, 최신 시세, 증거금, 중복 방지 등 계좌 제한은 계속 작동합니다. 기존 포지션 감시는 두 모드에서 유지됩니다."},{"청산 및 통신","ROE는 레버리지 반영 수익률입니다. 고정 익절·손절 및 독립 비상손절과 선택형 EMA20/50·MACD DIF 0선 청산을 확인하세요. BYPASS는 감시 유지이지 오래된 가격 체결 허용이 아닙니다. 통신 장애, 복구 청산 관련 기록을 구분하여 확인하세요."},{"검증 방법","동일 버전과 설정, 통신 환경을 기록하고 모의 결과를 분리 비교합니다. 승률뿐 아니라 순손익·PF·MDD·거래 수·비용·지연을 확인하세요. 12건 연속 손실만으로 원인 또는 새로운 우수 전략을 단정하지 않습니다."}});title("#128 · 모의투자 설정");SharedPreferences p=getSharedPreferences("v071",0);JSONObject st=Upgrade122.state(p);Ema2099.Config c=Strategy123.config(st);
 title("매매 전략 · EMA20/99");LinearLayout row=new LinearLayout(this);content.addView(row);btn(row,Strategy123.effectiveLabel(st)+" · 변경",()->new AlertDialog.Builder(this).setTitle("매매 전략 선택").setItems(new String[]{"R1 · 검증형 기본","A형 수익 우선","B형 빠른 진입","C형 비용 안정","사용자 지정","업그레이드 전 사용자 지정 복원"},(d,i)->selectStrategy(new String[]{"R1","A","B","C","CUSTOM","ORIGINAL128"}[i])).show());
 content.addView(compact("개별 조건을 변경하면 사용자 지정형으로 저장 · 보유 포지션 청산 설정 유지",11,DIM));
 settingNumber("레버리지 (배)",c.lev,1,5,1,x->setOption("leverage",(int)x));
 title("진입 필터");modeToggle("기울기 B + 강화 사용","weakOn128",c.weakOn);modeToggle("EMA20 접근 OR 사용","approachOn128",c.approachOn);modeToggle("회복 시 5분 EMA20 위치 확인","strictRecovery128",c.strictRecovery);modeToggle("자동진입 검증 6종목 제한","coreOnly128",c.coreOnly);settingNumber("기울기 A",c.slope,0,2,.025,x->setOption("slope123",x));
 settingNumber("기울기 B + 강화",c.weak,0,2,.025,x->setOption("weakSlope124",x));
 settingNumber("EMA20 접근 ATR",c.approach,0,2,.05,x->setOption("approach124",x));
 settingNumber("되돌림 ATR 배수",c.depth,.1,5,.25,x->setOption("depth123",x));
 settingNumber("진입 유효시간 (분)",c.window,5,480,5,x->setOption("window123",(int)x));
 settingNumber("ADX 최소",c.adx,0,60,1,x->setOption("adx123",x));
 LinearLayout f=new LinearLayout(this);content.addView(f);modeToggle("EMA99 기울기 필터","slopeOn123",c.slopeOn);modeToggle("ADX 필터","adxOn123",c.adxOn);content.addView(compact("최소 유리 이동 0.5 ATR · 5분봉 회복 확인",11,DIM));
 title("청산 · ROE");modeToggle("고정 익절", "fixedTpEnabled",st.optBoolean("fixedTpEnabled",true));
 settingNumber("고정 익절 ROE (%)",c.tp*100,.1,20,.1,x->setOption("fixedTpRoe",x/100));
 modeToggle("고정 손절","fixedSlEnabled",st.optBoolean("fixedSlEnabled",true));
 settingNumber("고정 손절 ROE (%)",c.sl*100,.1,10,.1,x->setOption("fixedSlRoe",x/100));
 content.addView(compact("비상손절 · 고정손절과 독립 상시 감시",11,GOLD));
 settingNumber("비상손절 ROE (%)",st.optDouble("stopRoe",.025)*100,.1,10,.1,x->setOption("stopRoe",x/100));
 title("선택형 지표 청산");
 modeToggle("EMA20/50 반대교차 · 15분봉","ema2050Exit124",st.optBoolean("ema2050Exit124"));
 modeToggle("MACD 0선 이탈 · 15분봉","macdZeroExit124",st.optBoolean("macdZeroExit124"));
 modeToggle("수익 보호 트레일링","trailingEnabled",st.optBoolean("trailingEnabled"));
 if(st.optBoolean("trailingEnabled")){settingNumber("트레일링 활성화 ROE (%)",st.optDouble("trailingActivation",.04)*100,1,15,.5,x->setOption("trailingActivation",x/100));
 settingNumber("허용 반납폭 (%p)",st.optDouble("trailingRoe",.02)*100,.5,10,.5,x->setOption("trailingRoe",x/100));}
 modeToggle("ATR 동적 익절/손절","atrEnabled",st.optBoolean("atrEnabled"));
 if(st.optBoolean("atrEnabled"))settingNumber("ATR 손절 배수",st.optDouble("atrMult",2),.5,5,.5,x->setOption("atrMult",x));
 modeToggle("ATR 추적청산 (2.5 ATR 활성 / 2 ATR 반납)","atrTrailExit",st.optBoolean("atrTrailExit"));
 riskSettings();
 settingNumber("최대 종목 수",maxPositions,1,4,1,x->setOption("maxPositions",(int)x));
 settingNumber("종목당 증거금 (%)",perMargin*100,1,50,1,x->setOption("perMargin",x/100));
 settingNumber("총 증거금 (%)",totalMargin*100,1,100,1,x->setOption("totalMargin",x/100));
 content.addView(compact("교차당 1회 · 동일 종목 중복 금지 · 연속 손절 휴식 · 일간 손실 제한",11,DIM));
 title("통신 및 엔진");toggleOption("교차 신호 복원",st.optBoolean("restoreCross124",true),x->{try{Strategy123.restoration(p,x);}catch(Exception e){message=e.getMessage();}});
 Switch auto=new Switch(this);auto.setText("자동운영 · 재부팅 후 재개 시도");auto.setTextColor(FG);auto.setChecked(autoOperate);content.addView(auto);auto.setOnCheckedChangeListener((v,x)->{autoOperate=x;if(x){systemStopped=false;running=true;allowEntries=true;}save();syncMonitor();render();});
 content.addView(text("6시간마다 분석 캐시 재초기화 · 모의 포지션/잔고/거래 기록 유지",12,DIM));
 Button halt=new Button(this);halt.setText(systemStopped?"시스템 정지됨 · 재개는 홈 시작 버튼":"시스템 정지 (자동 재시작 금지)");content.addView(halt);halt.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("시스템 정지").setMessage("신규 진입과 자동 분석을 중지합니다. 기존 모의 포지션 감시도 중단됩니다.").setNegativeButton("취소",null).setPositiveButton("정지",(d,w)->{systemStopped=true;autoOperate=false;running=false;allowEntries=false;save();syncMonitor();render();}).show());
 title("데이터 관리 및 초기화");if(st.has("backup128")){content.addView(compact("R1 테스트 · 이전 모의계좌 백업 보존",12,GREEN));Button prior=new Button(this);prior.setText("#128 이전 전체 백업 내보내기");content.addView(prior);prior.setOnClickListener(v->exportPrior128());}Button restore=new Button(this);restore.setText("기존 백업 복원");content.addView(restore);restore.setOnClickListener(v->startActivity(new Intent(this,RestoreActivity.class)));
 Button backup=new Button(this);backup.setText("초기화 전 전체 기록 내보내기");content.addView(backup);backup.setOnClickListener(v->export122(false));
 Button reset=new Button(this);reset.setText("모의계좌 초기화 (100 USDT)");reset.setEnabled(!running);content.addView(reset);reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("새 모의투자 테스트").setMessage("기존 기록을 앱 내 백업하고 포지션·잔고·성과·가동 통계를 100 USDT로 초기화합니다. 전략/위험/통신 설정은 유지됩니다.").setNegativeButton("취소",null).setPositiveButton("초기화",(d,w)->reset123()).show());alertSettings125();}
 boolean[] quietExpanded={false};
 void alertSettings125(){TradeAlerts125.channels(this);QuietAlertPanel.add(this,content,TradeAlerts125.prefs(this),TradeAlerts125.IDS,TradeAlerts125.NAMES,quietExpanded,TradeAlerts125.manager(this).areNotificationsEnabled(),PANEL,BLUE,FG,DIM,GREEN,RED,id->startActivity(TradeAlerts125.settings(this,id)),id->TradeAlerts125.test(this,id));}
 void exportPrior128(){try{JSONObject st=Upgrade122.state(getSharedPreferences("v071",0));String name=st.optString("backup128");if(!name.matches("ScalperBefore128_[0-9]+[.]json"))throw new IOException("백업 없음");File file=new File(getFilesDir(),name);exportPayload=new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8);Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(i,122);}catch(Exception e){Toast.makeText(this,"이전 백업 없음/내보내기 실패",Toast.LENGTH_LONG).show();}}
 void reset123(){
  SharedPreferences p=getSharedPreferences("v071",0);
  synchronized(Upgrade122.class){try{
   JSONObject st=Upgrade122.state(p);if(st.optBoolean("running"))throw new IOException("분석을 중지한 뒤 초기화하세요");
   JSONObject backup=new JSONObject();backup.put("state",st);JSONObject data=new JSONObject();for(Map.Entry<String,?> e:p.getAll().entrySet())if(!"state".equals(e.getKey())&&(e.getKey().startsWith("v122_")||e.getKey().startsWith("lock_")||e.getKey().startsWith("ban_")||e.getKey().startsWith("loss_")))data.put(e.getKey(),e.getValue());backup.put("diagnostics",data);
   File file=new File(getFilesDir(),"ScalperBeforeReset_"+System.currentTimeMillis()+".json");try(FileOutputStream f=new FileOutputStream(file)){f.write(backup.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));f.getFD().sync();}
   long now=System.currentTimeMillis();st.put("positions",new JSONArray()).put("trades",new JSONArray()).put("cash",100).put("dayStartEquity",100).put("dayStart",kstDayStart(now)).put("highWater",100).put("sessionGeneration123",st.optLong("sessionGeneration123")+1).put("strategyStart123",now).put("testStart128",now).put("running",false).put("systemStopped",true).put("autoOperate",false).put("allowEntries",false);
   for(String k:new String[]{"closed","wins","grossWins","grossLosses","lossStreak","cooldownUntil","blockedUntil","maxDrawdown","diagAnalyzed","diagTrend","diagRsi","diagEligible","diagEntered","diagTime","lastScan","lastEngineReset","engineResetCount"})st.put(k,0);
   for(String k:new String[]{"asset122","daily122","equityCurve","marketSnapshot","crossLog124","stats124"})st.remove(k);Iterator<String> it=st.keys();ArrayList<String> remove=new ArrayList<>();while(it.hasNext()){String k=it.next();if(k.startsWith("consumed123_"))remove.add(k);}for(String k:remove)st.remove(k);/* testStart128 prevents restoring pre-reset crosses */
   SharedPreferences.Editor ed=p.edit().putString("state",st.toString());for(String k:p.getAll().keySet())if(k.startsWith("ban_")||k.startsWith("loss_")||k.startsWith("lastSignal_")||k.startsWith("v122_block_")||k.startsWith("v122_seen_")||k.startsWith("engineNet")||k.equals("engineLastOk")||k.equals("engineSessionStart")||k.equals("serviceHeartbeat")||k.equals("serviceError")||k.equals("networkSafetyPause")||k.startsWith("v122_outage")||k.equals("v122_active")||k.equals("v122_lastTick")||k.equals("v122_lastOutage")||k.equals("v124_lastRecovery")||k.equals("v124_outageCount")||k.equals("v124_reconnectCount")||k.equals("engineActiveMillis")||k.equals("engineOutageTotalMillis")||k.equals("engineRetry")||k.startsWith("watch")||k.startsWith("manual")||k.equals("v122_close")||k.startsWith("readonlyMarket"))ed.remove(k);
   if(!ed.commit())throw new IOException("초기화 저장 실패");
   held.clear();trades.clear();equityCurve.clear();market.clear();cache.clear();marketFetched=0;load();render();Toast.makeText(this,"100 USDT 초기화 · 기존 기록 백업 완료",Toast.LENGTH_LONG).show();
  }catch(Exception e){Toast.makeText(this,"초기화 실패: "+e.getMessage(),Toast.LENGTH_LONG).show();}}
 }
 class Spark125 extends View{
  Paint pen=new Paint(3);Spark125(Context c){super(c);}
  @Override protected void onDraw(Canvas a){int n=equityCurve.size();if(n<2)return;double lo=Collections.min(equityCurve),hi=Collections.max(equityCurve);double range=Math.max(.000001,hi-lo);float pad=dp(5);Path line=new Path();for(int i=0;i<n;i++){float x=pad+(getWidth()-2*pad)*i/(n-1f),y=(float)(getHeight()-pad-(getHeight()-2*pad)*(equityCurve.get(i)-lo)/range);if(i==0)line.moveTo(x,y);else line.lineTo(x,y);}Path area=new Path(line);area.lineTo(getWidth()-pad,getHeight()-pad);area.lineTo(pad,getHeight()-pad);area.close();pen.setStyle(Paint.Style.FILL);pen.setColor(0x2241e6b7);a.drawPath(area,pen);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(2));pen.setStrokeJoin(Paint.Join.ROUND);pen.setColor(equityCurve.get(n-1)>=equityCurve.get(0)?GREEN:RED);a.drawPath(line,pen);}
 }
 class EquityPlot extends View{Paint p=new Paint(3);EquityPlot(Context c){super(c);setBackgroundColor(PANEL);}protected void onDraw(Canvas a){super.onDraw(a);if(equityCurve.size()<2)return;double lo=Math.min(0,Collections.min(equityCurve)-initialEquity),hi=Math.max(0,Collections.max(equityCurve)-initialEquity);if(hi-lo<.001)hi=lo+.001;for(int i=1;i<equityCurve.size();i++){float x1=getWidth()*(i-1f)/(equityCurve.size()-1),x2=getWidth()*i/(float)(equityCurve.size()-1),y1=(float)((hi-(equityCurve.get(i-1)-initialEquity))/(hi-lo)*getHeight()),y2=(float)((hi-(equityCurve.get(i)-initialEquity))/(hi-lo)*getHeight());p.setColor(GREEN);p.setStrokeWidth(3);a.drawLine(x1,y1,x2,y2,p);}p.setColor(FG);p.setTextSize(22);a.drawText(String.format(Locale.US,"%+.2f USDT",hi),6,24,p);a.drawText(String.format(Locale.US,"%+.2f USDT",lo),6,getHeight()-8,p);}}
 void syncMonitor(){try{Intent i=new Intent(this,AnalysisService.class);
 if(running&&!systemStopped){if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
 else stopService(i);
 }catch(Exception e){message="감시 서비스 시작 제한: "+e.getMessage();getSharedPreferences("v071",0).edit().putString("serviceError",message).apply();Watchdog125.check(this);if(running&&!systemStopped)Watchdog125.schedule(this);}}
 void save(){synchronized(Upgrade122.class){try{
 android.content.SharedPreferences pref=getSharedPreferences("v071",0);
 JSONObject j=new JSONObject(pref.getString("state","{}"));
 j.put("running",running);j.put("autoOperate",autoOperate);j.put("systemStopped",systemStopped);j.put("allowEntries",allowEntries);
 j.put("leverage",leverage);j.put("maxPositions",maxPositions);j.put("perMargin",perMargin);j.put("totalMargin",totalMargin);
 j.put("stopRoe",stopRoe);j.put("trailingEnabled",trailingEnabled);j.put("trailingActivation",trailingActivation);j.put("trailingRoe",trailingRoe);
 j.put("atrEnabled",atrEnabled);j.put("atrMult",atrMult);
 pref.edit().putString("state",j.toString()).commit();
 }catch(Exception e){message="설정 저장 실패: "+e.getMessage();}}}
 void load(){try{JSONObject j=new JSONObject(getSharedPreferences("v071",0).getString("state","{}"));cash=j.optDouble("cash",100);crossMode=j.optBoolean("crossMode",true);filterRsi=j.optBoolean("filterRsi",true);filter15m=j.optBoolean("filter15m",true);antiChase=j.optBoolean("antiChase",true);crossWindow=j.optInt("crossWindow",12);if(!getSharedPreferences("v071",0).getBoolean("v082_window12_migrated",false)){if(crossWindow==6)crossWindow=12;getSharedPreferences("v071",0).edit().putBoolean("v082_window12_migrated",true).apply();}crossVolume=j.optDouble("crossVolume",1.2);filterVolume=j.optBoolean("filterVolume",true);rsiLong=j.optInt("rsiLong",23);rsiShort=j.optInt("rsiShort",75);rsiExitLong=j.optInt("rsiExitLong",75);rsiExitShort=j.optInt("rsiExitShort",25);rsiExitEnabled=j.optBoolean("rsiExitEnabled",false);autoOperate=j.optBoolean("autoOperate",false);systemStopped=j.optBoolean("systemStopped",false);lastEngineReset=j.optLong("lastEngineReset",0);diagAnalyzed=j.optInt("diagAnalyzed",0);diagTrend=j.optInt("diagTrend",0);diagRsi=j.optInt("diagRsi",0);diagEligible=j.optInt("diagEligible",0);diagEntered=j.optInt("diagEntered",0);diagTime=j.optLong("diagTime",0);lastScan=j.optLong("lastScan",0);JSONArray snapshot=j.optJSONArray("marketSnapshot");if(snapshot!=null)for(int i=0;i<snapshot.length();i++){JSONObject o=snapshot.getJSONObject(i);Coin c=new Coin();c.v123=o;c.name=o.optString("name");c.change=o.optDouble("change");c.price=o.optDouble("price");c.rsi=o.optDouble("rsi");c.slope30=o.optDouble("slope30");c.slope60=o.optDouble("slope60");c.e5_20=o.optDouble("e5_20");c.e5_50=o.optDouble("e5_50");c.e15_20=o.optDouble("e15_20");c.e15_50=o.optDouble("e15_50");c.e7_5=o.optDouble("ema7_5");c.e99_5=o.optDouble("ema99_5");c.e7_15=o.optDouble("ema7_15");c.e99_15=o.optDouble("ema99_15");c.ma99Gap=o.optDouble("ma99Gap");c.gapATR=o.optDouble("gapATR",Double.NaN);c.atr5=o.optDouble("atr5",Double.NaN);c.bar5=o.optLong("bar5",0);c.bar15=o.optLong("bar15",0);c.rsi15=o.optDouble("rsi15",0);c.diPlus=o.optDouble("diPlus",0);c.diMinus=o.optDouble("diMinus",0);c.adx=o.optDouble("adx",0);c.adxPrev=o.optDouble("adxPrev",0);c.marketOk=o.optBoolean("marketOk");c.difValue=o.optDouble("dif");c.deaValue=o.optDouble("dea");c.macdHist=o.optDouble("macdHist");c.volume=o.optDouble("volume");c.volumeRatio=o.optDouble("volumeRatio",-1);c.longScore=o.optInt("longScore");c.shortScore=o.optInt("shortScore");c.updated=o.optLong("updated",0);c.signal=o.optString("signal","관망");c.why=o.optString("why");market.add(c);cache.put(c.name,c);}running=j.optBoolean("running",false);allowEntries=j.optBoolean("allowEntries",true);leverage=j.optInt("leverage",2);maxPositions=j.optInt("maxPositions",4);perMargin=j.optDouble("perMargin",.2);totalMargin=j.optDouble("totalMargin",.8);takeRoe=j.optDouble("takeRoe",.02);stopRoe=j.optDouble("stopRoe",.015);atrEnabled=j.optBoolean("atrEnabled",false);trailingEnabled=j.optBoolean("trailingEnabled",true);atrMult=j.optDouble("atrMult",2);trailingRoe=j.optDouble("trailingRoe",.02);trailingActivation=j.optDouble("trailingActivation",.04);dayStart=j.optLong("dayStart",0);dayStartEquity=j.optDouble("dayStartEquity",100);blockedUntil=j.optLong("blockedUntil",0);cooldownUntil=j.optLong("cooldownUntil",0);lossStreak=j.optInt("lossStreak",0);closed=j.optInt("closed",0);wins=j.optInt("wins",0);grossWins=j.optDouble("grossWins",0);grossLosses=j.optDouble("grossLosses",0);maxDrawdown=j.optDouble("maxDrawdown",0);highWater=j.optDouble("highWater",100);JSONArray ps=j.optJSONArray("positions");if(ps!=null)for(int i=0;i<ps.length();i++){JSONObject o=ps.getJSONObject(i);Position p=new Position(o.getString("n"),o.getString("s"),o.getDouble("e"),o.getDouble("q"),o.getDouble("m"));p.stop=o.getDouble("stop");p.take=o.getDouble("take");p.peakRoe=o.optDouble("peakRoe",0);p.trailArmed=o.optBoolean("trailArmed",false);p.lastExitBar=o.optLong("lastExitBar",0);p.prevExitDif=o.optDouble("prevExitDif",Double.NaN);p.prevExitDea=o.optDouble("prevExitDea",Double.NaN);p.high=o.optDouble("high",p.entry);p.low=o.optDouble("low",p.entry);p.time=o.optLong("entryTime",p.time);p.lastMarkTime=o.optLong("lastMarkTime",0);p.unrealized=o.optDouble("unrealized",0);p.entryLev=o.optInt("entryLeverage",leverage);p.strategy=o.optString("strategy123","LEGACY");p.mark=o.optDouble("lastMark123",0);held.add(p);}JSONArray ts=j.optJSONArray("trades");if(ts!=null)for(int i=0;i<ts.length();i++){JSONObject o=ts.getJSONObject(i);Trade t=new Trade(o.getString("n"),o.getString("s"),o.getString("r"),o.getDouble("p"),o.getDouble("roe"),o.getDouble("e"),o.getDouble("x"));t.time=o.getLong("time");t.entryTime=o.optLong("entryTime",0);t.origin=o.optString("origin","AUTO");t.target=o.optDouble("target",0);t.slippage=o.optDouble("slippage",0);t.strategy=o.optString("strategy123","LEGACY");t.entryDelay=o.optLong("entryDelay123",-1);t.grossRoe=o.optDouble("grossRoe123",Double.NaN);t.funding=o.optDouble("funding123",Double.NaN);trades.add(t);}}catch(Exception ignored){}}
 @Override protected void onPause(){foreground=false;super.onPause();if(running&&!systemStopped){try{Intent i=new Intent(this,AnalysisService.class);if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}catch(Exception e){message="백그라운드 시작 제한: "+e.getMessage();}}}
 @Override protected void onResume(){super.onResume();foreground=true;if(root!=null){held.clear();trades.clear();market.clear();cache.clear();load();if(page.equals("시장"))loadReadonlyMarket();render();}if(running&&!systemStopped)syncMonitor();}
 @Override protected void onDestroy(){destroyed=true;handler.removeCallbacks(loop);worker.shutdownNow();chartWorker.shutdownNow();super.onDestroy();}
}


