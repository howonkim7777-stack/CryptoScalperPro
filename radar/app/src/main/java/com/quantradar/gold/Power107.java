package com.quantradar.gold;
import java.io.Serializable;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;

/** Platform-neutral, read-only signal, hysteresis and protection state. All clocks are epoch milliseconds. */
public final class Power107 {
 public static final String[] PAIRS={"EMA20/50","EMA20/99","EMA50/99"};
 public static final int D=0,Q=1,B=2,EMA=3;
 static final long DAY=86400000L,KST=9*60*MIN;
 public static long day(long now){return Math.floorDiv(now,DAY);}
 public static final class Episode implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,start,posted,expires,lastClosed,lastEvent,rearmAt,version;public int phase; // 0 idle, 1 prepared, 2 confirmed, 3 cancelled/latched
  public double lastDistance=Double.NaN,eta=Double.NaN,peak=0;
  public boolean armed=false;
  public String status="대기";
  public boolean ready(long now){return phase==0&&now>=rearmAt;}
  public void prepare(long id,long now,long ttl,double eta,long version){this.id=id;start=now;posted=0;expires=now+ttl;phase=1;this.eta=eta;this.version=version;status="준비 예상";}
  public void end(int state,long now,long cooldown,String label){phase=state;status=label;rearmAt=now+cooldown;}
  public void reset(){phase=0;start=posted=expires=0;eta=Double.NaN;status="대기";}
  public long lead(long now){return posted>0?Math.max(0,(now-posted)/1000):-1;}
 }
 public static final class Config implements Serializable {
  private static final long serialVersionUID=1L;
  public boolean priceOn=true,priceSound=true,emaOn=true,emaSound=true,exitTracking=true;
  public boolean[] priceEnabled=new boolean[12],pairs={true,true,true};
  public double[] pricePct=new double[12],reference=new double[12];
  public long[] referenceTime=new long[12];
  public boolean[] previousMonitor=new boolean[12];
  public Episode[][][] episodes=new Episode[12][2][6]; // D,Q,B, 3 EMA pairs
  public double dNear=.25,dMin=3,dMax=8,bNear=.10,bExcursion=.75,bLegacy=.3,emaMin=12,emaMax=18,qMin=3,qMax=8;
  public int bLookback=6,emaBars=3,qNear=2,rearmMinutes=10;
  public boolean bLegacyPreset=false;
  public Guard guard=new Guard();
  public Config(){Arrays.fill(priceEnabled,true);Arrays.fill(previousMonitor,true);Arrays.fill(pricePct,3);pricePct[0]=2;for(int i=0;i<12;i++)for(int d=0;d<2;d++)for(int k=0;k<6;k++)episodes[i][d][k]=new Episode();}
  public void monitor(int i,boolean on){if(previousMonitor[i]!=on){previousMonitor[i]=on;reference[i]=0;referenceTime[i]=0;}}
  public boolean valid(){if(priceEnabled==null||pairs==null||pricePct==null||reference==null||referenceTime==null||previousMonitor==null||episodes==null||guard==null||!guard.valid()||priceEnabled.length!=12||pairs.length!=3||pricePct.length!=12||reference.length!=12||referenceTime.length!=12||previousMonitor.length!=12||episodes.length!=12)return false;for(int i=0;i<12;i++){if(!finite(pricePct[i])||pricePct[i]<=0||!finite(reference[i])||reference[i]<0||episodes[i]==null||episodes[i].length!=2)return false;for(Episode[] a:episodes[i]){if(a==null||a.length!=6)return false;for(Episode e:a)if(e==null||e.phase<0||e.phase>3)return false;}}return finite(dNear)&&dNear>0&&dNear<=1&&finite(dMin)&&dMin>0&&dMax>=dMin&&finite(dMax)&&finite(bNear)&&bNear>0&&finite(bExcursion)&&bExcursion>bNear&&bLookback>0&&bLookback<=80&&emaBars>=2&&emaBars<=20&&finite(emaMin)&&emaMin>0&&finite(emaMax)&&emaMax>=emaMin&&qNear>=1&&qNear<=5&&finite(qMin)&&qMin>0&&finite(qMax)&&qMax>=qMin&&rearmMinutes>=1;}
 }
 /** Reference is observed price, not an inferred threshold price. Returns change, or NaN. */
 public static double price(Config c,int i,double p,long now){if(!finite(p)||p<=0)return Double.NaN;if(c.reference[i]<=0){c.reference[i]=p;c.referenceTime[i]=now;return Double.NaN;}double change=100*(p/c.reference[i]-1);if(Math.abs(change)+1e-9<c.pricePct[i])return Double.NaN;c.reference[i]=p;c.referenceTime[i]=now;return change;}
 public static int mask(boolean[] monitor,boolean[] exit,boolean[] study){int m=0;for(int i=0;i<12;i++)if(monitor[i]||exit[i]||study[i])m|=1<<i;return m;}
 /** Three actual normalized threshold deficits. Nonpositive is satisfied. */
 public static double deficit(Strategy103.DSeries ds,int at,int d,int n,Strategy103.Profile p){int z=d==0?1:-1;if(n==0)return (p.difAtr+z*ds.difAtr[at])/p.difAtr;if(n==1)return d==0?(ds.rsi[at]-p.rsiLow)/Math.max(1,p.rsiLow):(p.rsiHigh-ds.rsi[at])/Math.max(1,100-p.rsiHigh);return (p.priceAtr+z*ds.distance[at])/p.priceAtr;}
 public static double dEta(Strategy103.DSeries live,Strategy103.DSeries closed,int d,Strategy103.Profile p,Config c,long now){int j=closed.n-1,k=live.n-1;if(j<3||!live.ready(k,p)||!closed.ready(j,p))return Double.NaN;double eta=0,elapsed=Math.max(.05,(now-(closed.bars.get(j).t+3*MIN))/(double)MIN);if(elapsed>3.1)return Double.NaN;boolean pending=false;for(int n=0;n<3;n++){double v=deficit(live,k,d,n,p),a=deficit(closed,j,d,n,p),b=deficit(closed,j-1,d,n,p),prev=deficit(closed,j-2,d,n,p);if(!finite(v)||v>c.dNear||!finite(a)||!finite(b))return Double.NaN;if(v<=0)continue;pending=true;if(!(prev>b&&b>a&&a>v))return Double.NaN;double speed=(prev-v)/(6+elapsed);if(speed<=0)return Double.NaN;eta=Math.max(eta,v/speed);}return pending?eta:Double.NaN;}
 public static double maxDeficit(Strategy103.DSeries ds,int d,Strategy103.Profile p){int i=ds.n-1;if(!ds.ready(i,p))return Double.NaN;double v=-Double.MAX_VALUE;for(int k=0;k<3;k++)v=Math.max(v,deficit(ds,i,d,k,p));return v;}
 public static double emaGap(Frame f,int pair,int i){return pair==0?f.e20[i]-f.e50[i]:pair==1?f.e20[i]-f.e99[i]:f.e50[i]-f.e99[i];}
 public static double emaEta(Frame closed,Frame live,int pair,int dir,int bars,long now){int j=closed.i,k=live.i,z=dir==0?1:-1;if(j<Math.max(99,bars)||k<0)return Double.NaN;double g=z*emaGap(live,pair,k);if(!(g<0))return Double.NaN;for(int i=j-bars+2;i<=j;i++)if(!(z*emaGap(closed,pair,i)>z*emaGap(closed,pair,i-1)))return Double.NaN;double last=z*emaGap(closed,pair,j);if(g<last)return Double.NaN;double elapsed=(now-(closed.b.get(j).t+3*MIN))/(double)MIN;if(elapsed<0||elapsed>3.1)return Double.NaN;double old=z*emaGap(closed,pair,j-bars+1),speed=(g-old)/(3*(bars-1)+elapsed);return speed>0?-g/speed:Double.NaN;}
 public static boolean emaCross(Frame closed,int pair,int d){int i=closed.i,z=d==0?1:-1;return i>99&&z*emaGap(closed,pair,i)>0&&z*emaGap(closed,pair,i-1)<=0;}
 public static double bDistance(Frame f,double price,int d){return f.i>=0&&f.atr[f.i]>0?(d==0?1:-1)*(price-f.e20[f.i])/f.atr[f.i]:Double.NaN;}
 public static double bPeak(Frame f,int d,int lookback){double peak=0;int z=d==0?1:-1;for(int i=Math.max(99,f.i-lookback+1);i<=f.i;i++)if(f.atr[i]>0)peak=Math.max(peak,z*((d==0?f.b.get(i).h:f.b.get(i).l)-f.e20[i])/f.atr[i]);return peak;}
 public static boolean bTrend(Frame top,Frame c,double price,int d,int slope,boolean adx){int z=d==0?1:-1;return top.i>=99&&c.i>=Math.max(99,slope)&&z*(top.e20[top.i]-top.e99[top.i])>0&&z*(c.e20[c.i]-c.e20[c.i-slope])>0&&z*(price-c.e50[c.i])>0&&(!adx||c.adx[c.i]>=25);}
 public static int qTarget(Settings s){for(int k=3;k<6;k++)if(Strategy103.enabled(s,k))return k;return -1;}
 public static double qEta(int score,int target,int old,long elapsed,boolean momentum,Config c){int gap=target-score;if(!momentum||gap<=0||gap>c.qNear||elapsed<MIN||score<=old)return Double.NaN;return gap*(elapsed/(double)MIN)/(score-old);}
 public static boolean in(double n,double lo,double hi){return finite(n)&&n>=lo&&n<=hi;}
 public static final class Guard implements Serializable {
  private static final long serialVersionUID=1L;
  public boolean observation=true,reviewRequired=true;public int maxTrades=0,maxAlerts=0,maxLev=0,maxStreak=0,coolMinutes=0;
  public double maxLoss=0,maxMargin=0;public long currentDay=Long.MIN_VALUE,attestedDay=Long.MIN_VALUE,lastWall=0,coolUntil=0,lastLoss=0,planDay=Long.MIN_VALUE,lastAlert=0;
  public long lossUntil=0;public boolean kstNine=false;public int alerts=0,entries=0,streak=0,blocked=0;public double pnl=0;public boolean clockUnsafe=false,lossLocked=false,countLocked=false;
  public boolean valid(){return maxTrades>=0&&maxAlerts>=0&&maxLev>=0&&maxStreak>=0&&coolMinutes>=0&&finite(maxLoss)&&maxLoss>=0&&finite(maxMargin)&&maxMargin>=0&&alerts>=0&&entries>=0&&blocked>=0;}
  public void migrate108(){if(kstNine)return;kstNine=true;if(lastWall>0){currentDay=day(lastWall);if(planDay!=Long.MIN_VALUE)planDay=currentDay;if(lossLocked)lossUntil=(currentDay+1)*DAY;}observation=true;reviewRequired=true;attestedDay=Long.MIN_VALUE;}
  public void roll(long now){migrate108();if(lastWall>0&&now+60_000<lastWall){clockUnsafe=true;observation=true;reviewRequired=true;}if(now>lastWall)lastWall=now;long day=day(now);if(currentDay==Long.MIN_VALUE||day>currentDay&&!clockUnsafe){currentDay=day;attestedDay=Long.MIN_VALUE;alerts=entries=streak=blocked=0;pnl=0;if(lossLocked&&now>=lossUntil){coolUntil=0;lossUntil=0;}lossLocked=countLocked=false;reviewRequired=true;observation=true;}}
  public boolean complete(){return maxTrades>0&&maxAlerts>0&&maxLev>0&&maxStreak>0&&coolMinutes>0&&maxLoss>0&&maxMargin>0;}
  public boolean configure(long now,int trades,int sounds,int lev,int losses,int minutes,double loss,double margin){roll(now);if(trades<1||sounds<1||lev<1||losses<1||minutes<1||!finite(loss)||loss<=0||!finite(margin)||margin<=0)return false;if(planDay==currentDay&&(trades>maxTrades||sounds>maxAlerts||lev>maxLev||losses>maxStreak||minutes<coolMinutes||loss>maxLoss||margin>maxMargin))return false;maxTrades=trades;maxAlerts=sounds;maxLev=lev;maxStreak=losses;coolMinutes=minutes;maxLoss=loss;maxMargin=margin;planDay=currentDay;observation=true;reviewRequired=true;return true;}
  public void update(long now,int count,double net,int consecutive,long lossTime){roll(now);entries=Math.max(entries,count);pnl=net;streak=consecutive;if(maxLoss>0&&net<=-maxLoss){lossLocked=true;lossUntil=(currentDay+1)*DAY;coolUntil=lossUntil;observation=true;reviewRequired=true;}if(complete()){if(entries>=maxTrades)countLocked=true;if(net<=-maxLoss){lossLocked=true;lossUntil=(currentDay+1)*DAY;}if(lossTime>lastLoss){lastLoss=lossTime;coolUntil=Math.max(coolUntil,lossTime+coolMinutes*MIN);if(coolUntil>now){observation=true;reviewRequired=true;}}if(consecutive>=maxStreak&&lossTime>0){coolUntil=Math.max(coolUntil,lossTime+coolMinutes*MIN);if(coolUntil>now){observation=true;reviewRequired=true;}}if(lossLocked)coolUntil=lossUntil;if(countLocked||lossLocked){observation=true;reviewRequired=true;}}}
  public String block(long now,boolean forLink){roll(now);if(clockUnsafe)return "기기시간 이상 · 잠금";if(!complete())return "사전 계획 미설정";if(countLocked)return "일일 매매 횟수 한도";if(lossLocked)return "일일 손실 한도";if(now<coolUntil)return "손실 후 냉각";if(observation||reviewRequired)return "관찰 전용 · 자기점검 필요";if(attestedDay!=currentDay)return "실제 거래기록 확인 필요";if(!forLink&&alerts>=maxAlerts)return "통합 소리 한도";return "";}
  public boolean resume(long now,boolean attested,boolean checked){roll(now);if(!attested||!checked||!complete()||clockUnsafe||now<coolUntil||countLocked||lossLocked)return false;attestedDay=currentDay;observation=false;reviewRequired=false;return true;}
  public void pause(){observation=true;reviewRequired=true;}
  public boolean violation(int lev,double margin){return complete()&&(lev>maxLev||margin>maxMargin);}
 }
}
