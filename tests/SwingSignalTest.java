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
  check(SwingRisk.canSwitch(1,-1,true),"long to short same minute");
  check(SwingRisk.canSwitch(-1,1,true),"short to long same minute");
  check(!SwingRisk.canSwitch(1,-1,false),"no switch on unqualified candle");
  check(!SwingRisk.canSwitch(1,1,true),"no same direction duplicate");
  check(SwingRisk.pendingForCross(-1,1)==-1,"opposite signal arms");
  check(SwingRisk.pendingForCross(1,1)==0,"return cross cancels reverse");
  check(SwingRisk.pendingForCross(1,0)==1,"flat cross arms");
  check(Math.abs(SwingRisk.marketEntry(100,1)-100.02)<1e-9,"manual long market slippage");
  check(Math.abs(SwingRisk.marketEntry(100,-1)-99.98)<1e-9,"manual short market slippage");
  check(Math.abs(SwingRisk.marketExit(100,1)-99.98)<1e-9,"long close slippage");
  check(Math.abs(SwingRisk.marketExit(100,-1)-100.02)<1e-9,"short close slippage");
  check("고정 ROE 익절".equals(SwingRisk.reason(.51,.51,false,.015,false,.5,true,.5,false,.04,.02,1,151,100,2,false,2,false,4)),"fixed TP 50 percent");
  check("고정 ROE 손절".equals(SwingRisk.reason(-.51,0,false,.015,true,.5,false,.5,false,.04,.02,-1,151,100,2,false,2,false,4)),"fixed SL 50 percent");
  check(SwingRisk.reason(.05,.05,false,.015,false,.5,true,0,false,.04,.02,1,105,100,2,false,2,false,4).isEmpty(),"0 fixed threshold inactive");
  check("수익보호 트레일링".equals(SwingRisk.reason(.025,.05,false,.015,false,.5,false,.5,true,.04,.02,1,105,100,2,false,2,false,4)),"trailing giveback");
  check("ATR 손절".equals(SwingRisk.reason(-.04,0,false,.015,false,.5,false,.5,false,.04,.02,1,96,100,2,true,2,false,4)),"ATR long stop");
  check("ATR 익절".equals(SwingRisk.reason(.08,.08,false,.015,false,.5,false,.5,false,.04,.02,-1,92,100,2,false,2,true,4)),"ATR short profit");
  check(SwingRisk.reason(.08,.08,false,.015,false,.5,false,.5,false,.04,.02,1,108,100,2,false,2,false,4).isEmpty(),"all protection switches off");
  double entry=1428.31,stop=1471.1593;
  for(double mark:new double[]{1473.93,1481.34,stop})check("고정 ROE 손절".equals(SwingRisk.reason((entry-mark)/entry*2,0,false,.015,true,.06,false,.02,false,.04,.02,-1,mark,entry,0,false,2,false,4)),"ETH reported stop "+mark);
  check(SwingRisk.reason((entry-1470.61)/entry*2,0,false,.015,true,.06,false,.02,false,.04,.02,-1,1470.61,entry,0,false,2,false,4).isEmpty(),"ETH just under stop");
  check(SwingRisk.quoteFresh(100000,105000),"fresh exchange time");
  check(!SwingRisk.quoteFresh(100000,130001),"reject stale exchange time");
  check(!SwingRisk.quoteFresh(0,105000),"reject missing exchange time");
  check(!SwingRisk.quoteFresh(120000,105000),"reject future exchange time");
  System.out.println("PASS: "+count+" Swing Signal & Risk checks");
 }
}
