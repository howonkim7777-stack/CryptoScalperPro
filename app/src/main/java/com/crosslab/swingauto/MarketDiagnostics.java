package com.crosslab.swingauto;
import java.util.*;
/** Read-only projection of the actual #102 strategy; never calls evaluate, allowed or chooseProfile. */
final class MarketDiagnostics {
 static final int WAIT=0,OK=1,FAIL=2,OFF=3,STALE=4;
 static final class Metric {
  final String label,value;final int state;final double fraction;
  Metric(String l,String v,int s,double f){label=l;value=v;state=s;fraction=f;}
 }
 static String n(double x){return Double.isFinite(x)?String.format(Locale.US,"%.3f",x).replaceAll("0+$","").replaceAll("\\.$",""):"—";}
 static double progress(double actual,double limit,boolean max){if(!Double.isFinite(actual)||!Double.isFinite(limit)||limit<=0)return 0;return max?(actual<=limit?1:limit/actual):Math.max(0,Math.min(1,actual/limit));}
 static Metric num(String label,double value,double limit,String units,boolean max,boolean strict,boolean fresh){
  if(!Double.isFinite(value))return new Metric(label,"수신 대기",WAIT,0);
  boolean ok=max?(strict?value<limit:value<=limit):(strict?value>limit:value>=limit);
  return new Metric(label,n(value)+" / "+(max?(strict?"<":"≤"):(strict?">":"≥"))+n(limit)+units,fresh?(ok?OK:FAIL):STALE,fresh?(limit<=0?(ok?1:0):progress(value,limit,max)):0);
 }
 static Metric bool(String label,boolean valid,boolean yes,boolean fresh){
  return new Metric(label,!valid?"대기":yes?"충족":"미충족",!valid?WAIT:!fresh?STALE:yes?OK:FAIL,valid&&fresh&&yes?1:0);
 }
 static boolean fresh(Engine.Market m,long now,boolean historical){return historical?m.last>=0:m.lastReceive>0&&now>=m.lastReceive&&now-m.lastReceive<90000&&"연결 정상".equals(m.net);}
 static boolean lead(Engine.Market m,int dir){Engine.Frame f=m.f(dir>0?60:15);Engine.Signal s=dir>0?m.longSig:m.shortSig;long k=f.n-1,age=dir>0?72:6;return f.ready()&&k-s.anchor>=0&&k-s.anchor<=age&&(dir>0?s.imp<s.anchor||s.imp!=s.used:s.anchor!=s.used);}
 static long next(Engine.Market m){return m.last<0?-1:m.last+Engine.MIN;}
 static boolean confirmed(Engine.Market m,int dir){return next(m)>=0&&(dir>0?m.longSig.due:m.shortSig.due)==next(m);}
 static boolean r2ready(Engine.Market m,int dir){return m.r2.direction==dir&&next(m)>=0&&next(m)<=m.r2.setup+15*Engine.MIN;}
 static boolean r2confirmed(Engine.Market m,int dir){return next(m)>=0&&m.r2.due==next(m)&&m.r2.pendingDir==dir;}
 static boolean enabled(Engine e,Engine.Market m,int account){return m.allow&&e.settings.entry&&e.settings.enabled[account]&&(account!=3||m.symbol.equals("SOLUSDT"));}
 static int direction(Engine e,Engine.Market m,int account,boolean fresh){
  if(!fresh||!enabled(e,m,account)||e.accounts[account].pos.containsKey(m.symbol))return 0;
  int bits=0;for(int dir:new int[]{1,-1}){if(dir>0&&!e.settings.allowLong||dir<0&&!e.settings.allowShort)continue;boolean ema=lead(m,dir)||confirmed(m,dir);
   // Actual C-only extra EMA trend gate; T/E selection remains unknown until the engine runs.
   if(account==2&&e.settings.auto&&m.strict(240)!=dir)ema=false;
   if(ema||e.settings.r2Enabled[account]&&(r2ready(m,dir)||r2confirmed(m,dir)))bits|=dir>0?1:2;
  }return bits;
 }
 static String label(int bits){return bits==1?"LONG 준비":bits==2?"SHORT 준비":bits==3?"양방향 준비":"관망";}
 static String status(Engine e,Engine.Market m,int account,boolean fresh){
  Engine.Position p=e.accounts[account].pos.get(m.symbol);if(p!=null)return (p.d>0?"LONG":"SHORT")+" 보유";
  if(account==3&&!m.symbol.equals("SOLUSDT"))return "SOL 전용";
  if(!enabled(e,m,account))return "진입 OFF";
  if(!fresh)return "데이터 지연";
  String actual=m.entryStatus.getOrDefault(account,"지표 준비");
  int bits=direction(e,m,account,fresh);if(bits!=0){boolean c=bits%2==1&&(confirmed(m,1)||e.settings.r2Enabled[account]&&r2confirmed(m,1))||bits>=2&&(confirmed(m,-1)||e.settings.r2Enabled[account]&&r2confirmed(m,-1));return c?"확정 신호 · 체결 검증 전":actual;}
  return actual;
 }
 static List<Metric> ema(Engine.Market m,int dir,boolean fresh){
  List<Metric> a=new ArrayList<>();Engine.Frame f=m.f(dir>0?60:15);Engine.Signal sig=dir>0?m.longSig:m.shortSig;
  Engine.Point p=f.p(0),one=f.p(1),three=f.p(3);if(!f.ready()||p==null||one==null||three==null){a.add(new Metric("EMA"+(dir>0?" 1h":" 15m"),"지표 준비",WAIT,0));return a;}
  double atr=p.atr,g=p.gap(),age=dir>0?72:6,vol=dir>0?.15:.10,touch=dir>0?.40:.50,chase=dir>0?1.15:1.40,far=dir>0?6:7.5;
  long k=f.n-1,n=k-sig.anchor;boolean anchor=n>=1&&n<=age;
  a.add(num("EMA20·99 접근",Math.abs(g)/atr,dir>0?.50:1.20," ATR",true,false,fresh));
  a.add(num("3봉 수렴",dir*(g-three.gap())/(3*atr),dir>0?.015:.010," ATR/봉",false,false,fresh));
  a.add(num("MACD H 변화",dir*(p.hist-three.hist)/(3*atr),dir>0?.003:0," ATR/봉",false,true,fresh));
  a.add(num("방향 DI 차",dir*p.di,dir>0?2:0,"",false,true,fresh));
  a.add(bool("4h 추세",true,dir>0?m.strict(240)==1:m.slow(240)==-1,fresh));
  a.add(num("ATR 변동률",100*atr/p.b.c,vol,"%",false,false,fresh));
  a.add(num("EMA20 이격",Math.abs(p.b.c-p.e20)/atr,chase," ATR",true,false,fresh));
  a.add(num("EMA99 이격",Math.abs(p.b.c-p.e99)/atr,far," ATR",true,false,fresh));
  double distance=Math.max(0,Math.max(p.b.l-p.e20,p.e20-p.b.h))/atr;
  a.add(num("EMA20 접촉",distance,touch," ATR",true,false,fresh));
  a.add(bool("교차 방향",true,dir*g<0&&dir*(g-one.gap())>0,fresh));
  a.add(bool("방향 회복",true,dir*(p.b.c-p.e20)>0&&dir*(p.e20-one.e20)>0&&dir*p.di>0&&dir*(p.b.c-p.b.o)>0,fresh));
  a.add(new Metric("선행신호 유효",n<0||n>age?"대기/만료":n+" / "+(long)age+"봉 · 잔여 "+(long)(age-n),!fresh?STALE:anchor?OK:WAIT,0));
  if(dir>0)a.add(bool("충격 후 눌림",anchor,sig.imp>=sig.anchor&&sig.imp<k,fresh));
  return a;
 }
 static List<Metric> range(Engine.Market m,int dir,boolean fresh,boolean on){
  List<Metric> a=new ArrayList<>();if(!on){a.add(new Metric("R2 전략","OFF",OFF,0));return a;}
  Engine.Point h=m.f(60).p(0),p=m.f(15).p(0),q=m.f(15).p(1),x=m.f(5).p(0),prev=m.f(5).p(1);
  a.add(num("1h ADX",h==null?Double.NaN:h.adx,25,"",true,false,fresh));
  boolean rs=p!=null&&q!=null&&Double.isFinite(p.rsi)&&Double.isFinite(q.rsi);boolean cross=rs&&(dir>0?q.rsi<=35&&p.rsi>35:q.rsi>=65&&p.rsi<65);a.add(new Metric("15m RSI 복귀",rs?n(q.rsi)+"→"+n(p.rsi)+" / "+(dir>0?"35↑":"65↓"):"수신 대기",!rs?WAIT:!fresh?STALE:cross?OK:FAIL,cross&&fresh?1:0));
  a.add(num("15m BB 위치",p==null?Double.NaN:p.bandPos*100,dir>0?35:65,"%",dir>0,false,fresh));
  boolean bd=x!=null&&prev!=null;boolean breakOk=bd&&(dir>0?x.b.c>prev.b.h:x.b.c<prev.b.l);a.add(new Metric("5m 종가 돌파",bd?n(x.b.c)+" / "+(dir>0?">"+n(prev.b.h):"<"+n(prev.b.l)):"수신 대기",!bd?WAIT:!fresh?STALE:breakOk?OK:FAIL,breakOk&&fresh?1:0));
  long remaining=m.r2.setup<0?0:Math.max(0,(m.r2.setup+15*Engine.MIN-next(m))/Engine.MIN);
  a.add(new Metric("R2 확인 유효",r2ready(m,dir)?remaining+"분 잔여":r2confirmed(m,dir)?"확정":"대기",!fresh?STALE:r2confirmed(m,dir)?OK:WAIT,0));
  return a;
 }
 private MarketDiagnostics(){}
}
