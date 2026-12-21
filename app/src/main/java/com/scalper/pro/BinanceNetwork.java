package com.scalper.pro;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import java.security.cert.CertificateException;

/** Bounded retries for public Binance Futures GETs. TLS validation is never disabled. */
final class BinanceNetwork {
 private BinanceNetwork(){}
 static final Map<String,JSONArray> bars=new ConcurrentHashMap<>();
 static final Map<String,Object> locks=new ConcurrentHashMap<>();
 static long interval(String tf){switch(tf){case "1m":return 60000;case "5m":return 300000;case "15m":return 900000;case "30m":return 1800000;case "1h":return 3600000;case "4h":return 14400000;default:return 86400000;}}
 static JSONArray klines(Context ctx,String name,String tf,int count,String prefix)throws Exception{
  String key=name+":"+tf;Object lock=locks.computeIfAbsent(key,k->new Object());synchronized(lock){
   JSONArray old=bars.get(key);long now=System.currentTimeMillis(),period=interval(tf),current=now/period*period;
   if(old!=null&&old.length()>=count&&valid(old,count,period,current))return tail(old,count);
   String path="/fapi/v1/klines?symbol="+name+"&interval="+tf;
   JSONArray result;
   if(old!=null&&old.length()>=count&&current-old.getJSONArray(old.length()-1).getLong(0)<period*12){
    long start=old.getJSONArray(old.length()-1).getLong(0);
    JSONArray add=new JSONArray(get(ctx,path+"&startTime="+start+"&limit="+Math.max(2,(current-start)/period+1),prefix));
    TreeMap<Long,JSONArray> ordered=new TreeMap<>();for(int i=0;i<old.length();i++)ordered.put(old.getJSONArray(i).getLong(0),old.getJSONArray(i));for(int i=0;i<add.length();i++)ordered.put(add.getJSONArray(i).getLong(0),add.getJSONArray(i));result=new JSONArray();for(JSONArray x:ordered.values())result.put(x);result=tail(result,Math.max(count,old.length()));
   }else result=new JSONArray(get(ctx,path+"&limit="+count,prefix));
   // Reject holes, stale and future candles; replace an invalid incremental window with a full window.
   if(!valid(result,count,period,current)){
    result=new JSONArray(get(ctx,path+"&limit="+count,prefix));
    if(!valid(result,count,period,current))throw new IOException("확정봉 갱신 대기/불연속");
   }
   bars.put(key,result);return tail(result,count);
  }
 }
 static boolean valid(JSONArray a,int count,long period,long current)throws JSONException{
  if(a.length()<count||a.getJSONArray(a.length()-1).getLong(0)!=current)return false;
  for(int i=Math.max(1,a.length()-count+1);i<a.length();i++)if(a.getJSONArray(i).getLong(0)-a.getJSONArray(i-1).getLong(0)!=period)return false;
  return true;
 }
 static JSONArray tail(JSONArray a,int n)throws JSONException{JSONArray r=new JSONArray();for(int i=Math.max(0,a.length()-n);i<a.length();i++)r.put(a.get(i));return r;}
 static volatile long rateLimitUntil=0;

 static String get(Context ctx,String path,String prefix)throws Exception {
  if(!path.startsWith("/fapi/v1/")&&!path.equals("/fapi/v2/ticker/price")&&!path.startsWith("/fapi/v2/ticker/price?symbol=")&&!path.startsWith("/futures/data/openInterestHist?"))throw new IOException("허용되지 않은 API 경로");
  SharedPreferences p=ctx.getSharedPreferences(SwingMarket.PREF,0);
  if(System.currentTimeMillis()<rateLimitUntil)throw new IOException("API 제한 복구 대기");
  long now=System.currentTimeMillis();if(now<p.getLong(prefix+"BackoffUntil",0))throw new IOException("네트워크 재접속 대기");
  IOException last=null;
  // Diagnostics contain only public endpoint paths and exception types, never secrets.
  String endpoint=path.split("\\?")[0];
  boolean priceRequest=prefix.equals("risk")||prefix.equals("manualClose")||prefix.equals("manual")&&endpoint.endsWith("/ticker/price");
  int attempts=priceRequest||prefix.startsWith("engine_")?1:3;
  for(int attempt=0;attempt<attempts;attempt++){
   HttpURLConnection c=null;
   p.edit().putInt(prefix+"Retry",attempt).apply();
   try{
    c=(HttpURLConnection)new URL("https://fapi.binance.com"+path).openConnection();
    c.setConnectTimeout(priceRequest?5000:7000);c.setReadTimeout(priceRequest?6000:9000);c.setUseCaches(false);
    c.setRequestProperty("Accept","application/json");
    c.setRequestProperty("Cache-Control","no-cache, no-store");
    c.setRequestProperty("Connection","close");
    int status=c.getResponseCode();
    if(status!=200){
     String error="HTTP "+status;
     p.edit().putString(prefix+"NetError",error).apply();
     if(status==418||status==429){long seconds=60;try{seconds=Long.parseLong(c.getHeaderField("Retry-After"));}catch(Exception ignored){}rateLimitUntil=System.currentTimeMillis()+Math.max(60,seconds)*1000;}
     if(status==418||status==429||status>=400&&status<500)throw new NonRetryable(error);
     throw new IOException(error);
    }
    ByteArrayOutputStream b=new ByteArrayOutputStream();
    try(InputStream in=c.getInputStream()){
     byte[] buf=new byte[8192];int n;
     while((n=in.read(buf))!=-1){if(b.size()+n>1024*1024)throw new IOException("API 응답 크기 초과");b.write(buf,0,n);}
    }
    String result=b.toString("UTF-8");
    if(result.isEmpty())throw new IOException("빈 API 응답");
    p.edit().putLong(prefix+"LastOk",System.currentTimeMillis()).putString(prefix+"NetError","").putString(prefix+"NetDetail","").putInt(prefix+"NetAttempt",0).putInt(prefix+"Retry",0).remove(prefix+"BackoffUntil").remove(prefix+"BackoffCount").apply();
    return result;
   }catch(NonRetryable e){backoff(p,prefix);throw e;
   }catch(IOException e){
    last=e;
    String error=e instanceof java.net.UnknownHostException?"DNS 오류":
     e instanceof SSLException?"TLS/SSL 연결 오류":
     e instanceof java.net.SocketTimeoutException?"연결 시간 초과":e.getClass().getSimpleName();
    String detail=error+" · "+e.getClass().getSimpleName()+" · "+String.valueOf(e.getMessage());
    if(detail.length()>240)detail=detail.substring(0,240);
    p.edit().putString(prefix+"NetError",error).putString(prefix+"NetDetail",detail)
      .putString(prefix+"NetEndpoint",endpoint).putInt(prefix+"NetAttempt",attempt+1)
      .putLong(prefix+"NetFailureTime",System.currentTimeMillis()).apply();
   }finally{if(c!=null)c.disconnect();}
   if(attempt+1<attempts)try{Thread.sleep(attempt==0?1200:3000);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("요청 중단",e);}
  }
  if(priceRequest)p.edit().putLong(prefix+"BackoffUntil",System.currentTimeMillis()+2000).apply();else backoff(p,prefix);
  throw last==null?new IOException("통신 실패"):last;
 }
 static void backoff(SharedPreferences p,String prefix){int n=Math.min(6,p.getInt(prefix+"BackoffCount",0)+1);p.edit().putInt(prefix+"Retry",-1).putInt(prefix+"BackoffCount",n).putLong(prefix+"BackoffUntil",System.currentTimeMillis()+Math.min(60000L,3000L*(1L<<n))).apply();}
 static final class NonRetryable extends IOException {NonRetryable(String s){super(s);}}
}

