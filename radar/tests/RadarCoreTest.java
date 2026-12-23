package com.quantradar.gold;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;
public class RadarCoreTest {
 static void check(boolean x,String name){if(!x)throw new AssertionError(name);System.out.println("PASS "+name);}
 public static void main(String[] args){
  Settings s=new Settings();check(SYMBOLS.length==12&&new HashSet<>(Arrays.asList(SYMBOLS)).size()==12,"12 unique symbols");
  Watch w=new Watch();w.start=100;w.posted=5000;check(!w.prepared(304999,5)&&w.prepared(305000,5),"299.999/300 second boundary");w.posted=0;check(!w.prepared(9999999,5),"no notification is not prepared");
  check(stale(100000,1,90)&&!stale(100000,20000,90),"stale gate");
  List<Bar> bars=new ArrayList<>();for(int j=0;j<130;j++)bars.add(new Bar(j*MIN,100+j,102+j,99+j,101+j,10,1000));Frame frame=new Frame(bars);check(frame.now(frame.e20)>frame.now(frame.e99)&&frame.now(frame.rsi14)>99,"trend EMA RSI");check(Math.abs(frame.now(frame.hist)-(frame.now(frame.dif)-frame.now(frame.dea)))<1e-10,"MACD identity");
  Series one=new Series(1);for(Bar b:bars)one.put(b,true);check(one.ready(130*MIN),"contiguous history");check(!one.ready(131*MIN),"missing bar detected");one.put(new Bar(131*MIN,101,102,100,101,1,101),true);check(!one.ready(132*MIN),"interior missing bar detected");
  Eval e=new Eval(0,false);e.add(0,19,true,Double.NaN,s,false);check(e.value[0][19]==-2&&e.available[0]==0,"disabled OI excluded");s.enabled[19]=true;e.add(0,19,true,Double.NaN,s,false);check(e.value[0][19]==-1&&e.available[0]==0,"missing OI N/A");
  check(Math.abs(target(100,1,2,2.5)-101.25)<1e-8&&Math.abs(target(100,-1,2,2.5)-98.75)<1e-8,"ROE conversion symmetric");
  Virtual v=new Virtual(1,"BTCUSDT","Q5",1,MIN,s);v.open(new Bar(MIN,100,100,100,100,10,1000),MIN+100,true);v.closeBar(new Bar(MIN,100,102,98,100,10,1000),true);check(v.status.equals("SL")&&v.net< -2.5,"SL first with fees");
  Virtual late=new Virtual(2,"BTCUSDT","Q5",1,MIN,s);late.open(new Bar(MIN,100,100,100,100,10,1000),MIN+100000,false);check(late.done()&&late.entryTime==0,"no stale virtual fill");
  System.out.println("ALL RADAR CORE CHECKS PASSED");
 }
}
