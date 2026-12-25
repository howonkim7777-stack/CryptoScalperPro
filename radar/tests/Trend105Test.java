package com.quantradar.gold;
import java.io.*;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class Trend105Test{
 static void check(boolean b,String n){if(!b)throw new AssertionError(n);System.out.println("PASS "+n);}
 public static void main(String[] args)throws Exception{
  Settings s=new Settings();Trend105.Config c=s.radar;Trend105.State t=new Trend105.State();long h=60*MIN;
  for(int i=1;i<=7;i++)check(t.accept(i*h,1,c,true)!=8,"initial not confirmed "+i);
  check(t.accept(8*h,1,c,true)==-8&&t.stable==1,"initial direction no retro alert");
  for(int i=9;i<=12;i++)t.accept(i*h,-1,c,true);check(t.count==4&&t.stable==1,"4/8 candidate only");
  t.accept(13*h,0,c,true);check(t.count==0&&t.stable==1,"neutral resets");
  for(int i=14;i<=20;i++)t.accept(i*h,-1,c,true);check(t.count==7&&t.stable==1,"7/8 not confirmed");
  check(t.accept(21*h,-1,c,true)==8&&t.stable==-1,"exact 8 confirmed");check(t.accept(21*h,-1,c,true)==0,"duplicate candle");
  t.accept(22*h,1,c,true);t.accept(24*h,1,c,true);check(t.count==1,"gap resets");
  Trend105.Episode episode=new Trend105.Episode();check(episode.update(true,100,1)&&!episode.update(true,101,1)&&!episode.update(false,102,1)&&episode.update(true,103,1)&&!episode.update(false,102,1),"D continuous episode and stale update");
  Strategy103.Profile p=s.profiles[3];check(Strategy103.matches(0,-.7,20,-5,p)&&Strategy103.matches(1,.7,75,5,p),"D inclusive three rules");
  check(!Strategy103.matches(0,-.7,20.1,-5,p)&&!Strategy103.matches(0,-.69,20,-5,p)&&!Strategy103.matches(1,.7,75,4.99,p),"one missing blocks");
  List<Bar> x=new ArrayList<>();for(int i=0;i<150;i++)x.add(new Bar(i*5*MIN,100+i,102+i,99+i,101+i,10,1000));
  Frame f=new Frame(x);Trend105.Reading r=Trend105.read(f,f.i,c);check(r!=null&&r.trend==2&&r.direction==1,"strong rising classification");
  check(Trend105.matches(r,16)&&!Trend105.matches(r,1)&&Trend105.matches(r,17)&&!Trend105.matches(null,17)&&Trend105.matches(null,31),"trend display mask");
  check(Trend105.strength(25,false).equals("강함")&&Trend105.strength(35,true).equals("강함"),"ADX boundaries");
  Market m=new Market("BTCUSDT");check(m.frame(240).tf==240&&!m.ready(0),"4h frame independent");
  if(args.length>0){try(ObjectInputStream in=new ObjectInputStream(new FileInputStream(args[0]))){Data d=(Data)in.readObject();d.migrate();check(d.seq==1050&&d.assets.get(0).balance==451.5&&d.trades.get(0).id==91&&d.events.get(0).id==92&&d.settings.q[0]==9&&!d.settings.notify[2]&&d.modelWatches[0][0][6].posted==5000,"#104 settings, watches, assets, trades and IDs survive");check(d.trends.length==12&&d.immediate.length==12&&d.settings.radar.bars==8,"new persisted state");}}
 }
}
