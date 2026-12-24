package com.quantlab.paper;
import android.content.*;
public final class LabBoot extends BroadcastReceiver {
 @Override public void onReceive(Context c,Intent i){if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))return;if(!LabRuntime.prefs(c).getBoolean("boot",false))return;for(int m=0;m<3;m++)if(LabRuntime.desired(c,m))try{LabRuntime.request(c,new Intent(c,LabRuntime.WORKERS[m]));}catch(Exception e){LabRuntime.prefs(c).edit().putString("error_"+m,e.toString()).apply();}}
}
