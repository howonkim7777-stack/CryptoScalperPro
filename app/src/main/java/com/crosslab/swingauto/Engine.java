package com.crosslab.swingauto;
import java.io.Serializable;
import java.util.*;

/** Causal, deterministic paper-trading state. No network and no orders. Times are UTC minute opens. */
public final class Engine implements Serializable {
 public static final long serialVersionUID=1L;
 public static final String[] SYMBOLS={"BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT"};
 public static final String[] ACC={"A 기준","B 개선","C 자동","D SOL 2026","T 통합","E 자동선정"};
 public static final int[] TF={1,5,15,30,60,240,1440};
 public static final long MIN=60000L;
 public static class Bar implements Serializable {
  public static final long serialVersionUID=1L;
  public long t;public double o,h,l,c,v;
  public Bar(long t,double o,double h,double l,double c,double v){this.t=t;this.o=o;this.h=h;this.l=l;this.c=c;this.v=v;}
  Bar copy(){return new Bar(t,o,h,l,c,v);}
  void merge(Bar b){h=Math.max(h,b.h);l=Math.min(l,b.l);c=b.c;v+=b.v;}
  public boolean valid(){return t%MIN==0&&Double.isFinite(o)&&Double.isFinite(h)&&Double.isFinite(l)&&Double.isFinite(c)&&o>0&&l>0&&l<=Math.min(o,c)&&h>=Math.max(o,c);}
 }
 public static class Point implements Serializable {
  public static final long serialVersionUID=1L;
  public Bar b; public double e20,e50,e99,atr,hist,di,adx,rsi=Double.NaN,bandPos=Double.NaN;
  public double gap(){return e20-e99;}
 }
 public static class Frame implements Serializable {
  public static final long serialVersionUID=1L;
  public final int tf; public int n,dxCount; double a20,a50,a99,m12,m26,ms,atr,pdm,ndm,adx,prevH,prevL,prevC;
  public Bar partial; public long lastEnd=-1;
  int rsiN; double rsiUp,rsiDown;
  private void rsiStep(Point p, Point prev){
   if(tf!=15)return;
   if(prev!=null){double change=p.b.c-prev.b.c,u=Math.max(change,0),v=Math.max(-change,0);
    if(rsiN<14){rsiUp+=u/14;rsiDown+=v/14;}else{rsiUp=(rsiUp*13+u)/14;rsiDown=(rsiDown*13+v)/14;}rsiN++;
   }
   p.rsi=rsiN>=14&&rsiUp+rsiDown>0?100*rsiUp/(rsiUp+rsiDown):Double.NaN;
  }
  private void band(Point p,int index){p.bandPos=Double.NaN;if(tf!=15||index<19)return;
   double mean=0;for(int i=index-19;i<=index;i++)mean+=points.get(i).b.c/20;
   double ss=0;for(int i=index-19;i<=index;i++){double d=points.get(i).b.c-mean;ss+=d*d/20;}
   double sd=Math.sqrt(ss);if(sd>0)p.bandPos=(p.b.c-mean+2*sd)/(4*sd);
  }
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{
   in.defaultReadObject();if(tf==15&&rsiN==0&&points.size()>1){
    rsiUp=rsiDown=0;for(int i=0;i<points.size();i++){Point p=points.get(i);rsiStep(p,i==0?null:points.get(i-1));band(p,i);}
   }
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
  public String symbol;public long last=-1,quoteTime;public double price;public Frame[] frames=new Frame[TF.length];public Signal longSig=new Signal(),shortSig=new Signal();public RangeSignal r2=new RangeSignal();public boolean allow=true;public String net="대기"; public TreeMap<Long,Double> appliedFunding=new TreeMap<>();
  Market(String s){symbol=s;for(int i=0;i<TF.length;i++)frames[i]=new Frame(TF[i]);}
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{in.defaultReadObject();if(r2==null)r2=new RangeSignal();}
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
  public double r2Sl=3,r2Act=5,r2Give=2;
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{
   in.defaultReadObject();if(r2Enabled==null||r2Enabled.length!=6){r2Enabled=new boolean[]{false,true,true,true,true,true};r2Sl=3;r2Act=5;r2Give=2;r2Trail=true;}
  }
 }
 public static class Position implements Serializable {
  public static final long serialVersionUID=1L;
  public String symbol,style,flag,switchMetrics="",entrySource="EMA";public int d,mode;public long t,armedAt=-1,hold;public double e,atr,initialStop,stop,target,act,give,best,qty,margin,fee,slip,lev,funding,roeBest=0,roeAct,roeGive,tpRoe,slRoe,emergencyRoe;public boolean armed,atrSL,atrTP,atrTR,fixTP,fixSL,emerg,roeTrail;
  public double pnl(double p){return d*(p-e)*qty-fee*qty*(e+p)+funding;}
  public double roe(double p){return 100*pnl(p)/margin;}
 }
 public static class Trade implements Serializable {
  public static final long serialVersionUID=1L;
  public String symbol,reason,style,flag,switchMetrics="",entrySource="EMA";public int d;public long t,x,sw;public double e,p,atr,pnl,funding,commission,slip,margin,qty; 
 }
 public static class Account implements Serializable {
  public static final long serialVersionUID=1L;
  public int id; public LinkedHashMap<String,Position> pos=new LinkedHashMap<>();public ArrayList<Trade> trades=new ArrayList<>();
  public double net,peak,dd,profit,loss,dayNet;public int wins,blocked,switches;public long day=Long.MIN_VALUE;public HashMap<String,Long> lastExit=new HashMap<>();public String block="";
  Account(int id){this.id=id;}
  public double pf(){return loss>0?profit/loss:Double.NaN;}
  public double equity(double initial,Map<String,Market> markets){double x=initial+net;for(Position p:pos.values()){Market m=markets.get(p.symbol);double quote=m.price>0?m.price:p.e;x+=p.pnl(quote);}return x;}
 }
 public Settings settings=new Settings();public LinkedHashMap<String,Market> markets=new LinkedHashMap<>();public Account[] accounts=new Account[ACC.length];
 public HashMap<String,Integer> chosen=new HashMap<>();public HashMap<String,Long> chosenMonth=new HashMap<>();public HashMap<String,String> selectionReason=new HashMap<>();
 public long uptimeMs,offlineMs,offlineSince,lastRx;public int reconnects;public String status="정지";public boolean running=false;
 public Engine(){for(String s:SYMBOLS)markets.put(s,new Market(s));for(int i=0;i<accounts.length;i++)accounts[i]=new Account(i);}
 public void resetAccount(int a){accounts[a]=new Account(a);}
 public void resetAll(){for(int i=0;i<accounts.length;i++)resetAccount(i);}
 public void setQuote(String s,double p,long t){Market m=markets.get(s);if(p>0&&Double.isFinite(p)&&t>=m.quoteTime){m.price=p;m.quoteTime=t;}}
 public void seed(String symbol,int tf,List<Bar> bars){Market m=markets.get(symbol);Frame f=m.f(tf);for(Bar b:bars)if(b.valid())f.close(b);}
 /** Each funding event supplied as rate*mark, aligned to the minute open. */
 public void minute(String symbol,Bar b,double fundPrice,boolean allowNew,String flag){
  Market m=markets.get(symbol);if(!b.valid()||b.t<=m.last)return;
  if(m.last>=0&&b.t!=m.last+MIN)throw new IllegalStateException("누락 1분봉: "+symbol);
  if(allowNew&&settings.autoOptimize)select(m,b.t);
  boolean l=m.longSig.due==b.t,s=m.shortSig.due==b.t;double la=m.longSig.pending,sa=m.shortSig.pending;
  for(Account a:accounts){
   long day=b.t/86400000L;if(a.day!=day){a.day=day;a.dayNet=0;}
   Position p=a.pos.get(symbol);
   if(p!=null&&p.t<b.t&&fundPrice!=0)p.funding-=p.d*p.qty*fundPrice;
   if(p==null&&allowNew&&settings.entry&&m.allow&&settings.enabled[a.id]&&(a.id!=3||symbol.equals("SOLUSDT"))){
    int ema=l&&settings.allowLong?1:s&&settings.allowShort?-1:0;
    int r=settings.r2Enabled[a.id]&&m.r2.due==b.t?m.r2.pendingDir:0;
    if(r>0&&!settings.allowLong||r<0&&!settings.allowShort)r=0;
    // Only EMA uses the C profile's trend gate. All routes obey common risk limits.
    if(ema!=0&&profile(a,m)==2&&settings.auto&&m.strict(240)!=ema){a.block="EMA 강한 추세 필터";ema=0;}
    if(ema!=0&&r!=0&&ema!=r){a.block="EMA/R2 방향 충돌";a.blocked++;}
    else if(ema!=0||r!=0){boolean range=ema==0;int dir=range?r:ema;
     if(allowed(a,m,dir,b.t,range)){p=open(a,m,dir,range?m.r2.pendingAtr:dir>0?la:sa,b,flag);
      if(range)configureR2(p);a.pos.put(symbol,p);
     }else a.blocked++;
    }
   }
   if(p!=null)exitCheck(a,m,p,b,flag);
  }
  if(fundPrice!=0)m.appliedFunding.put(b.t,fundPrice);while(!m.appliedFunding.isEmpty()&&m.appliedFunding.firstKey()<b.t-7*86400000L)m.appliedFunding.pollFirstEntry();m.update(b);if(m.quoteTime<=b.t+MIN)setQuote(symbol,b.c,b.t+MIN);
 }
 int profile(Account a,Market m){return a.id==5?(settings.autoOptimize?chosen.getOrDefault(m.symbol,1):1):a.id==4?1:a.id;}
 /** Monthly forward-only selection. The stress estimate is deliberately conservative, not an exact rerun. */
 void select(Market m,long t){
  java.time.ZonedDateTime dt=java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneOffset.UTC);long month=dt.getYear()*12L+dt.getMonthValue();
  if(chosenMonth.getOrDefault(m.symbol,-1L)==month)return;
  chosenMonth.put(m.symbol,month);long start=t-365L*86400000,mid=t-182L*86400000;
  int best=1;double bestNet=Double.NEGATIVE_INFINITY;String reason="표본/양반기 조건 미충족: 개선 기준 유지";
  for(int i=0;i<=3;i++){if(i==3&&!m.symbol.equals("SOLUSDT"))continue;int n=0,n1=0,n2=0;double net=0,h1=0,h2=0,stress=0,peak=0,dd=0;
   for(Trade r:accounts[i].trades){if("R2".equals(r.entrySource)||!r.symbol.equals(m.symbol)||r.x<start||r.x>=t)continue;n++;net+=r.pnl;stress+=r.pnl-r.commission-r.slip;peak=Math.max(peak,net);dd=Math.max(dd,peak-net);if(r.x<mid){n1++;h1+=r.pnl;}else{n2++;h2+=r.pnl;}}
   if(n>=20&&n1>=10&&n2>=10&&h1>0&&h2>0&&stress>0&&net>bestNet&&dd<settings.initial*.35){best=i;bestNet=net;reason="직전 365일 양반기 흑자 · 비용 스트레스 추정 흑자 · "+n+"건";}
  }
  chosen.put(m.symbol,best);selectionReason.put(m.symbol,reason);
 }
 boolean allowed(Account a,Market m,int d,long t){return allowed(a,m,d,t,false);}
 boolean allowed(Account a,Market m,int d,long t,boolean range){
  if(a.lastExit.getOrDefault(m.symbol,-1L)==t){a.block="동일 분 재진입 금지";return false;}
  if(!range&&profile(a,m)==2 && settings.auto && m.strict(240)!=d){a.block="자동 모드 강한 추세 필터";return false;}
  if(a.id==4){
   if(settings.maxGuard&&a.pos.size()>=settings.maxOpen){a.block="동시 보유 제한";return false;}
   int n=0;double used=0;for(Position p:a.pos.values()){used+=p.margin;if(p.d==d)n++;}
   if(settings.directionGuard&&n>=settings.dirMax){a.block="동일 방향 제한";return false;}
   if(a.equity(settings.initial,markets)-used<settings.margin){a.block="증거금 부족";return false;}
  }
  if(a.id!=0&&settings.dayGuard&&a.dayNet<=-settings.dayLoss){a.block="일일 손실 제한";return false;}
  if(a.id!=0&&settings.ddGuard&&a.dd>=settings.ddLimit){a.block="낙폭 제한";return false;}
  a.block="";return true;
 }
 Position open(Account a,Market m,int d,double atr,Bar b,String flag){
  Position p=new Position();Settings z=settings;p.symbol=m.symbol;p.d=d;p.t=b.t;p.atr=atr;p.e=b.o*(1+d*z.slip);p.best=p.e;p.margin=z.margin;p.lev=z.leverage;p.qty=p.margin*p.lev/p.e;p.fee=z.fee;p.slip=z.slip;p.flag=flag;
  int prof=profile(a,m);boolean sol=m.symbol.equals("SOLUSDT"),trail=m.symbol.equals("BTCUSDT")||m.symbol.equals("ETHUSDT");
  double sl=d>0?z.longSl:z.shortSl, act=d>0?z.longAct:z.shortAct,give=d>0?z.longGive:z.shortGive;if(a.id==0){sl=d>0?2:3;act=d>0?5:10;give=d>0?3:5;}
  p.mode=d>0?1:trail?1:0;
  if(d<0&&prof!=0&&sol&&z.auto){p.mode=4;sl=z.solSl;}
  if(d<0&&prof==2&&z.auto){p.mode=4;sl=sol?z.solSl:z.shortSl;}
  if(d>0&&prof==2&&z.auto)p.mode=4;
  if(d<0&&prof==3){sl=4;act=8;give=5;p.mode=m.expandingBear()?1:0;}
  p.act=act;p.give=give;p.target=p.e+d*atr*act;p.initialStop=p.stop=p.e-d*atr*sl;p.hold=(d>0?4320:10080)*MIN;
  p.style=p.mode==0?"고정 "+act:p.mode==1?"트레일 "+act+"/"+give:"목표가 자동 "+act+"/"+give;
  p.atrSL=a.id==0||z.atrSl;p.atrTP=a.id==0||z.atrTp;p.atrTR=a.id==0||z.atrTrail;
  p.fixTP=a.id!=0&&z.fixedTp;p.fixSL=a.id!=0&&z.fixedSl;p.emerg=a.id!=0&&z.emergency;p.roeTrail=a.id!=0&&z.roeTrail;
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
  if(!"R2".equals(p.entrySource)&&b.t>p.t&&b.t%(5*MIN)==0&&m.slow(240)==-d){close(a,p,b.t,b.o,"추세 반전",flag);return;}
  if(p.mode==4&&p.armed&&b.t%(5*MIN)==0&&!m.strong(d)){close(a,p,b.t,b.o,d*(b.o-p.stop)<=0?"ATR 트레일링":"추세 약화",flag);return;}
  double stop=p.atrSL?p.stop:(d>0?Double.NEGATIVE_INFINITY:Double.POSITIVE_INFINITY);
  if(p.armed&&p.atrTR)stop=d>0?Math.max(stop,p.stop):Math.min(stop,p.stop);
  String why=p.armed?"ATR 트레일링":"ATR 손절";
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
  if(p.roeTrail)p.roeBest=Math.max(p.roeBest,p.roe(favorable*(1-d*p.slip)));
  if(b.t>=p.t+p.hold-MIN)close(a,p,b.t,b.c,"보유시간 종료",flag);
 }
 public void close(Account a,Position p,long t,double raw,String reason,String flag){
  double price=raw*(1-p.d*p.slip);Trade r=new Trade();r.symbol=p.symbol;r.d=p.d;r.t=p.t;r.x=t;r.e=p.e;r.p=price;r.atr=p.atr;r.pnl=p.pnl(price);r.funding=p.funding;r.commission=p.fee*p.qty*(p.e+price);r.slip=p.qty*(Math.abs(p.e-p.e/(1+p.d*p.slip))+Math.abs(raw-price));r.margin=p.margin;r.qty=p.qty;r.sw=p.armedAt;r.style=p.style;r.switchMetrics=p.switchMetrics;r.reason=reason;r.flag=flag;r.entrySource=source(p.entrySource);
  a.trades.add(r);a.net+=r.pnl;a.dayNet+=r.pnl;if(r.pnl>0){a.wins++;a.profit+=r.pnl;}else a.loss-=r.pnl;a.peak=Math.max(a.peak,a.net);a.dd=Math.max(a.dd,a.peak-a.net);a.pos.remove(p.symbol);a.lastExit.put(p.symbol,t);
 }
 public void reconcileFunding(String symbol,long t,double rateMark){
  Market m=markets.get(symbol);if(t>m.last||!Double.isFinite(rateMark))return;double prior=m.appliedFunding.getOrDefault(t,0.0),diff=rateMark-prior;if(diff==0)return;
  if(m.last-t>7*86400000L)return;
  m.appliedFunding.put(t,rateMark);
  for(Account a:accounts){Position p=a.pos.get(symbol);if(p!=null&&p.t<t)p.funding-=p.d*p.qty*diff;boolean changed=false;
   for(Trade r:a.trades)if(r.symbol.equals(symbol)&&r.t<t&&r.x>=t){double add=-r.d*r.qty*diff;r.funding+=add;r.pnl+=add;changed=true;}
   if(changed){a.net=a.peak=a.dd=a.profit=a.loss=a.dayNet=0;a.wins=0;ArrayList<Trade> sorted=new ArrayList<>(a.trades);sorted.sort(Comparator.comparingLong(x->x.x));for(Trade r:sorted){a.net+=r.pnl;if(r.pnl>0){a.wins++;a.profit+=r.pnl;}else a.loss-=r.pnl;a.peak=Math.max(a.peak,a.net);a.dd=Math.max(a.dd,a.peak-a.net);if(r.x/86400000L==a.day)a.dayNet+=r.pnl;}}
  }
 }
 public void endPeriod(long t){for(Account a:accounts)for(Position p:new ArrayList<>(a.pos.values())){Market m=markets.get(p.symbol);Point b=m.f(1).p(0);if(b!=null)close(a,p,t,b.b.c,"기간 종료","과거 재현");}}
}
