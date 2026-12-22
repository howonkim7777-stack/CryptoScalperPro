package com.scalper.pro;
import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
public class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
 if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
 if(!L2Reset.ready(context.getSharedPreferences(SwingMarket.PREF,0)))return;
 try{
 JSONObject state=new JSONObject(context.getSharedPreferences(SwingMarket.PREF,0).getString("state","{}"));
 if(!state.optBoolean("autoOperate",false)||!state.optBoolean("running",false)||state.optBoolean("systemStopped",false))return;
 if(Build.VERSION.SDK_INT<35){
 Intent service=new Intent(context,AnalysisService.class);
 if(Build.VERSION.SDK_INT>=26)context.startForegroundService(service);else context.startService(service);
 }else{
 // Android 15+ prohibits BOOT_COMPLETED launching a dataSync foreground service.
 // Do not falsely report successful restart: prompt a user-initiated resume.
 SwingWatchdog.schedule(context);
 SwingWatchdog.check(context);

 }
 }catch(Exception ignored){}
 }
}
