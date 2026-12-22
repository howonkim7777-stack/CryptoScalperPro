package com.crosslab.swingauto;
import java.io.*;
public class EngineTest {
 static void check(boolean b,String name){if(!b)throw new AssertionError(name);System.out.println("PASS "+name);}
 static void near(double x,double y,String name){check(Math.abs(x-y)<1e-8,name);}
 static Engine.Bar b(long t,double o,double hi,double lo,double c){return new Engine.Bar(t,o,hi,lo,c,1);}
 public static void main(String[] args)throws Exception{
  Engine e=new Engine();Engine.Market m=e.markets.get("XRPUSDT");Engine.Account a=e.accounts[0];e.settings.slip=0;e.settings.fee=0;
  Engine.Position p=e.open(a,m,-1,1,b(0,100,100,100,100),"test");a.pos.put(m.symbol,p);
  e.exitCheck(a,m,p,b(0,100,104,89,99),"test");check(a.trades.size()==1&&a.trades.get(0).reason.equals("ATR 손절"),"same-minute SL before TP");near(a.trades.get(0).p,103,"short stop price");
  e.resetAccount(0);a=e.accounts[0];m=e.markets.get("BTCUSDT");p=e.open(a,m,-1,1,b(0,100,100,100,100),"test");a.pos.put(m.symbol,p);
  e.exitCheck(a,m,p,b(0,100,101,88,95),"test");check(p.armed&&a.trades.isEmpty(),"trail arms without retroactive same-bar stop");near(p.stop,93,"short trail stop");
  e.exitCheck(a,m,p,b(60000,91,92,85,86),"test");near(p.stop,90,"short trail tightens");
  e.exitCheck(a,m,p,b(120000,91,93,89,92),"test");near(a.trades.get(0).p,91,"gap-through stop uses worse open");
  Engine x=new Engine();m=x.markets.get("XRPUSDT");a=x.accounts[1];p=x.open(a,m,-1,1,b(0,100,100,100,100),"test");a.pos.put(m.symbol,p);m.last=60000;
  x.reconcileFunding(m.symbol,60000,0.1);double funded=p.funding;x.reconcileFunding(m.symbol,60000,0.1);near(p.funding,funded,"funding correction idempotent");x.close(a,p,120000,90,"test","test");
  x.reconcileFunding(m.symbol,60000,0.2);near(a.trades.get(0).funding,2*funded,"late funding correction after closing");
  ByteArrayOutputStream raw=new ByteArrayOutputStream();new ObjectOutputStream(raw).writeObject(x);Engine restored=(Engine)new ObjectInputStream(new ByteArrayInputStream(raw.toByteArray())).readObject();near(restored.accounts[1].net,a.net,"persistent state round trip");
  x=new Engine();m=x.markets.get("SOLUSDT");x.minute(m.symbol,b(0,100,101,99,100),0,false,"test");x.minute(m.symbol,b(0,100,101,99,100),0,false,"test");check(m.f(1).n==1,"duplicate minute ignored");boolean fail=false;try{x.minute(m.symbol,b(120000,100,101,99,100),0,false,"test");}catch(IllegalStateException expected){fail=true;}check(fail,"missing minute blocked");
  x.select(m,60000);check(x.chosen.get(m.symbol)==1,"automatic selection fallback without sample");
  x=new Engine();m=x.markets.get("ETHUSDT");a=x.accounts[1];x.settings.fixedSl=true;x.settings.emergency=true;x.settings.fixedTp=false;x.settings.slRoe=2;x.settings.emergencyRoe=1.5;p=x.open(a,m,1,2,b(0,100,100,100,100),"test");a.pos.put(m.symbol,p);x.exitCheck(a,m,p,b(0,100,101,95,99),"test");check(a.trades.get(0).reason.equals("비상손절"),"closest configured loss threshold wins");
  System.out.println("ALL TESTS PASSED");
 }
}
