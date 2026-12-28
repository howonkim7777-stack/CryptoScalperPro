package com.quantlab.paper;
import java.util.*;
public class PerformanceStatsTest {
 public static void main(String[] args){
  PerformanceStats s=new PerformanceStats();s.add(100,5);s.add(-40,-2);s.add(-30,-1);s.add(0,Double.NaN);s.add(20,1);s.add(Double.NaN,0);
  check(s.n==5&&s.wins==2&&s.losses==2&&s.flat==1&&s.maxStreak==2);check(s.net==50&&s.drawdown==70&&Math.abs(s.pf()-120.0/70)<1e-9);check(s.roeN==4&&s.avgRoe()==.75);
  PerformanceStats onlyWin=new PerformanceStats();onlyWin.add(1,0);check(Double.isInfinite(onlyWin.pf()));check(Double.isNaN(new PerformanceStats().pf()));
  List<double[]> pts=Arrays.asList(new double[]{3,90},new double[]{1,100},new double[]{2,120});
  check(PerformanceStats.sampledMdd(pts,0,4)==25);check(Double.isNaN(PerformanceStats.sampledMdd(pts,2,3)));
  check(PerformanceStats.csv("a,b","x\"y",Double.NaN,null,2).equals("\"a,b\",\"x\"\"y\",,,2\n"));
  System.out.println("QL performance stats tests passed");
 }
 static void check(boolean x){if(!x)throw new AssertionError();}
}
