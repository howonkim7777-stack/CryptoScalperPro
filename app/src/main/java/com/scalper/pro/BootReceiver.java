package com.scalper.pro;
import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
public class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
 if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
 try{
 JSONObject state=new JSONObject(context.getSharedPreferences("v071",0).getString("state","{}"));
 if(!state.optBoolean("autoOperate",false)||!state.optBoolean("running",false)||state.optBoolean("systemStopped",false))return;
 if(Build.VERSION.SDK_INT<35){
 Intent service=new Intent(context,AnalysisService.class);
 if(Build.VERSION.SDK_INT>=26)context.startForegroundService(service);else context.startService(service);
 }else{
 // Preserve explicit resume on Android 15+; do not claim the service has restarted.
 TradeAlerts125.channels(context);Watchdog125.check(context);Watchdog125.schedule(context);

 }
 }catch(Exception ignored){}
 }
}
