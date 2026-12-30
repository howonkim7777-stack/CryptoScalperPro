package com.quantradar.gold;
import java.io.*;
import static com.quantradar.gold.RadarStore.*;
public class LegacyFixture108 {
 public static void main(String[] args)throws Exception{
  Data d=new Data();d.seq=1071;d.assets.add(new Asset("2026-12-30",1000,0));d.settings.q[3]=15;d.settings.modelAlerts[6]=false;d.upgrade.guard.configure(1798610400000L,4,8,2,2,30,5,50);d.upgrade.guard.update(1798610401000L,1,-5,1,1798610401000L);
  Trade t=new Trade();t.id=7;t.symbol="ETHUSDT";t.entry=100;t.exit=99;t.qty=10;t.entryTime=1798610340000L;t.exitTime=1798610401000L;t.closed=true;t.realized=-10;t.fee=.2;t.funding=.1;d.trades.add(t);
  try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(args[0]))){o.writeObject(d);}
 }
}
