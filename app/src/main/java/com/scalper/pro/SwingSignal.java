package com.scalper.pro;

/** Pure confirmed-candle EMA strategy. Percent units: 0.02 means 0.02%, not 2%. */
final class SwingSignal {
 static final long M1=60_000L,M5=300_000L;
 static double[] ema(double[] closes,int period){
  double[] out=new double[closes.length]; if(out.length==0)return out;
  out[0]=closes[0]; double alpha=2.0/(period+1);
  for(int i=1;i<out.length;i++)out[i]=out[i-1]+alpha*(closes[i]-out[i-1]);
  return out;
 }
 static int cross(double prevFast,double prevSlow,double fast,double slow){
  if(prevFast<=prevSlow&&fast>slow)return 1;
  if(prevFast>=prevSlow&&fast<slow)return -1;
  return 0;
 }
 static double gap(double price,double ema){return 100*(price-ema)/ema;}
 static boolean hit(double low,double high,double close,double ema,double percent,boolean touch){
  if(!Double.isFinite(ema)||ema<=0||!Double.isFinite(percent)||percent<0||
     !Double.isFinite(low)||!Double.isFinite(high)||!Double.isFinite(close)||low<=0||high<low||close<low||close>high)return false;
  double band=ema*percent/100, lower=ema-band,upper=ema+band,eps=ema*1e-12;
  return touch?low<=upper+eps&&high>=lower-eps:close>=lower-eps&&close<=upper+eps;
 }
 static boolean afterCross(long minuteOpen,long crossClose){return crossClose>0&&minuteOpen>=crossClose;}
 static boolean latest(long candleOpen,long now,long period){return candleOpen>=0&&candleOpen%period==0&&candleOpen==now/period*period-period;}
 private SwingSignal(){}
}
