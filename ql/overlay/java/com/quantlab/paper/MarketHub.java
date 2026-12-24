package com.quantlab.paper;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Shared public read-only REST gateway. Independent callers retain validation, retry and fill clocks. */
public final class MarketHub {
 public static final class Response {public final int status,bytes;public final String body,retryAfter;final long received;Response(int code,byte[] b,String retry,long at){status=code;bytes=b.length;body=new String(b,StandardCharsets.UTF_8);retryAfter=retry;received=at;}}
 static final ConcurrentHashMap<String,FutureTask<Response>> flight=new ConcurrentHashMap<>();
 static final LinkedHashMap<String,Response> candles=new LinkedHashMap<>(32,.75f,true);
 public static final AtomicLong requested=new AtomicLong(),physical=new AtomicLong(),shared=new AtomicLong(),bytes=new AtomicLong(),failures=new AtomicLong();
 public static volatile long lastOk,lastError;public static volatile String error="";
 static final Set<String> PUBLIC=new HashSet<>(Arrays.asList("/fapi/v1/klines","/fapi/v1/fundingRate","/fapi/v1/exchangeInfo","/fapi/v1/time","/fapi/v1/ping","/fapi/v1/ticker/price","/fapi/v1/ticker/24hr","/fapi/v2/ticker/price","/futures/data/openInterestHist"));
 public static String key(String path)throws IOException{
  if(path==null||path.contains("#")||path.contains("\\")||path.contains(" "))throw new IOException("읽기 전용 URL 오류");
  String[] p=path.split("\\?",2);if(!PUBLIC.contains(p[0]))throw new IOException("읽기 전용 API 제한");
  if(p.length==1)return p[0];String[] args=p[1].split("&");Arrays.sort(args);return p[0]+"?"+String.join("&",args);
 }
 static boolean cacheable(String k){return k.startsWith("/fapi/v1/klines?");}
 public static Response request(String path,int connect,int read)throws IOException{
  String k=key(path);requested.incrementAndGet();
  long now=System.currentTimeMillis();
  if(cacheable(k))synchronized(candles){Response cached=candles.get(k);if(cached!=null&&now>=cached.received&&now-cached.received<=700&&now/60000==cached.received/60000&&lastError<=cached.received){shared.incrementAndGet();return cached;}}
  FutureTask<Response> task=new FutureTask<>(()->network(path,connect,read));
  FutureTask<Response> old=flight.putIfAbsent(k,task);
  boolean leader=old==null;
  if(leader){old=task;task.run();}else shared.incrementAndGet();
  try{
   Response r=old.get(connect+read,TimeUnit.MILLISECONDS);
   // Never reuse a quote after the response is old; a wall-clock minute boundary invalidates candle reuse.
   long received=System.currentTimeMillis();
   if(!leader&&(received-r.received>1000||received<r.received||(cacheable(k)&&received/60000!=r.received/60000)))return network(path,connect,read);
   if(r.status==200&&cacheable(k))synchronized(candles){candles.put(k,r);while(candles.size()>64)candles.remove(candles.keySet().iterator().next());}
   return r;
  }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("요청 중단",e);}
  catch(TimeoutException e){throw new SocketTimeoutException("공유 요청 시간 초과");}
  catch(ExecutionException e){Throwable c=e.getCause();if(c instanceof IOException)throw (IOException)c;throw new IOException(c);}
  finally{if(leader)flight.remove(k,task);}
 }
 static Response network(String path,int connect,int read)throws IOException{
  physical.incrementAndGet();HttpURLConnection c=null;
  try{
   c=(HttpURLConnection)new URL("https://fapi.binance.com"+path).openConnection();c.setRequestMethod("GET");c.setConnectTimeout(connect);c.setReadTimeout(read);c.setUseCaches(false);c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","application/json");c.setRequestProperty("Cache-Control","no-cache, no-store");
   int code=c.getResponseCode();ByteArrayOutputStream b=new ByteArrayOutputStream();
   if(code==200)try(InputStream in=c.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(b.size()+n>8*1024*1024)throw new IOException("응답 크기 초과");b.write(buffer,0,n);}}
   long at=System.currentTimeMillis();bytes.addAndGet(b.size());
   if(code==200&&b.size()>0){lastOk=at;error="";}else{lastError=at;error="HTTP "+code;failures.incrementAndGet();synchronized(candles){candles.clear();}}
   return new Response(code,b.toByteArray(),c.getHeaderField("Retry-After"),at);
  }catch(IOException e){lastError=System.currentTimeMillis();error=e.getClass().getSimpleName()+": "+e.getMessage();failures.incrementAndGet();synchronized(candles){candles.clear();}throw e;}
  finally{if(c!=null)c.disconnect();}
 }
}
