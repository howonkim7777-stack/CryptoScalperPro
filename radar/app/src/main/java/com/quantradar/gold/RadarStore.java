package com.quantradar.gold;
import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import static com.quantradar.gold.RadarCore.*;

public final class RadarStore {
 private static RadarStore instance;
 public static synchronized RadarStore get(Context c){if(instance==null)instance=new RadarStore(c.getApplicationContext());return instance;}
 public final Market[] market=new Market[12];public final AtomicFile file;public Data d;public String diskError="",network="대기";public long started,received,serverOffset;public int reconnects;public boolean online,monitorActive;
 private RadarStore(Context c){file=new AtomicFile(new File(c.getFilesDir(),"radar-v1.dat"));d=new Data();if(file.getBaseFile().exists())try(ObjectInputStream in=new ObjectInputStream(file.openRead())){d=(Data)in.readObject();}catch(Exception e){diskError="저장 파일 읽기 실패: "+e.getClass().getSimpleName();}for(int i=0;i<12;i++)market[i]=new Market(SYMBOLS[i]);}
 public synchronized boolean save(){if(!diskError.isEmpty())return false;FileOutputStream f=null;try{f=file.startWrite();ObjectOutputStream o=new ObjectOutputStream(f);o.writeObject(d);o.flush();file.finishWrite(f);return true;}catch(Exception e){if(f!=null)file.failWrite(f);diskError="저장 실패: "+e.getClass().getSimpleName();return false;}}
 public long now(){return System.currentTimeMillis()+serverOffset;}
 public static final class Data implements Serializable {
  private static final long serialVersionUID=1L;
  public Settings settings=new Settings();public Watch[][] watches=new Watch[12][2];public Channel[][] channels=new Channel[12][2];public int[][] masks=new int[12][2];public long[] lastBoundary=new long[12];public long seq=0;public ArrayList<Event> events=new ArrayList<>();public ArrayList<Virtual> virtual=new ArrayList<>();public ArrayList<Trade> trades=new ArrayList<>();public ArrayList<Asset> assets=new ArrayList<>();
  Data(){for(int i=0;i<12;i++)for(int j=0;j<2;j++){watches[i][j]=new Watch();channels[i][j]=new Channel();}}
 }
 public static final class Event implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,time,posted,prepare,lead;public String symbol,stage,note,models;public int dir,score,available;public double price,eta;
  Event(long id,long time,String sym,int dir,String stage,Watch w,Eval e,double p,int mask,String note){this.id=id;this.time=time;symbol=sym;this.dir=dir;this.stage=stage;this.note=note;posted=w.posted;prepare=w.start;lead=posted>0?Math.max(0,(time-posted)/1000):-1;score=e==null?0:e.score[dir];available=e==null?0:e.available[dir];eta=e==null?Double.NaN:e.eta[dir];price=p;models=RadarCore.models(mask);}
 }
 public static final class Trade implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,entryTime,exitTime,signal;public String symbol="",note="";public int dir=1,lev=2;public double entry,exit,margin,qty,tp=2.5,sl=2.5,fee,funding,realized;public boolean closed,alertTp,alertSl,alertWeak;
 }
 public static final class Asset implements Serializable {
  private static final long serialVersionUID=1L;
  public String date;public double balance,netDeposit;Asset(String d,double b,double n){date=d;balance=b;netDeposit=n;}
 }
 public static String direction(int d){return d==0?"LONG":"SHORT";}
 public Event event(int i,int d,String stage,Eval e,int mask,String note,long now){Watch w=this.d.watches[i][d];Event event=new Event(++this.d.seq,now,SYMBOLS[i],d,stage,w,e,market[i].price,mask,note);this.d.events.add(event);return event;}
}
