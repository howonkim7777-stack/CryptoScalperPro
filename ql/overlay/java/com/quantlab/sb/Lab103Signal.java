package com.quantlab.sb;
/** Separate experimental candidates, evaluated only from fully closed candles. */
final class Lab103Signal {
 static final String[] NAMES={"A L2 원본","B K1 추세 일치","C J1 추격 제한","D 추세 눌림목","E 1h 구조 돌파"};
 static int[] evaluate(L2Signal.Frame f,L2Signal.Frame h,L2Signal.Frame q,long t){
  int[] r=new int[5];int a=f.at(t),b=h.at(t),c=q.at(t);
  if(a<1||b<1||c<1)return r;
  L2Signal.Decision x=L2Signal.decide(f,h,q,t);r[0]=x.dir;
  if(x.state==L2Signal.K1&&x.dir!=0&&f.aligned(a,x.dir))r[1]=x.dir;
  int strong=f.strong(a);
  if(strong!=0&&f.end(a)==t&&L2Signal.breakDir(f.c[a],f.hi20[a],f.lo20[a])==strong&&strong*(f.c[a]-f.e20[a])<=1.5*f.atr[a])r[2]=strong;
  int d=f.trend[a];
  if(d!=0&&f.aligned(a,d)&&h.aligned(b,d)&&q.end(c)==t&&q.di[c]==d&&q.price[c]==d&&d*(q.c[c]-q.o[c])>0&&d*(q.c[c]-q.e20[c])<=q.atr[c]&&
     (d>0?q.l[c]<=q.e20[c]+.25*q.atr[c]:q.h[c]>=q.e20[c]-.25*q.atr[c])&&
     d*(q.c[c]-q.c[c-1])>0)r[3]=d;
  if(d!=0&&f.aligned(a,d)&&h.end(b)==t&&h.aligned(b,d)&&h.adx[b]>=15&&L2Signal.breakDir(h.c[b],h.hi10[b],h.lo10[b])==d&&d*(h.c[b]-h.e20[b])<=1.5*h.atr[b])r[4]=d;
  return r;
 }
}
