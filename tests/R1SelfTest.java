package com.scalper.pro;
import org.json.*;
import java.util.*;
import java.io.*;
import android.content.*;
final class R1SelfTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static final class Pref implements SharedPreferences {
  final Map<String,Object> m=new HashMap<>();
  public Map<String,?> getAll(){return new HashMap<>(m);}
  public String getString(String k,String d){return (String)m.getOrDefault(k,d);}
  public boolean getBoolean(String k,boolean d){return (Boolean)m.getOrDefault(k,d);}
  public Editor edit(){return new Editor(){final Map<String,Object> put=new HashMap<>();final Set<String> remove=new HashSet<>();
   public Editor putString(String k,String v){put.put(k,v);return this;}public Editor putBoolean(String k,boolean v){put.put(k,v);return this;}public Editor remove(String k){remove.add(k);return this;}
   public boolean commit(){for(String k:remove)m.remove(k);m.putAll(put);return true;}
  };}
 }
 public static void main(String[] args)throws Exception{
  Ema2099.Config r=Ema2099.Config.preset("R1"),a=Ema2099.Config.preset("A");
  check(r.lev==2&&r.slope==.30&&r.depth==1.25&&r.adx==25&&r.window==240&&r.tp==.05&&r.sl==.03,"R1 parameters");
  for(int d:new int[]{1,-1}){
   check(Ema2099.slopeType(d,d*.30,d*.31,r.slope,r.weak,r.weakOn)==1,"R1 A boundary");
   check(Ema2099.slopeType(d,d*.10,d*.09,r.slope,r.weak,r.weakOn)==0,"R1 B disabled");
   check(Ema2099.slopeType(d,d*.10,d*.09,a.slope,a.weak,a.weakOn)==2,"legacy B enabled");
  }
  check(!Ema2099.pullbackPass(r,false,true)&&Ema2099.pullbackPass(r,true,false)&&Ema2099.pullbackPass(a,false,true),"R1 ATR only");
  check(!Ema2099.recoveryPass(r,true,false)&&!Ema2099.recoveryPass(r,false,true)&&Ema2099.recoveryPass(r,true,true)&&Ema2099.recoveryPass(a,true,false),"strict recovery");
  for(String n:new String[]{"BTC","ETH","XRP","SOL","BNB","TRX"})check(Ema2099.autoSymbol(r,n+"USDT"),"core "+n);
  for(String n:new String[]{"DOGE","ADA","LINK","AVAX","LTC","XLM"})check(!Ema2099.autoSymbol(r,n+"USDT")&&Ema2099.autoSymbol(a,n+"USDT"),"observe "+n);
  JSONObject s=new JSONObject().put("strategy123","CUSTOM").put("leverage",3).put("slope123",.21).put("depth123",.75).put("fixedTpRoe",.072).put("stopRoe",.021).put("perMargin",.17).put("totalMargin",.68).put("maxPositions",4).put("cash",87.90).put("blockedUntil",1234).put("running",true).put("entryMode124","MANUAL").put("positions",new JSONArray().put(new JSONObject().put("n","BTCUSDT").put("e",100))).put("trades",new JSONArray().put(new JSONObject().put("p",-1))).put("sessionGeneration123",7).put("consumed123_BTCUSDT",222);
  s.put("schema123",1).put("schema124",1);
  JSONObject original=new JSONObject(s.toString());long now=1800000000000L;
  Strategy123.migrate128State(s,now,true);
  check(s.optDouble("cash")==100&&s.optJSONArray("positions").length()==0&&s.optJSONArray("trades").length()==0&&s.optLong("blockedUntil")==0&&s.optLong("testStart128")==now&&!s.optBoolean("running")&&"AUTO".equals(s.optString("entryMode124"))&&!s.has("consumed123_BTCUSDT"),"reset account safely");
  check(s.optDouble("perMargin")==.1&&s.optDouble("totalMargin")==.4&&s.optInt("maxPositions")==3&&s.optDouble("stopRoe")==.03&&Strategy123.config(s).riskA,"R1 risk");
  JSONObject copy=new JSONObject(s.toString());Strategy123.migrate128State(s,now+1000,true);check(copy.similar(s),"idempotent");
  Strategy123.selectState(s,"CUSTOM");check(s.optInt("leverage")==3&&s.optDouble("slope123")==.21&&s.optDouble("perMargin")==.17&&s.optDouble("totalMargin")==.68&&s.optDouble("stopRoe")==.021&&Strategy123.config(s).weakOn,"restore custom");
  Strategy123.selectState(s,"R1");check(s.optDouble("perMargin")==.1&&s.optDouble("stopRoe")==.03,"restore R1");
  Strategy123.selectState(s,"ORIGINAL128");check(s.optDouble("fixedTpRoe")==.072&&s.optDouble("depth123")==.75,"restore original");
  Strategy123.migrate128State(original,now,false);check(original.optDouble("cash")==87.90&&original.optJSONArray("trades").length()==1&&original.optJSONArray("positions").length()==1&&original.optLong("blockedUntil")==1234,"restored historical state not reset again");
  File dir=java.nio.file.Files.createTempDirectory("r1-backup").toFile();Pref pref=new Pref();pref.m.put("state",new JSONObject().put("schema123",1).put("schema124",1).put("strategy123","CUSTOM").put("cash",87.9).put("closed",1).put("trades",new JSONArray().put(new JSONObject().put("p",-12.1))).put("positions",new JSONArray()).toString());
  pref.m.put("v124_outageCount",8L);pref.m.put("v124_reconnectCount",6L);pref.m.put("v122_bypass",true);JSONObject prior=new JSONObject(pref.getString("state","{}"));Context bad=new Context(){public File getFilesDir(){return new File(dir,"nonexistent/subdir");}};
  boolean failed=false;try{Strategy123.migrate(bad,pref);}catch(IOException ex){failed=true;}check(failed&&prior.similar(new JSONObject(pref.getString("state","{}")))&&!pref.getBoolean("sp128ResetDone",false),"backup failure leaves data intact");
  Context good=new Context(){public File getFilesDir(){return dir;}};
  Strategy123.migrate(good,pref);JSONObject reset=new JSONObject(pref.getString("state","{}"));File backup=new File(dir,reset.getString("backup128"));check(backup.isFile()&&new JSONObject(java.nio.file.Files.readString(backup.toPath())).getJSONObject("state").similar(prior),"backup exact original state");
  check(reset.optDouble("cash")==100&&pref.getBoolean("sp128ResetDone",false),"real migration writes marker");check(!pref.m.containsKey("v124_outageCount")&&!pref.m.containsKey("v124_reconnectCount")&&Boolean.TRUE.equals(pref.m.get("v122_bypass")),"reset outage counters, preserve bypass");
  reset.put("cash",101);pref.m.put("state",reset.toString());Strategy123.migrate(good,pref);check(new JSONObject(pref.getString("state","{}")).optDouble("cash")==101&&dir.list().length==1,"no second reset");
  System.out.println("PASS R1 symmetric filters, 6 symbol scope, risk preset, idempotent reset, custom restore, preserve restored history");
 }
}
