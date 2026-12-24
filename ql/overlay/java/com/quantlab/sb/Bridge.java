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
}
