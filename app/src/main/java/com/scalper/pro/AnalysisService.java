package com.scalper.pro;

import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Foreground monitoring for PAPER positions only. No live exchange orders. */
public class AnalysisService extends Service {
 static final String CHANNEL="paper_monitor";
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
 volatile boolean busy=false;
 @Override public void onCreate(){super.onCreate();
  if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"모의투자 백그라운드 모니터링",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
  b.setSmallIcon(android.R.drawable.ic_popup_sync).setContentTitle("SCALPER PRO V0.81 RED").setContentText("모의 포지션 감시 중 · 실제 주문 없음").setOngoing(true); Intent open=new Intent(this,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);PendingIntent tap=PendingIntent.getActivity(this,721,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(tap);
  startForeground(721,b.build());
  timer.scheduleWithFixedDelay(()->{if(!busy){busy=true;try{monitor();}catch(Exception e){getSharedPreferences("v071",0).edit().putString("serviceError",e.toString()).apply();}finally{busy=false;}}},0,5,TimeUnit.SECONDS);
 }
 String get(String url)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);}return b.toString("UTF-8");}finally{c.disconnect();}}
 double lastConfirmedRsi(String symbol)throws Exception{JSONArray bars=new JSONArray(get("https://fapi.binance.com/fapi/v1/klines?symbol="+symbol+"&interval=1m&limit=40"));int n=bars.length()-1;if(n<16)return Double.NaN;double[] a=new double[n];for(int i=0;i<n;i++)a[i]=bars.getJSONArray(i).getDouble(4);double gain=0,loss=0;for(int i=1;i<=14;i++){double d=a[i]-a[i-1];gain+=Math.max(d,0);loss+=Math.max(-d,0);}gain/=14;loss/=14;for(int i=15;i<n;i++){double d=a[i]-a[i-1];gain=(gain*13+Math.max(d,0))/14;loss=(loss*13+Math.max(-d,0))/14;}return loss==0?(gain==0?50:100):100-100/(1+gain/loss);}
 void monitor()throws Exception{
  android.content.SharedPreferences pref=getSharedPreferences("v071",0);
  JSONObject state=new JSONObject(pref.getString("state","{}"));
  if(!state.optBoolean("running",false)||state.optBoolean("systemStopped",false)){stopSelf();return;}
  JSONArray positions=state.optJSONArray("positions");
  if(positions==null||positions.length()==0){pref.edit().putLong("serviceHeartbeat",System.currentTimeMillis()).apply();return;}
  JSONArray tickers=new JSONArray(get("https://fapi.binance.com/fapi/v1/ticker/price"));
  HashMap<String,Double> marks=new HashMap<>();
  for(int i=0;i<tickers.length();i++){JSONObject o=tickers.getJSONObject(i);marks.put(o.optString("symbol"),o.optDouble("price"));}
  JSONArray remaining=new JSONArray(),trades=state.optJSONArray("trades");if(trades==null)trades=new JSONArray();
  double cash=state.optDouble("cash",100),grossWins=state.optDouble("grossWins"),grossLosses=state.optDouble("grossLosses");
  int closed=state.optInt("closed"),wins=state.optInt("wins"),lossStreak=state.optInt("lossStreak");
  int leverage=Math.max(1,state.optInt("leverage",2));
  boolean trailing=state.optBoolean("trailingEnabled",false);double trail=state.optDouble("trailingRoe",.008);
  long cooldown=state.optLong("cooldownUntil",0);int rsiExitLong=state.optInt("rsiExitLong",75),rsiExitShort=state.optInt("rsiExitShort",25);boolean rsiEnabled=state.optBoolean("rsiExitEnabled",false);
  for(int i=0;i<positions.length();i++){
   JSONObject p=positions.getJSONObject(i);Double mark=marks.get(p.optString("n"));if(mark==null||mark<=0){remaining.put(p);continue;}
   boolean isLong="LONG".equals(p.optString("s"));double entry=p.getDouble("e"),qty=p.getDouble("q");
   double high=Math.max(p.optDouble("high",entry),mark),low=Math.min(p.optDouble("low",entry),mark);
   double stop=p.getDouble("stop"),take=p.getDouble("take");
   if(trailing){double t=isLong?high*(1-trail/leverage):low*(1+trail/leverage);stop=isLong?Math.max(stop,t):Math.min(stop,t);}
   boolean hitStop=isLong?mark<=stop:mark>=stop,hitTake=isLong?mark>=take:mark<=take;
   boolean hitRsi=false;long candleMinute=System.currentTimeMillis()/60000L-1; if(rsiEnabled&&!hitStop&&!hitTake&&System.currentTimeMillis()-p.optLong("entryTime",0)>=300000L&&p.optLong("lastRsiMinute",-1)<candleMinute){try{double rsi=lastConfirmedRsi(p.getString("n"));double estimatedExit=mark*(isLong?.9998:1.0002);double netEstimate=(estimatedExit-entry)*qty*(isLong?1:-1)-(entry+estimatedExit)*qty*.0005;hitRsi=netEstimate>0&&Double.isFinite(rsi)&&(isLong?rsi>=rsiExitLong:rsi<=rsiExitShort);p.put("lastRsiMinute",candleMinute);p.put("lastRsi",rsi);}catch(Exception ignored){}}if(!hitStop&&!hitTake&&!hitRsi){p.put("high",high);p.put("low",low);p.put("stop",stop);p.put("lastMarkTime",System.currentTimeMillis());remaining.put(p);continue;}
   double exit=mark*(isLong?.9998:1.0002),gross=(exit-entry)*qty*(isLong?1:-1),fee=(entry+exit)*qty*.0005,net=gross-fee;
   cash+=net;closed++;if(net>0){wins++;grossWins+=net;}else grossLosses+=-net;
   if(hitStop){String key="ban_"+p.optString("n")+"_"+p.optString("s");int consecutive=pref.getInt("loss_"+p.optString("n")+"_"+p.optString("s"),0)+1;long delay=consecutive==1?300000L:consecutive==2?900000L:1800000L;pref.edit().putInt("loss_"+p.optString("n")+"_"+p.optString("s"),consecutive).putLong(key,System.currentTimeMillis()+delay).commit();lossStreak++;if(lossStreak>=4){cooldown=System.currentTimeMillis()+900000L;lossStreak=0;}}else {lossStreak=0;pref.edit().putInt("loss_"+p.optString("n")+"_"+p.optString("s"),0).commit();}
   JSONObject trade=new JSONObject();trade.put("n",p.getString("n"));trade.put("s",p.getString("s"));trade.put("r",hitStop?"백그라운드 모의손절":hitTake?"백그라운드 모의익절":"백그라운드 RSI 청산");trade.put("p",net);trade.put("roe",net/p.getDouble("m"));trade.put("e",entry);trade.put("x",exit);trade.put("time",System.currentTimeMillis());trade.put("entryTime",p.optLong("entryTime",0));trade.put("target",hitStop?stop:hitTake?take:mark);trade.put("slippage",(isLong?mark-exit:exit-mark)/mark*100);trade.put("markTime",System.currentTimeMillis());if(p.has("lastRsi")&&Double.isFinite(p.optDouble("lastRsi")))trade.put("rsi",p.optDouble("lastRsi"));trade.put("targetGapRoe",Math.abs(mark-(hitStop?stop:take))/entry*leverage*100);
   JSONArray updated=new JSONArray();updated.put(trade);for(int j=0;j<Math.min(trades.length(),499);j++)updated.put(trades.get(j));trades=updated;
  }
  state.put("positions",remaining);state.put("trades",trades);state.put("cash",cash);state.put("closed",closed);state.put("wins",wins);state.put("grossWins",grossWins);state.put("grossLosses",grossLosses);state.put("lossStreak",lossStreak);state.put("cooldownUntil",cooldown);
  pref.edit().putString("state",state.toString()).putLong("serviceHeartbeat",System.currentTimeMillis()).commit();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
 @Override public void onTimeout(int startId,int fgsType){
  getSharedPreferences("v071",0).edit().putString("serviceError","Android foreground service time limit reached; stopped safely").apply();
  stopSelf();
 }
 @Override public void onDestroy(){timer.shutdownNow();super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}
