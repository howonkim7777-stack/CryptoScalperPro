package com.quantlab.paper;
import android.content.*;
import android.app.Service;
import java.io.File;
import java.util.concurrent.atomic.AtomicIntegerArray;
public final class LabRuntime {
 static final String[] NAMES={"SP","SB","CL"};
 static final Class<?>[] WORKERS={com.quantlab.sp.AnalysisService.class,com.quantlab.sb.AnalysisService.class,com.crosslab.swingauto.PaperService.class};
 static final Class<?>[] SCREENS={com.quantlab.sp.MainActivity.class,com.quantlab.sb.MainActivity.class,com.crosslab.swingauto.MainActivity.class};
 static final AtomicIntegerArray running=new AtomicIntegerArray(3);
 static int index(String name){for(int i=0;i<3;i++)if(WORKERS[i].getName().equals(name))return i;return -1;}
 public static boolean active(int i){return running.get(i)==1;}
 public static void workerUp(Service s){int i=index(s.getClass().getName());if(i>=0)running.set(i,1);}
 public static void workerDown(Service s){int i=index(s.getClass().getName());if(i>=0)running.set(i,0);}
 public static void request(Context c,Intent worker){int i=index(worker.getComponent().getClassName());if(i<0)throw new IllegalArgumentException("Unknown worker");c.startForegroundService(new Intent(c,LabService.class).putExtra("worker",i));}
 public static File dir(Context c,String module){File f=new File(c.getFilesDir(),module);if(!f.exists())f.mkdirs();return f;}
 public static SharedPreferences prefs(Context c){return c.getSharedPreferences("ql",0);}
 public static boolean desired(Context c,int i){try{return i==0?com.quantlab.sp.Bridge.desired(c):i==1?com.quantlab.sb.Bridge.desired(c):com.crosslab.swingauto.Bridge.desired(c);}catch(Exception e){prefs(c).edit().putString("error_"+i,e.toString()).apply();return false;}}
 public static void control(Context c,int i,int mode)throws Exception{if(i==0)com.quantlab.sp.Bridge.control(c,mode);else if(i==1)com.quantlab.sb.Bridge.control(c,mode);else com.crosslab.swingauto.Bridge.control(c,mode);if(mode==1)request(c,new Intent(c,WORKERS[i]));else if(mode<0)c.stopService(new Intent(c,WORKERS[i]));}
 public static void setBypass(Context c,boolean on){prefs(c).edit().putBoolean("bypass",on).apply();for(SharedPreferences p:new SharedPreferences[]{com.quantlab.sp.Bridge.pref(c),com.quantlab.sb.Bridge.pref(c)}){SharedPreferences.Editor ed=p.edit().putBoolean("v122_bypass",on);if(on)ed.putBoolean("networkSafetyPause",false);ed.apply();}com.crosslab.swingauto.Bridge.bypass(c,on);}
 public static void channels(Context c){com.quantlab.sp.Bridge.channels(c);com.quantlab.sb.Bridge.channels(c);com.crosslab.swingauto.Bridge.channels(c);}
 public static ModuleSnapshot snapshot(Context c,int i,int cl){if(i==0)return com.quantlab.sp.Bridge.snapshot(c);if(i==1)return com.quantlab.sb.Bridge.snapshot(c);return com.crosslab.swingauto.Bridge.snapshot(c,cl);}
}
