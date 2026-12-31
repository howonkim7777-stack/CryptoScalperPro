package com.quantradar.gold;
import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;

public final class RadarStore {
 private static RadarStore instance;
 public static synchronized RadarStore get(Context c){if(instance==null)instance=new RadarStore(c.getApplicationContext());return instance;}
 public final Market[] market=new Market[12];public final AtomicFile file;public Data d;public String diskError="",network="대기";public long started,received,serverOffset;public int reconnects;public boolean online,monitorActive;public volatile boolean uiVisible;public long packets,previews,confirmedEvals,dChecks,restCalls,diskWrites,cpuStart;public boolean dirty;public int subscribedMask;public final boolean[] exitTrack=new boolean[12],studyTrack=new boolean[12];
 private RadarStore(Context c){file=new AtomicFile(new File(c.getFilesDir(),"radar-v1.dat"));d=new Data();if(file.getBaseFile().exists())try(ObjectInputStream in=new ObjectInputStream(file.openRead())){d=(Data)in.readObject();if(d.modelWatches==null){File pre=new File(c.getFilesDir(),"radar-v1-pre103.dat");if(!pre.exists()){try(InputStream src=file.openRead();FileOutputStream out=new FileOutputStream(pre)){byte[] b=new byte[8192];int n;while((n=src.read(b))!=-1)out.write(b,0,n);out.getFD().sync();}catch(IOException e){pre.delete();throw e;}}}d.migrate();}catch(Exception e){diskError="저장 파일 읽기 실패: "+e.getClass().getSimpleName();}for(int i=0;i<12;i++)market[i]=new Market(SYMBOLS[i]);}
 public synchronized boolean save(){if(!diskError.isEmpty())return false;FileOutputStream f=null;try{f=file.startWrite();ObjectOutputStream o=new ObjectOutputStream(f);o.writeObject(d);o.flush();file.finishWrite(f);dirty=false;diskWrites++;return true;}catch(Exception e){if(f!=null)file.failWrite(f);diskError="저장 실패: "+e.getClass().getSimpleName();return false;}}
 public long now(){return System.currentTimeMillis()+serverOffset;}
 public static final class Data implements Serializable {
  private static final long serialVersionUID=1L;
  public Ledger108.Config ledger;public Power107.Config upgrade;public Settings settings=new Settings();public Trend105.State[] trends;public Trend105.Episode[][] immediate;public ArrayList<Trend105.Change> trendEvents;public Watch[][] watches=new Watch[12][2];public Channel[][] channels=new Channel[12][2];public int[][] masks=new int[12][2];public long[] lastBoundary=new long[12];public Watch[][][] modelWatches;public long[][][] alertTimes;public long[] evaluatedVersion;public long seq=0;public ArrayList<Event> events=new ArrayList<>();public ArrayList<Virtual> virtual=new ArrayList<>();public ArrayList<Trade> trades=new ArrayList<>();public ArrayList<Asset> assets=new ArrayList<>();
  Data(){for(int i=0;i<12;i++)for(int j=0;j<2;j++){watches[i][j]=new Watch();channels[i][j]=new Channel();}migrate();}
  public void migrate(){Strategy103.normalize(settings);if(upgrade==null){upgrade=new Power107.Config();upgrade.bLegacy=settings.profiles[1].approach;upgrade.previousMonitor=settings.monitor.clone();}if(settings.radar==null)settings.radar=new Trend105.Config();
   if(ledger==null){ledger=new Ledger108.Config();upgrade.guard.migrate108();} Assets109.migrate(this);
   if(trends==null){trends=new Trend105.State[12];for(int i=0;i<12;i++)trends[i]=new Trend105.State();}
   if(immediate==null){immediate=new Trend105.Episode[12][2];for(int i=0;i<12;i++)for(int j=0;j<2;j++)immediate[i][j]=new Trend105.Episode();}
   if(trendEvents==null)trendEvents=new ArrayList<>();
   for(Virtual v:virtual)if(v.early==null)v.early=new double[2];for(Event e:events){if(e.reaction==null)e.reaction=new double[7];}
   if(modelWatches==null){modelWatches=new Watch[12][2][MODELS.length];for(int i=0;i<12;i++)for(int j=0;j<2;j++)for(int k=0;k<MODELS.length;k++)modelWatches[i][j][k]=new Watch();}
   if(alertTimes==null)alertTimes=new long[12][2][4];else if(alertTimes[0][0].length<4)for(int i=0;i<12;i++)for(int j=0;j<2;j++)alertTimes[i][j]=Arrays.copyOf(alertTimes[i][j],4);if(evaluatedVersion==null)evaluatedVersion=new long[12];
   // #102 shared watches/channels/history are retained verbatim. A shared old preparation has no reliable per-model identity; never give the new model inherited notification lead.
  }
 }
 public void updateGuard(long now){
  Power107.Guard g=d.upgrade.guard;g.roll(now);Assets109.limits(d,now);int n=0,consecutive=0;double pnl=0;long loss=0;
  ArrayList<Trade> closed=new ArrayList<>();for(Trade t:d.trades){if(Power107.day(t.entryTime)==g.currentDay)n++;if(t.closed&&t.exitTime>0&&Power107.day(t.exitTime)==g.currentDay){closed.add(t);pnl+=Ledger108.pnl(t);}}
  closed.sort(Comparator.comparingLong(t->t.exitTime));for(Trade t:closed){if(Ledger108.pnl(t)<0){consecutive++;loss=Math.max(loss,t.exitTime);}else consecutive=0;}
  g.update(now,n,pnl,consecutive,loss); if(g.maxLoss>0&&Assets109.observedLoss(d,now,pnl)<=-g.maxLoss){g.lossLocked=true;g.lossUntil=Ledger108.next(now);g.coolUntil=g.lossUntil;g.observation=true;g.reviewRequired=true;}
 }
 public void changeMonitor(int i,boolean on){if(d.settings.monitor[i]==on)return;d.settings.monitor[i]=on;d.upgrade.monitor(i,on);d.lastBoundary[i]=0;market[i].lastClosedEval=0;market[i].preview=null;market[i].immediate=null;if(on)market[i].lastEvent=0;save();}
 public void guardAudit(String note){Watch w=new Watch();Event e=new Event(++d.seq,System.currentTimeMillis(),"GUARD",0,"보호",w,null,0,0,note);e.models="GUARD";e.legacy=false;e.modelVersion=d.settings.configVersion;d.events.add(e);dirty=true;}
 public static final class Event implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,time,posted,prepare,lead;public String symbol,stage,note,models;public int dir,score,available;public double price,eta;public long modelVersion,group,prepId,detectLead=-1,notifyTime;public int minLeadSeconds,criterion;public boolean alertEligible,alertSent,legacy=true;public String alertReason="",prepSnapshot="",snapshot="",indicatorSnapshot="",trendSnapshot="";public long exchangeEvent,receiveTime,evaluationTime,notifyApiTime;public double[] reaction=new double[7];public int reactionMask;public long reactionLast;public double reactionMfe,reactionMae;
  Event(long id,long time,String sym,int dir,String stage,Watch w,Eval e,double p,int mask,String note){this.id=id;this.time=time;symbol=sym;this.dir=dir;this.stage=stage;this.note=note;posted=w.posted;prepare=w.start;lead=posted>0?Math.max(0,(time-posted)/1000):-1;score=e==null?0:e.score[dir];available=e==null?0:e.available[dir];eta=e==null?Double.NaN:e.eta[dir];price=p;models=RadarCore.models(mask);}
 }
 public static final class Trade implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,entryTime,exitTime,signal;public String source="",raw="",externalId="",marginMode="";public int pnlMode=0;public boolean costKnown=false;public double roi=Double.NaN,maxOi=Double.NaN;public String symbol="",note="";public int dir=1,lev=2,guardCheck;public double entry,exit,margin,qty,tp=2.5,sl=2.5,fee,funding,realized;public boolean closed,alertTp,alertSl,alertWeak,alertTrail;public double peakPrice;
 }
 public static final class Asset implements Serializable {
  private static final long serialVersionUID=1L;
  public String date;public double balance,netDeposit;Asset(String d,double b,double n){date=d;balance=b;netDeposit=n;}
 }
 public static String direction(int d){return d==0?"LONG":"SHORT";}
 public Event event(int i,int d,String stage,Eval e,int mask,String note,long now){Watch w=this.d.watches[i][d];Event event=new Event(++this.d.seq,now,SYMBOLS[i],d,stage,w,e,market[i].price,mask,note);this.d.events.add(event);return event;}
 public Event modelEvent(int i,int d,int model,String stage,Watch w,Eval e,String note,long now,boolean eligible,boolean sent,String reason,long group){Event ev=new Event(++this.d.seq,now,SYMBOLS[i],d,stage,w,e,market[i].price,1<<model,note);ev.legacy=false;ev.modelVersion=w.version>0?w.version:this.d.settings.configVersion;ev.group=group;ev.prepId=w.id;ev.detectLead=w.start>0?Math.max(0,(now-w.start)/1000):-1;ev.minLeadSeconds=this.d.settings.minLead*60;ev.criterion=Strategy103.limit(this.d.settings,model);ev.alertEligible=eligible;ev.alertSent=sent;ev.notifyTime=sent?now:0;ev.alertReason=reason;ev.prepSnapshot=w.prepReason;int f=Strategy103.family(model);if(e!=null){StringBuilder b=new StringBuilder();if(f>=0){for(Strategy103.Condition c:e.required[d][f])b.append(c.name).append("=").append(c.value).append(" [").append(c.criterion).append("]; ");if(f==3)b.append("DIF=").append(e.dRaw).append(",DEA=").append(e.dDea).append(",Hist=").append(e.dHist).append(",ATR=").append(e.dAtr).append(",EMA=").append(e.dEma).append(",RSI=").append(e.dRsi);}else b.append("공통 ").append(e.score[d]).append("/").append(e.available[d]);ev.snapshot=b.toString();}if(e!=null){StringBuilder all=new StringBuilder();for(int j=0;j<NAMES.length;j++)all.append(NAMES[j]).append("=").append(e.actual[d][j]).append(" [").append(this.d.settings.threshold[j]).append("] ").append(e.value[d][j]).append("; ");ev.indicatorSnapshot=all.toString();}this.d.events.add(ev);return ev;}
}
