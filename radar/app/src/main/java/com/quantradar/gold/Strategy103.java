package com.quantradar.gold;
import java.io.Serializable;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;

/** Versioned strategy settings and D research math, independent of Android. */
public final class Strategy103 {
 public static final String[] TITLES={"추세돌파형","추세눌림목형","초기추세전환형","MACD 과도이격 회복형"};
 public static final String[] HELP={
  "기본 기준값 · 고정 참고용\n① 15분 EMA20/99 추세 확인\n② 3분 직전 20봉 채널 0.3 ATR 접근, MACD 개선, 거래량 1.5배\n③ 1분 확정종가 채널 돌파",
  "기본 기준값 · 고정 참고용\n① 15분 EMA20/99 및 5분 EMA20 3봉 기울기\n② 5분 EMA20 현재가 0.10 ATR 근접, 선행 0.75 ATR 조정, EMA50 유지\n③ 준비 1회, 3·1분 MACD 회복/돌파는 참고",
  "기본 기준값 · 고정 참고용\n① 5분 EMA20/99 0.5 ATR 이내, 3봉 연속 수렴\n② 3분 MACD 0.10 ATR 접근, RSI14 50선 방향\n③ 3분 MACD 교차 및 1분 직전 고저 돌파",
  "기본 기준값 · 고정 참고용\n① 3분 DIF/ATR ≤−0.7 LONG / ≥+0.7 SHORT\n② 같은 실시간 3분 RSI6 ≤20 / ≥75, EMA99 방향 이격 ≥5 ATR\n③ D 3m: 동시 충족 예상 약 5분 전 1회, MACD 회복 교차 없음\n기존 D1/D2 회복 연구 기록 보존"};
 public static final int[] INDEPENDENT={6,7,8,12}, STRONG={9,10,11,13};
 public static int family(int model){for(int f=0;f<4;f++)if(INDEPENDENT[f]==model||STRONG[f]==model)return f;return -1;}
 public static final class Profile implements Serializable{
  private static final long serialVersionUID=1;
  public boolean on=true,prepare=true,near=true,confirm=true;
  public int channel=20,volume=20,channelValid=10,slopeBars=3,histBars=1,breakBars=1,convergeBars=3,approachBars=3,approachRise=2,crossBars=3,valid=20,strong=12;
  public int fast=12,slow=26,signal=9,atr=14,ema=99,rsiPeriod=6;
  public double approach=.3,rvol=1.5,converge=.5,macdGap=.10,rsiPivot=50,difAtr=.7,priceAtr=5,rsiLow=20,rsiHigh=75,nearGap=.20;
  public Profile(int f){if(f==3){prepare=false;near=false;confirm=false;}}
 }
 public static void normalize(Settings s){
  if(s.q==null||s.q.length!=6)s.q=Q.clone();
  for(int i=0;i<6;i++)if(s.q[i]<1||s.q[i]>20)s.q[i]=Q[i];
  if(s.models==null)s.models=new boolean[0];
  if(s.models.length<MODELS.length){int len=s.models.length;s.models=Arrays.copyOf(s.models,MODELS.length);for(int i=len;i<12;i++)s.models[i]=true;s.models[12]=true;s.models[13]=false;}
  if(s.modelAlerts==null||s.modelAlerts.length!=MODELS.length){boolean[] old=s.modelAlerts;s.modelAlerts=new boolean[MODELS.length];Arrays.fill(s.modelAlerts,true);s.modelAlerts[12]=s.modelAlerts[13]=false;if(old!=null)System.arraycopy(old,0,s.modelAlerts,0,Math.min(old.length,s.modelAlerts.length));}
  if(s.profiles==null||s.profiles.length!=4){s.profiles=new Profile[4];for(int i=0;i<4;i++)s.profiles[i]=new Profile(i);for(int i=0;i<3;i++)s.profiles[i].valid=s.valid;s.profiles[0].approach=s.nearAtr;s.profiles[1].approach=s.nearAtr;s.profiles[2].converge=s.converge;s.profiles[0].rvol=s.threshold[14];}
  if(s.configVersion==0)s.configVersion=1030001;
 }
 public static boolean enabled(Settings s,int model){if(!s.models[model])return false;int f=family(model);return f<0?s.score:s.strategies&&s.profiles[f].on;}
 public static int limit(Settings s,int model){if(model<6)return s.q[model];int f=family(model);return f>=0&&STRONG[f]==model?s.profiles[f].strong:0;}
 public static boolean scoreOK(Eval e,int d,int m,Settings s){int n=limit(s,m);return e.available[d]>=n&&e.score[d]>=n;}
 public static class Condition {
  public final String name,criterion; public final double value; public final int state;
  Condition(String n,String c,double v,boolean ok){name=n;criterion=c;value=v;state=finite(v)?(ok?1:0):-1;}
 }
 public static void req(Eval e,int d,int f,String name,String criterion,double value,boolean ok){e.required[d][f].add(new Condition(name,criterion,value,ok));}
 public static void rel(Eval e,int d,int f,String name,String criterion,double value,boolean ok){e.related[d][f].add(new Condition(name,criterion,value,ok));}
 public static void common(Eval e,int d,int f,int k,String c){Condition item=new Condition(NAMES[k],c,e.actual[d][k],e.value[d][k]==1);if(e.value[d][k]<0)item=new Condition(NAMES[k],c,Double.NaN,false);e.related[d][f].add(item);}
 public static int good(List<Condition> list){int n=0;for(Condition c:list)if(c.state==1)n++;return n;}
 public static int available(List<Condition> list){int n=0;for(Condition c:list)if(c.state>=0)n++;return n;}
 public static double rvol(Frame f,int n){if(f.i<n)return Double.NaN;double sum=0;for(int j=f.i-n;j<f.i;j++)sum+=f.b.get(j).v;return sum>0?f.b.get(f.i).v/(sum/n):Double.NaN;}
 public static String signed(int d,double n){return (d==0?"≤ −":"≥ +")+String.format(Locale.US,"%.2f",n);}
 /** SMA-seeded EMA/Wilder exactly as the archived 3-day research. */
 static double[] seed(double[] x,int period,boolean wilder){double[] a=new double[x.length];if(x.length<period){Arrays.fill(a,Double.NaN);return a;}double m=0;for(int i=0;i<period;i++)m+=x[i];m/=period;Arrays.fill(a,0,period,m);double k=wilder?1.0/period:2.0/(period+1);for(int i=period;i<x.length;i++)a[i]=wilder?(a[i-1]*(period-1)+x[i])/period:a[i-1]+k*(x[i]-a[i-1]);return a;}
 public static final class DSeries{
  public final double[] dif,dea,atr,rsi,ema,hist,difAtr,distance;private final double[] fast,slow,gain,loss;
  public final List<Bar> bars;public final int n;
  public DSeries(List<Bar> b,Profile p){bars=b;n=b.size();double[] c=new double[n],tr=new double[n],g=new double[n],l=new double[n];for(int i=0;i<n;i++){Bar a=b.get(i);c[i]=a.c;tr[i]=i==0?a.h-a.l:Math.max(a.h-a.l,Math.max(Math.abs(a.h-c[i-1]),Math.abs(a.l-c[i-1])));if(i>0){g[i]=Math.max(0,c[i]-c[i-1]);l[i]=Math.max(0,c[i-1]-c[i]);}}
   fast=seed(c,p.fast,false);slow=seed(c,p.slow,false);dif=new double[n];for(int i=0;i<n;i++)dif[i]=fast[i]-slow[i];dea=seed(dif,p.signal,false);atr=seed(tr,p.atr,true);ema=seed(c,p.ema,false);gain=seed(g,p.rsiPeriod,true);loss=seed(l,p.rsiPeriod,true);rsi=new double[n];hist=new double[n];difAtr=new double[n];distance=new double[n];for(int i=0;i<n;i++){rsi[i]=loss[i]>0?100-100/(1+gain[i]/loss[i]):gain[i]>0?100:50;hist[i]=dif[i]-dea[i];difAtr[i]=atr[i]>0?dif[i]/atr[i]:Double.NaN;distance[i]=atr[i]>0?(c[i]-ema[i])/atr[i]:Double.NaN;}
  }
  void updateLast(Bar a,Profile p){int i=n-1,j=i-1;if(j<0||bars.get(i).t!=a.t)throw new IllegalArgumentException("live D");double prev=bars.get(j).c;bars.set(i,a);
   double tr=Math.max(a.h-a.l,Math.max(Math.abs(a.h-prev),Math.abs(a.l-prev))),g=Math.max(0,a.c-prev),l=Math.max(0,prev-a.c);
   fast[i]=fast[j]+2.0/(p.fast+1)*(a.c-fast[j]);slow[i]=slow[j]+2.0/(p.slow+1)*(a.c-slow[j]);dif[i]=fast[i]-slow[i];dea[i]=dea[j]+2.0/(p.signal+1)*(dif[i]-dea[j]);
   atr[i]=(atr[j]*(p.atr-1)+tr)/p.atr;ema[i]=ema[j]+2.0/(p.ema+1)*(a.c-ema[j]);gain[i]=(gain[j]*(p.rsiPeriod-1)+g)/p.rsiPeriod;loss[i]=(loss[j]*(p.rsiPeriod-1)+l)/p.rsiPeriod;
   rsi[i]=loss[i]>0?100-100/(1+gain[i]/loss[i]):gain[i]>0?100:50;hist[i]=dif[i]-dea[i];difAtr[i]=atr[i]>0?dif[i]/atr[i]:Double.NaN;distance[i]=atr[i]>0?(a.c-ema[i])/atr[i]:Double.NaN;
  }
  public boolean ready(int i,Profile p){return i>=Math.max(99,Math.max(p.ema,Math.max(p.slow+p.signal,p.atr))*2)&&i<n&&finite(difAtr[i])&&finite(distance[i])&&finite(rsi[i]);}
  public boolean setup(int i,int d,Profile p){return ready(i,p)&&matches(d,difAtr[i],rsi[i],distance[i],p);}
  public boolean cross(int i,int d){return i>0&&finite(hist[i])&&finite(hist[i-1])&&(d==0?hist[i]>0&&hist[i-1]<=0:hist[i]<0&&hist[i-1]>=0);}
  public double eta(int i,int d,Profile p){int z=d==0?1:-1;if(i<p.approachRise||atr[i]<=0||z*hist[i]>=0||Math.abs(hist[i])/atr[i]>p.nearGap)return Double.NaN;for(int j=i-p.approachRise+1;j<=i;j++)if(!(z*(hist[j]-hist[j-1])>0))return Double.NaN;double v=z*(hist[i]-hist[i-p.approachRise])/p.approachRise;return v>0?-z*hist[i]/v:Double.NaN;}
 }
 public static boolean matches(int d,double dif,double rsi,double distance,Profile p){return finite(dif)&&finite(rsi)&&finite(distance)&&(d==0?dif<=-p.difAtr&&rsi<=p.rsiLow&&distance<=-p.priceAtr:dif>=p.difAtr&&rsi>=p.rsiHigh&&distance>=p.priceAtr);}
 public static boolean dConfirm(Watch w,long boundary,boolean cross){return w.active()&&w.bar>0&&boundary>w.bar&&boundary<=w.expires&&cross;}
 public static void applyD(Eval e,Frame f,Profile p,DSeries ds,int d){
  int i=ds.n-1;if(!ds.ready(i,p))return;double dif=ds.difAtr[i],rsi=ds.rsi[i],dist=ds.distance[i],gap=Math.abs(ds.hist[i])/ds.atr[i],eta=ds.eta(i,d,p);int z=d==0?1:-1;
  e.dDif=dif;e.dRsi=rsi;e.dDist=dist;e.dAtr=ds.atr[i];e.dEma=ds.ema[i];e.dRaw=ds.dif[i];e.dDea=ds.dea[i];e.dHist=ds.hist[i];e.dEta[d]=eta;e.prep[d][3]=ds.setup(i,d,p);e.dCross[d]=ds.cross(i,d);
  req(e,d,3,"1m DIF / ATR",signed(d,p.difAtr),dif,d==0?dif<=-p.difAtr:dif>=p.difAtr);
  req(e,d,3,"1m RSI"+p.rsiPeriod,d==0?"≤ "+p.rsiLow:"≥ "+p.rsiHigh,rsi,d==0?rsi<=p.rsiLow:rsi>=p.rsiHigh);
  req(e,d,3,"1m 가격 / EMA"+p.ema+" 이격 ATR",signed(d,p.priceAtr),dist,d==0?dist<=-p.priceAtr:dist>=p.priceAtr);
  e.related[d][3].addAll(e.required[d][3]);
  rel(e,d,3,"1m |Hist| / ATR","≤ "+p.nearGap,gap,gap<=p.nearGap);
  rel(e,d,3,"MACD 교차 ETA","수렴 · ≤5분",eta,eta<=5);
  double kt=f.now(f.k)-f.now(f.d);rel(e,d,3,"1m Stoch K−D","최근 "+p.crossBars+"봉 방향 교차",kt,cross(f,f.k,f.d,p.crossBars,z));
 }
}
