package com.quantradar.gold;
import java.io.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class LegacyFixture103 {
 public static void main(String[] args)throws Exception{
  Data d=new Data();d.seq=88;d.settings.models[1]=false;d.settings.monitor[2]=false;d.settings.notify[3]=false;d.settings.valid=31;d.settings.nearAtr=.47;d.settings.converge=.71;d.settings.lev=3;d.settings.tp=2.7;d.settings.threshold[14]=1.8;
  Watch w=d.watches[0][0];w.start=100000;w.posted=101000;w.expires=1000000;w.stage="준비";d.channels[0][0].level=123.4;
  d.assets.add(new Asset("2026-12-23",123.45,12));Trade t=new Trade();t.id=42;t.symbol="BTCUSDT";t.entry=123;d.trades.add(t);d.events.add(new Event(43,102000,"BTCUSDT",0,"준비",w,null,123,1,"legacy"));d.virtual.add(new Virtual(44,"BTCUSDT","Q1",1,120000,d.settings));
  try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(args[0]))){o.writeObject(d);}
 }
}
