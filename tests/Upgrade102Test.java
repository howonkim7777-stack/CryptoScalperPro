package com.crosslab.swingauto;
import java.io.*;
import java.util.*;
public final class Upgrade102Test {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PASS "+name);}
 static Engine.Bar b(long t,double o,double h,double l,double c){return new Engine.Bar(t,o,h,l,c,1);}
 static Engine.Trade trade(String sym,long t,int dir,String route,double pnl,String regime,double vol){
  Engine.Trade r=new Engine.Trade();r.symbol=sym;r.t=t-60000;r.x=t;r.d=dir;r.entrySource=route;r.pnl=pnl;r.commission=2;r.slip=1;r.funding=0;r.margin=1000;r.qty=10;r.e=100;r.p=101;r.atr=1;r.flag="test";r.reason="test";r.style="test";r.regimeAtEntry=regime;r.atrRatio=vol;return r;
 }
 public static void main(String[] args)throws Exception{
  Engine e=new Engine();check(e.markets.size()==10&&e.accounts.length==6&&e.settings.maxOpen==2,"10 shared markets, 6 independent accounts, old holding limit");
  long t=1800000000000L;t-=t%60000;long day=86400000L;
  Engine.Market m=e.markets.get("BNBUSDT");m.r2.due=t;m.r2.pendingDir=1;m.r2.pendingAtr=1;
  e.settings.live=true;e.settings.r2Trail=false;e.settings.r2Act=2;e.settings.r2Sl=3;
  e.minute(m.symbol,b(t,100,104,99,103),0,true,"실시간 1분 재생");
  check(e.accounts[0].trades.isEmpty()&&e.accounts[1].trades.size()==1&&e.accounts[2].trades.size()==1&&e.accounts[3].trades.isEmpty()&&e.accounts[4].trades.isEmpty()&&e.accounts[5].trades.size()==1,"R2 OR new asset; A control, D SOL only, T waits, E fallback");
  check(e.events.size()==6&&e.events.get(0).exit==false&&e.events.get(1).exit,"same-minute entry and exit notifications independently queued");
  e.minute(m.symbol,b(t,100,104,99,103),0,true,"실시간 1분 재생");check(e.events.size()==6,"duplicate candle creates no duplicate alert");
  e=new Engine();m=e.markets.get("DOGEUSDT");m.r2.due=t;m.r2.pendingDir=1;m.r2.pendingAtr=1;e.settings.entry=false;e.minute(m.symbol,b(t,100,101,99,100),0,true,"실시간");check(e.accounts[1].pos.isEmpty(),"global OFF no entry");
  e.settings.entry=true;m.allow=false;m.r2.due=t+60000;e.minute(m.symbol,b(t+60000,100,101,99,100),0,true,"실시간");check(e.accounts[1].pos.isEmpty(),"symbol OFF no entry");
  e=new Engine();m=e.markets.get("BNBUSDT");Engine.Point p=new Engine.Point();p.b=b(t-900000,100,101,99,100);p.atr=1;m.f(15).points.add(p);
  for(int i=0;i<20;i++){long age=(i<10?65+i:10+i);e.accounts[1].trades.add(trade(m.symbol,t-age*day,1,"R2",20,m.regime(),.01));}
  check(e.candidate(m,1,true,t,true)==1,"T selects qualified prior matching context");
  for(int i=0;i<20;i++)e.accounts[2].trades.add(trade(m.symbol,t+(i+1)*day,1,"R2",500,m.regime(),.01));
  check(e.candidate(m,1,true,t,true)==1,"T excludes future trades");
  check(e.candidate(m,-1,true,t,true)<0,"T excludes other direction");
  check(e.chooseProfile(e.accounts[5],m,1,true,t)==1,"E low sample fallback B");
  e=new Engine();m=e.markets.get("SOLUSDT");for(int i=0;i<24;i++)e.accounts[2].trades.add(trade(m.symbol,t-(i<12?250+i:30+i)*day,-1,"R2",25,m.regime(),.01));
  check(e.chooseProfile(e.accounts[5],m,-1,true,t)==2,"E selects qualified nonrecursive source");
  e.accounts[2].trades.clear();check(e.chooseProfile(e.accounts[5],m,-1,true,t+60000)==2,"E monthly profile frozen");
  e=new Engine();m=e.markets.get("BTCUSDT");Engine.Account a=e.accounts[1];e.settings.streakGuard=true;e.settings.streakLimit=2;a.lossStreak=2;check(!e.allowed(a,m,1,t,true),"consecutive loss guard");
  e.settings.streakGuard=false;e.settings.totalMargin=500;check(!e.allowed(a,m,1,t,true),"portfolio margin cap");e.settings.totalMargin=10000;
  e.settings.earlyProtect=true;e.settings.earlyAct=3;e.settings.earlyLock=1;e.settings.peakProtect=true;e.settings.peakAct=4;e.settings.peakGivePct=25;e.settings.slip=e.settings.fee=0;
  Engine.Position po=e.open(a,m,1,1,b(t,100,100,100,100),"test");po.peakRoe=10;po.mode=0;po.target=150;a.pos.put(m.symbol,po);
  e.exitCheck(a,m,po,b(t+60000,104,104,103,104),"test");check(Double.isFinite(po.protectStop)&&po.protectStop>102,"optional peak protection ratchets");
  e.settings.peakProtect=false;check(po.peakProtect,"position exit immutable");
  a.trades.add(trade("BTCUSDT",t-2*day,1,"EMA",20,"",0));ResearchStats.rebuild(a);
  ByteArrayOutputStream out=new ByteArrayOutputStream();StateTransfer.write(e,out);Engine copy=StateTransfer.read(new ByteArrayInputStream(out.toByteArray()));
  check(copy.accounts[1].pos.size()==1&&copy.accounts[1].trades.size()==1&&copy.markets.size()==10&&!copy.settings.live,"full backup restore positions, trades, ten markets, stopped");
  byte[] corrupt=out.toByteArray();corrupt[corrupt.length-1]^=1;boolean rejected=false;try{StateTransfer.read(new ByteArrayInputStream(corrupt));}catch(IOException ex){rejected=true;}check(rejected,"corrupt backup refused");
  String csv="symbol,direction,entry_KST,exit_KST,entry_price,exit_price,ATR,pnl,fee,slippage,funding,margin,quantity,entry_source\nETHUSDT,LONG,2026-12-20 10:00:00,2026-12-20 10:30:00,100,101,1,7,2,1,0,1000,10,R2\n";
  check(StateTransfer.importCSV(copy.accounts[0],new ByteArrayInputStream(csv.getBytes("UTF-8")))==1,"legacy CSV import");
  check(StateTransfer.importCSV(copy.accounts[0],new ByteArrayInputStream(csv.getBytes("UTF-8")))==0,"CSV deduplicated");
  check(copy.accounts[0].net==7&&copy.accounts[0].trades.size()==1,"import realized statistics rebuilt");
  AlertPolicy.State st=new AlertPolicy.State();st.expected=true;long h=1710000000000L/3600000L*3600000L;
  check(AlertPolicy.apply(st,h+120000,false,"네트워크")==AlertPolicy.FAULT,"fault immediate");
  check(AlertPolicy.apply(st,h+180000,false,"네트워크")==AlertPolicy.NONE,"no duplicate same hour");
  check(AlertPolicy.apply(st,h+3600000L,false,"네트워크")==AlertPolicy.REPEAT,"hourly boundary repeat");
  check(AlertPolicy.apply(st,h+3660000L,true,"")==AlertPolicy.RECOVER,"one recovery event");
  check(AlertPolicy.apply(st,h+3700000L,true,"")==AlertPolicy.NONE,"recovery repeat stops");
  st.expected=false;check(AlertPolicy.apply(st,h+7200000L,false,"stop")==AlertPolicy.NONE,"intentional stop silent");
  if(args.length>0){try(ObjectInputStream in=new ObjectInputStream(new FileInputStream(args[0]))){Engine old=(Engine)in.readObject();check(old.markets.size()==10&&old.accounts[1].trades.size()==1&&old.accounts[1].pos.size()==1,"actual #101 serialization migration");check(old.settings.commonMax&&old.settings.totalMargin==10000&&old.settings.r2Enabled[1],"old settings migration defaults");}}
  System.out.println("ALL UPGRADE 102 TESTS PASSED");
 }
}
