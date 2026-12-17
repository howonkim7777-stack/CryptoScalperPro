package com.scalper.pro;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import java.security.cert.CertificateException;

/** Bounded retries for public Binance Futures GETs. TLS validation is never disabled. */
final class BinanceNetwork {
 private BinanceNetwork(){}
 static String get(Context ctx,String path,String prefix)throws Exception {
  if(!path.startsWith("/fapi/v1/"))throw new IOException("허용되지 않은 API 경로");
  SharedPreferences p=ctx.getSharedPreferences("v071",0);
  IOException last=null;
  // Diagnostics contain only public endpoint paths and exception types, never secrets.
  String endpoint=path.split("\\?")[0];
  for(int attempt=0;attempt<3;attempt++){
   HttpURLConnection c=null;
   p.edit().putInt(prefix+"Retry",attempt).apply();
   try{
    c=(HttpURLConnection)new URL("https://fapi.binance.com"+path).openConnection();
    c.setConnectTimeout(7000);c.setReadTimeout(9000);c.setUseCaches(false);
    c.setRequestProperty("Accept","application/json");
    c.setRequestProperty("Connection","close");
    int status=c.getResponseCode();
    if(status!=200){
     String error="HTTP "+status;
     p.edit().putString(prefix+"NetError",error).apply();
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
    p.edit().putLong(prefix+"LastOk",System.currentTimeMillis()).putString(prefix+"NetError","").putString(prefix+"NetDetail","").putInt(prefix+"NetAttempt",0).putInt(prefix+"Retry",0).apply();
    return result;
   }catch(NonRetryable e){p.edit().putInt(prefix+"Retry",-1).apply();throw e;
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
   if(attempt<2)try{Thread.sleep(attempt==0?1200:3000);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("요청 중단",e);}
  }
  p.edit().putInt(prefix+"Retry",-1).apply();
  throw last==null?new IOException("통신 실패"):last;
 }
 static final class NonRetryable extends IOException {NonRetryable(String s){super(s);}}
}
