package com.scalper.pro;
import android.content.*;
import android.os.*;
import org.json.*;
public class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
  if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
  try{
   JSONObject state=new JSONObject(context.getSharedPreferences("v071",0).getString("state","{}"));
   if(Build.VERSION.SDK_INT>=35)return; // Android 15 forbids dataSync FGS launches from BOOT_COMPLETED.
   if(state.optBoolean("autoOperate",false)&&state.optBoolean("running",false)&&!state.optBoolean("systemStopped",false)){
    Intent service=new Intent(context,AnalysisService.class);
    if(Build.VERSION.SDK_INT>=26)context.startForegroundService(service);else context.startService(service);
   }
  }catch(Exception ignored){}
 }
}