package com.scalper.pro;
import android.app.*;
import android.content.*;
import android.media.AudioAttributes;

import android.os.Build;
import android.provider.Settings;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Stable platform channels. No trading logic; notification errors never interrupt the engine. */
final class SwingAlerts {
 static final String PREF="sb_alerts";
 static final String[] IDS={"service_status","long_entry","short_entry","take_profit","stop_loss","manual_exit","auto_exit","emergency_exit","engine_error","hourly_warning","engine_recovered","network_error","network_recovered"};
 static final String[] NAMES={"정상 감시·매매","LONG 진입","SHORT 진입","익절 청산","손절 청산","수동 청산","기타 자동 청산","비상 손절","비정상 작동","매시간 반복 경고","정상 복구","통신 장애","통신 복구"};
 static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,0);}
 static NotificationManager manager(Context c){return c.getSystemService(NotificationManager.class);}
 static void channels(Context c){
  NotificationManager n=manager(c);
  
  for(int i=0;i<IDS.length;i++){
   String id=IDS[i];if(n.getNotificationChannel(id)!=null)continue;
   NotificationChannel ch=new NotificationChannel(id,NAMES[i],QuietAlertPolicy.trade(i)?NotificationManager.IMPORTANCE_HIGH:NotificationManager.IMPORTANCE_LOW);
   ch.setDescription(i==0?"실행 유지용 · 무음 · 상태줄 표시는 Android 설정에 따름":"SWING BLUE 모의매매 · 사용자 소리 및 진동 지정 가능");
   ch.setShowBadge(QuietAlertPolicy.trade(i));
   ch.enableVibration(QuietAlertPolicy.trade(i));
   if(!QuietAlertPolicy.trade(i))ch.setSound(null,null);
   else ch.setSound(sound(c,id),new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
   n.createNotificationChannel(ch);
  }
 }
 static android.net.Uri sound(Context c,String channel){
  String name;
  switch(channel){case "long_entry":name="sb_long";break;case "short_entry":name="sb_short";break;case "take_profit":name="sb_profit";break;case "stop_loss":name="sb_loss";break;case "manual_exit":case "auto_exit":name="sb_exit";break;case "engine_recovered":case "network_recovered":name="sb_recovery";break;default:name="sb_warning";}
  return android.net.Uri.parse("android.resource://"+c.getPackageName()+"/raw/"+name);
 }
 // Explicit user opt-in: launch platform sound picker for a single channel. Existing channel
 // settings are never rewritten; raw resource defaults apply to newly created categories.
 static PendingIntent tap(Context c){Intent i=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);return PendingIntent.getActivity(c,721,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static Notification ongoing(Context c){channels(c);return new Notification.Builder(c,"service_status").setGroup("quiet-service").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY).setSmallIcon(R.drawable.ic_trade_small).setContentTitle("SWING BLUE · PAPER TRADING").setContentText("모의매매 상시 감시 · 실제 주문 없음").setContentIntent(tap(c)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE).build();}
 static String stamp(long time){SimpleDateFormat f=new SimpleDateFormat("HH:mm:ss",Locale.KOREA);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));return f.format(new Date(time));}
 static String num(double n){return String.format(Locale.US,"%.6f",n);}
 static boolean enabled(Context c,String id){
  SharedPreferences p=prefs(c);
  if((id.equals("long_entry")||id.equals("short_entry"))&&!p.getBoolean("all_entry",true))return false;
  if(Arrays.asList("take_profit","stop_loss","manual_exit","auto_exit","emergency_exit").contains(id)&&!p.getBoolean("all_exit",true))return false;
  return QuietAlertPolicy.trade(Arrays.asList(IDS).indexOf(id))&&p.getBoolean(id,true);
 }
 static boolean send(Context c,String channel,String tag,String title,String body,long when,boolean test){
  try{
   channels(c);
   if(!QuietAlertPolicy.mayPost(Arrays.asList(IDS).indexOf(channel),enabled(c,channel),true,test))return false;
   NotificationManager nm=manager(c);
   if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return false;
   if(!nm.areNotificationsEnabled()||nm.getNotificationChannel(channel).getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
   Notification n=new Notification.Builder(c,channel).setSmallIcon(R.drawable.ic_trade_small).setContentTitle((test?"[TEST] ":"")+"SWING BLUE · 모의매매").setContentText(title).setStyle(new Notification.BigTextStyle().bigText(title+"\n"+body)).setContentIntent(tap(c)).setWhen(when).setShowWhen(true).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_EVENT).setOnlyAlertOnce(true).build();
   nm.notify(tag,125,n);return true;
  }catch(Exception e){prefs(c).edit().putString("last_error",e.toString()).apply();return false;}
 }
 static JSONObject event(JSONObject p,boolean entry,long gen)throws JSONException{
  String side=p.optString("s"),name=p.optString("n"),reason=p.optString("r");
  long when=System.currentTimeMillis();
  String id=gen+":"+name+":"+side+":"+p.optLong("entryTime")+":"+(entry?"in":"out");
  String detail=entry?"진입가 "+num(p.optDouble("e"))+" USDT · "+p.optInt("entryLeverage")+"배":
    "청산가 "+num(p.optDouble("x"))+" USDT · "+reason+"\n순 ROE "+String.format(Locale.US,"%+.2f%%",100*p.optDouble("roe"))+" / "+String.format(Locale.US,"%+.4f USDT",p.optDouble("p"));
  return new JSONObject().put("id",id).put("channel",entry?SwingAlertPolicy.entry(side):SwingAlertPolicy.exit(reason)).put("title",stamp(when)+" "+name+" "+side+(entry?" 진입":" 청산")).put("body",detail+"\n전략 "+p.optString("strategy","LEGACY")+" · "+p.optString("origin","AUTO")).put("when",when);
 }
 // Append an outbox value to the SAME editor as the committed account state.
 // Watchdog drains only committed events, never signals or restored historical trades.
 static void queue(JSONObject state,JSONObject fill,boolean entry){
  try{JSONArray events=state.optJSONArray("sbPendingAlerts");if(events==null){events=new JSONArray();state.put("sbPendingAlerts",events);}
   events.put(event(fill,entry,state.optLong("sbAlertGeneration",0)));
  }catch(Exception ignored){/* A notification must not prevent a fill. */}
 }
 static void append(SharedPreferences p,SharedPreferences.Editor ed,JSONArray events)throws JSONException{
  if(events==null||events.length()==0)return;
  JSONArray q=new JSONArray(p.getString("sbAlertOutbox","[]"));for(int i=0;i<events.length();i++)q.put(events.get(i));ed.putString("sbAlertOutbox",q.toString());
 }
 static void drain(Context c){
  SharedPreferences p=c.getSharedPreferences(SwingMarket.PREF,0);
  try{
   JSONArray q;
   synchronized(Upgrade122.class){
    q=new JSONArray(p.getString("sbAlertOutbox","[]"));if(q.length()==0)return;
    // Claim before notify: at-most-once audible notification, including after a crash.
    if(!p.edit().remove("sbAlertOutbox").commit())return;}
    long now=System.currentTimeMillis();
    for(int i=0;i<q.length();i++){JSONObject e=q.getJSONObject(i);long when=e.optLong("when");if(now-when>600000||when>now+60000)continue;send(c,e.optString("channel"),e.optString("id"),e.optString("title"),e.optString("body"),when,false);}
  }catch(Exception e){prefs(c).edit().putString("last_error",e.toString()).apply();}
 }
 static boolean test(Context c,String id){
  String title="알림 테스트 · "+stamp(System.currentTimeMillis()),body="실제 체결 및 계좌에는 영향 없음";
  if(id.equals("long_entry")||id.equals("short_entry"))title+=" BTCUSDT "+(id.equals("long_entry")?"LONG":"SHORT")+" 진입";
  else if(Arrays.asList("take_profit","stop_loss","manual_exit","auto_exit","emergency_exit").contains(id))title+=" BTCUSDT LONG 청산";
  return send(c,id,"test:"+id+":"+System.currentTimeMillis(),title,body,System.currentTimeMillis(),true);
 }
 static Intent settings(Context c,String id){return new Intent(id==null?Settings.ACTION_APP_NOTIFICATION_SETTINGS:Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,id);}
}
