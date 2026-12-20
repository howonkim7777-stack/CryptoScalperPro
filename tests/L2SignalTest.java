package com.scalper.pro;
public final class L2SignalTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static L2Signal.Frame frame(long step,int n,int shape){
  long[] t=new long[n]; double[] o=new double[n],h=new double[n],l=new double[n],c=new double[n];
  for(int i=0;i<n;i++){t[i]=i*step;double mid=100+(shape==1?i*.2:Math.sin(i*Math.PI/2)*.2);double r=shape==2&&i>=n-36?.08:.5;o[i]=mid-.01;c[i]=mid+.01;h[i]=mid+r;l[i]=mid-r;}
  return new L2Signal.Frame(step,t,o,h,l,c);
 }
 public static void main(String[] args){
  int n=150;long t=n*L2Signal.F;
  L2Signal.Frame f=frame(L2Signal.F,n,1),h=frame(L2Signal.H,n*4,1),q=frame(L2Signal.Q,n*16,1);
  check(f.at(t-1)==n-2,"unclosed candle excluded");check(f.at(t)==n-1,"confirmed candle included");
  check(L2Signal.decide(f,h,q,t).state==L2Signal.J1,"trend state");
  L2Signal.Frame flat=frame(L2Signal.F,n,0),prep=frame(L2Signal.F,n,2);
  check(L2Signal.decide(flat,h,q,t).state==L2Signal.FLAT,"flat state");
  check(L2Signal.decide(prep,h,q,t-24*L2Signal.F).state==L2Signal.K1,"ATR contraction preparation");
  check(L2Signal.oiAllowed(1002,1000)&&!L2Signal.oiAllowed(1001,1000)&&!L2Signal.oiAllowed(Double.NaN,1000),"OI filter");
  check(L2Signal.trail(1,100,110,2)==104&&L2Signal.trail(1,104,110,3)==104,"long trailing monotonic");
  check(L2Signal.trail(-1,100,90,2)==96&&L2Signal.trail(-1,96,90,3)==96,"short trailing monotonic");
  check(L2Signal.triggered(1,99,100)&&L2Signal.triggered(-1,101,100),"stops");
  check(L2Signal.cooldown("K1","J1")==60*L2Signal.M&&L2Signal.cooldown("J1","J1")==15*L2Signal.M,"cooldown");
  System.out.println("L2 confirmed candle, market states, OI and protection tests passed");
 }
}
