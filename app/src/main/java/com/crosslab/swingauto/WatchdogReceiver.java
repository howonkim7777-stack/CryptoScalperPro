package com.crosslab.swingauto;
import android.app.*;
import android.content.*;
import android.os.SystemClock;
/** Inexact OS alarm survives ordinary process death, never pretends to survive force stop. */
public final class WatchdogReceiver extends BroadcastReceiver {
 static PendingIntent pi(Context c){return PendingIntent.getBroadcast(c,102,new Intent(c,WatchdogReceiver.class).setAction("com.crosslab.WATCHDOG"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 static void schedule(Context c){
  long now=System.currentTimeMillis();long until=60000-now%60000;
  c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+Math.max(5000,until),pi(c));
 }
 static void cancel(Context c){c.getSystemService(AlarmManager.class).cancel(pi(c));}
 @Override public void onReceive(Context c,Intent i){if(!Alerts.prefs(c).getBoolean("expected",false))return;Alerts.channels(c);Alerts.evaluate(c);schedule(c);}
}
