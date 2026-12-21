package com.scalper.pro;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class Upgrade131Test {
 @Test public void resetKeepsSettingsNotLedger()throws Exception{
  JSONObject before=L2Reset.fresh();before.put("cash",87);before.put("closed",9);before.put("leverage",3);before.put("perMargin",.2);before.put("maxSame",4);before.put("tradeMode131","MANUAL");before.put("fixedSlEnabled",true);before.put("fixedSlRoe",.034);before.put("running",true);before.put("oiEnabled",true);before.put("signalLog131",new JSONArray().put("log"));
  JSONObject after=L2Reset.preserveSettings(before);
  assertEquals(100,after.getDouble("cash"),0);assertEquals(0,after.getInt("closed"));assertFalse(after.getBoolean("running"));assertFalse(after.getBoolean("allowEntries"));assertEquals(3,after.getInt("leverage"));assertEquals(.2,after.getDouble("perMargin"),0);assertEquals(4,after.getInt("maxSame"));assertEquals("MANUAL",after.getString("tradeMode131"));assertTrue(after.getBoolean("fixedSlEnabled"));assertEquals(.034,after.getDouble("fixedSlRoe"),0);assertTrue(after.getBoolean("oiEnabled"));assertFalse(after.has("signalLog131"));assertTrue(L2Reset.keepPreference("ui131_tf"));assertTrue(L2Reset.keepPreference("lock_BTCUSDT"));assertTrue(L2Reset.keepPreference("v122_bypass"));assertFalse(L2Reset.keepPreference("v122_block_foo"));
 }
 @Test public void confirmedCacheRejectsHoleOrFuture()throws Exception{
  JSONArray a=new JSONArray();for(int i=0;i<4;i++)a.put(new JSONArray().put(i*60000L));
  assertTrue(BinanceNetwork.valid(a,4,60000,180000));assertFalse(BinanceNetwork.valid(a,4,60000,240000));assertFalse(BinanceNetwork.valid(a,4,60000,120000));a.put(2,new JSONArray().put(90000));assertFalse(BinanceNetwork.valid(a,4,60000,180000));
 }
 static L2Signal.Frame frame(long step,int n){long[] t=new long[n];double[] o=new double[n],h=new double[n],l=new double[n],c=new double[n];for(int i=0;i<n;i++){t[i]=i*step;double mid=100+i*.2;o[i]=mid-.1;c[i]=mid+.1;h[i]=mid+.5;l[i]=mid-.5;}return new L2Signal.Frame(step,t,o,h,l,c);}
 @Test public void diagnosticsAreSameConfirmedData()throws Exception{
  int n=160;long t=n*L2Signal.F;L2Signal.Frame f=frame(L2Signal.F,n),h=frame(L2Signal.H,n*4),q=frame(L2Signal.Q,n*16);
  L2Signal.Decision d=L2Signal.decide(f,h,q,t);
  JSONObject o=new JSONObject();L2Diagnostics.annotate(o,f,h,q,d,t);
  JSONArray a=o.getJSONArray("atrRatioSeries");assertEquals(100*d.ratio,a.getJSONObject(a.length()-1).getDouble("v"),1e-10);assertEquals(d.upper,o.getDouble("jUpper"),1e-10);assertEquals(d.lower,o.getDouble("jLower"),1e-10);assertEquals(L2Signal.ext(f.h,n,20,true),o.getDouble("jNextUpper"),1e-10);assertEquals(t,o.getLong("bar4"));assertEquals(d.dir,L2Signal.decide(f,h,q,t).dir);
 }
 @Test public void defaultAutoAndExplicitManual()throws Exception{assertEquals("AUTO",AnalysisService.mode(new JSONObject()));assertEquals("MANUAL",AnalysisService.mode(new JSONObject().put("tradeMode131","MANUAL")));assertEquals("AUTO",AnalysisService.mode(new JSONObject().put("tradeMode131","invalid")));}
 @Test public void exactMinuteBoundary()throws Exception{
  int n=150;long t=n*L2Signal.F;L2Signal.Frame f=frame(L2Signal.F,n),h=frame(L2Signal.H,n*4),q=frame(L2Signal.Q,n*16);
  JSONArray minute=new JSONArray().put(new JSONArray().put(t-L2Signal.M).put(100).put(101).put(99).put(100));
  L2Market.Data d=new L2Market.Data(f,h,q,minute,null,t);assertEquals(t,d.minuteClose);assertEquals(t-L2Signal.M,d.decision.signal);
  try{new L2Market.Data(f,h,q,minute,null,t+L2Signal.M);fail("stale candle accepted");}catch(java.io.IOException expected){}
 }
}
