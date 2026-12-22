package com.crosslab.swingauto;
import java.util.*;
/** Closed-trade research aggregation, no synthetic fills. */
final class ResearchStats {
 int n,wins,streak,maxStreak;double net,profit,loss,peak,dd,cost,margin;
 void add(Engine.Trade r){n++;net+=r.pnl;cost+=r.commission+r.slip-r.funding;margin+=r.margin;
  if(r.pnl>0){wins++;profit+=r.pnl;streak=0;}else if(r.pnl<0){loss-=r.pnl;streak++;maxStreak=Math.max(maxStreak,streak);}else streak=0;
  peak=Math.max(peak,net);dd=Math.max(dd,peak-net);
 }
 static ResearchStats of(Collection<Engine.Trade> src,String symbol,String route,int d,long start,long end){
  ArrayList<Engine.Trade> rows=new ArrayList<>();for(Engine.Trade r:src)if((symbol==null||symbol.equals(r.symbol))&&(route==null||route.equals(Engine.source(r.entrySource)))&&(d==0||r.d==d)&&r.x>=start&&r.x<end)rows.add(r);
  rows.sort(Comparator.comparingLong(r->r.x));ResearchStats s=new ResearchStats();for(Engine.Trade r:rows)s.add(r);return s;
 }
 double pf(){return loss>0?profit/loss:Double.NaN;}double win(){return n>0?100.0*wins/n:Double.NaN;}double avg(){return n>0?net/n:Double.NaN;}
 static void rebuild(Engine.Account a){
  a.trades.sort(Comparator.comparingLong(r->r.x));ResearchStats s=of(a.trades,null,null,0,Long.MIN_VALUE,Long.MAX_VALUE);
  a.net=s.net;a.peak=s.peak;a.dd=s.dd;a.profit=s.profit;a.loss=s.loss;a.wins=s.wins;a.lossStreak=s.streak;a.maxLossStreak=s.maxStreak;a.dayNet=0;
  for(Engine.Trade t:a.trades)if(t.x/86400000L==a.day)a.dayNet+=t.pnl;
 }
}
