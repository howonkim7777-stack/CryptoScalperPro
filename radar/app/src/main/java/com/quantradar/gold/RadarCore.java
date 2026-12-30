package com.quantradar.gold;

import java.io.Serializable;
import java.util.*;

/** Independent, platform-neutral public-market research engine. No order or account API. */
public final class RadarCore {
 public static final long MIN=60000L;
 public static final String[] SYMBOLS={"BTCUSDT","ETHUSDT","XRPUSDT","BNBUSDT","SOLUSDT","TRXUSDT","DOGEUSDT","ADAUSDT","AVAXUSDT","LINKUSDT","SUIUSDT","LTCUSDT"};
 public static final int[] TF={1,3,5,15,60,240};
 public static final String[] NAMES={"15m EMA20/99","15m EMA99 기울기","5m EMA7/20/50","5m EMA20 기울기","5m MACD 방향","3m MACD 교차","1m MACD 교차","3m MACD 가속","5m MACD 0선","5m RSI14","1m RSI6","5m ADX14","5m DI","3m Stochastic","5m RVOL","5m ATR 확장","1m VWAP","3m 채널 돌파","5m BB 확장","5m OI"};
 public static final String[] MODELS={"Q1","Q2","Q3","Q4","Q5","Q6","A1","B1","C1","A2","B2","C2","D1","D2"};
 public static final int[] Q={8,10,12,14,16,18};
 public static class Bar implements Serializable {
  private static final long serialVersionUID=1L;
  public final long t; public final double o,h,l,c,v,q;
  public Bar(long t,double o,double h,double l,double c,double v,double q){this.t=t;this.o=o;this.h=h;this.l=l;this.c=c;this.v=v;this.q=q;}
  public boolean valid(){return t>=0&&finite(o)&&finite(h)&&finite(l)&&finite(c)&&finite(v)&&finite(q)&&l>0&&h>=Math.max(o,c)&&l<=Math.min(o,c)&&h>=l&&v>=0&&q>=0;}
 }
 public static boolean finite(double x){return Double.isFinite(x);}
 public static final class Series {
  public final int tf; private final TreeMap<Long,Bar> closed=new TreeMap<>(); public Bar live; public long lastEvent;
  private Frame cache,progressCache;private Strategy103.DSeries dClosed,dProgress;
  private long revision,progressRevision=-1,dClosedRevision=-1,dProgressRevision=-1;
  private long dKey=Long.MIN_VALUE,dProgressKey=Long.MIN_VALUE;public long fullFrames,fullD,incrementalFrames,incrementalD;
  public Series(int tf){this.tf=tf;}
  public long revision(){return revision;}
  public int size(){return closed.size();}
  public long first(){return closed.isEmpty()?-1:closed.firstKey();}
  public Bar at(long t){return closed.get(t);}
  static boolean same(Bar a,Bar b){return a!=null&&b!=null&&a.t==b.t&&a.o==b.o&&a.h==b.h&&a.l==b.l&&a.c==b.c&&a.v==b.v&&a.q==b.q;}
  public boolean put(Bar b,boolean isClosed){if(!b.valid()||b.t%(tf*MIN)!=0)return false;
   if(isClosed){if(closed.size()>=(tf==1?1600:500)&&b.t<first())return false;if(!same(closed.get(b.t),b)){cache=null;revision++;closed.put(b.t,b);while(closed.size()>(tf==1?1600:500))closed.pollFirstEntry();}if(live!=null&&live.t<=b.t)live=null;return true;}
   if((closed.isEmpty()||b.t>closed.lastKey())&&(live==null||b.t>=live.t)){live=b;return true;}return false;
  }
  public boolean attached(){return live!=null&&(closed.isEmpty()||live.t==last()+tf*MIN);}
  public Frame closedFrame(){if(cache==null){cache=new Frame(list(false));fullFrames++;}return cache;}
  /** Same seed/window as the old full computation, recompute only the unfinished row. */
  public Frame progressFrame(){if(!attached())return closedFrame();
   if(progressCache==null||progressRevision!=revision||progressCache.i<20||progressCache.b.get(progressCache.i).t!=live.t){progressCache=new Frame(list(true));progressRevision=revision;fullFrames++;}
   else if(!same(progressCache.b.get(progressCache.i),live)){progressCache.updateLast(live);incrementalFrames++;}
   return progressCache;
  }
  public Strategy103.DSeries dSeries(Strategy103.Profile p,boolean progress){
   long key=(((long)p.fast*1000+p.slow)*1000+p.signal)*1000+p.atr;key=(key*1000+p.ema)*1000+p.rsiPeriod;
   if(!progress||!attached()){
    if(dClosed==null||dClosedRevision!=revision||dKey!=key){dClosed=new Strategy103.DSeries(list(false),p);dClosedRevision=revision;dKey=key;fullD++;}return dClosed;
   }
   if(dProgress==null||dProgressRevision!=revision||dProgressKey!=key||dProgress.n<=Math.max(p.ema,Math.max(p.fast,Math.max(p.slow,Math.max(p.signal,Math.max(p.atr,p.rsiPeriod)))))||dProgress.bars.get(dProgress.n-1).t!=live.t){dProgress=new Strategy103.DSeries(list(true),p);dProgressRevision=revision;dProgressKey=key;fullD++;}
   else if(!same(dProgress.bars.get(dProgress.n-1),live)){dProgress.updateLast(live,p);incrementalD++;}
   return dProgress;
  }
  public long last(){return closed.isEmpty()?-1:closed.lastKey();}
  // Unique aligned TreeMap keys: matching span + count is equivalent to scanning every bar.
  public boolean contiguous(){return !closed.isEmpty()&&(last()-first())/(tf*MIN)+1==closed.size();}
  public boolean ready(long now){long expected=now/(tf*MIN)*(tf*MIN)-tf*MIN;return closed.size()>=120&&last()==expected&&contiguous();}
  /** If the old gap is outside the exchange's complete recently downloaded window,
   * discard only the obsolete candle prefix (never user records). Avoid endless full history downloads. */
  public void installRepair(List<Bar> bars){
   for(Bar b:bars)put(b,true);
   if(contiguous()||bars.size()<120)return;
   boolean valid=true;long t=bars.get(0).t;for(Bar b:bars){if(!b.valid()||b.t!=t){valid=false;break;}t+=tf*MIN;}
   if(!valid)return;long from=bars.get(0).t;NavigableMap<Long,Bar> tail=closed.tailMap(from,true);
   if(tail.size()>=120&&(tail.lastKey()-tail.firstKey())/(tf*MIN)+1==tail.size()&&!closed.headMap(from,false).isEmpty()){closed.headMap(from,false).clear();cache=null;revision++;}
  }
  public int repairLimit(long now){int cap=tf==1?1500:500;if(size()<120||!contiguous())return cap;long expected=now/(tf*MIN)*(tf*MIN)-tf*MIN;return (int)Math.min(cap,Math.max(3,(expected-last())/(tf*MIN)+2));}
  public List<Bar> list(boolean progress){ArrayList<Bar> a=new ArrayList<>(closed.values());if(progress&&attached())a.add(live);return a;}
 }
 public static final class Settings implements Serializable{
  private static final long serialVersionUID=1L;
  public boolean running=false,bypass=true,reconnect=true,quiet=true,score=true,strategies=true,priority=true,prepareAlert=true,nearAlert=true,confirmAlert=true,cancelAlert=false,exitAlert=true,exitMacd=true,exitRsi=true,exitDi=true,exitEma=true,exitVolume=true,exitTrail=false;
  public boolean[] monitor=new boolean[12],notify=new boolean[12],enabled=new boolean[20],models=new boolean[12];
  public Trend105.Config radar=new Trend105.Config();public int[] q;public boolean[] modelAlerts;public Strategy103.Profile[] profiles;public long configVersion;
  public double[] threshold={0,0,0,0,0,3,3,3,0,55,50,25,0,3,1.5,1.2,0,20,0,.2};
  public int prepare=12,rise=2,advantage=2,confirm=16,minLead=5,valid=20,cool=10,lev=2,hold=120,stale=90;public double tp=2.5,sl=2.5,fee=.05,slip=.02,margin=100,gap=.20,nearAtr=.3,converge=.5,trailAtr=1.5;public boolean trendFilter=false;
  public Settings(){Arrays.fill(monitor,true);Arrays.fill(notify,true);Arrays.fill(enabled,true);enabled[19]=false;Arrays.fill(models,true);Strategy103.normalize(this);}
  private void readObject(java.io.ObjectInputStream in)throws java.io.IOException,ClassNotFoundException{in.defaultReadObject();Strategy103.normalize(this);if(radar==null)radar=new Trend105.Config();}
 }
 public static final class Frame {
  public final List<Bar>b;public final double[] e7,e20,e50,e99,dif,dea,hist,atr,adx,plus,minus,rsi6,rsi14,k,d,bb,mid,rvol,ar;
  public final int i;
  private final double[] close,high,low,volume,fast,slow,pdm,mdm,g6,l6,g14,l14,raw;
  public Frame(List<Bar>b){
   this.b=b;i=b.size()-1;int n=b.size();close=new double[n];high=new double[n];low=new double[n];volume=new double[n];double[] tr=new double[n],pd=new double[n],md=new double[n],gain=new double[n],loss=new double[n];
   for(int j=0;j<n;j++){Bar x=b.get(j);close[j]=x.c;high[j]=x.h;low[j]=x.l;volume[j]=x.v;tr[j]=j==0?x.h-x.l:Math.max(x.h-x.l,Math.max(Math.abs(x.h-close[j-1]),Math.abs(x.l-close[j-1])));if(j>0){double up=x.h-high[j-1],dn=low[j-1]-x.l;pd[j]=up>dn&&up>0?up:0;md[j]=dn>up&&dn>0?dn:0;gain[j]=Math.max(0,x.c-close[j-1]);loss[j]=Math.max(0,close[j-1]-x.c);}}
   e7=ema(close,7);e20=ema(close,20);e50=ema(close,50);e99=ema(close,99);fast=ema(close,12);slow=ema(close,26);dif=new double[n];hist=new double[n];for(int j=0;j<n;j++)dif[j]=fast[j]-slow[j];dea=ema(dif,9);for(int j=0;j<n;j++)hist[j]=dif[j]-dea[j];
   atr=wilder(tr,14);pdm=wilder(pd,14);mdm=wilder(md,14);double[] dx=new double[n];plus=new double[n];minus=new double[n];for(int j=0;j<n;j++){plus[j]=atr[j]>0?100*pdm[j]/atr[j]:0;minus[j]=atr[j]>0?100*mdm[j]/atr[j]:0;dx[j]=plus[j]+minus[j]>0?100*Math.abs(plus[j]-minus[j])/(plus[j]+minus[j]):0;}adx=wilder(dx,14);g6=wilder(gain,6);l6=wilder(loss,6);g14=wilder(gain,14);l14=wilder(loss,14);rsi6=new double[n];rsi14=new double[n];for(int j=0;j<n;j++){rsi6[j]=rsiValue(g6[j],l6[j]);rsi14[j]=rsiValue(g14[j],l14[j]);}
   raw=new double[n];Arrays.fill(raw,Double.NaN);for(int j=13;j<n;j++){double hi=range(high,j-13,j,true),lo=range(low,j-13,j,false);raw[j]=hi>lo?100*(close[j]-lo)/(hi-lo):50;}k=sma(raw,3);d=sma(k,3);bb=new double[n];mid=new double[n];rvol=new double[n];ar=new double[n];Arrays.fill(bb,Double.NaN);Arrays.fill(mid,Double.NaN);Arrays.fill(rvol,Double.NaN);Arrays.fill(ar,Double.NaN);
   for(int j=19;j<n;j++){double mean=mean(close,j-19,j),sum=0;for(int h=j-19;h<=j;h++)sum+=(close[h]-mean)*(close[h]-mean);mid[j]=mean;bb[j]=mean>0?4*Math.sqrt(sum/20)/mean:Double.NaN;if(j>=20){double vm=mean(volume,j-20,j-1),am=mean(atr,j-20,j-1);rvol[j]=vm>0?volume[j]/vm:Double.NaN;ar[j]=am>0?atr[j]/am:Double.NaN;}}
  }
  private static double rsiValue(double g,double l){return l==0?(g==0?50:100):100-100/(1+g/l);}
  private static double step(double prev,double val,int n){return prev+(val-prev)*(2.0/(n+1));}
  private static double wild(double prev,double val,int n){return prev+(val-prev)/n;}
  /** Replaces the one provisional candle without allocating or replaying historical arrays. */
  void updateLast(Bar x){
   if(i<20||b.get(i).t!=x.t)throw new IllegalArgumentException("not same live candle");b.set(i,x);int j=i,pr=j-1;
   close[j]=x.c;high[j]=x.h;low[j]=x.l;volume[j]=x.v;
   double tr=Math.max(x.h-x.l,Math.max(Math.abs(x.h-close[pr]),Math.abs(x.l-close[pr]))),up=x.h-high[pr],dn=low[pr]-x.l;
   double gain=Math.max(0,x.c-close[pr]),loss=Math.max(0,close[pr]-x.c);
   e7[j]=step(e7[pr],x.c,7);e20[j]=step(e20[pr],x.c,20);e50[j]=step(e50[pr],x.c,50);e99[j]=step(e99[pr],x.c,99);
   fast[j]=step(fast[pr],x.c,12);slow[j]=step(slow[pr],x.c,26);dif[j]=fast[j]-slow[j];dea[j]=step(dea[pr],dif[j],9);hist[j]=dif[j]-dea[j];
   atr[j]=wild(atr[pr],tr,14);pdm[j]=wild(pdm[pr],up>dn&&up>0?up:0,14);mdm[j]=wild(mdm[pr],dn>up&&dn>0?dn:0,14);
   plus[j]=atr[j]>0?100*pdm[j]/atr[j]:0;minus[j]=atr[j]>0?100*mdm[j]/atr[j]:0;double dx=plus[j]+minus[j]>0?100*Math.abs(plus[j]-minus[j])/(plus[j]+minus[j]):0;adx[j]=wild(adx[pr],dx,14);
   g6[j]=wild(g6[pr],gain,6);l6[j]=wild(l6[pr],loss,6);g14[j]=wild(g14[pr],gain,14);l14[j]=wild(l14[pr],loss,14);rsi6[j]=rsiValue(g6[j],l6[j]);rsi14[j]=rsiValue(g14[j],l14[j]);
   double hi=range(high,j-13,j,true),lo=range(low,j-13,j,false);raw[j]=hi>lo?100*(close[j]-lo)/(hi-lo):50;k[j]=mean(raw,j-2,j);d[j]=mean(k,j-2,j);
   double mean=mean(close,j-19,j),sum=0;for(int h=j-19;h<=j;h++)sum+=(close[h]-mean)*(close[h]-mean);mid[j]=mean;bb[j]=mean>0?4*Math.sqrt(sum/20)/mean:Double.NaN;
   double vm=mean(volume,j-20,j-1),am=mean(atr,j-20,j-1);rvol[j]=vm>0?volume[j]/vm:Double.NaN;ar[j]=am>0?atr[j]/am:Double.NaN;
  }
  public double now(double[] x){return i<0?Double.NaN:x[i];}
  public double last(){return i<0?Double.NaN:b.get(i).c;}
  public double prevExtreme(int count,boolean high){if(i<count)return Double.NaN;double v=high?-Double.MAX_VALUE:Double.MAX_VALUE;for(int j=i-count;j<i;j++)v=high?Math.max(v,b.get(j).h):Math.min(v,b.get(j).l);return v;}
 }
 static double[] ema(double[]a,int n){double[] v=new double[a.length];if(a.length==0)return v;v[0]=a[0];double k=2.0/(n+1);for(int i=1;i<a.length;i++)v[i]=v[i-1]+k*(a[i]-v[i-1]);return v;}
 static double[] wilder(double[]a,int n){double[] v=new double[a.length];if(a.length==0)return v;v[0]=a[0];for(int i=1;i<a.length;i++)v[i]=v[i-1]+(a[i]-v[i-1])/n;return v;}
 static double[] rsi(double[]g,double[]l,int n){double[] a=wilder(g,n),b=wilder(l,n),v=new double[g.length];for(int i=0;i<v.length;i++)v[i]=b[i]==0?(a[i]==0?50:100):100-100/(1+a[i]/b[i]);return v;}
 static double[] sma(double[]a,int n){double[] v=new double[a.length];Arrays.fill(v,Double.NaN);for(int i=n-1;i<a.length;i++)v[i]=mean(a,i-n+1,i);return v;}
 static double mean(double[]a,int lo,int hi){double t=0;if(lo<0||hi>=a.length||hi<lo)return Double.NaN;for(int i=lo;i<=hi;i++){if(!finite(a[i]))return Double.NaN;t+=a[i];}return t/(hi-lo+1);}
 static double range(double[]a,int lo,int hi,boolean max){double r=max?-Double.MAX_VALUE:Double.MAX_VALUE;for(int i=lo;i<=hi;i++)r=max?Math.max(r,a[i]):Math.min(r,a[i]);return r;}
 static boolean rise(Frame f,double[]a,int n,int s){return f.i>=n&&s*(a[f.i]-a[f.i-n])>0;}
 static boolean allRise(Frame f,double[]a,int n,int s){if(f.i<n)return false;for(int i=f.i-n+1;i<=f.i;i++)if(!(s*(a[i]-a[i-1])>0))return false;return true;}
 static boolean cross(Frame f,double[]a,double[]b,int bars,int s){if(f.i<1||s*(a[f.i]-b[f.i])<=0)return false;for(int i=f.i;i>0&&i>f.i-bars;i--)if(s*(a[i]-b[i])>0&&s*(a[i-1]-b[i-1])<=0)return true;return false;}
 static boolean zeroCross(Frame f,double[]a,double level,int bars,int s){if(f.i<1||s*(a[f.i]-level)<=0)return false;for(int i=f.i;i>0&&i>f.i-bars;i--)if(s*(a[i]-level)>0&&s*(a[i-1]-level)<=0)return true;return false;}
 static boolean between(double x,double a,double b){return x>=a&&x<=b;}
 public static final class Market {
  public final String sym;public final Series[] frames=new Series[TF.length];public long lastRx,lastEvent,lastEval,lastClosedEval;public double price=Double.NaN,change=Double.NaN,oi=Double.NaN,funding=Double.NaN;public long oiTime,fundTime;public boolean supported=false; public String status="초기화";public Eval preview,confirmed,immediate;public Frame[] shown; public final Power106.Aggregator aggregator=new Power106.Aggregator();private long vwapRevision=-1,vwapDay=-1;private double vwapQ,vwapV;private boolean vwapStart;
  public Market(String s){sym=s;for(int i=0;i<TF.length;i++)frames[i]=new Series(TF[i]);}
  public Series frame(int tf){for(Series f:frames)if(f.tf==tf)return f;throw new IllegalArgumentException();}
  public boolean ready(long now){for(int i=0;i<4;i++)if(!frames[i].ready(now))return false;return supported;}
  public boolean fresh(long now,Settings s){return supported&&lastEvent>0&&now>=lastEvent&&now-lastEvent<=s.stale*1000L;}
  public double vwap(boolean progress){Series one=frames[0];Bar live=progress&&one.attached()?one.live:null;long last=live==null?one.last():live.t;if(last<0)return Double.NaN;long day=last/86400000L*86400000L;
   if(vwapRevision!=one.revision()||vwapDay!=day){vwapQ=vwapV=0;vwapStart=false;for(Bar x:one.list(false))if(x.t>=day){vwapStart|=x.t==day;vwapQ+=x.q;vwapV+=x.v;}vwapRevision=one.revision();vwapDay=day;}
   double q=vwapQ+(live==null?0:live.q),v=vwapV+(live==null?0:live.v);return (vwapStart||live!=null&&live.t==day)&&v>0?q/v:Double.NaN;
  }
 }
 public static final class Eval {
  public final int[][] value=new int[2][20];public final double[][] actual=new double[2][20]; public final int[] score=new int[2],available=new int[2];public final double[] eta={Double.NaN,Double.NaN},distance={Double.NaN,Double.NaN},gap={Double.NaN,Double.NaN},weight={0,0},support={Double.NaN,Double.NaN},resist={Double.NaN,Double.NaN};
  public final boolean[][] prep=new boolean[2][4],strategy=new boolean[2][4];public final boolean[] dCross=new boolean[2],ce=new boolean[2];public double dDif=Double.NaN,dRsi=Double.NaN,dDist=Double.NaN,dAtr=Double.NaN,dEma=Double.NaN,dRaw=Double.NaN,dDea=Double.NaN,dHist=Double.NaN;public double[] dEta={Double.NaN,Double.NaN};
  @SuppressWarnings("unchecked") public final List<Strategy103.Condition>[][] required=new List[2][4],related=new List[2][4];public final long time; public final boolean provisional;
  public Eval(long time,boolean p){this.time=time;provisional=p;for(double[] r:actual)Arrays.fill(r,Double.NaN);for(int[] r:value)Arrays.fill(r,-1);for(int x=0;x<2;x++)for(int y=0;y<4;y++){required[x][y]=new ArrayList<>();related[x][y]=new ArrayList<>();}}
  public void add(int d,int k,boolean test,double a,Settings s,boolean valid){actual[d][k]=a;value[d][k]=!s.enabled[k]?-2:!valid?-1:test?1:0;if(value[d][k]>=0){available[d]++;if(test)score[d]++;}}
 }
 public static final class Channel implements Serializable{private static final long serialVersionUID=1;public double level=Double.NaN;public long expires,seedTime;}
 public static Eval evaluate(Market m,Settings s,boolean progress,long now,Channel[] channel,boolean update){
  Frame[] f=new Frame[TF.length];for(int j=0;j<TF.length;j++)f[j]=progress&&j<4?m.frames[j].progressFrame():m.frames[j].closedFrame();if(progress)m.shown=f;Eval e=new Eval(now,progress);
  Frame a=f[0],b=f[1],c=f[2],d=f[3];if(a.i<99||b.i<99||c.i<99||d.i<99)return e;
  Strategy103.Profile ap=s.profiles[0],bp=s.profiles[1],cp=s.profiles[2],dp=s.profiles[3];Strategy103.DSeries ds=m.frame(1).dSeries(dp,progress);double vwap=m.vwap(progress);boolean oiReady=finite(m.oi)&&now>=m.oiTime&&now-m.oiTime<=12*MIN;
  for(int ix=0;ix<2;ix++){int z=ix==0?1:-1;double p=a.last(),atr=c.now(c.atr),atr3=b.now(b.atr),h=b.now(b.hist),signed=z*h,vel=b.i>=2?z*(h-b.hist[b.i-2])/2:Double.NaN;
   e.distance[ix]=atr>0?z*(p-c.now(c.e20))/atr:Double.NaN;e.gap[ix]=atr3>0?Math.abs(h)/atr3:Double.NaN;double eta=signed<0&&vel>0?-signed/vel*3:Double.NaN;e.eta[ix]=allRise(b,b.hist,2,z)&&finite(e.gap[ix])&&e.gap[ix]<=s.gap?eta:Double.NaN;
   boolean tend=z*(d.now(d.e20)-d.now(d.e99))>0; if(s.trendFilter&&(!tend||!rise(c,c.e20,3,z)))e.eta[ix]=Double.NaN;
   double de=d.now(d.atr),cSlope=atr>0?(c.now(c.e20)-c.e20[c.i-3])/atr:Double.NaN;
   e.add(ix,0,tend,d.now(d.e20)-d.now(d.e99),s,true);
   e.add(ix,1,rise(d,d.e99,4,z),de>0?(d.now(d.e99)-d.e99[d.i-4])/de:Double.NaN,s,de>0);
   e.add(ix,2,z*(c.now(c.e7)-c.now(c.e20))>0&&z*(c.now(c.e20)-c.now(c.e50))>0,c.now(c.e7)-c.now(c.e50),s,true);
   e.add(ix,3,z*cSlope>0,cSlope,s,finite(cSlope));e.add(ix,4,z*c.now(c.hist)>0,c.now(c.hist),s,true);
   e.add(ix,5,cross(b,b.dif,b.dea,(int)s.threshold[5],z),h,s,true);e.add(ix,6,cross(a,a.dif,a.dea,(int)s.threshold[6],z),a.now(a.hist),s,true);
   e.add(ix,7,allRise(b,b.hist,(int)s.threshold[7],z),h-b.hist[b.i-1],s,true);e.add(ix,8,z*c.now(c.dif)>0,c.now(c.dif),s,true);
   double r=c.now(c.rsi14);e.add(ix,9,z==1?between(r,s.threshold[9],70):between(r,30,100-s.threshold[9]),r,s,true);
   e.add(ix,10,zeroCross(a,a.rsi6,s.threshold[10],3,z),a.now(a.rsi6),s,true);
   e.add(ix,11,c.now(c.adx)>=s.threshold[11],c.now(c.adx),s,true);
   e.add(ix,12,z*(c.now(c.plus)-c.now(c.minus))>0,c.now(c.plus)-c.now(c.minus),s,true);
   e.add(ix,13,cross(b,b.k,b.d,(int)s.threshold[13],z),b.now(b.k)-b.now(b.d),s,finite(b.now(b.k))&&finite(b.now(b.d)));
   e.add(ix,14,c.now(c.rvol)>=s.threshold[14],c.now(c.rvol),s,finite(c.now(c.rvol)));
   e.add(ix,15,c.now(c.ar)>=s.threshold[15],c.now(c.ar),s,finite(c.now(c.ar)));
   e.add(ix,16,z*(p-vwap)>0,finite(vwap)?100*(p/vwap-1):Double.NaN,s,finite(vwap));
   double ch=b.prevExtreme((int)s.threshold[17],z>0);
   e.add(ix,17,z*(b.last()-ch)>0,b.last()-ch,s,finite(ch));
   e.add(ix,18,c.i>0&&c.now(c.bb)>c.bb[c.i-1]&&z*(c.last()-c.now(c.mid))>0&&z*(c.last()-c.b.get(c.i-1).c)>0,c.now(c.bb),s,finite(c.now(c.bb)));
   e.add(ix,19,m.oi>=s.threshold[19]&&z*(c.last()-c.b.get(c.i-1).c)>0,m.oi,s,oiReady);
   double high=b.prevExtreme(ap.channel,true),low=b.prevExtreme(ap.channel,false);e.support[ix]=low;e.resist[ix]=high;
   double level=z>0?high:low;double touch=z*(level-b.last()),arv=Strategy103.rvol(b,ap.volume);boolean aTouch=atr3>0&&touch>=0&&touch<=ap.approach*atr3,aMomentum=rise(b,b.hist,ap.histBars,z),aVolume=arv>=ap.rvol;
   boolean aPrep=tend&&aTouch&&aMomentum&&aVolume;e.prep[ix][0]=aPrep;
   Channel l=channel[ix];if(update&&ap.on&&aPrep&&b.b.get(b.i).t!=l.seedTime){l.level=level;l.seedTime=b.b.get(b.i).t;l.expires=now+ap.channelValid*MIN;}e.strategy[ix][0]=tend&&finite(l.level)&&now<=l.expires&&z*(p-l.level)>0;
   Strategy103.req(e,ix,0,"15m EMA20−99","방향 일치",d.now(d.e20)-d.now(d.e99),tend);
   Strategy103.req(e,ix,0,"3m 채널 접근 ATR","0 ~ "+ap.approach,atr3>0?touch/atr3:Double.NaN,aTouch);
   Strategy103.req(e,ix,0,"3m MACD 막대 변화",ap.histBars+"봉 방향 개선",b.i>=ap.histBars?h-b.hist[b.i-ap.histBars]:Double.NaN,aMomentum);
   Strategy103.req(e,ix,0,"3m RVOL","≥ "+ap.rvol,arv,aVolume);
   Strategy103.rel(e,ix,0,"1m 채널 돌파 / 보존 기준","방향 돌파 · "+ap.channelValid+"분",finite(l.level)?z*(p-l.level):Double.NaN,e.strategy[ix][0]);
   e.related[ix][0].addAll(e.required[ix][0]);Strategy103.common(e,ix,0,11,"ADX ≥ "+s.threshold[11]);Strategy103.common(e,ix,0,12,"DI 우세");
   Bar cb=c.b.get(c.i);boolean slope=rise(c,c.e20,bp.slopeBars,z),ema50=z*(c.last()-c.now(c.e50))>0,band=atr>0&&cb.l<=c.now(c.e20)+bp.approach*atr&&cb.h>=c.now(c.e20)-bp.approach*atr;
   boolean pull=tend&&slope&&ema50&&band;
   e.prep[ix][1]=pull&&(!s.radar.bAdx||c.now(c.adx)>=25);boolean br=rise(b,b.hist,bp.histBars,z),ar=rise(a,a.hist,bp.histBars,z),rec=z*(p-a.now(a.e20))>0,break1=z*(p-a.prevExtreme(bp.breakBars,z>0))>0;
   e.strategy[ix][1]=pull&&br&&ar&&rec&&break1;
   Strategy103.req(e,ix,1,"15m EMA20−99","방향 일치",d.now(d.e20)-d.now(d.e99),tend);
   Strategy103.req(e,ix,1,"5m EMA20 기울기",bp.slopeBars+"봉 방향",c.now(c.e20)-c.e20[c.i-bp.slopeBars],slope);
   Strategy103.req(e,ix,1,"5m EMA50 유지","방향 유지",z*(c.last()-c.now(c.e50)),ema50);
   Strategy103.req(e,ix,1,"5m EMA20 접촉 ATR","±"+bp.approach,atr>0?(c.last()-c.now(c.e20))/atr:Double.NaN,band);
   e.related[ix][1].addAll(e.required[ix][1]);Strategy103.rel(e,ix,1,"3m MACD 변화","방향 회복",b.now(b.hist)-b.hist[b.i-bp.histBars],br);Strategy103.rel(e,ix,1,"1m MACD 변화","방향 회복",a.now(a.hist)-a.hist[a.i-bp.histBars],ar);Strategy103.rel(e,ix,1,"1m EMA20 회복","방향",z*(p-a.now(a.e20)),rec);Strategy103.rel(e,ix,1,"1m 고저 돌파","직전 "+bp.breakBars+"봉",z*(p-a.prevExtreme(bp.breakBars,z>0)),break1);
   boolean cv=z*(c.now(c.e20)-c.now(c.e99))<=0&&atr>0&&Math.abs(c.now(c.e20)-c.now(c.e99))<=cp.converge*atr;for(int j=0;j<cp.convergeBars&&cv;j++)cv=Math.abs(c.e20[c.i-j]-c.e99[c.i-j])<Math.abs(c.e20[c.i-j-1]-c.e99[c.i-j-1]);
   boolean recent=false;for(int j=b.i;j>=b.i-cp.approachBars&&j>=cp.approachRise;j--){boolean rr=z*b.hist[j]<=0&&b.atr[j]>0&&Math.abs(b.hist[j])/b.atr[j]<=cp.macdGap;for(int x=0;x<cp.approachRise&&rr;x++)rr=z*(b.hist[j-x]-b.hist[j-x-1])>0;if(rr)recent=true;}
   boolean rp=z*(b.now(b.rsi14)-cp.rsiPivot)>0,mc=cross(b,b.dif,b.dea,cp.crossBars,z),bt=z*(p-a.prevExtreme(cp.breakBars,z>0))>0;
   boolean ce=z*(c.now(c.e20)-c.now(c.e99))<=0&&atr>0&&Math.abs(c.now(c.e20)-c.now(c.e99))/atr<=.75;
   for(int j=0;j<2&&ce;j++)ce=Math.abs(c.e20[c.i-j]-c.e99[c.i-j])<Math.abs(c.e20[c.i-j-1]-c.e99[c.i-j-1]);
   boolean ceHist=z*h<=0&&atr3>0&&Math.abs(h)/atr3<=.20&&allRise(b,b.hist,2,z);
   e.ce[ix]=ce&&ceHist;e.prep[ix][2]=cv&&recent||s.radar.ce&&e.ce[ix];e.strategy[ix][2]=cv&&recent&&rp&&mc&&bt;
   Strategy103.req(e,ix,2,"5m EMA20/99 간격 / ATR","≤ "+cp.converge+" · "+cp.convergeBars+"봉 수렴",atr>0?Math.abs(c.now(c.e20)-c.now(c.e99))/atr:Double.NaN,cv);
   Strategy103.req(e,ix,2,"3m MACD 교차 접근","최근 "+cp.approachBars+"봉 ≤ "+cp.macdGap+" ATR",e.gap[ix],recent);
   e.related[ix][2].addAll(e.required[ix][2]);Strategy103.rel(e,ix,2,"3m RSI14","방향 "+cp.rsiPivot,b.now(b.rsi14),rp);Strategy103.rel(e,ix,2,"3m MACD 교차","최근 "+cp.crossBars+"봉",h,mc);Strategy103.rel(e,ix,2,"1m 고저 돌파","직전 "+cp.breakBars+"봉",z*(p-a.prevExtreme(cp.breakBars,z>0)),bt);Strategy103.common(e,ix,2,12,"DI 우세");Strategy103.common(e,ix,2,13,"Stoch 교차");
   Strategy103.applyD(e,a,dp,ds,ix);
   int[][] group={{0,1,2,3,9,16},{5,6,7,10,13,17},{14,19},{4,8,11,12},{15,18}};int[] weights={25,25,20,15,15};for(int k=0;k<group.length;k++){int good=0,on=0;for(int j:group[k]){if(e.value[ix][j]>=0)on++;if(e.value[ix][j]==1)good++;}if(on>0)e.weight[ix]+=weights[k]*good/(double)on;}
  }return e;
 }
 public static int modelMask(Eval e,int d,Settings s){int mask=0;for(int i=0;i<MODELS.length;i++){if(!Strategy103.enabled(s,i)||!Strategy103.scoreOK(e,d,i,s))continue;int f=Strategy103.family(i);if(f<0||e.strategy[d][f])mask|=1<<i;}return mask;}
 public static String models(int mask){StringBuilder b=new StringBuilder();for(int i=0;i<MODELS.length;i++)if((mask&(1<<i))!=0){if(b.length()>0)b.append("/");b.append(MODELS[i]);}return b.toString();}
 public static final class Watch implements Serializable {
  public boolean muted108;
  private static final long serialVersionUID=1; public long start,posted,expires,lastPrep,lastConfirmAlert;public boolean near,previous;public double price;public String stage="감시";public int score,mask;public long id,bar,version,lastTime,lastDetect;public String lastStage="";public int prepScore,prepAvailable;public double prepDif=Double.NaN,prepRsi=Double.NaN,prepDistance=Double.NaN,prepAtr=Double.NaN;public String prepReason="";
  public boolean active(){return start>0;}
  public boolean prepared(long now,int minutes){return posted>0&&now-posted>=minutes*MIN;}
  public void reset(String label){start=posted=expires=bar=id=version=0;prepReason="";near=false;stage=label;}
 }
 public static boolean stale(long now,long event,int seconds){return event<=0||now<event||now-event>seconds*1000L;}
 public static double target(double entry,int dir,int lev,double roe){return entry*(1+dir*roe/(100*lev));}
 public static double pnl(double initial,double out,int dir,int lev,double margin,double fee,double slip){return dir*(out/initial-1)*margin*lev-margin*lev*(fee+slip)/100*(1+out/initial);}
 public static final class Virtual implements Serializable{
  private static final long serialVersionUID=1; public long id,signal,entryTime,exitTime,lastBar=-1;public String symbol,model,status="대기";public int dir,lev,hold;public double tp,sl,margin,fee,slip,entry,exit,net,mfe,mae,funding;public boolean fundingKnown=false;public double[] future=new double[5];public double[] early=new double[2];public int earlyMask;public int futureMask;public long created,configVersion; public boolean done(){return exitTime>0||"취소".equals(status);}
  public Virtual(long id,String sym,String model,int dir,long signal,Settings s){this.id=id;symbol=sym;this.model=model;this.dir=dir;this.signal=signal;created=signal;configVersion=s.configVersion;lev=s.lev;tp=s.tp;sl=s.sl;hold=s.hold;margin=s.margin;fee=s.fee;slip=s.slip;}
  public void open(Bar b,long now,boolean fresh){if(entryTime!=0||done())return;if(!fresh||b.t!=signal||now-b.t>90_000){if(now-signal>90_000){status="취소";}return;}entryTime=b.t;entry=b.o;status="추적";}
  public void closeBar(Bar b,boolean contiguous){if(entryTime==0||b.t<entryTime||b.t<=lastBar)return;if(!contiguous||lastBar>=0&&b.t!=lastBar+MIN){if(!done())status="취소";return;}lastBar=b.t;double fav=100*dir*((dir>0?b.h:b.l)/entry-1)*lev,adv=100*dir*((dir>0?b.l:b.h)/entry-1)*lev;mfe=Math.max(mfe,fav);mae=Math.min(mae,adv);if(early==null)early=new double[2];int[] eh={1,3};for(int i=0;i<2;i++)if(b.t+MIN>=entryTime+eh[i]*MIN&&(earlyMask&(1<<i))==0){early[i]=100*dir*(b.c/entry-1);earlyMask|=1<<i;}int[] hh={5,15,30,60,120};for(int i=0;i<5;i++)if(b.t+MIN>=entryTime+hh[i]*MIN&&(futureMask&(1<<i))==0){future[i]=100*dir*(b.c/entry-1);futureMask|=1<<i;}
   if(done())return;double stop=target(entry,dir,lev,-sl),take=target(entry,dir,lev,tp);boolean hitS=dir>0?b.l<=stop:b.h>=stop,hitT=dir>0?b.h>=take:b.l<=take;if(hitS){exit=dir>0?Math.min(stop,b.o):Math.max(stop,b.o);status="SL";}else if(hitT){exit=take;status="TP";}else if(b.t+MIN>=entryTime+hold*MIN){exit=b.c;status="시간만료";}else return;exitTime=b.t+MIN;net=pnl(entry,exit,dir,lev,margin,fee,slip)+funding;
  }
 }
}
