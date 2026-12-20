package com.scalper.pro;
import android.content.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class L2Reset {
 static boolean ready(SharedPreferences p){return p.getBoolean("l2_reset_done",false);}
 static JSONObject fresh()throws JSONException{
  JSONObject s=new JSONObject();s.put("initialEquity",100);s.put("cash",100);s.put("highWater",100);s.put("dayStartEquity",100);s.put("grossWins",0);s.put("grossLosses",0);s.put("closed",0);s.put("wins",0);s.put("maxDrawdown",0);s.put("running",false);s.put("allowEntries",false);s.put("autoOperate",false);s.put("systemStopped",false);s.put("leverage",2);s.put("maxPositions",4);s.put("maxSame",6);s.put("perMargin",.05);s.put("totalMargin",.8);s.put("dailyGuard",true);s.put("oiEnabled",false);
  for(String key:new String[]{"fixedTpEnabled","fixedSlEnabled","emergencyStop","trailingEnabled","atrTpEnabled","atrSlEnabled"})s.put(key,false);
  for(String key:new String[]{"positions","trades","equityCurve","asset122","marketSnapshot"})s.put(key,new JSONArray());
  for(String key:new String[]{"daily122","swingSignals","l2Cooldown"})s.put(key,new JSONObject());
  return s;
 }
 static void reset(Context c,SharedPreferences p)throws Exception{
  synchronized(Upgrade122.class){
   long t=System.currentTimeMillis();JSONObject old=new JSONObject();old.put("backupTime",t);old.put("state",Upgrade122.state(p));JSONObject prefs=new JSONObject();for(Map.Entry<String,?> e:p.getAll().entrySet())if(!e.getKey().equals("state"))prefs.put(e.getKey(),e.getValue());old.put("preferences",prefs);
   File folder=new File(c.getFilesDir(),"l2_backups");if(!folder.exists()&&!folder.mkdirs())throw new IOException("백업 폴더 생성 실패");
   File dest=new File(folder,"SwingBlue_backup_"+t+".json");try(FileOutputStream out=new FileOutputStream(dest)){out.write(old.toString(2).getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
   if(!p.edit().clear().putLong("swing_epoch",t).putBoolean("l2_reset_done",true).putBoolean("v122_bypass",true).putString("l2_backup",dest.getName()).putString("state",fresh().toString()).commit())throw new IOException("초기화 저장 실패 · 백업 유지");
  }
 }
}
