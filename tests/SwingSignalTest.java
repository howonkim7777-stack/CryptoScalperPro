package com.scalper.pro;
public final class SwingSignalTest {
 static int count;
 static void check(boolean pass,String name){count++;if(!pass)throw new AssertionError(name);}
 public static void main(String[] args){
  check(SwingSignal.cross(99,100,101,100)==1,"golden");
  check(SwingSignal.cross(101,100,99,100)==-1,"dead");
  check(SwingSignal.cross(101,100,102,100)==0,"no repeat");
  check(SwingSignal.cross(100,100,101,100)==1,"equality then cross");
  check(SwingSignal.cross(99,100,100,100)==0,"touch not cross");
  double[] e=SwingSignal.ema(new double[]{100,110,105},20);
  check(Math.abs(e[1]-(100+10*2.0/21))<1e-10,"EMA recurrence");
  check(SwingSignal.hit(99.9,100.04,100.02,100,.02,false),"upper exact 0.02%");
  check(SwingSignal.hit(99.95,100.1,99.98,100,.02,false),"lower exact");
  check(!SwingSignal.hit(99.9,100.1,100.03,100,.02,false),"outside close");
  check(SwingSignal.hit(99.97,100.15,100.15,100,.02,true),"touch then close outside");
  check(!SwingSignal.hit(100.021,100.3,100.2,100,.02,true),"no intrabar touch");
  check(!SwingSignal.hit(99,101,102,100,.02,true),"reject invalid candle");
  check(!SwingSignal.hit(99,101,100,0,.02,true),"reject invalid ema");
  check(SwingSignal.afterCross(300000,300000),"next minute");
  check(!SwingSignal.afterCross(240000,300000),"no same crossing candle");
  check(SwingSignal.latest(240000,310000,60000),"fresh minute");
  check(!SwingSignal.latest(180000,310000,60000),"stale minute");
  System.out.println("PASS: "+count+" Swing Signal checks");
 }
}
