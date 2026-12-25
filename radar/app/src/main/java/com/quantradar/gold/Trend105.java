package com.quantradar.gold;
import java.io.Serializable;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;

/** Closed-candle trend display and independent persisted T8 change detector. */
public final class Trend105 {
 public static final int[] PERIODS={5,15,60,240};
 public static final String[] LABELS={"강하락","약하락","횡보","약상승","강상승"};
 public static String label(int x){return x>=-2&&x<=2?LABELS[x+2]:"N/A";}
 public static String tf(int n){return n>=60?n/60+"h":n+"m";}
 public static final class Config implements Serializable {
  private static final long serialVersionUID=1;
  public boolean on=true,notify=true,prepare=false,near=false,fourHour=false,fiveAdx=false,immediate=true,immediateAlert=true,ce=false,bAdx=false,legacySound=false,strategyChannels=false,qMute=false;
  public int votes=4,bars=8,filterTf=15,filterMask=31,sort=0,signalFilter=0,modelFilter=-2;
  public boolean descending=true,fastPreview=false;
  public double strongAdx=25,strongSlope=.25,emaNeutral=.10,slopeNeutral=.05,diNeutral=2;
 }
 public static final class State implements Serializable {
  private static final long serialVersionUID=1;
  public long last,confirmed,id; public int stable,candidate,count,lastDirection,votes,bars; public boolean fourHour;
  /** Returns milestone 4/6/8 (or scaled thresholds for other windows), negative if new baseline. */
  public int accept(long t,int direction,Config c,boolean higher){
   if(t<=last)return 0;
   if(votes!=c.votes||bars!=c.bars||fourHour!=c.fourHour){candidate=count=0;votes=c.votes;bars=c.bars;fourHour=c.fourHour;}
   if(last>0&&t!=last+60*MIN){candidate=count=0;}
   last=t;lastDirection=direction;
   if(direction==0||direction==stable){candidate=count=0;return 0;}
   if(candidate!=direction){candidate=direction;count=0;}
   count++;
   if(count>=c.bars){if(c.fourHour&&!higher){count=c.bars-1;return 0;}boolean baseline=stable==0;stable=direction;confirmed=t;candidate=0;count=0;id++;return baseline?-c.bars:c.bars;}
   return count==Math.max(1,(c.bars+1)/2)||count==Math.max(1,(c.bars*3+3)/4)?count:0;
  }
 }
 public static final class Reading {
  public final int trend,direction,up,down;public final double adx,plus,minus,slope,delta;public final long time;
  Reading(int trend,int direction,int up,int down,double adx,double plus,double minus,double slope,double delta,long time){this.trend=trend;this.direction=direction;this.up=up;this.down=down;this.adx=adx;this.plus=plus;this.minus=minus;this.slope=slope;this.delta=delta;this.time=time;}
 }
 static int sign(double x,double threshold){return x>threshold?1:x< -threshold?-1:0;}
 public static Reading read(Frame f,int i,Config c){
  if(i<99||i>=f.b.size()||!(f.atr[i]>0))return null;
  double a=f.atr[i],s=(f.e20[i]-f.e20[i-3])/a,e=(f.e20[i]-f.e50[i])/a,di=f.plus[i]-f.minus[i];
  int[] v={sign(f.b.get(i).c-f.e20[i],0),sign(s,0),sign(f.hist[i],0),sign(di,0),sign(e,0)};int u=0,d=0;for(int x:v){if(x==1)u++;if(x==-1)d++;}
  int dir=u>=c.votes?1:d>=c.votes?-1:0;
  int[] small={sign(e,c.emaNeutral),sign(s,c.slopeNeutral),sign(di,c.diNeutral)};int up=0,down=0;for(int x:small){if(x>0)up++;if(x<0)down++;}
  int trend=up>=2?1:down>=2?-1:0;
  if((up==3||down==3)&&f.adx[i]>=c.strongAdx&&Math.abs(s)>=c.strongSlope)trend*=2;
  return new Reading(trend,dir,u,d,f.adx[i],f.plus[i],f.minus[i],s,f.adx[i]-f.adx[i-1],f.b.get(i).t);
 }
 public static Reading latest(Market m,int tf,long now,Settings s){if(!m.supported||!m.frame(tf).ready(now)||stale(now,m.frame(tf).lastEvent,s.stale))return null;Frame f=m.frame(tf).closedFrame();return read(f,f.i,s.radar);}
 public static boolean matches(Reading r,int mask){return mask==31||r!=null&&(mask&(1<<(r.trend+2)))!=0;}
 public static String strength(double a,boolean five){if(!finite(a))return "N/A";return a<20?"미약":a<25?"형성":five?(a<35?"뚜렷":a<50?"강함":"매우 강함"):(a<40?"강함":"매우 강함");}
 public static String direction(int x){return x>0?"상승":x<0?"하락":"미정/중립";}
 /** Evaluate 1m only, not contingent on other timeframes. */
 public static Eval immediate(Market m,Settings s,long now){
  Frame f=m.frame(1).progressFrame();Eval e=new Eval(now,true);
  Strategy103.Profile p=s.profiles[3];Strategy103.DSeries ds=m.frame(1).dSeries(p,true);
  for(int d=0;d<2;d++)Strategy103.applyD(e,f,p,ds,d);return e;
 }
 public static final class Episode implements Serializable{
  private static final long serialVersionUID=1;
  public boolean active;public long lastEvent,id;public long version;
  public boolean update(boolean match,long event,long config){if(event<=lastEvent)return false;lastEvent=event;if(!match){active=false;return false;}if(active)return false;active=true;version=config;return true;}
 }
 public static final class Change implements Serializable{
  private static final long serialVersionUID=1;
  public long id,time,bar;public String symbol;public int direction,count,target;public boolean sent;public Change(){}
 }
}
