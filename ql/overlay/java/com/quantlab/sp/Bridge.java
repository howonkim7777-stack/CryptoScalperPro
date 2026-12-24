package com.quantlab.sp;
import android.content.*;
import org.json.*;
import com.quantlab.paper.*;
public final class Bridge {
 public static SharedPreferences pref(Context c){return c.getSharedPreferences("sp_v071",0);}
 public static boolean desired(Context c){JSONObject s=Upgrade122.state(pref(c));return s.optBoolean("running")&&!s.optBoolean("systemStopped");}
 public static void channels(Context c){TradeAlerts125.channels(c);}
 public static void initialize(Context c)throws Exception{Strategy123.migrate(c,pref(c));}
 public static void control(Context c,int mode)throws Exception{synchronized(Upgrade122.class){SharedPreferences p=pref(c);if(mode==1){initialize(c);Strategy123.mode(p,false);}JSONObject s=Upgrade122.state(p);if(mode==1){s.put("running",true).put("systemStopped",false).put("allowEntries",true).put("autoOperate",true);p.edit().putBoolean("networkSafetyPause",false).apply();}else if(mode==0)s.put("allowEntries",false);else s.put("running",false).put("allowEntries",false).put("autoOperate",false).put("systemStopped",true);if(!p.edit().putString("state",s.toString()).commit())throw new java.io.IOException("SP 저장 실패");}}
 public static ModuleSnapshot snapshot(Context c){SharedPreferences p=pref(c);ModuleSnapshot s=ModuleSnapshot.from("SP",Upgrade122.state(p));s.last=p.getLong("engineLastOk",0);s.status=Watchdog125.status(c);s.active=LabRuntime.active(0);return s;}
}
