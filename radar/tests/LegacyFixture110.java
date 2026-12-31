package com.quantradar.gold;
import java.io.*;
import static com.quantradar.gold.RadarStore.*;
public class LegacyFixture110 {
 public static void main(String[] args)throws Exception{
  Data d=new Data();d.seq=10988;d.settings.q[3]=15;d.ledger.groups[1]=false;d.ledger.qOpen=true;d.assets.add(new Asset("2026-12-29",103.2,0));d.assets.add(new Asset("2026-12-30",105.55,0));
  Ledger108.Balance b=new Ledger108.Balance();b.id=1;b.time=Ledger108.time("2026-12-31 08:48:15");b.amount=108.04;d.ledger.balances.add(b);
  long now=Ledger108.time("2026-12-31 08:50:00");Power107.Guard g=d.upgrade.guard;d.ledger.lossPct109=7;d.ledger.marginPct109=40;g.configure(now,10,20,3,4,10,8,40);g.update(now,1,-9,1,now);g.lossLocked=true;
  Trade t=new Trade();t.symbol="ETHUSDT";t.entryTime=now-20000;t.exitTime=now;t.closed=true;t.realized=-9;d.trades.add(t);
  try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(args[0]))){o.writeObject(d);}
 }
}
