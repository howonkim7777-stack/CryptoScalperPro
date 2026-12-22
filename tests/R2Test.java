package com.crosslab.swingauto;
import java.io.*;
public final class R2Test {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);}
 static Engine.Bar b(long t,double o,double h,double l,double c){return new Engine.Bar(t,o,h,l,c,1);}
 static Engine.Point point(Engine.Frame f,long end,double h,double l,double c){Engine.Point p=new Engine.Point();p.b=b(end-f.tf*Engine.MIN,c,h,l,c);p.atr=1;f.points.add(p);f.lastEnd=end;return p;}
 static void setup(Engine.Market m,int d,double adx){point(m.f(60),0,110,90,100).adx=adx;Engine.Point a=point(m.f(15),0,105,95,100),q=point(m.f(15),15*Engine.MIN,105,95,100);a.rsi=d>0?34:66;q.rsi=d>0?36:64;q.bandPos=d>0?.3:.7;}
 static Engine entry(int d,boolean ema,boolean r2,boolean allow,boolean enabled){
  Engine e=new Engine();e.settings.fee=e.settings.slip=0;
  Engine.Market m=e.markets.get("ETHUSDT");long t=100*Engine.MIN;
  if(ema){Engine.Signal sig=d>0?m.longSig:m.shortSig;sig.due=t;sig.pending=1;}
  if(r2){m.r2.due=t;m.r2.pendingDir=d;m.r2.pendingAtr=1;}
  e.settings.r2Enabled[1]=enabled;e.minute(m.symbol,b(t,100,100.2,99.8,100),0,allow,"test");
  return e;
 }
 public static void main(String[] args)throws Exception{
  long m=Engine.MIN;Engine e=new Engine();Engine.Market x=e.markets.get("ETHUSDT");
  setup(x,1,25);point(x.f(5),10*m,100,98,99);point(x.f(5),15*m,102,99,101);x.r2.eval(x,true,true);
  check(x.r2.direction==1&&x.r2.due==-1,"same-time confirmation prohibited");
  point(x.f(5),20*m,104,100,103);x.r2.eval(x,false,true);
  check(x.r2.due==20*m&&x.r2.pendingDir==1&&x.r2.direction==0,"long confirm after setup");
  point(x.f(5),25*m,105,102,105);x.r2.eval(x,false,true);check(x.r2.due==20*m,"one signal per setup");
  x=new Engine().markets.get("ETHUSDT");setup(x,-1,25);x.r2.eval(x,true,false);point(x.f(5),25*m,102,100,101);point(x.f(5),30*m,101,97,98);x.r2.eval(x,false,true);check(x.r2.due==30*m&&x.r2.pendingDir==-1,"short at 15-minute deadline inclusive");
  x=new Engine().markets.get("ETHUSDT");setup(x,1,25.01);x.r2.eval(x,true,false);check(x.r2.direction==0,"ADX cap");
  x=new Engine().markets.get("ETHUSDT");setup(x,1,20);x.r2.eval(x,true,false);point(x.f(5),30*m,102,100,101);point(x.f(5),35*m,104,100,103);x.r2.eval(x,false,true);check(x.r2.due==-1&&x.r2.direction==0,"expired setup rejected");
  e=entry(1,false,true,true,true);check(e.accounts[0].pos.isEmpty()&&"R2".equals(e.accounts[1].pos.get("ETHUSDT").entrySource),"A control and B R2 route");check(e.accounts[2].pos.size()==1&&e.accounts[3].pos.isEmpty(),"R2 bypasses EMA trend gate but D remains SOL only");
  Engine.Position p=e.accounts[1].pos.get("ETHUSDT");check(p.initialStop==97&&p.target==105&&p.give==2&&p.hold==4320*m,"R2 default C0 exit");
  e.settings.r2Sl=1;e.settings.r2Enabled[1]=false;check(p.initialStop==97,"exit not altered by settings");
  e=entry(-1,true,true,true,true);check("EMA".equals(e.accounts[1].pos.get("ETHUSDT").entrySource)&&e.accounts[1].pos.size()==1,"same direction EMA preference");
  e=entry(-1,false,true,false,true);check(e.accounts[1].pos.isEmpty(),"no historical or stale entry");
  e=entry(-1,false,true,true,false);check(e.accounts[1].pos.isEmpty(),"per-engine R2 OFF");
  e=new Engine();x=e.markets.get("ETHUSDT");x.longSig.due=0;x.longSig.pending=1;x.r2.due=0;x.r2.pendingDir=-1;x.r2.pendingAtr=1;e.minute(x.symbol,b(0,100,100,100,100),0,true,"test");check(e.accounts[1].pos.isEmpty()&&e.accounts[1].block.equals("EMA/R2 방향 충돌"),"opposite signal conflict rejected");
  e=new Engine();x=e.markets.get("ETHUSDT");x.r2.due=0;x.r2.pendingDir=1;x.r2.pendingAtr=1;e.settings.r2Trail=false;e.settings.r2Act=3;e.settings.r2Sl=2;e.settings.fee=e.settings.slip=0;e.minute(x.symbol,b(0,100,104,97,101),0,true,"test");check(e.accounts[1].trades.size()==1&&e.accounts[1].trades.get(0).p==98&&"R2".equals(e.accounts[1].trades.get(0).entrySource),"fixed R2 stop before target, tagged trade");
  if(args.length>0){try(ObjectInputStream in=new ObjectInputStream(new FileInputStream(args[0]))){e=(Engine)in.readObject();check(e.accounts[1].trades.size()==1&&e.accounts[1].pos.size()==1,"actual #100 serialized trade and open position preserved");check(e.settings.r2Enabled[1]&&!e.settings.r2Enabled[0]&&e.settings.r2Sl==3,"#100 settings migration");check(Double.isFinite(e.markets.get("BTCUSDT").f(15).p(0).rsi)&&e.markets.get("BTCUSDT").r2!=null,"#100 RSI warm-up migration");check("EMA".equals(Engine.source(e.accounts[1].trades.get(0).entrySource)),"old trades tagged EMA");}}
  System.out.println("ALL R2 TESTS PASSED");
 }
}
