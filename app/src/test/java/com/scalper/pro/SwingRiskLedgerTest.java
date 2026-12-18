package com.scalper.pro;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import android.content.SharedPreferences;
import java.lang.reflect.Proxy;

public class SwingRiskLedgerTest {
 static SharedPreferences pref(){
  return (SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),new Class[]{SharedPreferences.class},(proxy,method,args)->{
   if(method.getName().equals("getInt"))return args[1];throw new UnsupportedOperationException(method.getName());
  });
 }
 static JSONObject legacy()throws Exception{
  return new JSONObject("{\"cash\":100,\"fixedSlEnabled\":true,\"fixedSlRoe\":0.06,\"positions\":[{\"n\":\"ETHUSDT\",\"s\":\"SHORT\",\"e\":1428.31,\"q\":0.028005,\"m\":20,\"entryLeverage\":2,\"entryTime\":1000}]}");
 }
 @Test public void firstStopWithoutCounters()throws Exception{
  JSONObject s=legacy();JSONArray ps=s.getJSONArray("positions");JSONObject p=ps.getJSONObject(0);
  AnalysisService.updateMark(p,1473.93,2000);
  String why=AnalysisService.riskReason(s,p,1473.93);assertEquals("고정 ROE 손절",why);
  AnalysisService.close(s,ps,p,1473.93,2000,why,false,pref());
  assertEquals(0,ps.length());assertEquals(1,s.getInt("closed"));assertEquals(0,s.getInt("wins"));assertEquals(0,s.getDouble("grossWins"),0);
  JSONObject trade=s.getJSONArray("trades").getJSONObject(0);double pnl=trade.getDouble("p");assertTrue(pnl<0);
  assertEquals(-pnl,s.getDouble("grossLosses"),1e-9);assertEquals(100+pnl,s.getDouble("cash"),1e-9);
  assertTrue(s.getJSONObject("pendingRiskPrefs").getLong("ban_ETHUSDT_SHORT")>0);
  assertNotNull(new JSONObject(s.toString()));
 }
 @Test public void firstManualCloseWithProfit()throws Exception{
  JSONObject s=legacy();JSONArray ps=s.getJSONArray("positions");JSONObject p=ps.getJSONObject(0);
  AnalysisService.updateMark(p,1400,2000);AnalysisService.close(s,ps,p,1400,2000,"수동청산",false,pref());
  assertEquals(0,ps.length());assertEquals(1,s.getInt("wins"));assertTrue(s.getDouble("grossWins")>0);assertEquals(0,s.getDouble("grossLosses"),0);
 }
 @Test public void missingTotalsRecoverFromTrades()throws Exception{
  JSONObject s=new JSONObject("{\"cash\":100,\"closed\":2,\"wins\":1,\"trades\":[{\"p\":3},{\"p\":-2}]}");SwingRiskLedger.record(s,-1.5);
  assertEquals(3,s.getDouble("grossWins"),0);assertEquals(3.5,s.getDouble("grossLosses"),0);assertEquals(3,s.getInt("closed"));
 }
 @Test public void quoteValidationAndFreshness()throws Exception{
  assertEquals(1481.34,new AnalysisService.Quote(new JSONObject("{\"price\":\"1481.34\",\"time\":100000}"),100100).price,0);
  try{new AnalysisService.Quote(new JSONObject("{\"price\":\"1481.34\",\"time\":100000}"),131000);fail("stale quote accepted");}catch(java.io.IOException expected){}
 }
 @Test public void invalidPositionNotSilentlyClosed()throws Exception{
  JSONObject s=legacy();JSONArray ps=s.getJSONArray("positions");JSONObject p=ps.getJSONObject(0);p.put("m",0);
  try{AnalysisService.close(s,ps,p,1481.34,2000,"수동청산",false,pref());fail("invalid margin accepted");}catch(JSONException expected){}
  assertEquals(1,ps.length());assertEquals(100,s.getDouble("cash"),0);
 }
}
