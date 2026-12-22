package com.crosslab.swingauto;
import android.app.*;
import android.content.*;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.text.SimpleDateFormat;
import java.util.*;

/** Persistent independent channels; the platform retains existing user preferences. */
final class Alerts {
 static final String STATUS="crosslab_swing", LONG="fill_long",SHORT="fill_short",WIN="exit_profit",LOSS="exit_loss",MANUAL="exit_manual",OTHER="exit_other",EMERGENCY="exit_emergency",FAULT="engine_fault",HOURLY="hourly_warning",RECOVER="engine_recovered",NETWORK="network_error",NETRECOVER="network_recovered";
 static final String[] CHANNELS={STATUS,LONG,SHORT,WIN,LOSS,MANUAL,OTHER,EMERGENCY,FAULT,HOURLY,RECOVER,NETWORK,NETRECOVER};
 static final String[] NAMES={"정상 감시·매매","LONG 진입","SHORT 진입","익절 청산","손절 청산","수동 청산","기타 자동 청산","비상 손절","비정상 작동","매시간 반복 경고","정상 복구","통신 장애","통신 복구"};
 static final int STATUS_ID=114,FAULT_ID=115;
 static final String PREF="crosslab_watchdog";
 static NotificationManager manager(Context c){return c.getSystemService(NotificationManager.class);}
 static Uri sound(Context c,String id){
  String name;switch(id){case LONG:name="cl_long";break;case SHORT:name="cl_short";break;case WIN:name="cl_profit";break;case LOSS:name="cl_loss";break;case MANUAL:case OTHER:name="cl_exit";break;case RECOVER:case NETRECOVER:name="cl_recovery";break;default:name="cl_warning";}
  return Uri.parse("android.resource://"+c.getPackageName()+"/raw/"+name);
 }
 static void channels(Context c){
  NotificationManager n=manager(c);for(int i=0;i<CHANNELS.length;i++){if(n.getNotificationChannel(CHANNELS[i])!=null)continue;
   NotificationChannel ch=new NotificationChannel(CHANNELS[i],NAMES[i],i==0?NotificationManager.IMPORTANCE_LOW:NotificationManager.IMPORTANCE_HIGH);
   ch.setDescription(i==0?"모의매매 상시 감시 · 무음":"CROSSLAB 모의매매 전용음 · 사용자 변경 가능");ch.enableVibration(i!=0);ch.setShowBadge(i!=0);ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
   ch.setSound(i==0?null:sound(c,CHANNELS[i]),i==0?null:new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());n.createNotificationChannel(ch);
  }
 }
 static PendingIntent tap(Context c){return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static String time(long t){if(t<=0)return "-";SimpleDateFormat f=new SimpleDateFormat("MM-dd HH:mm:ss",Locale.KOREA);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));return f.format(new Date(t));}
 static Notification status(Context c,String text){return new Notification.Builder(c,STATUS).setSmallIcon(R.drawable.ic_trade_small).setContentTitle("CROSSLAB #103 · 모의매매").setContentText(text).setContentIntent(tap(c)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_SERVICE).build();}
 static boolean permitted(Context c){return manager(c).areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED);}
 static boolean send(Context c,String channel,String tag,String title,String body,long when){
  try{channels(c);if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return false;
   NotificationManager nm=manager(c);if(!nm.areNotificationsEnabled()||nm.getNotificationChannel(channel).getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
   Notification n=new Notification.Builder(c,channel).setSmallIcon(R.drawable.ic_trade_small).setContentTitle("CROSSLAB · 모의매매").setContentText(title).setStyle(new Notification.BigTextStyle().bigText(title+"\n"+body)).setContentIntent(tap(c)).setWhen(when).setShowWhen(true).setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC).build();nm.notify(tag,103,n);return true;
  }catch(Exception ex){prefs(c).edit().putString("notificationError",ex.toString()).apply();return false;}
 }
 static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 // Claim prior to notifying. A process crash cannot resend the same event; a crash after claim can lose that alert.
 static synchronized boolean claim(Context c,String id){
  SharedPreferences p=prefs(c);ArrayList<String> ids=new ArrayList<>(Arrays.asList(p.getString("claimed103","").split("\n")));if(ids.contains(id))return false;ids.add(id);while(ids.size()>512)ids.remove(0);return p.edit().putString("claimed103",String.join("\n",ids)).commit();
 }
 static void fill(Context c,Engine.FillEvent ev){
  if(!AlertRouting.recent(ev,System.currentTimeMillis())||!permitted(c)||!claim(c,AlertRouting.id(ev)))return;
  String dir=ev.d>0?"LONG":"SHORT",stage=ev.exit?"청산":"진입";
  String who=Engine.ACC[ev.account]+(ev.selected>=0&&ev.selected<4&&ev.selected!=ev.account?" / "+Engine.ACC[ev.selected]:"")+" · "+ev.source;
  String title=time(ev.at)+" "+ev.symbol+" "+dir+" "+stage;
  String body=who+"\n"+String.format(Locale.US,"%s가 %.8g USDT · %.1fx",stage,ev.price,ev.lev)+"\n완료봉 "+time(ev.barTime);
  if(ev.exit)body+=String.format(Locale.US,"\n%s · 순 ROE %+.2f%% · %+.2f USDT",ev.reason,ev.roe,ev.pnl);
  send(c,AlertRouting.channel(ev),"fill:"+AlertRouting.id(ev),title,body,ev.at);
 }
 static synchronized void expected(Context c,boolean on){
  SharedPreferences p=prefs(c);if(on&&!p.getBoolean("expected",false)){SharedPreferences.Editor ed=p.edit().putLong("start103",System.currentTimeMillis()).putLong("beat",System.currentTimeMillis()).putLong("lastRx",0).putString("reported","").putString("networkReported","").putBoolean("networkAnnounced",false).putBoolean("engineAnnounced",false);for(int i=0;i<6;i++)ed.remove("accountBeat"+i);ed.apply();}
  p.edit().putBoolean("expected",on).apply();if(on){try{WatchdogReceiver.schedule(c);}catch(Exception ignored){}}else{p.edit().remove("since").remove("hour").remove("reason").remove("reported").remove("networkReported").remove("networkAnnounced").remove("engineAnnounced").putString("health","사용자 중지").apply();WatchdogReceiver.cancel(c);manager(c).cancel(FAULT_ID);}
 }
 static synchronized void beat(Context c,long lastRx){if(prefs(c).getBoolean("expected",false))prefs(c).edit().putLong("beat",System.currentTimeMillis()).putLong("lastRx",lastRx).apply();}
 static synchronized void accountBeats(Context c,long[] beats){if(beats==null)return;SharedPreferences.Editor ed=prefs(c).edit();for(int i=0;i<Math.min(6,beats.length);i++)if(beats[i]>0)ed.putLong("accountBeat"+i,beats[i]);ed.apply();}
 static synchronized void report(Context c,boolean healthy,String reason,long lastRx){SharedPreferences p=prefs(c);if(p.getBoolean("expected",false)){p.edit().putString("reported",healthy?"":reason).putLong("lastRx",lastRx).apply();evaluate(c);}}
 static synchronized void reportNetwork(Context c,String reason,long lastRx){SharedPreferences p=prefs(c);if(p.getBoolean("expected",false)){p.edit().putString("networkReported",reason).putLong("lastRx",lastRx).apply();evaluate(c);}}
 static synchronized void cycleHealthy(Context c,long lastRx,long[] beats){accountBeats(c,beats);SharedPreferences p=prefs(c);if(p.getBoolean("expected",false)){p.edit().putString("reported","").putString("networkReported","").putLong("lastRx",lastRx).apply();evaluate(c);}}
 static String health(Context c){return prefs(c).getString("health","감시 준비");}
 static synchronized void evaluate(Context c){
  SharedPreferences p=prefs(c);long now=System.currentTimeMillis(),last=p.getLong("beat",0),start=p.getLong("start103",now),rx=p.getLong("lastRx",0);boolean expected=p.getBoolean("expected",false);
  if(!expected){p.edit().putString("health","사용자 중지").apply();return;}
  String engine=p.getString("reported",""),network=p.getString("networkReported","");boolean grace=now-start<180000;
  if(last<=0||now-last>180000||now<last-60000)engine="공통 엔진 heartbeat 중단";
  if(!grace){
   if(rx<=0||now-rx>90000||now<rx-60000){if(network.isEmpty())network="최신 시세 수신 지연";}
   ArrayList<String> missing=new ArrayList<>();for(int i=0;i<6;i++){long at=p.getLong("accountBeat"+i,0);if(at<=0||now-at>180000||now<at-60000)missing.add(Engine.ACC[i]);}
   if(!missing.isEmpty())engine+=(engine.isEmpty()?"":" · ")+"처리 지연 "+String.join(", ",missing);
  }
  boolean healthy=engine.isEmpty()&&network.isEmpty()&&!grace;String reason=(engine+(engine.isEmpty()||network.isEmpty()?"":" · ")+network).trim();if(reason.isEmpty()&&grace){p.edit().putString("health","초기 지표·계좌 감시 준비").apply();return;}
  AlertPolicy.State st=new AlertPolicy.State();st.expected=true;st.since=p.getLong("since",0);st.lastHour=p.getLong("hour",-1);
  // Recovery requires each account to complete an evaluation after the fault and a fresh network cycle.
  if(healthy&&st.since>0){for(int i=0;i<6;i++)if(p.getLong("accountBeat"+i,0)<st.since){healthy=false;reason="6개 엔진 정상 처리 재확인 대기";break;}}
  p.edit().putString("health",healthy?"정상 감시·매매":reason).apply();
  if(!permitted(c))return;
  boolean announcedNet=p.getBoolean("networkAnnounced",false),announcedEngine=p.getBoolean("engineAnnounced",false);
  String detail=reason+"\n마지막 수신 "+time(rx)+" · "+(PaperService.active?"자동 복구 중":"앱 재개 확인 필요");
  if(!network.isEmpty()&&!announcedNet){send(c,NETWORK,"network:"+now,time(now)+" 통신 장애",detail,now);announcedNet=true;}
  if(!engine.isEmpty()&&!announcedEngine){send(c,FAULT,"engine:"+now,time(now)+" 비정상 작동",detail,now);announcedEngine=true;}
  long oldSince=st.since;int out=AlertPolicy.apply(st,now,healthy,reason);
  if(out==AlertPolicy.REPEAT)send(c,HOURLY,"hour:"+st.lastHour,time(now)+" 미복구 정시 경고",detail+"\n발생 "+time(st.since),now);
  if(out==AlertPolicy.RECOVER){String body="최신 시세 및 6개 엔진 처리 확인 · 반복 경고 종료\n장애 "+Math.max(0,(now-oldSince)/60000)+"분";if(announcedNet)send(c,NETRECOVER,"network-ok:"+oldSince,time(now)+" 통신 복구",body,now);if(announcedEngine)send(c,RECOVER,"engine-ok:"+oldSince,time(now)+" 정상 복구",body,now);announcedNet=false;announcedEngine=false;}
  p.edit().putLong("since",st.since).putLong("hour",st.lastHour).putString("reason",st.reason).putBoolean("networkAnnounced",announcedNet).putBoolean("engineAnnounced",announcedEngine).apply();
 }
 static boolean test(Context c,String id){return send(c,id,"test:"+id+":"+System.currentTimeMillis(),"[TEST] "+time(System.currentTimeMillis())+" · "+NAMES[Arrays.asList(CHANNELS).indexOf(id)],"알림 경로 점검 · 실제 거래 및 계좌에는 영향 없음",System.currentTimeMillis());}
 static void settings(Context c){settings(c,null);}
 static void settings(Context c,String channel){Intent i=new Intent(channel==null?Settings.ACTION_APP_NOTIFICATION_SETTINGS:Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName());if(channel!=null)i.putExtra(Settings.EXTRA_CHANNEL_ID,channel);try{c.startActivity(i);}catch(ActivityNotFoundException ex){c.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()));}}
}
