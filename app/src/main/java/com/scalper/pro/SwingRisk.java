package com.scalper.pro;
/** Pure simulated risk and reversal checks; ROE values are fractions. */
final class SwingRisk {
 static boolean positive(double value){return Double.isFinite(value)&&value>0;}
 static boolean quoteFresh(long quoteTime,long now){return quoteTime>0&&quoteTime<=now+5000&&now-quoteTime<=30000;}
 static boolean reached(double actual,double threshold){return Double.isFinite(actual)&&Double.isFinite(threshold)&&actual+1e-12>=threshold;}
 static String reason(double roe,double peak,boolean emergency,double emergencyRoe,
     boolean fixedSl,double sl,boolean fixedTp,double tp,
     boolean trail,double activation,double giveback,
     int dir,double mark,double entry,double atr,boolean atrSl,double slMult,boolean atrTp,double tpMult){
  if(emergency&&emergencyRoe>0&&reached(-roe,emergencyRoe))return "비상손절";
  if(fixedSl&&sl>0&&reached(-roe,sl))return "고정 ROE 손절";
  if(fixedTp&&tp>0&&reached(roe,tp))return "고정 ROE 익절";
  if(trail&&activation>0&&giveback>0&&reached(peak,activation)&&reached(peak-roe,giveback))return "수익보호 트레일링";
  if(atr>0&&atrSl&&slMult>0&&dir*(mark-entry)<=-slMult*atr)return "ATR 손절";
  if(atr>0&&atrTp&&tpMult>0&&dir*(mark-entry)>=tpMult*atr)return "ATR 익절";
  return "";
 }
 static boolean canSwitch(int held,int pending,boolean qualified){return held!=0&&pending==-held&&qualified;}
 static double marketEntry(double target,int dir){return target*(dir>0?1.0002:.9998);}
 static double marketExit(double target,int dir){return target*(dir>0?.9998:1.0002);}
 static int pendingForCross(int cross,int held){return cross==held?0:cross;}
 private SwingRisk(){}
}
