package com.quantradar.gold;
import java.io.*;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class Assets109Test {
 static void ck(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println("PASS "+m);}
 static void near(double a,double b,String m){ck(Math.abs(a-b)<1e-7,m+" "+a);}
 static String card(String h,String amounts,String prices,String open,String close){return h+"\nRealized PNL (US... ROI Closed Vol.\n"+amounts+"\nAvg. Entry Price Avg. Close Price Max OI\n"+prices+"\nOpened "+open+"\nClosed (Lasting 18m) "+close+"\n";}
 static Trade trade(String s,long t,double pnl,boolean closed,double margin){Trade z=new Trade();z.symbol=s;z.closed=closed;z.entryTime=t-MIN;z.exitTime=t;z.realized=pnl;z.pnlMode=1;z.margin=margin;return z;}
 public static void main(String[] args)throws Exception{
  String a=card(Ocr109.withSide("XRPUSDT Perp cross 4x of Closed",1),"3.12 2.02% 827.8","0.7461 0.7505 552.2","2026-12-31 00:13:09","2026-12-31 07:11:02");
  String b=card(Ocr109.withSide("ETHUSDT Perp cross 3x_ af Closed",-1),"0.62 1.21% 0.098","1,579 1,571.44 0.098","2026-12-31 00:52:38","2026-12-31 01:11:26");
  String c=card("BETHUSDT Perp cross 3x Closed","0.00 0.01% 0.099","1,578 1,579.18 0.099","2026-12-31 00:34:52","2026-12-31 00:51:43");
  Ocr109.Result r=Ocr109.parse(a+b+c);ck(r.expected==3&&r.complete()==3,"3 cards including fused side and missing textual badge");ck(r.trades.get(0).dir==1&&r.trades.get(1).dir==-1&&r.trades.get(2).dir==1,"LONG SHORT LONG");near(r.trades.get(0).qty,827.8,"close quantity preserved");near(r.trades.get(0).maxOi,552.2,"max OI separate");near(r.trades.stream().mapToDouble(Ledger108::pnl).sum(),3.74,"sum actual displayed PNL");ck(Ocr109.identity(r.trades.get(1),Ocr109.parse(b).trades.get(0)),"overlap recognition identity");ck(Ocr109.parse(a+b.replace("S ETHUSDT","ETHUSDT")+c).complete()==2,"missing side requires review");ck(Ocr109.parse(a.substring(a.indexOf("Realized"))+b+c).expected==3,"header missing exposes partial card");ck(Ocr109.badge(787,0)==1&&Ocr109.badge(0,868)==-1&&Ocr109.badge(80,80)==0,"color confidence");
  Data d=new Data();d.assets.add(new Asset("2026-12-29",103.2,0));d.assets.add(new Asset("2026-12-30",105.55,0));Ledger108.Balance obs=new Ledger108.Balance();obs.time=Ledger108.time("2026-12-31 08:48:15");obs.amount=108.04;d.ledger.balances.add(obs);long start=Ledger108.time("2026-12-31 09:00:00");d.trades.add(trade("ETHUSDT",obs.time-MIN,3.74,true,0));d.upgrade.guard.roll(start);Assets109.limits(d,start);
  near(d.ledger.base109,108.04,"09 opening");near(d.upgrade.guard.maxLoss,10.804,"10 percent limit");near(d.upgrade.guard.maxMargin,54.02,"50 percent per symbol");
  ArrayList<Asset> curve=Assets109.curve(d,start);near(curve.get(0).balance,103.2,"legacy first observation");near(curve.get(curve.size()-1).balance,108.04,"immediate photo observation");
  d.trades.add(trade("ETHUSDT",start+MIN,1,true,0));near(Assets109.current(d,start+MIN).amount,109.04,"new trade updates assets only once");
  Ledger108.Cash deposit=new Ledger108.Cash();deposit.time=start+2*MIN;deposit.amount=20;d.ledger.cash.add(deposit);Assets109.limits(d,start+2*MIN);near(d.upgrade.guard.maxLoss,10.804,"deposit does not raise loss cap");near(d.upgrade.guard.maxMargin,64.52,"margin recalculated from current asset");
  d.trades.add(trade("ETHUSDT",start+MIN,0,false,30));d.trades.add(trade("ETHUSDT",start+MIN,0,false,36));d.trades.add(trade("XRPUSDT",start+MIN,0,false,50));near(Assets109.symbolMargin(d,"ETHUSDT"),66,"same symbol aggregation");near(Assets109.symbolMargin(d,"XRPUSDT"),50,"other symbol separate");
  ck(Assets109.ratios(d,start,5,40)&&!Assets109.ratios(d,start,10,50),"same day cannot loosen ratios");Assets109.limits(d,start+2*MIN);near(d.upgrade.guard.maxLoss,5.402,"stricter limit applied");
  d.upgrade.guard.roll(start+Ledger108.DAY);Assets109.limits(d,start+Ledger108.DAY);near(d.ledger.base109,129.04,"next day opening");
  try(ObjectInputStream in=new ObjectInputStream(new FileInputStream(args[0]))){Data old=(Data)in.readObject();old.migrate();ck(old.seq==10888&&old.assets.size()==2&&old.trades.size()==1&&old.ledger.balances.size()==1&&!old.ledger.groups[1]&&old.settings.q[3]==15,"108 serialized settings, observations and trades retained");ck(old.upgrade.guard.lossLocked,"108 active loss lock retained");near(old.ledger.lossPct109,10,"migration default loss");near(old.ledger.marginPct109,50,"migration default symbol margin");Assets109.limits(old,Ledger108.time("2026-12-31 08:51:00"));near(old.upgrade.guard.maxLoss,8,"stricter legacy lock limit retained");}
 }
}
