package com.crosslab.swingauto;
import java.io.*;
import java.time.*;
import java.util.Locale;
/** Replays one archived Binance UTC 1m stream with June-August warmup; no tuning or live fills. */
public final class ExitResearch102 {
 static void set(Engine e,String field,Object value)throws Exception{e.settings.getClass().getField(field).set(e.settings,value);}
 public static void main(String[] args)throws Exception{
  String config=args[1];Engine e=new Engine();for(int i=0;i<6;i++)e.settings.enabled[i]=i<3;
  if(config.equals("early"))set(e,"earlyProtect",true);
  if(config.equals("peak"))set(e,"peakProtect",true);
  if(config.equals("weak"))set(e,"weakProtect",true);
  if(config.equals("r2reversal"))set(e,"r2Reversal",true);
  if(config.equals("r2fixed")){e.settings.r2Trail=false;e.settings.r2Sl=2;e.settings.r2Act=3;}
  long start=Instant.parse("2026-09-01T00:00:00Z").toEpochMilli(),last=0;
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(args[0]),1<<20))){while(true){long t;try{t=in.readLong();}catch(EOFException ex){break;}double o=in.readDouble(),h=in.readDouble(),l=in.readDouble(),c=in.readDouble(),v=in.readDouble(),f=in.readDouble();e.minute("BTCUSDT",new Engine.Bar(t,o,h,l,c,v),f,t>=start,"과거 재현");last=t;}}
  e.endPeriod(last);
  for(int i=0;i<3;i++){Engine.Account a=e.accounts[i];System.out.printf(Locale.US,"%s,%d,%d,%.6f,%.8f,%.6f,%.6f%n",config,i,a.trades.size(),a.trades.size()>0?100.0*a.wins/a.trades.size():0,a.net,a.pf(),a.dd);}
 }
}
