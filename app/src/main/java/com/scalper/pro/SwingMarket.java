package com.scalper.pro;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.IOException;

final class SwingMarket {
 static final String PREF="swing_blue_v09";
 static final String[] WATCH={"BTCUSDT","ETHUSDT","XRPUSDT","BNBUSDT","SOLUSDT","TRXUSDT"};
 static final int WARMUP=500;
 static final double DEFAULT_GAP=.02;
 static double defaultGap(String symbol){switch(symbol){case "BTCUSDT":return .10;case "ETHUSDT":return .15;case "BNBUSDT":return .075;default:return .02;}}
 static double lower(double ema,double limit){return ema*(1-limit/100);}
 static double upper(double ema,double limit){return ema*(1+limit/100);}
 static double limit(SharedPreferences p,String symbol){double x=p.getFloat("swing_gap_"+symbol,(float)defaultGap(symbol));return Double.isFinite(x)&&x>=0&&x<=5?Math.round(x*1000000d)/1000000d:defaultGap(symbol);}
 static int exitPeriod(SharedPreferences p){return 99;}
 static boolean touch(SharedPreferences p){return true;}
 static final class Data {
  final long[] times;
  final double[] close,e20,e50,e90,e99;
  final int n,ref;
  final long minute,minuteClose;
  final double price,low,high,atr;
  Data(JSONArray five,JSONArray one,long now)throws Exception{
   int count=five.length()-1;if(count<400||one.length()<2)throw new IOException("확정봉 부족");
   times=new long[count];close=new double[count];
   for(int i=0;i<count;i++){JSONArray k=five.getJSONArray(i);times[i]=k.getLong(0);close[i]=k.getDouble(4);
    if(!Double.isFinite(close[i])||close[i]<=0||(i>0&&times[i]-times[i-1]!=SwingSignal.M5))throw new IOException("5분봉 불연속/가격 오류");
   }
   n=count-1;JSONArray m=one.getJSONArray(one.length()-2);
   minute=m.getLong(0);minuteClose=minute+SwingSignal.M1;price=m.getDouble(4);high=m.getDouble(2);low=m.getDouble(3);
   if(!SwingSignal.latest(times[n],now,SwingSignal.M5)||!SwingSignal.latest(minute,now,SwingSignal.M1))throw new IOException("최신 확정봉 갱신 대기");
   if(!Double.isFinite(price)||!Double.isFinite(low)||!Double.isFinite(high)||low<=0||price<low||price>high)throw new IOException("1분봉 가격 오류");
   double tr=0;for(int i=count-14;i<count;i++){JSONArray z=five.getJSONArray(i);double h=z.getDouble(2),l=z.getDouble(3);tr+=Math.max(h-l,Math.max(Math.abs(h-close[i-1]),Math.abs(l-close[i-1])));}atr=tr/14;
   e20=SwingSignal.ema(close,20);e50=SwingSignal.ema(close,50);e90=SwingSignal.ema(close,90);e99=SwingSignal.ema(close,99);
   int r=n;while(r>=0&&times[r]+SwingSignal.M5>minute)r--;if(r<1)throw new IOException("EMA 기준봉 부족");ref=r;
  }
  long barClose(int i){return times[i]+SwingSignal.M5;}
  int entryCross(int i){return SwingSignal.cross(e20[i-1],e99[i-1],e20[i],e99[i]);}
  int exitCross(int i,int period){double[] e=period==90?e90:e99;return SwingSignal.cross(e20[i-1],e[i-1],e20[i],e[i]);}
  double emaRef(){return e20[ref];}
  JSONObject snapshot(String symbol,SharedPreferences p)throws JSONException{
   JSONObject c=new JSONObject();c.put("name",symbol);c.put("price",price);c.put("change",100*(close[n]/close[n-1]-1));
   c.put("ema20",e20[n]);c.put("ema50",e50[n]);c.put("ema90",e90[n]);c.put("ema99",e99[n]);c.put("emaRef",emaRef());
   c.put("atr5",atr);c.put("gap20",SwingSignal.gap(price,emaRef()));c.put("gapLimit",limit(p,symbol));c.put("touchMode",touch(p));c.put("bar5",times[n]);c.put("bar1",minute);
   c.put("updated",System.currentTimeMillis());c.put("regime",e20[n]>e99[n]?"LONG":e20[n]<e99[n]?"SHORT":"중립");
   c.put("signal","관망");c.put("why","새 EMA20/99 교차 대기");return c;
  }
 }
 static Data read(Context c,String symbol,String prefix)throws Exception{return read(c,symbol,prefix,0);}
 static Data read(Context c,String symbol,String prefix,long recoverFrom)throws Exception{
  JSONArray five=BinanceNetwork.klines(c,symbol,"5m",WARMUP,prefix);
  long newest=five.getJSONArray(five.length()-1).getLong(0);
  if(recoverFrom>0&&recoverFrom<five.getJSONArray(350).getLong(0)){
   long start=(recoverFrom/SwingSignal.M5-500)*SwingSignal.M5;
   if(newest-start>30L*24*3600000L)throw new IOException("30일 초과 교차 복구 필요 · 준비 신호 보존");
   JSONArray all=new JSONArray();String base="/fapi/v1/klines?symbol="+symbol+"&interval=5m";
   for(long at=start;at<newest;){
    int count=(int)Math.min(1000,(newest-at)/SwingSignal.M5);
    JSONArray page=new JSONArray(BinanceNetwork.get(c,base+"&startTime="+at+"&endTime="+(newest-1)+"&limit="+count,prefix));
    if(page.length()!=count||page.getJSONArray(0).getLong(0)!=at)throw new IOException("복구 5분봉 불연속 · 준비 신호 보존");
    for(int j=0;j<count;j++)all.put(page.getJSONArray(j));at+=count*SwingSignal.M5;
   }
   all.put(five.getJSONArray(five.length()-1));five=all;
  }
  JSONArray one=BinanceNetwork.klines(c,symbol,"1m",3,prefix);
  return new Data(five,one,System.currentTimeMillis());
 }
 private SwingMarket(){}
}
