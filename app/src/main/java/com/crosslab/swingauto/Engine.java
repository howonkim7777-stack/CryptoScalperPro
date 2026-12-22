package com.crosslab.swingauto;
import java.io.Serializable;
import java.util.*;

/** Causal, deterministic paper-trading state. No network and no orders. Times are UTC minute opens. */
public final class Engine implements Serializable {
 public static final long serialVersionUID=1L;
 public static final String[] SYMBOLS={"BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT","BNBUSDT","TRXUSDT","ADAUSDT","DOGEUSDT","LINKUSDT","AVAXUSDT"};
 public static final String[] ACC={"A 기준","B 개선","C 자동","D SOL 2026","T 통합","E 자동선정"};
 public static final int[] TF={1,5,15,30,60,240,1440};
 public static final long MIN=60000L;
 public static class Bar implements Serializable {
  public static final long serialVersionUID=1L;
  public long t;public double o,h,l,c,v;
  public Bar(long t,double o,double h,double l,double c,double v){this.t=t;this.o=o;this.h=h;this.l=l;this.c=c;this.v=v;}
  Bar copy(){return new Bar(t,o,h,l,c,v);}
  void merge(Bar b){h=Math.max(h,b.h);l=Math.min(l,b.l);c=b.c;v+=b.v;}
  public boolean valid(){return t%MIN==0&&Double.isFinite(o)&&Double.isFinite(h)&&Double.isFinite(l)&&Double.isFinite(c)&&o>0&&l>0&&l<=Math.min(o,c)&&h>=Math.max(o,c)&&Double.isFinite(v)&&v>=0;}
 }
 public static class Point implements Serializable {
  public static final long serialVersionUID=1L;
  public Bar b; public double e20,e50,e99,atr,hist,di,adx,rsi=Double.NaN,bandPos=Double.NaN,bbMid=Double.NaN,bbUpper=Double.NaN,bbLower=Double.NaN;
  public double gap(){return e20-e99;}
 }
 public static class Frame implements Serializable {
  public static final long serialVersionUID=1L;
  public final int tf; public int n,dxCount; double a20,a50,a99,m12,m26,ms,atr,pdm,ndm,adx,prevH,prevL,prevC;
  public Bar partial; public long lastEnd=-1;
  int rsiN; double rsiUp,rsiDown;
  private void rsiStep(Point p, Point prev){
   
   if(prev!=null){double change=p.b.c-prev.b.c,u=Math.max(change,0),v=Math.max(-change,0);
    if(rsiN<14){rsiUp+=u/14;rsiDown+=v/14;}else{rsiUp=(rsiUp*13+u)/14;rsiDown=(rsiDown*13+v)/14;}rsiN++;
   }
   p.rsi=rsiN>=14&&rsiUp+rsiDown>0?100*rsiUp/(rsiUp+rsiDown):Double.NaN;
  }
  private void band(Point p,int index){p.bandPos=Double.NaN;p.bbMid=p.bbUpper=p.bbLower=Double.NaN;if(index<19)return;
   double mean=0;for(int i=index-19;i<=index;i++)mean+=points.get(i).b.c/20;
   double ss=0;for(int i=index-19;i<=index;i++){double d=points.get(i).b.c-mean;ss+=d*d/20;}
   double sd=Math.sqrt(ss);p.bbMid=mean;p.bbUpper=mean+2*sd;p.bbLower=mean-2*sd;if(sd>0)p.bandPos=(p.b.c-mean+2*sd)/(4*sd);
  }
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{
   in.defaultReadObject();if(rsiN==0&&points.size()>1){
    rsiUp=rsiDown=0;for(int i=0;i<points.size();i++){Point p=points.get(i);rsiStep(p,i==0?null:points.get(i-1));band(p,i);}
   }else{for(int i=0;i<points.size();i++)band(points.get(i),i);}
  }
  public ArrayList<Point> points=new ArrayList<>();
  Frame(int tf){this.tf=tf;}
  public Point p(int back){int i=points.size()-1-back;return i>=0?points.get(i):null;}
  public boolean ready(){Point p=p(0);return n>=99&&p!=null&&p.atr>0;}
  static double ema(double old,double x,int n){return old+(x-old)*2.0/(n+1);}
  boolean close(Bar b){
   if(b.t<lastEnd)return false;
   double up=n==0?0:b.h-prevH,dn=n==0?0:prevL-b.l;
   double tr=n==0?b.h-b.l:Math.max(b.h-b.l,Math.max(Math.abs(b.h-prevC),Math.abs(b.l-prevC)));
   double plus=up>0&&up>dn?up:0,minus=dn>0&&dn>up?dn:0;
   if(n==0){a20=a50=a99=m12=m26=b.c;ms=0;}
   else {a20=ema(a20,b.c,20);a50=ema(a50,b.c,50);a99=ema(a99,b.c,99);m12=ema(m12,b.c,12);m26=ema(m26,b.c,26);ms=ema(ms,m12-m26,9);}
   if(n<14){atr+=tr/14;pdm+=plus/14;ndm+=minus/14;}
   else {atr=(atr*13+tr)/14;pdm=(pdm*13+plus)/14;ndm=(ndm*13+minus)/14;}
   double pdi=atr>0?100*pdm/atr:0,mdi=atr>0?100*ndm/atr:0;
   if(n>=13 && pdi+mdi>0){double dx=100*Math.abs(pdi-mdi)/(pdi+mdi);if(dxCount<14)adx+=dx/14;else adx=(adx*13+dx)/14;dxCount++;}
   n++;prevH=b.h;prevL=b.l;prevC=b.c;lastEnd=b.t+tf*MIN;
   Point p=new Point();p.b=b.copy();p.e20=a20;p.e50=a50;p.e99=a99;p.atr=n>=14?atr:Double.NaN;p.hist=m12-m26-ms;p.di=n>=14?pdi-mdi:Double.NaN;p.adx=dxCount>=14?adx:Double.NaN;
   rsiStep(p,p(0));points.add(p);band(p,points.size()-1);if(points.size()>160)points.remove(0);return true;
  }
  boolean add(Bar b){
   if(b.t<lastEnd)return false;
   long start=b.t-b.t%(tf*MIN);
   if(partial==null||partial.t!=start){if(b.t!=start){partial=null;return false;}partial=b.copy();partial.t=start;}
   else partial.merge(b);
   if(b.t+MIN==start+tf*MIN){Bar x=partial;partial=null;return close(x);}
   return false;
  }
 }
 public static class Signal implements Serializable {
  public static final long serialVersionUID=1L;
  long anchor=-100000000,imp=-100000000,used=-100000000;boolean prior;double pending;long due=-1;String why="지표 준비";
  void eval(Market m,int d){
   Frame f=m.f(d>0?60:15); if(!f.ready()||f.p(3)==null)return;
   Point p=f.p(0),one=f.p(1),three=f.p(3);long k=f.n-1;
   double a=p.atr,g=p.gap(),gap=d>0?.50:1.20,sp=d>0?.015:.010,hh=d>0?.003:0,dm=d>0?2:0;
   long age=d>0?72:6; double vol=d>0?.0015:.001,touch=d>0?.40:.50,chase=d>0?1.15:1.40,far=d>0?6:7.5;
   boolean alert=d*g<0&&Math.abs(g)/a<=gap&&d*(g-three.gap())/(3*a)>=sp&&d*(g-one.gap())>0&&d*(p.hist-three.hist)/(3*a)>hh&&d*p.di>dm;
   if(alert&&!prior)anchor=k;prior=alert;
   if(d>0&&k-anchor>=0&&k-anchor<=age&&d*(p.b.c-p.e20)/a>=1.2)imp=k;
   long rearm=d>0?imp:anchor;
   boolean reg=d>0?m.strict(240)==1:m.slow(240)==-1;
   if(k-anchor<1||k-anchor>age){why="교차 선행신호 대기";return;}
   if(!reg){why="4시간 추세 불일치";return;}
   if(d>0&&(imp<anchor||imp>=k)){why="가격 충격 후 눌림 대기";return;}
   if(rearm==used){why="해당 신호 사용 완료";return;}
   if(a/p.b.c<vol){why="ATR 변동성 부족";return;}
   if(Math.abs(p.b.c-p.e20)/a>chase||Math.abs(p.b.c-p.e99)/a>far){why="추격 이격 차단";return;}
   if(!(p.b.l<=p.e20+touch*a&&p.b.h>=p.e20-touch*a)){why="EMA20 접촉 대기";return;}
   if(!(d*(p.b.c-p.e20)>0&&d*(p.e20-one.e20)>0&&d*p.di>0&&d*(p.b.c-p.b.o)>0)){why="방향 회복 대기";return;}
   used=rearm;pending=a;due=f.lastEnd;why="진입 신호 확정";
  }
 }
 /** R2: confirm only AFTER a 15m setup; 5m close breaks prior 5m high/low within 15m. */
 public static class RangeSignal implements Serializable {
  public static final long serialVersionUID=1L;
  public long setup=-1,due=-1; public int direction,pendingDir; public double pendingAtr;
  public String why="15분 RSI 복귀 대기";
  void eval(Market m,boolean close15,boolean close5){
   if(close5){
    Frame f=m.f(5);Point p=f.p(0),prev=f.p(1);
    long end=f.lastEnd;
    if(direction!=0&&end>setup){
     if(end>setup+15*MIN){direction=0;why="확인 시간 만료";}
     else if(p!=null&&prev!=null&&(direction>0?p.b.c>prev.b.h:p.b.c<prev.b.l)){
      // ATR from most recent completed 15m, including coincident close.
      Point q=m.f(15).p(0);if(q!=null&&Double.isFinite(q.atr)&&q.atr>0){pendingAtr=q.atr;pendingDir=direction;due=end;why="R2 "+(direction>0?"LONG":"SHORT")+" 확정";}
      direction=0;
     }
    }
   }
   if(close15){
    Point q=m.f(15).p(0),prev=m.f(15).p(1),h=m.f(60).p(0);
    if(q==null||prev==null||h==null||!Double.isFinite(h.adx)||!Double.isFinite(q.rsi)||!Double.isFinite(prev.rsi)||!Double.isFinite(q.bandPos)){if(direction==0)why="RSI/ADX 지표 준비";return;}
    if(h.adx<=25){
     boolean l=prev.rsi<=35&&q.rsi>35&&q.bandPos<=.35;
     boolean s=prev.rsi>=65&&q.rsi<65&&q.bandPos>=.65;
     if(l||s){direction=l?1:-1;setup=m.f(15).lastEnd;why="R2 "+(l?"LONG":"SHORT")+" 5분 확인 대기";return;}
    }
    if(direction==0&&due!=m.f(15).lastEnd)why=h.adx>25?"1시간 ADX > 25":"15분 RSI 복귀 대기";
   }
  }
 }
 public static class Market implements Serializable {
  public static final long serialVersionUID=1L;
  public String symbol;public long last=-1,quoteTime;public double price;public Frame[] frames=new Frame[TF.length];public Signal longSig=new Signal(),shortSig=new Signal();public RangeSignal r2=new RangeSignal();public boolean allow=true;public String net="대기",contract="거래소 확인 대기";public long lastReceive;public HashMap<Integer,String> entryStatus=new HashMap<>(); public TreeMap<Long,Double> appliedFunding=new TreeMap<>();
  Market(String s){symbol=s;for(int i=0;i<TF.length;i++)frames[i]=new Frame(TF[i]);}
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{in.defaultReadObject();if(r2==null)r2=new RangeSignal();if(contract==null)contract="거래소 확인 대기";if(entryStatus==null)entryStatus=new HashMap<>();}
  public Frame f(int tf){for(Frame x:frames)if(x.tf==tf)return x;throw new IllegalArgumentException();}
  public int slow(int tf){Frame x=f(tf);Point p=x.p(0);if(!x.ready())return 0;double g=p.gap()/p.atr;return g>.1?1:g<-.1?-1:0;}
  public int strict(int tf){Frame x=f(tf);Point p=x.p(0),p2=x.p(2);if(!x.ready()||p2==null)return 0;double g=p.gap()/p.atr,s=(p.e20-p2.e20)/p.atr;return g>.1&&s>.02&&p.di>0?1:g<-.1&&s<-.02&&p.di<0?-1:0;}
  public boolean strong(int d){Point p=f(60).p(0);return slow(240)==d&&strict(60)==d&&p!=null&&p.adx>=25;}
  public boolean expandingBear(){Frame x=f(240);Point p=x.p(0),p2=x.p(2);return strict(240)==-1&&p2!=null&&(p.gap()-p2.gap())/p.atr<=-.05;}
  public String regime(){int d=slow(240);if(d==0)return "횡보 / 중립";return strong(d)?(d>0?"강한 상승":"강한 하락"):(d>0?"일반 상승":"일반 하락");}
  void update(Bar b){boolean l=false,s=false,five=false;for(Frame f:frames){boolean close=f.add(b);if(f.tf==60)l=close;if(f.tf==15)s=close;if(f.tf==5)five=close;}if(l)longSig.eval(this,1);if(s)shortSig.eval(this,-1);r2.eval(this,s,five);last=b.t;}
 }
 public static class Settings implements Serializable {
  public static final long serialVersionUID=1L;
  public double margin=1000,leverage=3,fee=.0005,slip=.0002,initial=10000,tpRoe=3,slRoe=2,emergencyRoe=1.5,roeAct=3,roeGive=2,dayLoss=200,ddLimit=500;
  public double longSl=2,longAct=5,longGive=3,shortSl=3,shortAct=10,shortGive=5,solSl=4;
  public boolean entry=true,bypass=true,auto=true,autoOptimize=true,live=false,fixedTp=false,fixedSl=false,emergency=false,roeTrail=false,atrSl=true,atrTp=true,atrTrail=true,dayGuard=false,ddGuard=false,directionGuard=false,maxGuard=true;
  public boolean allowLong=true,allowShort=true;public int maxOpen=2,dirMax=2;public boolean[] enabled={true,true,true,true,true,true};
  public boolean[] r2Enabled={false,true,true,true,true,true};
  public boolean r2Trail=true;
  public boolean commonMax=true,streakGuard=false;
  public int streakLimit=3;
  public double totalMargin=10000;
  public boolean earlyProtect=false,peakProtect=false,weakProtect=false,r2Reversal=false;
  public double earlyAct=5,earlyLock=1,peakAct=8,peakGivePct=35,weakAct=4,weakLock=1;
  int schema=102;
  public double r2Sl=3,r2Act=5,r2Give=2;
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{
   in.defaultReadObject();if(r2Enabled==null||r2Enabled.length!=6){r2Enabled=new boolean[]{false,true,true,true,true,true};r2Sl=3;r2Act=5;r2Give=2;r2Trail=true;}if(schema<102){commonMax=true;streakLimit=3;totalMargin=10000;earlyAct=5;earlyLock=1;peakAct=8;peakGivePct=35;weakAct=4;weakLock=1;schema=102;}
  }
 }
 public static class Position implements Serializable {
  public static final long serialVersionUID=1L;
  public String symbol,style,flag,switchMetrics="",entrySource="EMA";public int d,mode;public long t,armedAt=-1,hold;public double e,atr,initialStop,stop,target,act,give,best,qty,margin,fee,slip,lev,funding,roeBest=0,roeAct,roeGive,tpRoe,slRoe,emergencyRoe;public boolean armed,atrSL,atrTP,atrTR,fixTP,fixSL,emerg,roeTrail;
  public int selected=-1;
  public String regimeAtEntry="",selection="";
  public String protectReason="";public double protectStop=Double.NaN;public double peakRoe,earlyAct,earlyLock,peakAct,peakGivePct,weakAct,weakLock,atrRatio;
  public boolean earlyProtect,peakProtect,weakProtect,reversal;
  public double pnl(double p){return d*(p-e)*qty-fee*qty*(e+p)+funding;}
  public double roe(double p){return 100*pnl(p)/margin;}
 }
 public static class Trade implements Serializable {
  public static final long serialVersionUID=1L;
  public String symbol,reason,style,flag,switchMetrics="",entrySource="EMA";public int d,selected=-1;public String regimeAtEntry="",selection="";public double peakRoe,atrRatio,lev;public long t,x,sw;public double e,p,atr,pnl,funding,commission,slip,margin,qty; 
 }
 public static class Account implements Serializable {
  public static final long serialVersionUID=1L;
  public int id; public LinkedHashMap<String,Position> pos=new LinkedHashMap<>();public ArrayList<Trade> trades=new ArrayList<>();
  public double net,peak,dd,profit,loss,dayNet;public int wins,blocked,switches,lossStreak,maxLossStreak;public double initialOverride;public TreeMap<Long,Double> dailyEquity=new TreeMap<>();public long day=Long.MIN_VALUE;public HashMap<String,Long> lastExit=new HashMap<>();public String block="";
  Account(int id){this.id=id;}
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{in.defaultReadObject();if(dailyEquity==null)dailyEquity=new TreeMap<>();recountStreak();}
  public void recountStreak(){lossStreak=maxLossStreak=0;for(Trade r:trades){lossStreak=r.pnl<0?lossStreak+1:0;maxLossStreak=Math.max(maxLossStreak,lossStreak);}}
  public double initial(double global){return initialOverride>0?initialOverride:global;}
  public double pf(){return loss>0?profit/loss:Double.NaN;}
  public double equity(double initial,Map<String,Market> markets){double x=initial(initial)+net;for(Position p:pos.values()){Market m=markets.get(p.symbol);double quote=m!=null&&m.price>0?m.price:p.e;x+=p.pnl(quote);}return x;}
 }
 // #103 read-only operational telemetry; not serialized or used for trading.
 public transient int processingAccount=-1;public transient long[] accountBeat;
 public Settings settings=new Settings();public LinkedHashMap<String,Market> markets=new LinkedHashMap<>();public Account[] accounts=new Account[ACC.length];
 public HashMap<String,Integer> chosen=new HashMap<>();public HashMap<String,Long> chosenMonth=new HashMap<>();public HashMap<String,String> selectionReason=new HashMap<>();
 public HashMap<String,Integer> routeChoices=new HashMap<>();
 public HashMap<String,Long> routeMonths=new HashMap<>();
 public ArrayList<String> selectionHistory=new ArrayList<>();
 public ArrayList<FillEvent> events=new ArrayList<>();
 public long eventSeq=0;
 public String recentError="";
 public long uptimeMs,offlineMs,offlineSince,lastRx;public int reconnects;public String status="정지";public boolean running=false;
 public Engine(){for(String s:SYMBOLS)markets.put(s,new Market(s));for(int i=0;i<accounts.length;i++)accounts[i]=new Account(i);}
 private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{
  in.defaultReadObject();for(String sym:SYMBOLS)if(!markets.containsKey(sym))markets.put(sym,new Market(sym));
  if(routeChoices==null)routeChoices=new HashMap<>();if(routeMonths==null)routeMonths=new HashMap<>();
  if(selectionHistory==null)selectionHistory=new ArrayList<>();if(events==null)events=new ArrayList<>();if(recentError==null)recentError="";
  for(Account a:accounts){for(Position p:a.pos.values())if(p.selection==null){p.selected=a.id<4?a.id:-1;p.selection="기존 포지션 · 선택 정보 없음";p.protectStop=Double.NaN;p.protectReason="";}for(Trade r:a.trades)if(r.selection==null){r.selected=a.id<4?a.id:-1;r.selection="기존 기록";}}

 }
 public static final class FillEvent implements Serializable {
  public static final long serialVersionUID=1L;
  public long seq,at,barTime;public int account,d,selected;public boolean exit,replay;public String symbol,source,reason;public double price,lev,pnl,roe;
 }
 private void event(Account a,Position p,Trade r,String flag){
  if(!settings.live||flag==null||!(flag.startsWith("실시간")||flag.startsWith("통신복구")))return;
  FillEvent ev=new FillEvent();ev.seq=++eventSeq;ev.at=System.currentTimeMillis();ev.barTime=r==null?p.t:r.x;ev.account=a.id;ev.selected=p.selected;ev.d=p.d;ev.exit=r!=null;ev.replay=flag.startsWith("통신복구");ev.symbol=p.symbol;ev.source=source(p.entrySource);ev.price=r==null?p.e:r.p;ev.lev=p.lev;
  if(r!=null){ev.pnl=r.pnl;ev.roe=r.margin>0?100*r.pnl/r.margin:0;ev.reason=r.reason;}
  events.add(ev);
 }
 public void resetAccount(int a){accounts[a]=new Account(a);}
 public void resetAll(){for(int i=0;i<accounts.length;i++)resetAccount(i);chosen.clear();chosenMonth.clear();routeChoices.clear();routeMonths.clear();selectionReason.clear();selectionHistory.clear();events.clear();}
 public void setQuote(String s,double p,long t){Market m=markets.get(s);if(p>0&&Double.isFinite(p)&&t>=m.quoteTime){m.price=p;m.quoteTime=t;}}
 public void seed(String symbol,int tf,List<Bar> bars){Market m=markets.get(symbol);Frame f=m.f(tf);for(Bar b:bars)if(b.valid())f.close(b);}
 /** Each funding event supplied as rate*mark, aligned to the minute open. */
 public void minute(String symbol,Bar b,double fundPrice,boolean allowNew,String flag){
  processingAccount=-1;
  Market m=markets.get(symbol);if(!b.valid()||b.t<=m.last)return;
  if(m.last>=0&&b.t!=m.last+MIN)throw new IllegalStateException("누락 1분봉: "+symbol);

  boolean l=m.longSig.due==b.t,s=m.shortSig.due==b.t;double la=m.longSig.pending,sa=m.shortSig.pending;
  if(accountBeat==null)accountBeat=new long[ACC.length];
  for(Account a:accounts){
   processingAccount=a.id;
   long day=b.t/86400000L; // UTC midnight = 09:00 KST
   if(a.day!=day){a.day=day;a.dayNet=0;}
   if(allowNew&&flag!=null&&flag.startsWith("실시간")&&!a.dailyEquity.containsKey(day)){a.dailyEquity.put(day,a.equity(settings.initial,markets));while(a.dailyEquity.size()>1000)a.dailyEquity.pollFirstEntry();}
   Position p=a.pos.get(symbol);String before=a.block;a.block="";
   m.entryStatus.put(a.id,p!=null?"보유 중":!allowNew?"신선한 봉/통신 확인":!settings.entry?"자동매매 신규 진입 OFF":!m.allow?"종목 진입 OFF":!settings.enabled[a.id]?"계좌 진입 OFF":a.id==3&&!symbol.equals("SOLUSDT")?"SOL 전용":!l&&!s&&m.r2.due!=b.t?"진입 신호 대기":"진입 조건 확인");
   if(p!=null&&p.t<b.t&&fundPrice!=0)p.funding-=p.d*p.qty*fundPrice;
   if(p==null&&allowNew&&settings.entry&&m.allow&&settings.enabled[a.id]&&(a.id!=3||symbol.equals("SOLUSDT"))){
    int ema=l&&settings.allowLong?1:s&&settings.allowShort?-1:0;
    int r=settings.r2Enabled[a.id]&&m.r2.due==b.t?m.r2.pendingDir:0;
    if(r>0&&!settings.allowLong||r<0&&!settings.allowShort)r=0;
    // A-D are reference profiles; C's strong trend gate applies only to EMA.
    if(ema!=0&&a.id==2&&settings.auto&&m.strict(240)!=ema){a.block="EMA 강한 추세 필터";ema=0;}
    if(ema!=0&&r!=0&&ema!=r){a.block="EMA/R2 방향 충돌";a.blocked++;}
    else if(ema!=0||r!=0){boolean range=ema==0;int dir=range?r:ema;
     int prof=a.id<4?a.id:chooseProfile(a,m,dir,range,b.t);
     if(prof<0){a.block="검증된 적합 엔진 없음";a.blocked++;}
     else if(!range&&prof==2&&settings.auto&&m.strict(240)!=dir){a.block="EMA 강한 추세 필터";a.blocked++;}
     else if(allowed(a,m,dir,b.t,range,prof)){p=openWithProfile(a,m,dir,range?m.r2.pendingAtr:dir>0?la:sa,b,flag,prof);
      if(range)configureR2(p);a.pos.put(symbol,p);event(a,p,null,flag);
     }else a.blocked++;
    }
   }
   if(!a.block.isEmpty())m.entryStatus.put(a.id,a.block);else if(p!=null)m.entryStatus.put(a.id,"보유/청산 감시");
   if(a.block.isEmpty())a.block=before;
   if(p!=null)exitCheck(a,m,p,b,flag);
   accountBeat[a.id]=System.currentTimeMillis();
  }
  processingAccount=-1;
  if(fundPrice!=0)m.appliedFunding.put(b.t,fundPrice);while(!m.appliedFunding.isEmpty()&&m.appliedFunding.firstKey()<b.t-7*86400000L)m.appliedFunding.pollFirstEntry();m.update(b);if(m.quoteTime<=b.t+MIN)setQuote(symbol,b.c,b.t+MIN);
 }
 int profile(Account a,Market m){return a.id==5?(settings.autoOptimize?chosen.getOrDefault(m.symbol,1):1):a.id==4?1:a.id;}
 /** Strictly forward evaluation on closed reference-account trades only. */
 static class Score {
  int n,n1,n2;double net,stress,profit,loss,peak,dd,h1,h2,fees;
  void add(Trade t,long mid){n++;net+=t.pnl;stress+=t.pnl-t.commission-t.slip;
   if(t.pnl>0)profit+=t.pnl;else loss-=t.pnl;peak=Math.max(peak,net);dd=Math.max(dd,peak-net);
   if(t.x<mid){n1++;h1+=t.pnl;}else{n2++;h2+=t.pnl;}fees+=t.commission+t.slip;}
  boolean qualifies(int min,int half,double cap){return n>=min&&n1>=half&&n2>=half&&h1>0&&h2>0&&stress>0&&profit>loss*1.1&&dd<=cap;}
  double rank(){return stress/(1+dd)+Math.log1p(n)*.01;}
 }
 int candidate(Market m,int dir,boolean range,long t,boolean recent){return candidate(m,dir,range,t,recent,recent);}
 int candidate(Market m,int dir,boolean range,long t,boolean recent,boolean context){
  long days=recent?90:365,start=t-days*86400000L,mid=t-(days/2)*86400000L;
  int best=-1;double high=-Double.MAX_VALUE;String route=range?"R2":"EMA";String regime=m.regime();
  Point q=m.f(15).p(0);double vol=q==null||q.b.c<=0?0:q.atr/q.b.c;
  for(int i=0;i<4;i++){
   if(i==3&&!m.symbol.equals("SOLUSDT")||!settings.enabled[i]||range&&!settings.r2Enabled[i]||!range&&i==2&&settings.auto&&m.strict(240)!=dir)continue;
   Score sc=new Score();ArrayList<Trade> rows=new ArrayList<>();
   for(Trade r:accounts[i].trades){
    if(!m.symbol.equals(r.symbol)||r.d!=dir||!source(r.entrySource).equals(route)||r.x<start||r.x>=t||!Double.isFinite(r.pnl))continue;
    // T requires comparable regime + volatility. E uses broader route/direction samples.
    if(context&&(!regime.equals(r.regimeAtEntry)||!(r.atrRatio>0&&vol>0&&r.atrRatio>=vol*.5&&r.atrRatio<=vol*2)))continue;
    rows.add(r);
   }
   rows.sort(Comparator.comparingLong(r->r.x));for(Trade r:rows)sc.add(r,mid);
   if(sc.qualifies(recent?12:20,recent?4:8,settings.initial*.35)&&sc.rank()>high){high=sc.rank();best=i;}
  }
  return best;
 }
 int chooseProfile(Account a,Market m,int d,boolean range,long t){
  String key=m.symbol+":"+d+":"+(range?"R2":"EMA")+":"+m.regime();int best;String reason;
  if(a.id==4){best=candidate(m,d,range,t,true);reason=best<0?"T: 최근 90일 동일 시장·변동성 표본 미충족":"T: 90일 양구간 흑자·비용 스트레스·PF/MDD 검증";}
  else{
   java.time.ZonedDateTime dt=java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneOffset.UTC);long month=dt.getYear()*12L+dt.getMonthValue();
   if(!settings.autoOptimize){best=1;reason="E 자동 선정 OFF: B 유지";}
   else if(routeMonths.getOrDefault(key,-1L)==month){best=routeChoices.getOrDefault(key,1);reason="E 월별 동결 선택: "+ACC[best];}
   else{int eligible=candidate(m,d,range,t,false,true);boolean contextual=eligible>=0;if(!contextual)eligible=candidate(m,d,range,t,false);best=eligible<0?1:eligible;routeMonths.put(key,month);routeChoices.put(key,best);reason=eligible<0?"E: 365일 표본/수익 기준 미충족 B 유지":(contextual?"E: 365일 시장/변동성 적합 · ":"E: 365일 방향/전략 종합 · ")+"양구간 흑자·비용 스트레스·PF/MDD 검증";}
  }
  String sk=a.id+":"+m.symbol;String label=(best<0?"대기":ACC[best])+" · "+(range?"R2":"EMA")+" · "+(d>0?"LONG":"SHORT")+" · "+reason;
  if(!label.equals(selectionReason.get(sk))){selectionHistory.add(t+" | "+sk+" | "+label);if(selectionHistory.size()>2000)selectionHistory.remove(0);}
  selectionReason.put(sk,label);if(a.id==5){chosen.put(m.symbol,best);selectionReason.put(m.symbol,label);}
  return best;
 }
 void select(Market m,long t){chooseProfile(accounts[5],m,1,false,t);}
 boolean allowed(Account a,Market m,int d,long t){return allowed(a,m,d,t,false);}
 boolean allowed(Account a,Market m,int d,long t,boolean range){return allowed(a,m,d,t,range,profile(a,m));}
 boolean allowed(Account a,Market m,int d,long t,boolean range,int prof){
  if(a.lastExit.getOrDefault(m.symbol,-1L)==t){a.block="동일 분 재진입 금지";return false;}
  if(!range&&prof==2 && settings.auto && m.strict(240)!=d){a.block="자동 모드 강한 추세 필터";return false;}
  if(a.id==4||settings.commonMax){
   if(settings.maxGuard&&a.pos.size()>=settings.maxOpen){a.block="동시 보유 제한";return false;}
   int n=0;double used=0;for(Position p:a.pos.values()){used+=p.margin;if(p.d==d)n++;}
   if(settings.directionGuard&&n>=settings.dirMax){a.block="동일 방향 제한";return false;}
   if(used+settings.margin>settings.totalMargin||a.equity(settings.initial,markets)-used<settings.margin){a.block="증거금 부족";return false;}
  }
  if(settings.streakGuard&&a.lossStreak>=settings.streakLimit){a.block="연속 손실 제한";return false;}
  if(settings.dayGuard&&a.dayNet<=-settings.dayLoss){a.block="일일 손실 제한";return false;}
  if(settings.ddGuard&&a.dd>=settings.ddLimit){a.block="낙폭 제한";return false;}
  a.block="";return true;
 }
 Position open(Account a,Market m,int d,double atr,Bar b,String flag){return openWithProfile(a,m,d,atr,b,flag,profile(a,m));}
 Position openWithProfile(Account a,Market m,int d,double atr,Bar b,String flag,int prof){
  Position p=new Position();Settings z=settings;p.symbol=m.symbol;p.d=d;p.t=b.t;p.atr=atr;p.e=b.o*(1+d*z.slip);p.best=p.e;p.margin=z.margin;p.lev=z.leverage;p.qty=p.margin*p.lev/p.e;p.fee=z.fee;p.slip=z.slip;p.flag=flag;
  p.selected=prof;p.regimeAtEntry=m.regime();p.selection=selectionReason.getOrDefault(a.id+":"+m.symbol,ACC[prof]);
  Point q=m.f(15).p(0);p.atrRatio=q==null||q.b.c<=0?0:q.atr/q.b.c;
  p.earlyProtect=z.earlyProtect;p.peakProtect=z.peakProtect;p.weakProtect=z.weakProtect;p.reversal=z.r2Reversal;p.earlyAct=z.earlyAct;p.earlyLock=z.earlyLock;p.peakAct=z.peakAct;p.peakGivePct=z.peakGivePct;p.weakAct=z.weakAct;p.weakLock=z.weakLock;
  boolean sol=m.symbol.equals("SOLUSDT"),trail=m.symbol.equals("BTCUSDT")||m.symbol.equals("ETHUSDT");
  double sl=d>0?z.longSl:z.shortSl, act=d>0?z.longAct:z.shortAct,give=d>0?z.longGive:z.shortGive;if(prof==0){sl=d>0?2:3;act=d>0?5:10;give=d>0?3:5;}
  p.mode=d>0?1:trail?1:0;
  if(d<0&&prof!=0&&sol&&z.auto){p.mode=4;sl=z.solSl;}
  if(d<0&&prof==2&&z.auto){p.mode=4;sl=sol?z.solSl:z.shortSl;}
  if(d>0&&prof==2&&z.auto)p.mode=4;
  if(d<0&&prof==3){sl=4;act=8;give=5;p.mode=m.expandingBear()?1:0;}
  p.act=act;p.give=give;p.target=p.e+d*atr*act;p.initialStop=p.stop=p.e-d*atr*sl;p.hold=(d>0?4320:10080)*MIN;
  p.style=p.mode==0?"고정 "+act:p.mode==1?"트레일 "+act+"/"+give:"목표가 자동 "+act+"/"+give;
  p.atrSL=prof==0||z.atrSl;p.atrTP=prof==0||z.atrTp;p.atrTR=prof==0||z.atrTrail;
  p.fixTP=prof!=0&&z.fixedTp;p.fixSL=prof!=0&&z.fixedSl;p.emerg=prof!=0&&z.emergency;p.roeTrail=prof!=0&&z.roeTrail;
  p.roeAct=z.roeAct;p.roeGive=z.roeGive;p.tpRoe=z.tpRoe;p.slRoe=z.slRoe;p.emergencyRoe=z.emergencyRoe;
  return p;
 }
 void configureR2(Position p){
  Settings z=settings;p.entrySource="R2";p.mode=z.r2Trail?1:0;p.act=z.r2Act;p.give=z.r2Give;
  p.initialStop=p.stop=p.e-p.d*p.atr*z.r2Sl;p.target=p.e+p.d*p.atr*p.act;
  p.hold=4320*MIN;p.atrSL=true;p.atrTP=!z.r2Trail;p.atrTR=z.r2Trail;
  // R2 uses its separately configured exit; common optional ROE risk overrides remain active.
  p.style=z.r2Trail?"R2 트레일 "+p.act+"/"+p.give:"R2 고정 "+p.act;
 }
 public static String source(String value){return "R2".equals(value)?"R2":"EMA";}
 double roePrice(Position p,double roe){return (roe*p.margin/100 + p.d*p.e*p.qty + p.fee*p.qty*p.e-p.funding)/(p.qty*(p.d-p.fee))/(1-p.d*p.slip);}
 static String metrics(Market m){
  Point h=m.f(60).p(0),h2=m.f(60).p(2),q=m.f(240).p(0);
  if(h==null||h2==null||q==null)return "지표 없음";
  return String.format(Locale.US,"4h gap %.4f; 1h gap %.4f; slope %.4f; DI diff %.2f; ADX %.2f",q.gap()/q.atr,h.gap()/h.atr,(h.e20-h2.e20)/h.atr,h.di,h.adx);
 }
 void exitCheck(Account a,Market m,Position p,Bar b,String flag){
  int d=p.d;double adverse=d>0?b.l:b.h,favorable=d>0?b.h:b.l;
  // At minute open the last complete higher-timeframe bar is already known.
  if((!"R2".equals(p.entrySource)||p.reversal)&&b.t>p.t&&b.t%(5*MIN)==0&&m.slow(240)==-d){close(a,p,b.t,b.o,"추세 반전",flag);return;}
  if(p.mode==4&&p.armed&&b.t%(5*MIN)==0&&!m.strong(d)){close(a,p,b.t,b.o,d*(b.o-p.stop)<=0?"ATR 트레일링":"추세 약화",flag);return;}
  double stop=p.atrSL?p.stop:(d>0?Double.NEGATIVE_INFINITY:Double.POSITIVE_INFINITY);
  if(p.armed&&p.atrTR)stop=d>0?Math.max(stop,p.stop):Math.min(stop,p.stop);
  String why=p.armed?"ATR 트레일링":"ATR 손절";
  if(Double.isFinite(p.protectStop)&&d*(p.protectStop-stop)>0){stop=p.protectStop;why=p.protectReason;}
  if(p.earlyProtect&&p.peakRoe>=p.earlyAct){double x=roePrice(p,Math.min(p.earlyLock,p.earlyAct));if(d*(x-stop)>0){stop=x;why="조기 수익 보호";}}
  if(p.peakProtect&&p.peakRoe>=p.peakAct){double x=roePrice(p,p.peakRoe*(1-p.peakGivePct/100));if(d*(x-stop)>0){stop=x;why="최대 수익 반납 보호";}}
  if(p.weakProtect&&p.peakRoe>=p.weakAct&&!m.strong(d)){double x=roePrice(p,Math.min(p.weakLock,p.weakAct));if(d*(x-stop)>0){stop=x;why="추세 약화 보호";}}
  if(p.earlyProtect||p.peakProtect||p.weakProtect){if(Double.isFinite(stop)&&(!Double.isFinite(p.protectStop)||d*(stop-p.protectStop)>0)){p.protectStop=stop;p.protectReason=why;}}

  if(p.fixSL){double x=roePrice(p,-p.slRoe);if(d*(x-stop)>0){stop=x;why="고정 ROE 손절";}}
  if(p.emerg){double x=roePrice(p,-p.emergencyRoe);if(d*(x-stop)>0){stop=x;why="비상손절";}}
  if(p.roeTrail&&p.roeBest>=p.roeAct){double x=roePrice(p,p.roeBest-p.roeGive);if(d*(x-stop)>0){stop=x;why="ROE 트레일링";}}
  if(d*(adverse-stop)<=0){close(a,p,b.t,d>0?Math.min(b.o,stop):Math.max(b.o,stop),why,flag);return;}
  // Conservative tick order when both thresholds are in one OHLC candle.
  if(p.fixTP){double x=roePrice(p,p.tpRoe);if(d*(favorable-x)>=0 && (p.mode!=0||!p.atrTP||d*(x-p.target)<=0)){close(a,p,b.t,x,"고정 ROE 익절",flag);return;}}
  if(!p.armed&&d*(favorable-p.target)>=0){
   boolean tr=p.atrTR&&(p.mode==1||p.mode==4&&m.strong(d));
   if(tr){p.armed=true;p.armedAt=b.t;a.switches++;p.switchMetrics=metrics(m);}
   else if(p.atrTP&&(p.mode==0||p.mode==4)){close(a,p,b.t,p.target,"ATR 고정 익절",flag);return;}
  }
  if(p.fixTP&&d*(favorable-roePrice(p,p.tpRoe))>=0){close(a,p,b.t,roePrice(p,p.tpRoe),"고정 ROE 익절",flag);return;}
  if(p.armed){p.best=d>0?Math.max(p.best,b.h):Math.min(p.best,b.l);double x=p.best-d*p.give*p.atr;if(d*(x-p.stop)>0)p.stop=x;}
  p.peakRoe=Math.max(p.peakRoe,p.roe(favorable*(1-d*p.slip)));
  if(p.roeTrail)p.roeBest=Math.max(p.roeBest,p.roe(favorable*(1-d*p.slip)));
  if(b.t>=p.t+p.hold-MIN)close(a,p,b.t,b.c,"보유시간 종료",flag);
 }
 public void close(Account a,Position p,long t,double raw,String reason,String flag){
  double price=raw*(1-p.d*p.slip);Trade r=new Trade();r.symbol=p.symbol;r.d=p.d;r.t=p.t;r.x=t;r.e=p.e;r.p=price;r.atr=p.atr;r.pnl=p.pnl(price);r.funding=p.funding;r.commission=p.fee*p.qty*(p.e+price);r.slip=p.qty*(Math.abs(p.e-p.e/(1+p.d*p.slip))+Math.abs(raw-price));r.margin=p.margin;r.qty=p.qty;r.sw=p.armedAt;r.style=p.style;r.switchMetrics=p.switchMetrics;r.reason=reason;r.flag=flag;r.entrySource=source(p.entrySource);r.selected=p.selected;r.selection=p.selection;r.peakRoe=Math.max(p.peakRoe,100*r.pnl/p.margin);r.regimeAtEntry=p.regimeAtEntry;r.atrRatio=p.atrRatio;r.lev=p.lev;
  a.trades.add(r);a.lossStreak=r.pnl<0?a.lossStreak+1:0;a.maxLossStreak=Math.max(a.maxLossStreak,a.lossStreak);event(a,p,r,flag);a.net+=r.pnl;a.dayNet+=r.pnl;if(r.pnl>0){a.wins++;a.profit+=r.pnl;}else a.loss-=r.pnl;a.peak=Math.max(a.peak,a.net);a.dd=Math.max(a.dd,a.peak-a.net);a.pos.remove(p.symbol);a.lastExit.put(p.symbol,t);
 }
 public void reconcileFunding(String symbol,long t,double rateMark){
  Market m=markets.get(symbol);if(t>m.last||!Double.isFinite(rateMark))return;double prior=m.appliedFunding.getOrDefault(t,0.0),diff=rateMark-prior;if(diff==0)return;
  if(m.last-t>7*86400000L)return;
  m.appliedFunding.put(t,rateMark);
  for(Account a:accounts){Position p=a.pos.get(symbol);if(p!=null&&p.t<t)p.funding-=p.d*p.qty*diff;boolean changed=false;
   for(Trade r:a.trades)if(r.symbol.equals(symbol)&&r.t<t&&r.x>=t){double add=-r.d*r.qty*diff;r.funding+=add;r.pnl+=add;changed=true;}
   if(changed){a.recountStreak();a.net=a.peak=a.dd=a.profit=a.loss=a.dayNet=0;a.wins=0;ArrayList<Trade> sorted=new ArrayList<>(a.trades);sorted.sort(Comparator.comparingLong(x->x.x));for(Trade r:sorted){a.net+=r.pnl;if(r.pnl>0){a.wins++;a.profit+=r.pnl;}else a.loss-=r.pnl;a.peak=Math.max(a.peak,a.net);a.dd=Math.max(a.dd,a.peak-a.net);if(r.x/86400000L==a.day)a.dayNet+=r.pnl;}}
  }
 }
 public void endPeriod(long t){for(Account a:accounts)for(Position p:new ArrayList<>(a.pos.values())){Market m=markets.get(p.symbol);Point b=m.f(1).p(0);if(b!=null)close(a,p,t,b.b.c,"기간 종료","과거 재현");}}
}
