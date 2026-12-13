package com.scalper.pro;
import android.content.*;
import android.os.*;
import org.json.JSONObject;
/** Best-effort reboot recovery; Android may defer foreground service starts. */
public class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
  if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
  try{
   JSONObject state=new JSONObject(context.getSharedPreferences("v071",0).getString("state","{}"));
   if(!state.optBoolean("autoOperation",true)||!state.optBoolean("bootResume",true))return;
   if(!state.optBoolean("running",false))return;
   Intent service=new Intent(context,AnalysisService.class);
   if(Build.VERSION.SDK_INT>=26)context.startForegroundService(service);else context.startService(service);
  }catch(Exception e){context.getSharedPreferences("v071",0).edit().putString("bootError",e.toString()).apply();}
 }
}