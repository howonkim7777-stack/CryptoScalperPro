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
  final String mode; final int lev,window; final double slope,depth,adx,tp,sl;
  final boolean slopeOn,adxOn;
  Config(String m,int v,double s,double d,int w,double a,double t,double l,boolean so,boolean ao){
   mode=m;lev=v;slope=s;depth=d;window=w;adx=a;tp=t;sl=l;slopeOn=so;adxOn=ao;
  }
  static Config preset(String m){return "B".equals(m)?new Config("B",2,.20,1.5,120,20,.06,.025,true,true):"C".equals(m)?new Config("C",2,.30,1.25,240,25,.05,.03,true,true):new Config("A",2,.25,1.5,240,20,.06,.025,true,true);}
 }
 static final class Result {
  int side;long cross,signal,bar5,bar15,expires;double ema20,ema99,slope,adx,atr,crossAtr,advance,depth;
  boolean advanceOk,depthOk,slopeOk,adxOk,recovered,active,valid;
  String reason="교차 대기";
  boolean ready(long now){return valid&&active&&signal>0&&now>=signal&&now<signal+60000&&now<=expires+59999;}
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
  double[][] v=indicators(fifteen);double[] atr=v[0],adx=v[1];int last=t.length-1;
  r.valid=true;r.bar5=five.get(five.size()-1).open;r.bar15=fifteen.get(last).open;
  r.ema20=e20[last];r.ema99=e99[last];r.atr=atr[last];r.adx=adx[last];r.slope=(e99[last]-e99[last-4])/atr[last];
  int old=0,cross=-1;
  for(int j=0;j<t.length;j++){int d=e20[j]>e99[j]?1:e20[j]<e99[j]?-1:old;if(old!=0&&d!=old&&j>=4)cross=j;old=d;}
  if(cross<0){r.reason="교차 기록 없음";return r;}
  r.side=old;r.cross=fifteen.get(cross).end;r.expires=r.cross+cfg.window*60000L;r.crossAtr=atr[cross];
  if(r.cross<start){r.reason="새 테스트/전략 이후 교차 대기";return r;}
  if(r.crossAtr<=0||!Double.isFinite(r.crossAtr)||r.cross<five.get(0).open){r.reason="교차 구간 자료 부족";return r;}
  r.active=now<=r.expires+59999;
  double peak=t[cross],maxDepth=0;int ti=cross;
  for(int j=1;j<five.size();j++){
   Bar b=five.get(j);if(b.open<r.cross)continue;if(b.end>r.expires)break;
   while(ti+1<fifteen.size()&&fifteen.get(ti+1).end<=b.end)ti++;
   double hi=r.side==1?b.h:b.l,lo=r.side==1?b.l:b.h;
   r.advance=r.side*(peak-t[cross])/r.crossAtr;
   maxDepth=Math.max(maxDepth,r.side*(peak-lo)/r.crossAtr);r.depth=maxDepth;
   double slope=(e99[ti]-e99[ti-4])/atr[ti];
   r.advanceOk=r.advance>=.5;r.depthOk=r.depth>=cfg.depth;
   r.slopeOk=!cfg.slopeOn||r.side*slope>=cfg.slope;
   r.adxOk=!cfg.adxOn||adx[ti]>=cfg.adx;
   r.recovered=r.side*(f[j]-f[j-1])>0&&r.side*(f[j]-e5[j])>=0;
   if(r.signal==0&&r.advanceOk&&r.depthOk&&r.slopeOk&&r.adxOk&&r.recovered)r.signal=b.end;
   if(r.side*(hi-peak)>0){peak=hi;maxDepth=0;}
  }
  if(!r.active)r.reason="진입 유효시간 만료";
  else if(r.signal>0)r.reason=r.ready(now)?"진입 조건 충족":"확정 신호 경과 · 추격 금지";
  else {ArrayList<String> a=new ArrayList<>();if(!r.advanceOk)a.add("0.5 ATR 이동");if(!r.depthOk)a.add("되돌림");if(!r.slopeOk)a.add("EMA99 기울기");if(!r.adxOk)a.add("ADX");if(!r.recovered)a.add("5분봉 방향 회복");r.reason=String.join(" · ",a);if(r.reason.isEmpty())r.reason="확정봉 대기";}
  return r;
 }
 static double roe(int side,double entry,double mark,int lev){return side*(mark-entry)/entry*lev;}
 static int touched(int side,double entry,int lev,double tp,double sl,double high,double low){double bad=roe(side,entry,side==1?low:high,lev),good=roe(side,entry,side==1?high:low,lev);return bad<=-sl+1e-12?-1:good>=tp-1e-12?1:0;}
}
