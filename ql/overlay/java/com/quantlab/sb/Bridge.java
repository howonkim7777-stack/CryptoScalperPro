package com.quantlab.sb;
import android.content.*;
import org.json.*;
import com.quantlab.paper.*;
public final class Bridge {
 public static SharedPreferences pref(Context c){return c.getSharedPreferences("sb_swing_blue_v09",0);}
 public static boolean desired(Context c){JSONObject s=Upgrade122.state(pref(c));return L2Reset.ready(pref(c))&&s.optBoolean("running")&&!s.optBoolean("systemStopped");}
 public static void channels(Context c){SwingAlerts.channels(c);}
 public static void initialize(Context c)throws Exception{if(!L2Reset.ready(pref(c)))L2Reset.reset(c,pref(c));}
 public static void control(Context c,int mode)throws Exception{synchronized(Upgrade122.class){SharedPreferences p=pref(c);if(mode==1)initialize(c);JSONObject s=Upgrade122.state(p);if(mode==1){s.put("tradeMode131","AUTO").put("running",true).put("systemStopped",false).put("allowEntries",true).put("autoOperate",true);p.edit().putBoolean("networkSafetyPause",false).apply();}else if(mode==0)s.put("allowEntries",false);else s.put("running",false).put("allowEntries",false).put("autoOperate",false).put("systemStopped",true);if(!p.edit().putString("state",s.toString()).commit())throw new java.io.IOException("SB 저장 실패");}}
 public static ModuleSnapshot snapshot(Context c){SharedPreferences p=pref(c);ModuleSnapshot s=ModuleSnapshot.from("SB",Upgrade122.state(p));s.ready=L2Reset.ready(p);s.last=p.getLong("engineLastOk",0);s.status=SwingWatchdog.status(c);s.active=LabRuntime.active(1);return s;}
 public static JSONObject riskConfig(Context c){JSONObject s=Upgrade122.state(pref(c));JSONObject o=new JSONObject();try{o.put("protected",s.optBoolean("ql103Protected",true)).put("cap",Lab103Risk.cap(s.optDouble("ql103Cap",.03))).put("research",s.optBoolean("ql103ResearchEnabled",true)).put("positions",s.optJSONArray("positions")==null?new JSONArray():s.optJSONArray("positions"));}catch(Exception ignored){}return o;}
 public static void riskConfig(Context c,String key,Object value)throws Exception{synchronized(Upgrade122.class){SharedPreferences p=pref(c);JSONObject s=Upgrade122.state(p);if(!s.has("cash"))initialize(c);s=Upgrade122.state(p);if(key.equals("cap"))s.put("ql103Cap",Lab103Risk.cap(((Number)value).doubleValue()));else if(key.equals("protected"))s.put("ql103Protected",value);else if(key.equals("research"))s.put("ql103ResearchEnabled",value);else throw new IllegalArgumentException("설정");if(!p.edit().putString("state",s.toString()).commit())throw new java.io.IOException("SB 저장 실패");}}
 public static JSONObject research(Context c){JSONObject b=Upgrade122.state(pref(c)).optJSONObject("ql103Research");return b==null?new JSONObject():b;}
 public static String[] researchNames(){return Lab103Signal.NAMES.clone();}
}
