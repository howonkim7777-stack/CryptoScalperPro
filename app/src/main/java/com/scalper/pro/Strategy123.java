package com.scalper.pro;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Persistent preset and migration; all actual trading remains paper-only. */
final class Strategy123 {
 static final String ID="ema2099v1";
 static final String[] EXIT_KEYS={"fixedTpEnabled","fixedSlEnabled","fixedTpRoe","fixedSlRoe","stopRoe","trailingEnabled","trailingActivation","trailingRoe","atrEnabled","atrMult","emaExitEnabled","ema2099Exit","macdCrossExit","macdZeroExit","atrTrailExit"};
 static Ema2099.Config config(JSONObject s){
  String m=s.optString("strategy123","A");
  if(!"CUSTOM".equals(m))return Ema2099.Config.preset(m);
  return new Ema2099.Config(m,Math.max(1,s.optInt("leverage",2)),s.optDouble("slope123",.25),s.optDouble("depth123",1.5),Math.max(1,s.optInt("window123",240)),s.optDouble("adx123",20),s.optDouble("fixedTpRoe",.06),s.optDouble("fixedSlRoe",.025),s.optBoolean("slopeOn123",true),s.optBoolean("adxOn123",true));
 }
 static JSONObject exits(JSONObject s,boolean legacy)throws JSONException{
  JSONObject x=new JSONObject();
  for(String k:EXIT_KEYS)if(s.has(k))x.put(k,s.get(k));
  if(legacy){
   // Preserve defaults as they were interpreted by the prior service, including keys absent in old backups.
   x.put("fixedTpEnabled",s.optBoolean("fixedTpEnabled",false)).put("fixedSlEnabled",s.optBoolean("fixedSlEnabled",false));
   x.put("fixedTpRoe",Math.max(.001,Math.min(.10,s.optDouble("fixedTpRoe",.02)))).put("fixedSlRoe",Math.max(.001,Math.min(.05,s.optDouble("fixedSlRoe",.015))));
   x.put("stopRoe",s.optDouble("stopRoe",.015)).put("trailingEnabled",s.optBoolean("trailingEnabled",true)).put("trailingActivation",s.optDouble("trailingActivation",.04)).put("trailingRoe",s.optDouble("trailingRoe",.02));
   x.put("atrEnabled",s.optBoolean("atrEnabled",false)).put("emaExitEnabled",s.optBoolean("emaExitEnabled",false));
   x.put("macdCrossExit",true).put("macdZeroExit",true).put("legacy",true);
  }
  return x;
 }
 static void preset(JSONObject s,String m)throws JSONException{
  Ema2099.Config c=Ema2099.Config.preset(m);s.put("strategy123",c.mode).put("leverage",c.lev).put("slope123",c.slope).put("depth123",c.depth).put("window123",c.window).put("adx123",c.adx).put("slopeOn123",true).put("adxOn123",true);
  s.put("fixedTpEnabled",true).put("fixedSlEnabled",true).put("fixedTpRoe",c.tp).put("fixedSlRoe",c.sl).put("stopRoe",c.sl);
  for(String k:new String[]{"trailingEnabled","atrEnabled","emaExitEnabled","ema2099Exit","macdCrossExit","macdZeroExit","atrTrailExit"})s.put(k,false);
 }
 static void migrate(SharedPreferences p)throws JSONException{
  synchronized(Upgrade122.class){
   JSONObject s=Upgrade122.state(p);if(s.optInt("schema123",0)==1)return;
   JSONArray a=s.optJSONArray("positions");if(a!=null)for(int i=0;i<a.length();i++){
    JSONObject pos=a.getJSONObject(i);if(!pos.has("exit123"))pos.put("exit123",exits(s,true));if(!pos.has("strategy123"))pos.put("strategy123","LEGACY");if(!pos.has("entryLeverage"))pos.put("entryLeverage",s.optInt("leverage",2));
   }
   preset(s,"A");s.put("schema123",1).put("strategyStart123",System.currentTimeMillis());
   s.remove("marketSnapshot");s.remove("diagTime");s.remove("lastScan");
   // Require explicit restart after upgrade; preserve positions and past records.
   s.put("running",false).put("allowEntries",false);
   p.edit().putString("state",s.toString()).remove("readonlyMarket").remove("readonlyMarketTime").remove("manualRequest").remove("manualResult").remove("v122_close").commit();
  }
 }
 static void select(SharedPreferences p,String mode)throws JSONException{
  synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);if("CUSTOM".equals(mode)){JSONObject c=s.optJSONObject("custom123");if(c!=null){Iterator<String> keys=c.keys();while(keys.hasNext()){String k=keys.next();s.put(k,c.get(k));}}s.put("strategy123","CUSTOM");}else preset(s,mode);s.put("strategyRevision123",s.optLong("strategyRevision123")+1);p.edit().putString("state",s.toString()).commit();}
 }
 static final String[] CONFIG_KEYS={"strategy123","strategyRevision123","strategyStart123","custom123","slope123","depth123","window123","adx123","slopeOn123","adxOn123","ema2099Exit","macdCrossExit","macdZeroExit","atrTrailExit"};
 static void custom(SharedPreferences p,String k,Object v)throws JSONException{
  synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);s.put("strategy123","CUSTOM").put(k,v);s.put("strategyRevision123",s.optLong("strategyRevision123")+1);
   if("fixedSlRoe".equals(k))s.put("stopRoe",v);
   JSONObject c=new JSONObject();for(String key:new String[]{"leverage","slope123","depth123","window123","adx123","slopeOn123","adxOn123"})if(s.has(key))c.put(key,s.get(key));for(String key:EXIT_KEYS)if(s.has(key))c.put(key,s.get(key));s.put("custom123",c);p.edit().putString("state",s.toString()).commit();}
 }
 static String label(String m){return "A".equals(m)?"A형 수익 우선":"B".equals(m)?"B형 빠른 진입":"C".equals(m)?"C형 비용 안정":"CUSTOM".equals(m)?"사용자 지정":"기존 전략";}
 static List<Ema2099.Bar> bars(JSONArray a,long now)throws JSONException{
  ArrayList<Ema2099.Bar> out=new ArrayList<>();
  for(int i=0;i<a.length();i++){JSONArray z=a.getJSONArray(i);long end=z.getLong(6)+1;if(end<=now)out.add(new Ema2099.Bar(z.getLong(0),end,z.getDouble(2),z.getDouble(3),z.getDouble(4)));}return out;
 }
 static JSONObject snapshot(String name,JSONArray k5,JSONArray k15,JSONObject s,long now)throws JSONException{
  List<Ema2099.Bar> b5=bars(k5,now),b15=bars(k15,now);
  Ema2099.Config c=config(s);Ema2099.Result r=Ema2099.evaluate(b5,b15,c,now,s.optLong("strategyStart123",0));
  JSONObject j=new JSONObject();j.put("name",name).put("updated",now).put("strategy123",c.mode).put("revision123",s.optLong("strategyRevision123")).put("signal",r.side>0?"LONG":r.side<0?"SHORT":"관망");
  if(b5.size()>=2){double x=b5.get(b5.size()-1).c,prev=b5.get(b5.size()-2).c;j.put("price",x).put("change",100*(x/prev-1));}
  j.put("bar5",r.bar5).put("bar15",r.bar15).put("cross123",r.cross).put("signal123",r.signal).put("expires123",r.expires).put("active123",r.active).put("valid123",r.valid).put("marketOk",r.ready(now)).put("why",r.reason);
  put(j,"ema20_15",r.ema20);put(j,"ema99_15",r.ema99);put(j,"adx",r.adx);put(j,"slope123",r.slope);put(j,"atr15",r.atr);put(j,"crossAtr123",r.crossAtr);put(j,"advance123",r.advance);put(j,"depth123",r.depth);
  j.put("advanceOk123",r.advanceOk).put("depthOk123",r.depthOk).put("slopeOk123",r.slopeOk).put("adxOk123",r.adxOk).put("recovered123",r.recovered);
  j.put("targetDepth123",c.depth).put("targetSlope123",c.slope).put("targetAdx123",c.adx).put("slopeOn123",c.slopeOn).put("adxOn123",c.adxOn);
  return j;
 }
 static void put(JSONObject j,String k,double v)throws JSONException{if(Double.isFinite(v))j.put(k,v);}
 static boolean ready(JSONObject c,long now){long sig=c.optLong("signal123");return c.optBoolean("valid123")&&c.optBoolean("active123")&&sig>0&&now>=sig&&now<sig+60000&&now<=c.optLong("expires123")+59999;}
}
