package com.scalper.pro;
import android.content.SharedPreferences;
import android.content.Context;
import java.io.*;
import org.json.*;
import java.util.*;

/** Persistent preset and migration; all actual trading remains paper-only. */
final class Strategy123 {
 static final String ID="ema2099v1";
 static final String[] EXIT_KEYS={"fixedTpEnabled","fixedSlEnabled","fixedTpRoe","fixedSlRoe","stopRoe","trailingEnabled","trailingActivation","trailingRoe","atrEnabled","atrMult","emaExitEnabled","ema2099Exit","macdCrossExit","macdZeroExit","ema2050Exit124","macdZeroExit124","atrTrailExit"};
 static Ema2099.Config config(JSONObject s){
  String m=s.optString("strategy123","A");
  if(!"CUSTOM".equals(m))return Ema2099.Config.preset(m);
  return new Ema2099.Config(m,Math.max(1,s.optInt("leverage",2)),s.optDouble("slope123",.15),s.optDouble("weakSlope124",.05),s.optDouble("approach124",.25),s.optDouble("depth123",1.5),Math.max(1,s.optInt("window123",240)),s.optDouble("adx123",20),s.optDouble("fixedTpRoe",.06),s.optDouble("fixedSlRoe",.025),s.optBoolean("slopeOn123",true),s.optBoolean("adxOn123",true),s.optBoolean("weakOn128",true),s.optBoolean("approachOn128",true),s.optBoolean("strictRecovery128",false),s.optBoolean("coreOnly128",false),s.optBoolean("riskA128",false));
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
  Ema2099.Config c=Ema2099.Config.preset(m);s.put("strategy123",c.mode).put("leverage",c.lev).put("slope123",c.slope).put("weakSlope124",c.weak).put("approach124",c.approach).put("depth123",c.depth).put("window123",c.window).put("adx123",c.adx).put("slopeOn123",true).put("adxOn123",true);
  s.put("fixedTpEnabled",true).put("fixedSlEnabled",true).put("fixedTpRoe",c.tp).put("fixedSlRoe",c.sl);if(!s.has("stopRoe")||"R1".equals(m))s.put("stopRoe",c.sl);
  s.put("weakOn128",c.weakOn).put("approachOn128",c.approachOn).put("strictRecovery128",c.strictRecovery).put("coreOnly128",c.coreOnly).put("riskA128",c.riskA);
  if("R1".equals(m))s.put("maxPositions",3).put("perMargin",.10).put("totalMargin",.40);
  for(String k:new String[]{"trailingEnabled","atrEnabled","emaExitEnabled","ema2099Exit","macdCrossExit","macdZeroExit","ema2050Exit124","macdZeroExit124","atrTrailExit"})s.put(k,false);
 }
 static void migrate(Context ctx,SharedPreferences p)throws Exception{
  synchronized(Upgrade122.class){
   JSONObject s=Upgrade122.state(p);if(s.optInt("schema123",0)==1){migrate124(p,s);migrate128(ctx,p);return;}
   JSONArray a=s.optJSONArray("positions");if(a!=null)for(int i=0;i<a.length();i++){
    JSONObject pos=a.getJSONObject(i);if(!pos.has("exit123"))pos.put("exit123",exits(s,true));if(!pos.has("strategy123"))pos.put("strategy123","LEGACY");if(!pos.has("entryLeverage"))pos.put("entryLeverage",s.optInt("leverage",2));
   }
   preset(s,"A");s.put("schema123",1).put("strategyStart123",System.currentTimeMillis());
   s.remove("marketSnapshot");s.remove("diagTime");s.remove("lastScan");
   // Require explicit restart after upgrade; preserve positions and past records.
   s.put("running",false).put("allowEntries",false);
   p.edit().putString("state",s.toString()).remove("readonlyMarket").remove("readonlyMarketTime").remove("manualRequest").remove("manualResult").remove("v122_close").commit();migrate124(p,s);migrate128(ctx,p);
  }
 }
 static void migrate124(SharedPreferences p,JSONObject s)throws JSONException{
  if(s.optInt("schema124")==1)return;
  s.put("priorSlope123",s.optDouble("slope123",.25)).put("slope123",.15).put("weakSlope124",.05).put("approach124",.25).put("entryMode124","AUTO").put("restoreCross124",true).put("ema2050Exit124",false).put("macdZeroExit124",false).put("schema124",1);
  JSONObject custom=s.optJSONObject("custom123");if(custom!=null){custom.put("priorSlope123",custom.optDouble("slope123",.25)).put("slope123",.15).put("weakSlope124",.05).put("approach124",.25).put("ema2050Exit124",false).put("macdZeroExit124",false);}
  JSONArray pos=s.optJSONArray("positions");if(pos!=null)for(int i=0;i<pos.length();i++){JSONObject x=pos.getJSONObject(i);JSONObject ex=x.optJSONObject("exit123");if(ex==null){ex=exits(s,true);x.put("exit123",ex);}if(!ex.has("stopRoe"))ex.put("stopRoe",s.optDouble("stopRoe",.025));}
  s.remove("marketSnapshot");s.remove("diagTime");s.remove("lastScan");s.put("running",false).put("allowEntries",false);
  p.edit().putString("state",s.toString()).remove("readonlyMarket").remove("readonlyMarketTime").remove("manualRequest").remove("manualResult").commit();
 }
 static final String[] PROFILE_KEYS={"leverage","maxPositions","perMargin","totalMargin","slope123","weakSlope124","approach124","depth123","window123","adx123","slopeOn123","adxOn123","weakOn128","approachOn128","strictRecovery128","coreOnly128","riskA128"};
 static JSONObject profile(JSONObject s)throws JSONException{
  JSONObject c=new JSONObject();for(String k:PROFILE_KEYS)if(s.has(k))c.put(k,s.get(k));for(String k:EXIT_KEYS)if(s.has(k))c.put(k,s.get(k));return c;
 }
 static void applyProfile(JSONObject s,JSONObject c)throws JSONException{
  if(c==null)return;for(String k:PROFILE_KEYS)if(c.has(k))s.put(k,c.get(k));for(String k:EXIT_KEYS)if(c.has(k))s.put(k,c.get(k));
  for(String k:new String[]{"weakOn128","approachOn128","strictRecovery128","coreOnly128","riskA128"})if(!c.has(k))s.put(k, k.equals("weakOn128")||k.equals("approachOn128"));
 }
 static void migrate128State(JSONObject s,long now,boolean reset)throws JSONException{
  if(s.optInt("schema128")==1)return;
  JSONObject before=effective(s),previous=profile(s);
  s.put("previousSettings128",previous).put("previousStrategy128",s.optString("strategy123","A"));
  JSONObject old=s.optJSONObject("custom123");
  if("CUSTOM".equals(s.optString("strategy123"))||old==null)s.put("custom123",new JSONObject(previous.toString()));
  else {JSONObject saved=new JSONObject(previous.toString());Iterator<String> keys=old.keys();while(keys.hasNext()){String k=keys.next();saved.put(k,old.get(k));}s.put("custom123",saved);}
  s.put("originalCustom128",new JSONObject(s.getJSONObject("custom123").toString()));
  preset(s,"R1");s.put("schema128",1).put("strategyRevision123",s.optLong("strategyRevision123")+1);
  if(reset){
   java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul"));cal.setTimeInMillis(now);if(cal.get(java.util.Calendar.HOUR_OF_DAY)<9)cal.add(java.util.Calendar.DAY_OF_MONTH,-1);cal.set(java.util.Calendar.HOUR_OF_DAY,9);cal.set(java.util.Calendar.MINUTE,0);cal.set(java.util.Calendar.SECOND,0);cal.set(java.util.Calendar.MILLISECOND,0);
   s.put("positions",new JSONArray()).put("trades",new JSONArray()).put("cash",100).put("initialEquity",100).put("dayStartEquity",100).put("dayStart",cal.getTimeInMillis()).put("highWater",100).put("sessionGeneration123",s.optLong("sessionGeneration123")+1).put("strategyStart123",now).put("testStart128",now).put("entryMode124","AUTO").put("running",false).put("systemStopped",true).put("autoOperate",false).put("allowEntries",false);
   for(String k:new String[]{"closed","wins","grossWins","grossLosses","lossStreak","cooldownUntil","blockedUntil","maxDrawdown","diagAnalyzed","diagTrend","diagRsi","diagEligible","diagEntered","diagLong124","diagShort124","diagTime","lastScan","lastEngineReset","engineResetCount"})s.put(k,0);
   for(String k:new String[]{"asset122","daily122","equityCurve","marketSnapshot","crossLog124","stats124"})s.remove(k);
   List<String> drop=new ArrayList<>();Iterator<String> it=s.keys();while(it.hasNext()){String k=it.next();if(k.startsWith("consumed123_"))drop.add(k);}for(String k:drop)s.remove(k);
  }
  recordChange(s,before);
 }
 static void migrate128(Context ctx,SharedPreferences p)throws Exception{
  JSONObject s=Upgrade122.state(p);if(s.optInt("schema128")==1)return;
  boolean reset=!p.getBoolean("sp128ResetDone",false);
  if(reset){
   JSONObject backup=new JSONObject().put("state",new JSONObject(s.toString()));JSONObject diag=new JSONObject();
   for(Map.Entry<String,?> e:p.getAll().entrySet())if(!"state".equals(e.getKey())&&(e.getKey().startsWith("v122_")||e.getKey().startsWith("v124_")||e.getKey().startsWith("lock_")||e.getKey().startsWith("ban_")||e.getKey().startsWith("loss_")||e.getKey().startsWith("engine")||e.getKey().startsWith("watch")||e.getKey().equals("serviceHeartbeat")))diag.put(e.getKey(),e.getValue());
   backup.put("diagnostics",diag).put("version","#127").put("backupTime",System.currentTimeMillis());
   File file=new File(ctx.getFilesDir(),"ScalperBefore128_"+System.currentTimeMillis()+".json");
   try(FileOutputStream f=new FileOutputStream(file)){f.write(backup.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));f.getFD().sync();}
   s.put("backup128",file.getName());
  }
  migrate128State(s,System.currentTimeMillis(),reset);
  SharedPreferences.Editor ed=p.edit().putString("state",s.toString()).putBoolean("sp128ResetDone",true);
  if(reset)for(String k:p.getAll().keySet())if(k.startsWith("ban_")||k.startsWith("loss_")||k.startsWith("lastSignal_")||k.startsWith("v122_block_")||k.startsWith("v122_seen_")||k.startsWith("engineNet")||k.equals("engineLastOk")||k.equals("engineSessionStart")||k.equals("serviceHeartbeat")||k.equals("serviceError")||k.equals("networkSafetyPause")||k.startsWith("v122_outage")||k.equals("v122_active")||k.equals("v122_lastTick")||k.equals("v122_lastOutage")||k.equals("v124_lastRecovery")||k.equals("v124_outageCount")||k.equals("v124_reconnectCount")||k.equals("engineActiveMillis")||k.equals("engineOutageTotalMillis")||k.equals("engineRetry")||k.startsWith("watch")||k.startsWith("manual")||k.equals("v122_close")||k.startsWith("readonlyMarket"))ed.remove(k);
  if(!ed.commit())throw new IOException("R1 이전 저장 실패");
 }
 static JSONObject effective(JSONObject s)throws JSONException{
  Ema2099.Config c=config(s);JSONObject j=exits(s,false);return j.put("mode",c.mode).put("lev",c.lev).put("slope",c.slope).put("weak",c.weak).put("approach",c.approach).put("depth",c.depth).put("window",c.window).put("adx",c.adx).put("slopeOn",c.slopeOn).put("adxOn",c.adxOn).put("weakOn",c.weakOn).put("approachOn",c.approachOn).put("strictRecovery",c.strictRecovery).put("coreOnly",c.coreOnly).put("riskA",c.riskA).put("perMargin",s.optDouble("perMargin",.2)).put("totalMargin",s.optDouble("totalMargin",.8)).put("maxPositions",s.optInt("maxPositions",4));
 }
 static void recordChange(JSONObject s,JSONObject before)throws JSONException{
  JSONArray a=s.optJSONArray("strategyHistory124");if(a==null)a=new JSONArray();a.put(new JSONObject().put("time",System.currentTimeMillis()).put("before",before).put("after",effective(s)));s.put("strategyHistory124",a);
 }
 static String effectiveLabel(JSONObject s){Ema2099.Config c=config(s);if(!"CUSTOM".equals(c.mode))return label(c.mode);for(String m:new String[]{"A","B","C"}){Ema2099.Config x=Ema2099.Config.preset(m);if(c.lev==x.lev&&c.slope==x.slope&&c.weak==x.weak&&c.approach==x.approach&&c.depth==x.depth&&c.window==x.window&&c.adx==x.adx&&c.tp==x.tp&&c.sl==x.sl&&c.slopeOn&&c.adxOn&&c.weakOn==x.weakOn&&c.approachOn==x.approachOn&&c.strictRecovery==x.strictRecovery&&c.coreOnly==x.coreOnly)return "사용자 지정 ("+label(m)+" 진입값 동일)";}return "사용자 지정";}
 static boolean manual(JSONObject s){return "MANUAL".equals(s.optString("entryMode124","AUTO"));}
 static void mode(SharedPreferences p,boolean manual)throws JSONException{synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);String next=manual?"MANUAL":"AUTO",old=s.optString("entryMode124","AUTO");if(!next.equals(old)){JSONArray a=s.optJSONArray("modeHistory128");if(a==null)a=new JSONArray();a.put(new JSONObject().put("time",System.currentTimeMillis()).put("before",old).put("after",next));s.put("modeHistory128",a);}s.put("entryMode124",next).put("strategyRevision123",s.optLong("strategyRevision123")+1);p.edit().putString("state",s.toString()).remove("manualRequest").commit();}}
 static void markStartIfOff(SharedPreferences p)throws JSONException{synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);if(!s.optBoolean("restoreCross124",true)){s.put("strategyStart123",System.currentTimeMillis());p.edit().putString("state",s.toString()).commit();}}}
 static void restoration(SharedPreferences p,boolean on)throws JSONException{synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);s.put("restoreCross124",on);if(!on)s.put("strategyStart123",System.currentTimeMillis());s.put("strategyRevision123",s.optLong("strategyRevision123")+1);p.edit().putString("state",s.toString()).commit();}}
 static void select(SharedPreferences p,String mode)throws JSONException{
  synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);JSONObject before=effective(s);selectState(s,mode);s.put("strategyRevision123",s.optLong("strategyRevision123")+1);recordChange(s,before);p.edit().putString("state",s.toString()).commit();}
 }
 static void selectState(JSONObject s,String mode)throws JSONException{
  String old=s.optString("strategy123","A");
  if("CUSTOM".equals(old))s.put("custom123",profile(s));
  if("CUSTOM".equals(mode)||"ORIGINAL128".equals(mode)){JSONObject c=s.optJSONObject("ORIGINAL128".equals(mode)?"originalCustom128":"custom123");applyProfile(s,c);s.put("strategy123","CUSTOM");s.put("custom123",profile(s));}
  else {if("R1".equals(old)&&!"R1".equals(mode)){JSONObject prev=s.optJSONObject("previousSettings128");if(prev!=null)for(String k:new String[]{"maxPositions","perMargin","totalMargin","stopRoe"})if(prev.has(k))s.put(k,prev.get(k));}preset(s,mode);}
 }
 static final String[] CONFIG_KEYS={"schema123","schema124","schema128","backup128","testStart128","previousSettings128","previousStrategy128","originalCustom128","modeHistory128","weakOn128","approachOn128","strictRecovery128","coreOnly128","riskA128","strategy123","strategyRevision123","strategyStart123","custom123","entryMode124","restoreCross124","strategyHistory124","weakSlope124","approach124","slope123","depth123","window123","adx123","slopeOn123","adxOn123","ema2099Exit","macdCrossExit","macdZeroExit","ema2050Exit124","macdZeroExit124","atrTrailExit"};
 static void custom(SharedPreferences p,String k,Object v)throws JSONException{
  synchronized(Upgrade122.class){JSONObject s=Upgrade122.state(p);JSONObject before=effective(s);s.put("strategy123","CUSTOM").put(k,v);s.put("strategyRevision123",s.optLong("strategyRevision123")+1);

   s.put("custom123",profile(s));recordChange(s,before);p.edit().putString("state",s.toString()).commit();}
 }
 static String label(String m){return "R1".equals(m)?"R1 · 검증형 기본":"A".equals(m)?"A형 수익 우선":"B".equals(m)?"B형 빠른 진입":"C".equals(m)?"C형 비용 안정":"CUSTOM".equals(m)?"사용자 지정":"기존 전략";}
 static List<Ema2099.Bar> bars(JSONArray a,long now)throws JSONException{
  ArrayList<Ema2099.Bar> out=new ArrayList<>();
  for(int i=0;i<a.length();i++){JSONArray z=a.getJSONArray(i);long end=z.getLong(6)+1;if(end<=now)out.add(new Ema2099.Bar(z.getLong(0),end,z.getDouble(2),z.getDouble(3),z.getDouble(4)));}return out;
 }
 static JSONObject snapshot(String name,JSONArray k5,JSONArray k15,JSONObject s,long now)throws JSONException{
  List<Ema2099.Bar> b5=bars(k5,now),b15=bars(k15,now);
  Ema2099.Config c=config(s);Ema2099.Result r=Ema2099.evaluate(b5,b15,c,now,Math.max(s.optLong("testStart128",0),s.optBoolean("restoreCross124",true)?0:s.optLong("strategyStart123",0)));
  JSONObject j=new JSONObject();j.put("name",name).put("updated",now).put("strategy123",c.mode).put("revision123",s.optLong("strategyRevision123")).put("signal",r.side>0?"LONG":r.side<0?"SHORT":"관망");
  if(b5.size()>=2){double x=b5.get(b5.size()-1).c,prev=b5.get(b5.size()-2).c;j.put("price",x).put("change",100*(x/prev-1));}
  j.put("autoScope128",Ema2099.autoSymbol(c,name)).put("weakOn128",c.weakOn).put("approachOn128",c.approachOn).put("strictRecovery128",c.strictRecovery).put("recoveryDirection128",r.recoveryDirection).put("recoveryEma128",r.recoveryEma).put("bar5",r.bar5).put("bar15",r.bar15).put("cross123",r.cross).put("signal123",r.signal).put("expires123",r.expires).put("active123",r.active).put("valid123",r.valid).put("marketOk",r.ready(now)).put("why",r.reason);
  put(j,"ema20_15",r.ema20);put(j,"ema99_15",r.ema99);put(j,"adx",r.adx);put(j,"slope123",r.slope);put(j,"prevSlope124",r.prevSlope);put(j,"crossSlope124",r.crossSlope);put(j,"crossPrevSlope124",r.crossPrevSlope);put(j,"maxSlope124",r.maxSlope);put(j,"approachDistance124",r.approachDistance);put(j,"atr15",r.atr);put(j,"crossAtr123",r.crossAtr);put(j,"advance123",r.advance);put(j,"depth123",r.depth);
  j.put("advanceOk123",r.advanceOk).put("depthOk123",r.depthOk).put("slopeOk123",r.slopeOk).put("adxOk123",r.adxOk).put("recovered123",r.recovered);
  JSONArray sh=new JSONArray();for(double[] h:r.slopeHistory)sh.put(new JSONObject().put("time",(long)h[0]).put("slope",h[1]));j.put("slopeHistory124",sh).put("slopeType124",r.slopeType).put("atrDepthOk124",r.atrDepthOk).put("approachOk124",r.approachOk).put("firstAdvance124",r.firstAdvance).put("firstDepth124",r.firstDepth).put("firstApproach124",r.firstApproach).put("firstSlope124",r.firstSlope).put("firstAdx124",r.firstAdx).put("firstRecovery124",r.firstRecovery).put("firstSignal124",r.firstSignal).put("weakSlope124",c.weak).put("targetApproach124",c.approach);
  j.put("targetDepth123",c.depth).put("targetSlope123",c.slope).put("targetAdx123",c.adx).put("slopeOn123",c.slopeOn).put("adxOn123",c.adxOn);
  return j;
 }
 static void put(JSONObject j,String k,double v)throws JSONException{if(Double.isFinite(v))j.put(k,v);}
 static boolean ready(JSONObject c,long now){long sig=c.optLong("signal123");return c.optBoolean("valid123")&&c.optBoolean("active123")&&sig>0&&now>=sig&&now<=c.optLong("expires123")&&now<c.optLong("bar5")+2*Ema2099.M5&&now<c.optLong("bar15")+2*Ema2099.M15;}
}
