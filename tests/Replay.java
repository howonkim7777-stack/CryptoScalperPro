package com.crosslab.swingauto;
import java.io.*;
import java.time.*;
public class Replay {
 public static void main(String[] args)throws Exception{
  String sym=args[0];long begin=Long.parseLong(args[2]),end=Long.parseLong(args[3]);
  Engine e=new Engine();for(int i=0;i<e.settings.enabled.length;i++)e.settings.enabled[i]=i<4;
  long yr=0, last=0;double sum=0;
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(args[1]),1<<20))){
   while(true){long t;try{t=in.readLong();}catch(EOFException x){break;}double o=in.readDouble(),h=in.readDouble(),l=in.readDouble(),c=in.readDouble(),v=in.readDouble(),fund=in.readDouble();if(t>=end)break;
    long y=Instant.ofEpochMilli(t).atZone(ZoneOffset.UTC).getYear();
    if(t>=begin && y!=yr){if(yr!=0){e.endPeriod(last);report(sym,yr,e);e.resetAll();}yr=y;}
    e.minute(sym,new Engine.Bar(t,o,h,l,c,v),fund,t>=begin,"과거 재현");last=t;
   }
  }
  if(yr!=0){e.endPeriod(last);report(sym,yr,e);}
 }
 static void report(String sym,long yr,Engine e){for(Engine.Account a:e.accounts)if(a.id<4&&(a.id!=3||sym.equals("SOLUSDT")))System.out.printf(java.util.Locale.US,"%s,%d,%d,%d,%.8f,%.6f,%.6f,%d%n",sym,yr,a.id,a.trades.size(),a.net,a.pf(),a.dd,a.switches);}
}
