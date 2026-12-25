package com.quantradar.gold;
import java.util.*;
import java.io.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class Power106Test {
 static void check(boolean b,String n){if(!b)throw new AssertionError(n);System.out.println("PASS "+n);}
 static void eq(double a,double b,String n){if(Double.isNaN(a)&&Double.isNaN(b))return;if(!(Math.abs(a-b)<=1e-10*Math.max(1,Math.max(Math.abs(a),Math.abs(b)))))throw new AssertionError(n+" "+a+" != "+b);}
 static double[][] values(Frame f){return new double[][]{f.e7,f.e20,f.e50,f.e99,f.dif,f.dea,f.hist,f.atr,f.adx,f.plus,f.minus,f.rsi6,f.rsi14,f.k,f.d,f.bb,f.mid,f.rvol,f.ar};}
 static void compare(Frame a,Frame b){checkSilent(a.i==b.i,"size");double[][] x=values(a),y=values(b);for(int k=0;k<x.length;k++)for(int i=Math.max(0,a.i-4);i<=a.i;i++)eq(x[k][i],y[k][i],"frame "+k+"/"+i);}
 static void compareD(Strategy103.DSeries a,Strategy103.DSeries b,Strategy103.Profile p){int i=a.n-1;checkSilent(a.n==b.n,"D size");double[][] x={a.dif,a.dea,a.atr,a.rsi,a.ema,a.hist,a.difAtr,a.distance},y={b.dif,b.dea,b.atr,b.rsi,b.ema,b.hist,b.difAtr,b.distance};for(int k=0;k<x.length;k++)eq(x[k][i],y[k][i],"D "+k);for(int d=0;d<2;d++){checkSilent(a.setup(i,d,p)==b.setup(i,d,p)&&a.cross(i,d)==b.cross(i,d),"D decision");eq(a.eta(i,d,p),b.eta(i,d,p),"D eta");}}
 static void checkSilent(boolean v,String n){if(!v)throw new AssertionError(n);}
 static Bar sample(long t,int v){double o=100+Math.sin(t/MIN*.13)*9,c=o+Math.sin(v*.21)*2;return new Bar(t,o,Math.max(o,c)+.1,Math.min(o,c)-.1,c,100+v,10000+77*v);}
 public static void main(String[] args)throws Exception{
  Settings s=new Settings();Strategy103.Profile p=s.profiles[3];Series f=new Series(1);
  for(int i=0;i<1600;i++)f.put(sample(i*MIN,i%100),true);
  check(f.ready(1600*MIN),"contiguous O(1) history");
  for(int minute=1600;minute<1605;minute++){for(int k=0;k<30;k++){Bar live=sample(minute*MIN,k);f.put(live,false);compare(f.progressFrame(),new Frame(f.list(true)));compareD(f.dSeries(p,true),new Strategy103.DSeries(f.list(true),p),p);}
   f.put(sample(minute*MIN,30),true);compare(f.closedFrame(),new Frame(f.list(false)));compareD(f.dSeries(p,false),new Strategy103.DSeries(f.list(false),p),p);}
  check(f.incrementalFrames>=140&&f.incrementalD>=140&&f.fullFrames<=10&&f.fullD<=10,"incremental full-window parity across 1600-bar rollover");
  p.fast=8;p.slow=30;p.signal=7;p.ema=80;p.atr=10;p.rsiPeriod=9;f.put(sample(1605*MIN,1),false);compareD(f.dSeries(p,true),new Strategy103.DSeries(f.list(true),p),p);f.put(sample(1605*MIN,2),false);compareD(f.dSeries(p,true),new Strategy103.DSeries(f.list(true),p),p);check(true,"D parameter change cache invalidates");
  Series gap=new Series(1);for(int i=0;i<125;i++)if(i!=60)gap.put(sample(i*MIN,0),true);check(!gap.ready(125*MIN),"hole rejected despite latest candle");gap.put(sample(60*MIN,0),true);check(gap.ready(125*MIN),"hole repair restores exact readiness");long rev=gap.revision();gap.put(sample(60*MIN,0),true);check(gap.revision()==rev,"identical REST bar does not invalidate");check(gap.repairLimit(126*MIN)==3,"targeted single missing candle");
  Series oldGap=new Series(1);for(int i=0;i<1600;i++)if(i!=20)oldGap.put(sample(i*MIN,0),true);check(!oldGap.ready(1600*MIN),"old gap outside fetch range detected");ArrayList<Bar> repair=new ArrayList<>();for(int i=100;i<1600;i++)repair.add(sample(i*MIN,0));oldGap.installRepair(repair);check(oldGap.ready(1600*MIN)&&oldGap.size()==1500,"fresh complete repair removes obsolete gapped prefix and avoids full refetch");
  Market m=new Market("BTCUSDT");for(int i=0;i<480;i++){Bar bar=sample(i*MIN,i%80);m.frame(1).put(bar,true);m.aggregator.update(m,bar,true,bar.t+MIN);}
  for(int tf:TF)if(tf!=1){Series x=m.frame(tf);checkSilent(x.size()==480/tf,"aggregated count "+tf);for(Bar b:x.list(false)){Bar ref=Power106.aggregate(m.frame(1),b.t,b.t+tf*MIN);eq(ref.o,b.o,"open");eq(ref.h,b.h,"high");eq(ref.l,b.l,"low");eq(ref.c,b.c,"close");eq(ref.v,b.v,"volume");eq(ref.q,b.q,"quote");}}
  check(true,"all 3/5/15/60/240m OHLCV and UTC boundaries equal reference");
  Bar live=sample(480*MIN,1);m.frame(1).put(live,false);m.aggregator.update(m,live,false,480*MIN+1);Bar updated=sample(480*MIN,35);m.frame(1).put(updated,false);m.aggregator.update(m,updated,false,480*MIN+2);for(int tf:TF)if(tf>1){eq(m.frame(tf).live.v,updated.v,"live replacement volume");checkSilent(m.frame(tf).last()==(480-tf)*MIN,"no premature close");}
  check(true,"all live updates replace, not double-count volume or close early");
  Market g=new Market("XRPUSDT");for(int i=0;i<5;i++){if(i==2)continue;Bar bar=sample(i*MIN,i);g.frame(1).put(bar,true);g.aggregator.update(g,bar,true,bar.t+MIN);}check(g.frame(5).size()==0,"missing source minute blocks higher close");
  Virtual v=new Virtual(1,"XRPUSDT","Q",1,MIN,s);v.entryTime=MIN;v.exitTime=2*MIN;check(Power106.track(v,120*MIN)&&!Power106.track(v,123*MIN),"archived virtual rows leave hot loop after horizon");
  // Controlled benchmark: old full Frame + D series vs unchanged math on mutable final provisional row.
  Series bench=new Series(1);for(int i=0;i<1600;i++)bench.put(sample(i*MIN,i%100),true);Strategy103.Profile def=new Strategy103.Profile(3);int count=1000;double sum=0;long start=System.nanoTime();for(int i=0;i<count;i++){bench.put(sample(1600*MIN,i),false);Frame q=new Frame(bench.list(true));Strategy103.DSeries d=new Strategy103.DSeries(bench.list(true),def);sum+=q.hist[q.i]+d.hist[d.n-1];}long old=System.nanoTime()-start;
  start=System.nanoTime();double sum2=0;for(int i=0;i<count;i++){bench.put(sample(1600*MIN,i),false);Frame q=bench.progressFrame();Strategy103.DSeries d=bench.dSeries(def,true);sum2+=q.hist[q.i]+d.hist[d.n-1];}long fast=System.nanoTime()-start;eq(sum,sum2,"benchmark parity");check(bench.fullFrames==1&&bench.fullD==1&&bench.incrementalFrames==999&&bench.incrementalD==999,"1000 updates only 1 full frame + 1 full D build");
  System.out.printf(Locale.US,"BENCH 1000 live updates full=%.2fms cached=%.2fms (JVM synthetic only, not phone battery)\n",old/1e6,fast/1e6);
  if(args.length>0){try(ObjectInputStream in=new ObjectInputStream(new FileInputStream(args[0]))){Data d=(Data)in.readObject();d.migrate();check(d.seq==1060&&d.settings.q[0]==9&&!d.settings.notify[2]&&d.settings.radar.filterTf==240&&d.settings.radar.filterMask==17&&d.trends[0].stable==1&&d.trends[0].count==6&&d.immediate[0][1].active&&d.assets.get(0).balance==580.5&&d.trades.get(0).id==91&&d.events.get(0).id==92&&d.modelWatches[0][0][6].posted==5000&&!d.settings.radar.fastPreview,"#105 T8, D, market filters, settings, balances, signal IDs migrate");}}
 }
}
