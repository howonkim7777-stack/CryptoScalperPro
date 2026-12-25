package com.quantradar.gold;
import java.io.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class LegacyFixture105 {
 public static void main(String[] args)throws Exception{
  Data d=new Data();d.seq=1050;d.settings.q[0]=9;d.settings.notify[2]=false;d.assets.add(new Asset("2026-12-25",451.5,0));Trade tr=new Trade();tr.id=91;d.trades.add(tr);d.events.add(new Event(92,1000,"BTCUSDT",0,"준비",new Watch(),null,100,1,"legacy"));d.modelWatches[0][0][6].start=4000;d.modelWatches[0][0][6].posted=5000;
  try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(args[0]))){o.writeObject(d);}
 }
}
