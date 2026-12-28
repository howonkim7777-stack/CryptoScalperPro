package com.quantlab.paper;
import java.util.*;
final class PerformanceStats {
 int n,wins,losses,flat,streak,maxStreak;double net,grossWin,grossLoss,peak,drawdown,roeSum;int roeN;
 void add(double pnl,double roePct){if(!Double.isFinite(pnl))return;n++;net+=pnl;peak=Math.max(peak,net);drawdown=Math.max(drawdown,peak-net);
  if(pnl>0){wins++;grossWin+=pnl;streak=0;}else if(pnl<0){losses++;grossLoss-=pnl;maxStreak=Math.max(maxStreak,++streak);}else{flat++;streak=0;}
  if(Double.isFinite(roePct)){roeN++;roeSum+=roePct;}
 }
 double winPct(){return n>0?100.0*wins/n:Double.NaN;}
 double avgRoe(){return roeN>0?roeSum/roeN:Double.NaN;}
 double pf(){return grossLoss>0?grossWin/grossLoss:grossWin>0?Double.POSITIVE_INFINITY:Double.NaN;}
 static double sampledMdd(List<double[]> points,long from,long to){ArrayList<double[]> sorted=new ArrayList<>(points);sorted.sort(Comparator.comparingDouble(a->a[0]));double peak=Double.NaN,max=0;int n=0;for(double[] p:sorted){if(p[0]<from||p[0]>=to||!Double.isFinite(p[1]))continue;peak=Double.isNaN(peak)?p[1]:Math.max(peak,p[1]);if(peak>0){max=Math.max(max,(peak-p[1])/peak*100);n++;}}return n>=2?max:Double.NaN;}
 static String csv(Object... values){StringBuilder b=new StringBuilder();for(int i=0;i<values.length;i++){if(i>0)b.append(',');Object v=values[i];if(v==null||v instanceof Double&&!Double.isFinite((Double)v))continue;String s=String.valueOf(v);if(s.contains(",")||s.contains("\"")||s.contains("\n")||s.contains("\r"))b.append('"').append(s.replace("\"","\"\"")).append('"');else b.append(s);}return b.append('\n').toString();}
 static Long positiveTime(long x){return x>0?x:null;}
}
