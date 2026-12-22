package com.scalper.pro;
import android.content.*;
import org.json.*;
import java.io.IOException;
import java.util.*;
/** Public confirmed multi-timeframe data. Failed requests preserve prior state, never fabricate samples. */
final class L2Market {
 static final long M=L2Signal.M,Q=L2Signal.Q,H=L2Signal.H,F=L2Signal.F;
 static final Map<String,JSONArray> oiCache=new java.util.concurrent.ConcurrentHashMap<>();
 static final Map<String,Long> oiFetch=new java.util.concurrent.ConcurrentHashMap<>();
 static L2Signal.Frame frame(JSONArray raw,long tf,long now)throws Exception{
  int n=0;while(n<raw.length()&&raw.getJSONArray(n).getLong(0)+tf<=now)n++;
  long[] t=new long[n];double[] o=new double[n],h=new double[n],l=new double[n],c=new double[n];
  for(int i=0;i<n;i++){JSONArray k=raw.getJSONArray(i);t[i]=k.getLong(0);o[i]=k.getDouble(1);h[i]=k.getDouble(2);l[i]=k.getDouble(3);c[i]=k.getDouble(4);}
  if(n==0||t[n-1]+tf!=now/tf*tf)throw new IOException("최신 확정봉 미수신");
  return new L2Signal.Frame(tf,t,o,h,l,c);
 }
 static JSONArray oi(Context ctx,String name,String prefix)throws Exception{
  long now=System.currentTimeMillis();JSONArray old=oiCache.get(name);if(old!=null&&now-oiFetch.getOrDefault(name,0L)<60000)return old;
  JSONArray a=new JSONArray(BinanceNetwork.get(ctx,"/futures/data/openInterestHist?symbol="+name+"&period=5m&limit=96",prefix));
  oiCache.put(name,a);oiFetch.put(name,now);return a;
 }
 static double oiAt(JSONArray a,long time){if(a==null)return Double.NaN;double found=Double.NaN;for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&x.optLong("timestamp")==time){double v=x.optDouble("sumOpenInterest",Double.NaN);if(!Double.isFinite(v)||v<=0||Double.isFinite(found)&&v!=found)return Double.NaN;found=v;}}return found;}
 static final class Data {
  final L2Signal.Frame f,h,q;final L2Signal.Decision decision,display;final long minute,minuteClose,analyzedAt;long analysisMs;final double price;final JSONArray oi;final double recent,old;final boolean oiOK;
  Data(L2Signal.Frame f,L2Signal.Frame h,L2Signal.Frame q,JSONArray one,JSONArray oi,long now)throws Exception{
   this.f=f;this.h=h;this.q=q;this.oi=oi;analyzedAt=now;
   JSONArray k=null;for(int i=one.length()-1;i>=0;i--){JSONArray a=one.getJSONArray(i);if(a.getLong(0)+M<=now){k=a;break;}}
   if(k==null)throw new IOException("1분 확정봉 없음");minute=k.getLong(0);minuteClose=minute+M;price=k.getDouble(4);
   if(minuteClose!=now/M*M||!Double.isFinite(price)||price<=0)throw new IOException("1분 확정봉 지연");
   decision=L2Signal.decide(f,h,q,minute);display=L2Signal.decide(f,h,q,(minuteClose/Q)*Q);
   recent=oiAt(oi,minute-15*M);old=oiAt(oi,minute-75*M);oiOK=L2Signal.oiAllowed(recent,old);
  }
  JSONObject snapshot(String name)throws JSONException{
   JSONObject c=new JSONObject();L2Signal.Decision d=display;c.put("name",name);c.put("price",price);c.put("updated",analyzedAt);c.put("analysisMs",analysisMs);c.put("signalAt",decision.dir==0?0:decision.signal);c.put("fillBarClose",minuteClose);c.put("bar1",minute);c.put("state",d.state==2?"K1 준비":d.state==1?"J1 추세":"진입 금지");
   c.put("regime",d.state==0?"중립":d.d4>0?"LONG":d.d4<0?"SHORT":"중립");c.put("d4",d.d4);c.put("d1",d.d1);c.put("d15",d.d15);c.put("adx",d.adx);c.put("atr4",d.atr);c.put("atrRatio",d.ratio);c.put("prepAt",d.prep);c.put("prepUntil",d.prep==0?0:d.prep+12*H);c.put("entryAt",d.confirm);c.put("upper",d.upper);c.put("lower",d.lower);c.put("bar4",d.exitAt);c.put("signal",d.dir>0?"LONG":d.dir<0?"SHORT":"관망");c.put("marketOk",d.dir!=0);
   c.put("why",d.state==2?"K1 · 1h 방향/15m 돌파 대기":d.state==1?"J1 · 4h 20봉 돌파 대기":"횡보·불확실 · 신규진입 금지");
   long label=(minuteClose/(5*M))*5*M-15*M;double r=oiAt(oi,label),o=oiAt(oi,label-60*M);if(Double.isFinite(r)&&Double.isFinite(o)&&o>0){c.put("oiPct",100*(r/o-1));c.put("oiTime",label);}
   JSONArray history=new JSONArray();for(int i=Math.max(0,f.adx.length-24);i<f.adx.length;i++)history.put(f.adx[i]);c.put("adxSeries",history);
   JSONArray oh=new JSONArray();if(oi!=null)for(int i=0;i<oi.length();i++){JSONObject x=oi.optJSONObject(i);if(x!=null&&x.optLong("timestamp")<=label){double v=x.optDouble("sumOpenInterest");if(Double.isFinite(v)&&v>0){JSONObject z=new JSONObject();z.put("t",x.optLong("timestamp"));z.put("v",v);oh.put(z);}}}c.put("oiSeries",oh);
   c.put("oiDecisionOk",oiOK);if(Double.isFinite(recent)&&Double.isFinite(old)&&old>0)c.put("oiDecisionPct",100*(recent/old-1));
   L2Diagnostics.annotate(c,f,h,q,d,(minuteClose/Q)*Q);
   return c;
  }
 }
 static Data read(Context ctx,String name,String prefix)throws Exception{return read(ctx,name,prefix,false);}
 static Data read(Context ctx,String name,String prefix,boolean oiRequired)throws Exception{
  long began=System.currentTimeMillis();
  JSONArray r4=BinanceNetwork.klines(ctx,name,"4h",501,prefix),r1=BinanceNetwork.klines(ctx,name,"1h",501,prefix),r15=BinanceNetwork.klines(ctx,name,"15m",501,prefix);
  JSONArray o=oiCache.get(name);if(oiRequired)try{o=oi(ctx,name,prefix+"OI");}catch(Exception ignored){o=null;}
  JSONArray one=BinanceNetwork.klines(ctx,name,"1m",3,prefix);long now=System.currentTimeMillis();
  Data d=new Data(frame(r4,F,now),frame(r1,H,now),frame(r15,Q,now),one,o,now);d.analysisMs=now-began;return d;
 }
}

