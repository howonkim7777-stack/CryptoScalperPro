package com.quantlab.sb;
/** Gross ROE limits are decimal fractions, not price percentages. No simulated fill guarantee. */
final class Lab103Risk {
 static final double DEFAULT_CAP=.03, PER_RISK=.006, TOTAL_RISK=.018;
 static double cap(double v){return Double.isFinite(v)&&v>=.02&&v<=.05?v:DEFAULT_CAP;}
 static double stop(int dir,double entry,int lev,double cap){return entry*(1-dir*cap(cap)/Math.max(1,lev));}
 static double tighter(int dir,double a,double b){if(!(a>0))return b;return dir>0?Math.max(a,b):Math.min(a,b);}
 static double estimatedLoss(double entry,double stop,int dir,int lev){if(!(entry>0&&stop>0))return Double.POSITIVE_INFINITY;return Math.max(0,dir*(entry-stop)/entry*lev)+lev*.0014;}
 static double sized(double max,double equity,double existing,double loss){if(!Double.isFinite(loss)||loss<=0||equity<=0||!Double.isFinite(existing))return 0;return Math.max(0,Math.min(max,Math.min(equity*PER_RISK,Math.max(0,equity*TOTAL_RISK-existing))/loss));}
 static boolean hit(int dir,double mark,double entry,int lev,double cap){return dir*(mark-entry)/entry*Math.max(1,lev)<=-cap(cap)+1e-12;}
 private Lab103Risk(){}
}
