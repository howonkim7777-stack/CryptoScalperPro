package com.crosslab.swingauto;
import java.io.*;
public final class LegacyFixture {
 public static void main(String[] args)throws Exception{
  Engine e=new Engine();Engine.Market m=e.markets.get("BTCUSDT");Engine.Account a=e.accounts[1];Engine.Bar b=new Engine.Bar(0,100,101,99,100,1);
  Engine.Position p=e.open(a,m,1,1,b,"legacy");a.pos.put(m.symbol,p);e.close(a,p,60000,101,"legacy","legacy");
  a.pos.put(m.symbol,e.open(a,m,-1,1,new Engine.Bar(120000,100,101,99,100,1),"legacy"));
  try(ObjectOutputStream out=new ObjectOutputStream(new FileOutputStream(args[0]))){out.writeObject(e);}
 }
}
