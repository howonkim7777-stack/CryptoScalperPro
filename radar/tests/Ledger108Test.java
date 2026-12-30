package com.quantradar.gold;
import java.util.*;
import java.io.*;
import static com.quantradar.gold.Ledger108.*;
import static com.quantradar.gold.RadarStore.*;
import static com.quantradar.gold.RadarCore.*;
public class Ledger108Test {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);}
 static void near(double a,double b,String s){check(Math.abs(a-b)<1e-6,s);}
 public static void main(String[] args)throws Exception{
  long start=time("2026-12-30 09:00:00"),end=time("2026-12-31 09:00:00");
  check(day(start-1)!=day(start)&&day(start)==day(end-1)&&day(end)!=day(start),"KST 08:59:59/09 boundary");
  check(day(time("2026-12-30 23:59:59"))==day(time("2026-12-31 00:00:00")),"midnight does not reset");
  Config cfg=new Config();for(int k=0;k<8;k++){cfg.groups[k]=false;check(!cfg.permitted(k,start),"individual group gate "+k);cfg.groups[k]=true;}cfg.focus(start,15);check(!cfg.permitted(0,start+15*MIN-1)&&cfg.permitted(0,start+15*MIN),"focus duration boundary");for(int m:new int[]{30,60,120}){cfg.focus(start,m);check(!cfg.permitted(3,start+m*MIN-1)&&cfg.permitted(3,start+m*MIN),"focus "+m);}
  Settings settings=new Settings();settings.modelAlerts[3]=false;check(qTarget(settings,cfg)==4,"Q5 sound target if Q4 silent");cfg.groups[QG]=false;check(qTarget(settings,cfg)==3,"Q group mute preserves research target");check(channelGroup("qr107_ema")==EMA&&channelGroup("qr105_T8_watch")==T8&&channelGroup("qr105_A_confirm")==A,"channel routing");
  String x="S ETHUSDT Perp Cross 2x Closed\nRealized PNL (USDT) ROI Closed Vol. (ETH)\n-0.41 -0.69% 0.073\nAvg. Entry Price Avg. Close Price Max OI (ETH)\n1,569.35 1,573.27 0.073\nOpened 2026-12-30 14:00:00\nClosed (Lasting 7m) 2026-12-30 14:07:12\n"+
   "B ETHUSDT Perp Cross 2x Closed\nRealized PNL (USDT) ROI Closed Vol. (ETH)\n2.36 4.34% 0.071\nAvg. Entry Price Avg. Close Price Max OI\n1,535 1,569.33 0.071\nOpened 2026-12-30 07:00:00\nClosed 2026-12-30 14:00:00\n"+
   "B BTCUSDT Perp Cross 2x Closed\nRealized PNL ROI Closed Vol.\n0.61 1.28% 0.002\nAvg. Entry Price Avg. Close Price Max OI\n48,215.3 48,561.2 0.002\nOpened 2026-12-30 07:00:00\nClosed 2026-12-30 14:00:00";
  ArrayList<Trade> ts=positions(x);check(ts.size()==3,"position layout 3 cards");check(ts.get(0).dir==-1&&ts.get(1).dir==1&&ts.get(2).lev==2,"side leverage");Summary sm=summary(ts,start,end);near(sm.net,2.56,"position display total");check(sm.wins==2&&sm.losses==1&&sm.unknown==3,"wins losses and costs unknown");check(positions(x.substring(0,x.indexOf("Opened"))).isEmpty(),"truncated trade rejected");check(duplicate(ts,positions(x).get(0))!=null,"overlap duplicate");
  Trade t=ts.get(0);t.fee=.2;t.funding=-.1;near(pnl(t),-.41,"no duplicate cost subtraction");t.pnlMode=0;near(pnl(t),-.71,"confirmed gross cost calculation");t.pnlMode=1;t.fee=t.funding=0;
  Data d=new Data();d.trades.addAll(ts);Balance b=new Balance();b.time=start;b.amount=1000;d.ledger.balances.add(b);near(estimate(d,end-1,false),1002.56,"balance base plus closes");Cash c=new Cash();c.time=start+MIN;c.amount=200;d.ledger.cash.add(c);Cash w=new Cash();w.time=start+2*MIN;w.amount=-50;d.ledger.cash.add(w);near(estimate(d,end-1,false),1152.56,"net deposit separate");Balance fresh=new Balance();fresh.time=end-2*MIN;fresh.amount=1152.56;near(difference(d,fresh),0,"compare before reset");d.ledger.balances.add(fresh);near(estimate(d,end-1,false),1152.56,"new anchor no double count");check(same(c,c),"cash duplicate");check(balances("Wallet Balance (USDT) 1,000.25",start).get(0).amount==1000.25,"wallet OCR text");check(cash("Deposit Amount 200 USDT 2026-12-30 10:00:00\nWithdrawal Amount 50 USDT 2026-12-30 11:00:00").size()==2,"cash OCR text unified");check(csvPositions("symbol,side,leverage,avg entry price,avg close price,closed volume,opened,closed,realized pnl\nETHUSDT,SHORT,2,1569.35,1573.27,0.073,2026-12-30 14:00:00,2026-12-30 14:07:12,-0.41").size()==1,"CSV position schema");
  Power107.Guard g=new Power107.Guard();check(g.configure(start,100,100,2,9,30,10,100),"guard plan");check(g.resume(start,true,true),"guard resume after plan");g.update(start+MIN,1,-10,1,start+MIN);check(g.lossLocked&&g.lossUntil==end&&!g.resume(end-1,true,true),"loss exact locked until 09");g.update(start+2*MIN,1,0,0,0);check(g.lossLocked,"correction can't unlock day");g.roll(end);check(!g.lossLocked&&g.observation&&!g.block(end,true).isEmpty(),"next day review remains");check(g.resume(end,true,true),"new day review resume");
  d.ledger.focus(start,60);try(ByteArrayOutputStream o=new ByteArrayOutputStream();ObjectOutputStream oo=new ObjectOutputStream(o)){oo.writeObject(d);oo.flush();try(ObjectInputStream in=new ObjectInputStream(new ByteArrayInputStream(o.toByteArray()))){Data z=(Data)in.readObject();z.migrate();check(z.ledger.focusUntil==start+60*MIN&&z.trades.size()==3&&z.ledger.cash.size()==2,"serialization ledger/alerts survives");}}
 }
}
