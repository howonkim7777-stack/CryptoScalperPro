package com.scalper.pro;
import java.util.*;
import java.nio.file.*;
public final class Ema2099SelfTest {
 static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
 static void run(String[] c,List<Ema2099.Bar> f,List<Ema2099.Bar> t){
  long sig=Long.parseLong(c[3]),cross=Long.parseLong(c[4]);int side=Integer.parseInt(c[2]);
  Ema2099.Config cfg=Ema2099.Config.preset(c[1]);
  Ema2099.Result r=Ema2099.evaluate(f,t,cfg,sig+1000,0);
  check(r.valid && r.side==side && r.cross==cross && r.signal==sig && r.ready(sig+1000),Arrays.toString(c)+" actual cross="+r.cross+" signal="+r.signal+" "+r.reason);
  check(r.ready(sig+60000),"60s restriction removed for still-fresh signal");
  check(!r.ready(sig+Ema2099.M5),"stale closed bar blocks fill");
  check(!Ema2099.evaluate(f,t,cfg,sig+1000,cross+1).active,"reset excludes old cross");
  ArrayList<Ema2099.Bar> gap=new ArrayList<>(f);gap.remove(15);
  check(!Ema2099.evaluate(gap,t,cfg,sig+1000,0).valid,"gap blocks entry");
  check(!Ema2099.evaluate(f,t,cfg,sig+Ema2099.M5+1000,0).valid,"stale bars block entry");
  System.out.println("Replay OK "+c[1]+" "+side+" "+sig);
 }
 public static void main(String[] args)throws Exception{
  String[] c=null;List<Ema2099.Bar> f=new ArrayList<>(),t=new ArrayList<>();int n=0;
  for(String l:Files.readAllLines(Paths.get(args[0]))){String[] p=l.split("\t");
   if(p[0].equals("CASE")){if(c!=null){run(c,f,t);n++;}c=p;f.clear();t.clear();continue;}
   long now=Long.parseLong(p[1]),step=Long.parseLong(p[0])*60000;
   (step==Ema2099.M5?f:t).add(new Ema2099.Bar(now,now+step,Double.parseDouble(p[2]),Double.parseDouble(p[3]),Double.parseDouble(p[4])));
  }
  run(c,f,t);check(++n==6,"all six cases");
  Ema2099.Config cfg=Ema2099.Config.preset("A");
  check(cfg.lev==2 && cfg.tp==.06 && cfg.sl==.025 && cfg.slope==.15 && cfg.weak==.05 && cfg.approach==.25 && cfg.depth==1.5 && cfg.window==240 && cfg.adx==20,"A defaults");
  check(Ema2099.touched(1,100,2,.06,.025,103,99)==1,"long TP");
  check(Ema2099.touched(1,100,2,.06,.025,103,98.75)==-1,"ambiguous bar stop first");
  check(Ema2099.touched(-1,100,2,.06,.025,101.25,97)==-1,"short stop first");
  check(Ema2099.touched(-1,100,2,.06,.025,101,97)==1,"short TP");
  check(Ema2099.slopeType(1,.15,.16,.15,.05)==1,"A long");
  check(Ema2099.slopeType(1,.06,.05,.15,.05)==2,"B long");
  check(Ema2099.slopeType(-1,-.15,-.16,.15,.05)==1,"A short");
  check(Ema2099.slopeType(-1,-.06,-.05,.15,.05)==2,"B short");
  check(Ema2099.slopeType(-1,-.06,-.07,.15,.05)==0,"weak short decreasing");
  check(Ema2099.opposite(1,1,-1)&&Ema2099.opposite(-1,-1,1),"opposite crosses");
  System.out.println("#124 EMA20/99 replay and risk checks passed.");
 }
}
