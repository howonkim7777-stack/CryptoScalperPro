package com.crosslab.swingauto;
import java.io.*;
import java.util.*;
public class Upgrade103Test{
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);}
 public static void main(String[] args)throws Exception{
  Engine e;try(InputStream in=new FileInputStream(args[0])){e=StateTransfer.read(in);}
  check(e.accounts.length==6&&e.markets.size()==10,"actual #102 backup restores 6 engines and 10 markets");
  for(int i=0;i<6;i++){Engine.Account a=e.accounts[i];check(a.initialOverride==15000+i*100&&a.net==10+i&&a.pos.size()==1&&a.trades.size()==1&&a.dailyEquity.size()==1,"account "+Engine.ACC[i]+" balance, position, trade and snapshot preserved");check(a.pos.values().iterator().next().margin==1234&&a.pos.values().iterator().next().lev==2.5,"account "+i+" existing position sizing preserved");}
  check(e.settings.margin==1234&&e.settings.leverage==2.5&&!e.settings.r2Enabled[1]&&!e.settings.enabled[4]&&!e.settings.bypass&&!e.settings.live&&!e.running,"settings retained; safe stopped import");
  check(!e.markets.get("BTCUSDT").allow&&e.markets.get("BTCUSDT").longSig.anchor==42&&e.eventSeq==12345,"symbol gate, prep signal and event sequence preserved");
  byte[] before=StateTransfer.serialize(e);Engine.Market m=e.markets.get("BTCUSDT");
  for(int i=0;i<6;i++){MarketDiagnostics.direction(e,m,i,true);MarketDiagnostics.status(e,m,i,true);MarketDiagnostics.ema(m,1,true);MarketDiagnostics.ema(m,-1,true);MarketDiagnostics.range(m,1,true,true);}
  check(Arrays.equals(before,StateTransfer.serialize(e)),"market display does not modify any serialized engine state");
  check(MarketDiagnostics.progress(74,80,true)==1&&Math.abs(MarketDiagnostics.progress(100,80,true)-.8)<1e-9&&Math.abs(MarketDiagnostics.progress(80,100,false)-.8)<1e-9,"max/min metric direction");
  Engine.FillEvent ev=new Engine.FillEvent();ev.account=1;ev.symbol="BTCUSDT";ev.d=1;ev.at=1000000;ev.barTime=900000;ev.seq=7;
  check(AlertRouting.channel(ev).equals("fill_long"),"LONG entry route");ev.d=-1;check(AlertRouting.channel(ev).equals("fill_short"),"SHORT entry route");
  ev.exit=true;String[] reasons={"고정 ROE 익절","ATR 손절","비상손절","수동 청산","추세 반전"};String[] ids={"exit_profit","exit_loss","exit_emergency","exit_manual","exit_other"};for(int i=0;i<reasons.length;i++){ev.reason=reasons[i];check(AlertRouting.channel(ev).equals(ids[i]),reasons[i]+" alert route");}
  String id=AlertRouting.id(ev);ev.account=2;check(!id.equals(AlertRouting.id(ev)),"independent account event identity");
  check(AlertRouting.recent(ev,1000001),"fresh fill");ev.replay=true;check(!AlertRouting.recent(ev,1000001),"replayed history silent");ev.replay=false;check(!AlertRouting.recent(ev,1700000),"stale event silent");
  Engine z=new Engine();z.minute("BTCUSDT",new Engine.Bar(1800000000000L,100,101,99,100,1),0,true,"test");check(z.processingAccount==-1&&z.accountBeat.length==6&&Arrays.stream(z.accountBeat).allMatch(x->x>0),"six account heartbeats after minute processing");
 }
}
