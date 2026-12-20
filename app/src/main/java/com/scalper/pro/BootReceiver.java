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
 String channel="swing_blue_restart";
 if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(channel,"Swing Blue 재부팅 후 재개 안내",NotificationManager.IMPORTANCE_HIGH);((NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(c);}
 Intent open=new Intent(context,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
 PendingIntent tap=PendingIntent.getActivity(context,884,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 Notification.Builder n=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,channel):new Notification.Builder(context);
 n.setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Swing Blue 자동운영 재개 필요").setContentText("Android 정책으로 재부팅 후 자동 시작이 제한됩니다. 눌러서 모의운영을 재개하세요.").setContentIntent(tap).setAutoCancel(true);
 ((NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE)).notify(884,n.build());
 }
 }catch(Exception ignored){}
 }
}