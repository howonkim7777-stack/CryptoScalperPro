package com.crosslab.swingauto;
import java.io.*;
/** Compile and run using the unmodified #102 source. */
public final class Backup103Fixture {
 public static void main(String[] args)throws Exception{
  Engine e=new Engine();long t=1790000000000L/60000*60000;e.settings.initial=14000;e.settings.leverage=2.5;e.settings.margin=1234;e.settings.r2Enabled[1]=false;e.settings.enabled[4]=false;e.settings.live=true;e.settings.bypass=false;
  for(int i=0;i<6;i++){Engine.Account a=e.accounts[i];a.initialOverride=15000+i*100;a.net=10+i;a.peak=20+i;a.dailyEquity.put(t/86400000L,15000.0+i);
   String sym=i==3?"SOLUSDT":"BTCUSDT";Engine.Position pos=e.openWithProfile(a,e.markets.get(sym),i%2==0?1:-1,2,new Engine.Bar(t,100,101,99,100,1),"fixture",i<4?i:1);a.pos.put(sym,pos);
   Engine.Trade tr=new Engine.Trade();tr.symbol=sym;tr.d=1;tr.t=t-120000;tr.x=t-60000;tr.e=100;tr.p=101;tr.atr=1;tr.pnl=10+i;tr.margin=50;tr.qty=2;tr.lev=2;tr.commission=1;tr.slip=.1;tr.funding=.2;tr.reason="fixture";tr.style="fixture";tr.flag="fixture";a.trades.add(tr);
  }
  e.markets.get("BTCUSDT").allow=false;e.markets.get("BTCUSDT").longSig.anchor=42;e.eventSeq=12345;
  try(OutputStream out=new FileOutputStream(args[0])){StateTransfer.write(e,out);}System.out.println("PASS actual #102 full backup fixture written");
 }
}
