package com.scalper.pro;
import java.util.*;
/** Pure confirmed-candle rules ported from research_multitf/frame, make_signals and LOCAL_A20_PREP_V1. */
final class L2Signal {
 static final long M=60000,H=60*M,Q=15*M,F=4*H;
 static final int FLAT=0,J1=1,K1=2;
 static final class Frame {
  final long step;final long[] time;final double[] o,h,l,c,atr,adx,e20,e50,gap,medianAtr,hi20,lo20,hi10,lo10,hi3,lo3;
  final int[] di,trend,price;final boolean[] prep,ed;
  Frame(long step,long[] time,double[] o,double[] h,double[] l,double[] c){
   this.step=step;this.time=time;this.o=o;this.h=h;this.l=l;this.c=c;int n=c.length;
   if(n<100)throw new IllegalArgumentException("확정봉 부족");
   double[] tr=new double[n],p=new double[n],m=new double[n];
   for(int i=0;i<n;i++){if(!Double.isFinite(c[i])||c[i]<=0||!Double.isFinite(h[i])||!Double.isFinite(l[i])||!Double.isFinite(o[i])||l[i]<=0||l[i]>Math.min(o[i],c[i])||h[i]<Math.max(o[i],c[i])||(i>0&&time[i]-time[i-1]!=step))throw new IllegalArgumentException("확정봉 불연속/가격 오류");if(i>0){tr[i]=Math.max(h[i]-l[i],Math.max(Math.abs(h[i]-c[i-1]),Math.abs(l[i]-c[i-1])));double up=h[i]-h[i-1],dn=l[i-1]-l[i];p[i]=up>dn&&up>0?up:0;m[i]=dn>up&&dn>0?dn:0;}}
   atr=wilder(tr);double[] plus=wilder(p),minus=wilder(m),dx=new double[n];di=new int[n];trend=new int[n];price=new int[n];adx=new double[n];Arrays.fill(adx,Double.NaN);
   for(int i=0;i<n;i++){di[i]=sgn(plus[i]-minus[i]);dx[i]=plus[i]+minus[i]>0?100*Math.abs(plus[i]-minus[i])/(plus[i]+minus[i]):0;}
   double sum=0;for(int i=14;i<=27;i++)sum+=dx[i];adx[27]=sum/14;for(int i=28;i<n;i++)adx[i]=(adx[i-1]*13+dx[i])/14;
   e20=ema(c,20);e50=ema(c,50);gap=new double[n];medianAtr=new double[n];hi20=new double[n];lo20=new double[n];hi10=new double[n];lo10=new double[n];hi3=new double[n];lo3=new double[n];prep=new boolean[n];ed=new boolean[n];
   for(int i=0;i<n;i++){trend[i]=sgn(e20[i]-e50[i]);price[i]=sgn(c[i]-e20[i]);gap[i]=Math.abs(e20[i]-e50[i])/atr[i];medianAtr[i]=median(atr,i-48,i);hi20[i]=ext(h,i,20,true);lo20[i]=ext(l,i,20,false);hi10[i]=ext(h,i,10,true);lo10[i]=ext(l,i,10,false);hi3[i]=ext(h,i,3,true);lo3[i]=ext(l,i,3,false);
    prep[i]=atr[i]<=.8*medianAtr[i]&&adx[i]<=25&&breakDir(c[i],hi20[i],lo20[i])==0;
    if(i>1)ed[i]=adx[i-1]<=25&&adx[i]>=adx[i-1]+.5&&gap[i-1]<=.7*median(gap,i-49,i-1)&&gap[i]>=1.1*gap[i-1]&&di[i]!=0&&trend[i]==di[i]&&price[i]==di[i]&&di[i]*(e20[i]-e20[i-1])>0;
   }
  }
  long end(int i){return time[i]+step;}
  int at(long end){int lo=0,hi=time.length-1,ans=-1;while(lo<=hi){int m=(lo+hi)/2;if(end(m)<=end){ans=m;lo=m+1;}else hi=m-1;}return ans;}
  boolean aligned(int i,int d){return d!=0&&trend[i]==d&&price[i]==d&&di[i]==d;}
  int strong(int i){return i>=0&&aligned(i,di[i])&&adx[i]>=20&&atr[i]>=medianAtr[i]?di[i]:0;}
  long prepared(int i){for(int j=i;j>=Math.max(0,i-2);j--)if(prep[j])return end(j);return 0;}
 }
 static int sgn(double d){return d>0?1:d<0?-1:0;}
 static int breakDir(double c,double upper,double lower){return c>upper?1:c<lower?-1:0;}
 static double[] ema(double[] a,int span){double[] r=new double[a.length];r[0]=a[0];double k=2.0/(span+1);for(int i=1;i<a.length;i++)r[i]=r[i-1]+k*(a[i]-r[i-1]);return r;}
 static double[] wilder(double[] x){double[] r=new double[x.length];Arrays.fill(r,Double.NaN);double s=0;for(int i=1;i<=14;i++)s+=x[i];r[14]=s/14;for(int i=15;i<x.length;i++)r[i]=(r[i-1]*13+x[i])/14;return r;}
 static double median(double[] a,int from,int until){if(from<0||until>a.length||from>=until)return Double.NaN;double[] b=Arrays.copyOfRange(a,from,until);for(double x:b)if(!Double.isFinite(x))return Double.NaN;Arrays.sort(b);return (b[(b.length-1)/2]+b[b.length/2])/2;}
 static double ext(double[] a,int i,int n,boolean max){if(i<n)return Double.NaN;double v=a[i-n];for(int k=i-n+1;k<i;k++)v=max?Math.max(v,a[k]):Math.min(v,a[k]);return v;}
 static final class Decision {
  final int state,dir,d4,d1,d15,exit;final long prep,confirm,signal,exitAt;final double atr,ratio,adx,upper,lower;
  Decision(int state,int dir,int d4,int d1,int d15,int exit,long prep,long confirm,long signal,long exitAt,double atr,double ratio,double adx,double upper,double lower){this.state=state;this.dir=dir;this.d4=d4;this.d1=d1;this.d15=d15;this.exit=exit;this.prep=prep;this.confirm=confirm;this.signal=signal;this.exitAt=exitAt;this.atr=atr;this.ratio=ratio;this.adx=adx;this.upper=upper;this.lower=lower;}
 }
 static Decision decide(Frame f,Frame h,Frame q,long t){
  int a=f.at(t),b=h.at(t),c=q.at(t);if(a<0||b<0||c<0)throw new IllegalArgumentException("상위 확정봉 부족");
  long prep=f.prepared(a);int strong=f.strong(a),state=prep>0?K1:strong!=0?J1:FLAT;
  int dir=0;long confirm=0;int latest=0;
  double upper=state==K1?q.hi3[c]:f.hi20[a],lower=state==K1?q.lo3[c]:f.lo20[a];
  if(state==K1){
   int before=h.at(t-1);
   for(int i=before;i>=0&&t-h.end(i)<=4*H;i--){if(t-h.end(i)<Q)continue;int ix=f.at(h.end(i)-1);if(h.ed[i]&&ix>=0&&f.prepared(ix)>0){latest=h.di[i];confirm=h.end(i);break;}}
   if(latest!=0&&h.aligned(b,latest)&&!(h.ed[b]&&h.di[b]!=latest)&&q.end(c)==t&&q.di[c]==latest&&q.price[c]==latest&&latest*(q.c[c]-q.o[c])>0&&latest*(q.c[c]-q.e20[c])<=2*q.atr[c]&&breakDir(q.c[c],upper,lower)==latest)dir=latest;
  }else if(state==J1&&f.end(a)==t&&breakDir(f.c[a],upper,lower)==strong&&strong*(f.c[a]-f.e20[a])<=3*f.atr[a])dir=strong;
  return new Decision(state,dir,f.di[a],h.di[b],q.di[c],breakDir(f.c[a],f.hi10[a],f.lo10[a]),prep,confirm,t,f.end(a),f.atr[a],f.atr[a]/f.medianAtr[a],f.adx[a],upper,lower);
 }
 static boolean oiAllowed(double recent,double old){return Double.isFinite(recent)&&Double.isFinite(old)&&old>0&&recent/old-1>=.002-1e-12;}
 static long cooldown(String previous,String next){return "K1".equals(previous)||"K1".equals(next)?60*M:15*M;}
 static boolean triggered(int d,double mark,double stop){return d!=0&&Double.isFinite(stop)&&(d>0?mark<=stop:mark>=stop);}
 static double trail(int d,double old,double extreme,double atr){double v=extreme-d*3*atr;return d>0?Math.max(old,v):Math.min(old,v);}
 private L2Signal(){}
}
