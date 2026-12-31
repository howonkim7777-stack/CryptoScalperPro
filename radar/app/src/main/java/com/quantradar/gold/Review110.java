package com.quantradar.gold;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;

/** Read-only reporting: never changes trading, account or protection state. */
final class Review110 {
 static final long DAY=86400000L;
 static final class Pt {final long t;final double value;final String kind;final boolean actual,cash;Pt(long t,double v,String k,boolean a,boolean cash){this.t=t;value=v;kind=k;actual=a;this.cash=cash;}}
 static List<Pt> timeline(Data d,long now){
  TreeMap<Long,Assets109.Point> a=Assets109.anchors(d);TreeMap<Long,Double> changes=Assets109.changes(d);
  HashSet<Long> cashTimes=new HashSet<>();for(Ledger108.Cash c:d.ledger.cash)if(c.valid())cashTimes.add(c.time);TreeSet<Long> times=new TreeSet<>(a.keySet());times.addAll(changes.keySet());ArrayList<Pt> out=new ArrayList<>();double v=Double.NaN;String kind="";
  for(long t:times){if(t>now)break;Assets109.Point p=a.get(t);if(p!=null){v=p.amount;kind=p.source;}else if(finite(v))v+=changes.get(t);if(finite(v))out.add(new Pt(t,v,kind,p!=null,cashTimes.contains(t)));}return out;
 }
 static boolean compatible(Pt a,Pt b){return a!=null&&b!=null&&(a.kind.equals(b.kind)||a.kind.equals("기존 잔고")||b.kind.equals("기존 잔고"));}
 static final class Day {long start;Pt open,end;double cash=0,pnl=Double.NaN,rate=Double.NaN;boolean live,initial,conflict;}
 static List<Day> days(Data d,List<Pt> ts,long now){
  ArrayList<Day> out=new ArrayList<>();if(ts.isEmpty())return out;long first=Math.floorDiv(ts.get(0).t,DAY)*DAY,last=Math.floorDiv(now,DAY)*DAY;
  // Bound UI computation for corrupt/unreasonable dates; never create account observations.
  first=Math.max(first,last-36500L*DAY);int i=0;Pt prev=null;while(i<ts.size()&&ts.get(i).t<first)prev=ts.get(i++);
  TreeMap<Long,Double> flows=new TreeMap<>();for(Ledger108.Cash c:d.ledger.cash)if(c.valid()&&c.time<=now&&c.time>ts.get(0).t)flows.merge(Math.floorDiv(c.time,DAY)*DAY,c.amount,Double::sum);
  TreeMap<Long,Double> legacy=new TreeMap<>();for(Asset a:d.assets)try{long t=Ledger108.time(a.date+" 09:00:00")-DAY;if(finite(a.netDeposit)&&a.netDeposit!=0)legacy.put(t,a.netDeposit);}catch(Exception ignored){}
  for(long day=first;day<=last;day+=DAY){
   Day r=new Day();r.start=day;r.live=day==last;
   // exact observation at 09 belongs to new period and also closes previous; other changes at boundary are new period.
   if(i<ts.size()&&ts.get(i).t==day&&ts.get(i).actual)prev=ts.get(i++);
   r.open=prev;r.initial=out.isEmpty()&&r.open!=null&&r.open.t==day;
   boolean activity=false;while(i<ts.size()&&ts.get(i).t<day+DAY&&ts.get(i).t<=now){prev=ts.get(i++);activity=true;}
   Pt exact=i<ts.size()&&ts.get(i).t==day+DAY&&ts.get(i).actual?ts.get(i):null;
   r.end=exact!=null?exact:activity?prev:null;
   r.cash=flows.getOrDefault(day,0.0);Double old=legacy.get(day);if(old!=null){if(!flows.containsKey(day))r.cash=old;else if(Math.abs(old-r.cash)>.005)r.conflict=true;}
   if(compatible(r.open,r.end)&&!r.conflict){r.pnl=r.end.value-r.open.value-r.cash;if(r.open.value>0)r.rate=100*r.pnl/r.open.value;}out.add(r);
  }return out;
 }
 static final class Stats {int prep,near,confirm,cancel,expire,pending,linked,resolved,sentPrep,sentResolved,sentLinked,det5,send5,detCfg,sendCfg,sentConf,legacy,reactions,immediate,unsent,shortLead,normalLead,longLead,missingLead;double reaction;long seconds;int leadCount;final Set<Long> groups=new HashSet<>();final ArrayList<Long> leads=new ArrayList<>();final Map<String,Integer> reasons=new TreeMap<>(),symbols=new TreeMap<>();final int[] hours=new int[24],reactionN=new int[7];final double[] reactionSum=new double[7];double median(){if(leads.isEmpty())return Double.NaN;Collections.sort(leads);int n=leads.size();return n%2==1?leads.get(n/2):(leads.get(n/2-1)+leads.get(n/2))/2.0;}}
 static final class Episode {boolean prep,confirm,cancel,expire,sent;}
 static boolean confirmation(String s){return Arrays.asList("확정","조건 충족","충족","교차 확인","회복 참고","즉시").contains(s);}
 static Map<String,Stats> signals(List<Event> events){
  TreeMap<String,Stats> out=new TreeMap<>();Map<String,Episode> episodes=new HashMap<>();
  for(Event e:events){String models=e.models==null?"미분류":e.models;for(String model:models.split("/")){
   Stats s=out.computeIfAbsent(model,k->new Stats());if(e.legacy||e.modelVersion<=0){s.legacy++;continue;}
   boolean prep=e.stage.startsWith("준비"),confirm=confirmation(e.stage),cancel=e.stage.equals("취소"),expire=e.stage.equals("만료");
   if(prep)s.prep++;if(e.stage.contains("임박"))s.near++;if(cancel)s.cancel++;if(expire)s.expire++;
   if(e.alertSent){long g=e.group>0?e.group:e.id;if(s.groups.add(g)){s.symbols.merge(e.symbol,1,Integer::sum);s.hours[(int)Math.floorMod((e.time+9*3600000L)/3600000L,24)]++;}if(prep)s.sentPrep++;}else{s.unsent++;String reason=e.alertReason==null||e.alertReason.isEmpty()?"미기록":e.alertReason;s.reasons.merge(reason,1,Integer::sum);}if(e.stage.equals("즉시"))s.immediate++;
   if(confirm){s.confirm++;if(e.detectLead>=300)s.det5++;if(e.minLeadSeconds>0&&e.detectLead>=e.minLeadSeconds)s.detCfg++;if(e.alertSent)s.sentConf++;if(e.lead>=300)s.send5++;if(e.minLeadSeconds>0&&e.lead>=e.minLeadSeconds)s.sendCfg++;if(e.detectLead>=0){s.seconds+=e.detectLead;s.leadCount++;s.leads.add(e.detectLead);if(e.detectLead<300)s.shortLead++;else if(e.detectLead<=900)s.normalLead++;else s.longLead++;}if(e.detectLead<0)s.missingLead++;if(e.reaction!=null)for(int k=0;k<Math.min(7,e.reaction.length);k++)if((e.reactionMask&(1<<k))!=0){s.reactionN[k]++;s.reactionSum[k]+=e.reaction[k];}if((e.reactionMask&4)!=0&&e.reaction!=null&&e.reaction.length>2){s.reaction+=e.reaction[2];s.reactions++;}}
   if(e.prepId>0){String key=model+"\u001f"+e.symbol+"\u001f"+e.dir+"\u001f"+e.modelVersion+"\u001f"+e.prepId;Episode ep=episodes.computeIfAbsent(key,k->new Episode());ep.prep|=prep;ep.sent|=prep&&e.alertSent;ep.confirm|=confirm;ep.cancel|=cancel;ep.expire|=expire;}
  }}
  for(Map.Entry<String,Episode> en:episodes.entrySet()){Episode ep=en.getValue();if(!ep.prep)continue;Stats s=out.get(en.getKey().split("\u001f",2)[0]);boolean resolved=ep.confirm||ep.cancel||ep.expire;if(resolved)s.resolved++;else s.pending++;if(ep.confirm)s.linked++;if(ep.sent&&resolved){s.sentResolved++;if(ep.confirm)s.sentLinked++;}}
  return out;
 }
 static double drawdown(List<Pt> ps,boolean actualOnly){double peak=Double.NaN,max=0;int n=0;boolean comparable=false;String kind=null;for(Pt p:ps){if(actualOnly&&!p.actual)continue;if(kind==null||!kind.equals(p.kind)){peak=Double.NaN;n=0;kind=p.kind;}if(!finite(peak)||p.value>peak)peak=p.value;if(peak>0){max=Math.max(max,100*(peak-p.value)/peak);n++;if(n>=2)comparable=true;}}return comparable?max:Double.NaN;}
 static double rate(double a,double b){return b>0?100*a/b:Double.NaN;}
 static double candle(Bar b){return b.o>0?100*(b.c/b.o-1):Double.NaN;}
 static double range(Bar b){return b.o>0?100*(b.h-b.l)/b.o:Double.NaN;}
}
