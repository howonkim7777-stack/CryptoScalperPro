package com.quantradar.gold;
import java.io.*;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class Review110Test {
 static void ck(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println("PASS "+m);}
 static void near(double a,double b,String m){ck(Math.abs(a-b)<1e-7,m+" "+a);}
 static Event event(long id,long t,String stage,long prep,boolean sent,int lead,String model){Event e=new Event(id,t,"ETHUSDT",0,stage,new Watch(),null,100,0,"");e.models=model;e.legacy=false;e.modelVersion=10;e.prepId=prep;e.alertSent=sent;e.lead=lead;e.detectLead=lead;e.minLeadSeconds=300;e.group=prep;return e;}
 public static void main(String[] args)throws Exception{
  Data d=new Data();d.assets.add(new Asset("2026-12-29",103.20,0));d.assets.add(new Asset("2026-12-30",105.55,0));Ledger108.Balance b=new Ledger108.Balance();b.time=Ledger108.time("2026-12-31 08:48:15");b.amount=108.04;d.ledger.balances.add(b);
  long start=Ledger108.time("2026-12-31 09:00:00"),now=start+MIN;Trade t=new Trade();t.symbol="ETHUSDT";t.closed=true;t.exitTime=now;t.pnlMode=1;t.realized=2.39;d.trades.add(t);List<Review110.Pt> ps=Review110.timeline(d,now);near(ps.get(0).value,103.2,"initial balance");near(ps.get(ps.size()-1).value,110.43,"instant update");ck(!ps.get(ps.size()-1).actual,"estimate not observation");List<Review110.Day> days=Review110.days(d,ps,now);near(days.get(0).pnl,2.35,"first 09 interval");near(days.get(1).pnl,2.49,"second 09 interval");near(days.get(2).pnl,2.39,"current period");near(days.get(2).rate,100*2.39/108.04,"current return");
  List<Event> ev=new ArrayList<>();ev.add(event(1,start,"준비",1,true,-1,"A2"));ev.add(event(2,start+300000,"확정",1,true,300,"A2"));ev.add(event(3,start,"준비",2,true,-1,"A2"));ev.add(event(4,start+299000,"확정",3,true,299,"A2"));Review110.Stats z=Review110.signals(ev).get("A2");ck(z.resolved==1&&z.linked==1&&z.pending==1,"matched IDs and pending excluded");ck(z.det5==1&&z.send5==1&&z.confirm==2,"299/300 seconds");ck(z.shortLead==1&&z.normalLead==1&&z.median()==299.5,"lead distribution and median");for(int i=0;i<20000;i++)ev.add(event(100+i,start+i,"준비",100+i,false,-1,"Q1"));ck(Review110.signals(ev).get("Q1").pending==20000,"20k records retained");
  near(Review110.candle(new Bar(0,100,112,97,105,1,1)),5,"candle return");
  try(ObjectInputStream in=new ObjectInputStream(new FileInputStream(args[0]))){Data old=(Data)in.readObject();old.migrate();ck(old.seq==10988&&old.ledger.lossPct109==7&&old.ledger.marginPct109==40&&old.upgrade.guard.lossLocked&&old.settings.q[3]==15&&!old.ledger.groups[1]&&old.assets.size()==2&&old.trades.size()==1,"#109 data/settings/lock preserved");}
 }
}
