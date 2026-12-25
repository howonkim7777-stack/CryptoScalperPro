package com.quantradar.gold;
import java.io.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class LegacyFixture106 {
 public static void main(String[] args)throws Exception{
  Data d=new Data();d.seq=1060;d.settings.q[0]=9;d.settings.notify[2]=false;d.settings.radar.filterTf=240;d.settings.radar.filterMask=17;d.trends[0].stable=1;d.trends[0].candidate=-1;d.trends[0].count=6;d.immediate[0][1].active=true;
  d.assets.add(new Asset("2026-12-25",580.5,0));Trade tr=new Trade();tr.id=91;d.trades.add(tr);d.events.add(new Event(92,1000,"BTCUSDT",0,"준비",new Watch(),null,100,1,"legacy"));d.modelWatches[0][0][6].start=4000;d.modelWatches[0][0][6].posted=5000;
  try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(args[0]))){o.writeObject(d);}
 }
}
