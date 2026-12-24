package com.scalper.pro;

import java.util.*;
/** Pure strategy math. Closed candles only; same ordering as the research grid. */
final class Ema2099 {
 static final long M5=300000L,M15=900000L;
 static final class Bar {
  final long open,end;final double h,l,c;
  Bar(long o,long e,double hi,double lo,double cl){open=o;end=e;h=hi;l=lo;c=cl;}
 }
 static final class Config {
  final String mode; final int lev,window; final double slope,weak,approach,depth,adx,tp,sl;
  final boolean slopeOn,adxOn,weakOn,approachOn,strictRecovery,coreOnly,riskA;
  Config(String m,int v,double s,double weak,double approach,double d,int w,double a,double t,double l,boolean so,boolean ao){
   this(m,v,s,weak,approach,d,w,a,t,l,so,ao,true,true,false,false,false);
  }
  Config(String m,int v,double s,double weak,double approach,double d,int w,double a,double t,double l,boolean so,boolean ao,boolean wo,boolean apo,boolean strict,boolean core,boolean ra){
   weakOn=wo;approachOn=apo;strictRecovery=strict;coreOnly=core;riskA=ra;
   mode=m;lev=v;slope=s;this.weak=weak;this.approach=approach;depth=d;window=w;adx=a;tp=t;sl=l;slopeOn=so;adxOn=ao;
  }
  static Config preset(String m){return "R1".equals(m)?new Config("R1",2,.30,.05,.25,1.25,240,25,.05,.03,true,true,false,false,true,true,true):"B".equals(m)?new Config("B",2,.15,.05,.25,1.5,120,20,.06,.025,true,true):"C".equals(m)?new Config("C",2,.15,.05,.25,1.25,240,25,.05,.03,true,true):new Config("A",2,.15,.05,.25,1.5,240,20,.06,.025,true,true);}
 }
 static final class Result {
  int side;long cross,signal,bar5,bar15,expires;double ema20,ema99,slope,prevSlope,adx,atr,crossAtr,advance,depth,approachDistance=Double.NaN,crossSlope=Double.NaN,crossPrevSlope=Double.NaN,maxSlope=Double.NaN; long firstAdvance,firstDepth,firstApproach,firstSlope,firstAdx,firstRecovery,firstSignal; final List<double[]> slopeHistory=new ArrayList<>();
  boolean advanceOk,depthOk,atrDepthOk,approachOk,slopeOk,adxOk,recovered,recoveryDirection,recoveryEma,active,valid; int slopeType;
  String reason="교차 대기";
  boolean ready(long now){return valid&&active&&signal>0&&now>=signal&&now<=expires&&now<bar5+2*M5&&now<bar15+2*M15;}
 }
 static double[] ema(double[] x,int n){
  double[] t=new double[x.length];if(x.length==0)return t;
  t[0]=x[0];double a=2.0/(1+n);
  for(int i=1;i<t.length;i++)t[i]=t[i-1]+a*(x[i]-t[i-1]);return t;
 }
 static double[] wild(double[] x){
  double[] y=new double[x.length];Arrays.fill(y,Double.NaN);double prev=Double.NaN;int n=0;
  for(int i=0;i<x.length;i++)if(Double.isFinite(x[i])){
   prev=Double.isFinite(prev)?prev+(x[i]-prev)/14.0:x[i];if(++n>=14)y[i]=prev;
  }return y;
 }
 static double[] close(List<Bar> x){double[] a=new double[x.size()];for(int i=0;i<a.length;i++)a[i]=x.get(i).c;return a;}
 static double[][] indicators(List<Bar> b){
  int n=b.size();double[] tr=new double[n],p=new double[n],m=new double[n];for(int i=0;i<n;i++){
   Bar x=b.get(i),prev=b.get(Math.max(0,i-1));tr[i]=Math.max(x.h-x.l,Math.max(Math.abs(x.h-prev.c),Math.abs(x.l-prev.c)));
   double u=x.h-prev.h,d=prev.l-x.l;p[i]=u>d&&u>0?u:0;m[i]=d>u&&d>0?d:0;
  }
  double[] a=wild(tr),pp=wild(p),mm=wild(m),dx=new double[n];Arrays.fill(dx,Double.NaN);
  for(int i=0;i<n;i++)if(Double.isFinite(a[i])&&a[i]>0){
   double plus=100*pp[i]/a[i],minus=100*mm[i]/a[i];dx[i]=100*Math.abs(plus-minus)/Math.max(1e-15,plus+minus);
  }return new double[][]{a,wild(dx)};
 }
 static boolean contiguous(List<Bar> x,long step,long now){
  if(x.size()<300)return false;long last=-1;
  for(Bar b:x){if(b.end!=b.open+step||b.end>now||b.open%step!=0||(last>=0&&b.open!=last+step)||!Double.isFinite(b.c)||!Double.isFinite(b.h)||!Double.isFinite(b.l)||b.l<=0||b.h<b.c||b.l>b.c)return false;last=b.open;}
  return now-x.get(x.size()-1).end<step;
 }
 static Result evaluate(List<Bar> five,List<Bar> fifteen,Config cfg,long now,long start){
  Result r=new Result();
  if(!contiguous(five,M5,now)||!contiguous(fifteen,M15,now)){r.reason="확정봉 누락/최신성";return r;}
  double[] t=close(fifteen),f=close(five),e20=ema(t,20),e99=ema(t,99),e5=ema(f,20);
  double[][] v=indicators(fifteen);double[] atr=v[0],adx=v[1],atr5=indicators(five)[0];int last=t.length-1;
  r.valid=true;r.bar5=five.get(five.size()-1).open;r.bar15=fifteen.get(last).open;
  r.ema20=e20[last];r.ema99=e99[last];r.atr=atr[last];r.adx=adx[last];r.slope=slope(e99,atr,last);r.prevSlope=slope(e99,atr,last-1);
  int old=0,cross=-1;
  for(int j=0;j<t.length;j++){int d=e20[j]>e99[j]?1:e20[j]<e99[j]?-1:old;if(old!=0&&d!=old&&j>=4)cross=j;old=d;}
  if(cross<0){r.reason="교차 기록 없음";return r;}
  r.side=old;r.cross=fifteen.get(cross).end;r.expires=r.cross+cfg.window*60000L;r.crossAtr=atr[cross];
  if(r.cross<start){r.reason="새 테스트/전략 이후 교차 대기";return r;}
  if(r.crossAtr<=0||!Double.isFinite(r.crossAtr)||r.cross<five.get(0).open){r.reason="교차 구간 자료 부족";return r;}
  r.active=now<=r.expires;
  r.crossSlope=slope(e99,atr,cross);r.crossPrevSlope=slope(e99,atr,cross-1);
  for(int i=cross;i<t.length&&fifteen.get(i).end<=r.expires;i++){
   double k=slope(e99,atr,i);if(!Double.isFinite(k))continue;
   r.slopeHistory.add(new double[]{fifteen.get(i).end,k});
   if(!Double.isFinite(r.maxSlope)||r.side*k>r.side*r.maxSlope)r.maxSlope=k;
  }
  double peak=t[cross],maxDepth=0;boolean approached=false;int ti=cross;
  for(int j=1;j<five.size();j++){
   Bar b=five.get(j);if(b.open<r.cross)continue;if(b.end>r.expires)break;
   while(ti+1<fifteen.size()&&fifteen.get(ti+1).end<=b.end)ti++;
   double hi=r.side==1?b.h:b.l,lo=r.side==1?b.l:b.h;
   r.advance=r.side*(peak-t[cross])/r.crossAtr;
   r.advanceOk=r.advance>=.5;
   if(r.advanceOk&&r.firstAdvance==0)r.firstAdvance=b.end;
   if(r.advanceOk){
    maxDepth=Math.max(maxDepth,r.side*(peak-lo)/r.crossAtr);
    r.approachDistance=Double.isFinite(atr5[j])&&atr5[j]>0?Math.max(0,Math.max(b.l-e5[j],e5[j]-b.h))/atr5[j]:Double.NaN;
    approached|=Double.isFinite(r.approachDistance)&&r.approachDistance<=cfg.approach;
   }
   r.depth=maxDepth;r.atrDepthOk=r.advanceOk&&r.depth>=cfg.depth;r.approachOk=r.advanceOk&&approached;r.depthOk=pullbackPass(cfg,r.atrDepthOk,r.approachOk);
   r.slopeType=slopeType(r.side,slope(e99,atr,ti),slope(e99,atr,ti-1),cfg.slope,cfg.weak,cfg.weakOn);
   r.slopeOk=!cfg.slopeOn||r.slopeType>0;
   r.adxOk=!cfg.adxOn||adx[ti]>=cfg.adx;
   r.recoveryDirection=r.side*(f[j]-f[j-1])>0;r.recoveryEma=r.side*(f[j]-e5[j])>0;r.recovered=recoveryPass(cfg,r.recoveryDirection,r.recoveryEma);
   if(r.atrDepthOk&&r.firstDepth==0)r.firstDepth=b.end;
   if(r.approachOk&&r.firstApproach==0)r.firstApproach=b.end;
   if(r.slopeType>0&&r.firstSlope==0)r.firstSlope=b.end;
   if(adx[ti]>=cfg.adx&&r.firstAdx==0)r.firstAdx=b.end;
   if(r.recovered&&r.firstRecovery==0)r.firstRecovery=b.end;
   boolean pass=r.advanceOk&&r.depthOk&&r.slopeOk&&r.adxOk&&r.recovered;
   if(pass&&r.firstSignal==0)r.firstSignal=b.end;
   r.signal=pass?b.end:0; // latest candle only; no first-signal 60s latch
   if(r.side*(hi-peak)>0){peak=hi;maxDepth=0;approached=false;}
  }
  // The numerical values and filter checks must describe the same latest 15m bar.
  r.slopeType=slopeType(r.side,r.slope,r.prevSlope,cfg.slope,cfg.weak,cfg.weakOn);
  r.slopeOk=!cfg.slopeOn||r.slopeType>0;r.adxOk=!cfg.adxOn||r.adx>=cfg.adx;
  if(!r.slopeOk||!r.adxOk||!r.active||r.signal!=r.bar5+M5)r.signal=0;
  if(!r.active)r.reason="진입 유효시간 만료";
  else if(r.ready(now))r.reason="진입 조건 충족";
  else {ArrayList<String> a=new ArrayList<>();if(!r.advanceOk)a.add("0.5 ATR 이동");if(!r.depthOk)a.add(cfg.approachOn?"ATR/EMA20 되돌림":"ATR 되돌림");if(!r.slopeOk)a.add("EMA99 기울기");if(!r.adxOk)a.add("ADX");if(!r.recovered)a.add(cfg.strictRecovery?"5분봉 방향·EMA20 회복":"5분봉 방향 회복");r.reason=String.join(" · ",a);if(r.reason.isEmpty())r.reason="확정봉 대기";}
  return r;
 }
 static double slope(double[] e,double[] atr,int i){return i>=4&&atr[i]>0?(e[i]-e[i-4])/atr[i]:Double.NaN;}
 static int slopeType(int side,double cur,double prev,double strong,double weak){if(side==0||!Double.isFinite(cur))return 0;return (side*cur>=strong?1:0)|(side*cur>=weak&&side*cur>side*prev?2:0);}
 static boolean pullbackPass(Config c,boolean atr,boolean approach){return atr||(c.approachOn&&approach);}
 static boolean recoveryPass(Config c,boolean direction,boolean ema){return direction&&(!c.strictRecovery||ema);}
 static int slopeType(int side,double cur,double prev,double strong,double weak,boolean b){return slopeType(side,cur,prev,strong,weak)&(b?3:1);}
 static boolean autoSymbol(Config c,String name){return !c.coreOnly||Arrays.asList("BTCUSDT","ETHUSDT","XRPUSDT","SOLUSDT","BNBUSDT","TRXUSDT").contains(name);}
 static double provisional(double base,double close,int n){return base+(close-base)*2.0/(n+1);}
 static boolean opposite(int side,double old,double cur){return Double.isFinite(old)&&Double.isFinite(cur)&&side*old>=0&&side*cur<0;}
 static double roe(int side,double entry,double mark,int lev){return side*(mark-entry)/entry*lev;}
 static int touched(int side,double entry,int lev,double tp,double sl,double high,double low){double bad=roe(side,entry,side==1?low:high,lev),good=roe(side,entry,side==1?high:low,lev);return bad<=-sl+1e-12?-1:good>=tp-1e-12?1:0;}
}
