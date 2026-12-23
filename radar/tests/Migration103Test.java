package com.quantradar.gold;
import java.io.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
public class Migration103Test {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);}
 static Data load(String p)throws Exception{try(ObjectInputStream o=new ObjectInputStream(new FileInputStream(p))){Data d=(Data)o.readObject();d.migrate();return d;}}
 public static void main(String[] args)throws Exception{
  Data d=load(args[0]);Settings s=d.settings;
  check(d.seq==88&&d.assets.size()==1&&d.assets.get(0).balance==123.45&&d.trades.get(0).id==42&&d.events.get(0).id==43&&d.virtual.get(0).id==44,"#102 records IDs and balance preserved");
  check(!s.models[1]&&!s.monitor[2]&&!s.notify[3]&&s.lev==3&&s.tp==2.7&&s.valid==31&&s.profiles[0].valid==31&&s.profiles[0].approach==.47&&s.profiles[2].converge==.71&&s.profiles[0].rvol==1.8,"#102 user settings preserved");
  check(s.models[12]&&!s.models[13]&&!s.modelAlerts[12]&&!s.profiles[3].prepare&&s.q[0]==8&&s.q[5]==18,"new defaults without D sound");
  check(d.watches[0][0].posted==101000&&d.channels[0][0].level==123.4&&!d.modelWatches[0][0][0].active()&&d.events.get(0).modelVersion==0,"legacy state preserved without falsely borrowing model lead");
  Strategy103.Profile p=s.profiles[3];check(Strategy103.matches(0,-.7,20,-5,p)&&Strategy103.matches(1,.7,75,5,p)&&!Strategy103.matches(0,-.69,20,-5,p)&&!Strategy103.matches(1,.7,74.9,5,p),"D thresholds inclusive and symmetric");
  Watch w=d.modelWatches[0][0][12];w.start=1;w.bar=60000;w.expires=1260000;check(!Strategy103.dConfirm(w,60000,true)&&Strategy103.dConfirm(w,120000,true)&&Strategy103.dConfirm(w,1260000,true)&&!Strategy103.dConfirm(w,1320000,true)&&!Strategy103.dConfirm(w,120000,false),"D later cross and time window");
  s.q[0]=9;s.profiles[3].difAtr=.9;try(ObjectOutputStream o=new ObjectOutputStream(new FileOutputStream(args[1]))){o.writeObject(d);}Data x=load(args[1]);check(x.settings.q[0]==9&&x.settings.profiles[3].difAtr==.9&&x.modelWatches[0][0][12].bar==60000&&x.trades.get(0).id==42,"#103 settings watch and history roundtrip");
  Eval e=new Eval(0,false);e.available[0]=19;e.score[0]=11;check(!Strategy103.scoreOK(e,0,13,s),"D2 excludes mandatory condition points");e.score[0]=12;check(Strategy103.scoreOK(e,0,13,s),"D2 12 common points");
 }
}
