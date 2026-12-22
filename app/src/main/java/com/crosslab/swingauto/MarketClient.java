package com.crosslab.swingauto;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

final class MarketClient {
 static final String BASE="https://fapi.binance.com";
 static final String[] INTERVAL={"1m","5m","15m","30m","1h","4h","1d"};
 static String read(String path)throws Exception {
  // Public, unauthenticated market-data GET only. No order endpoints.
  if(!path.startsWith("/fapi/v1/klines?")&&!path.startsWith("/fapi/v1/fundingRate?")&&!path.startsWith("/fapi/v2/ticker/price?")&&!path.equals("/fapi/v1/time")&&!path.equals("/fapi/v1/exchangeInfo")&&!path.equals("/fapi/v2/ticker/price")&&!path.equals("/fapi/v1/ticker/24hr"))throw new SecurityException("읽기 전용 경로 제한");
  HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();c.setRequestMethod("GET");c.setConnectTimeout(9000);c.setReadTimeout(12000);c.setRequestProperty("Accept","application/json");c.setInstanceFollowRedirects(false);
  try{int status=c.getResponseCode();if(status!=200)throw new IOException("Binance HTTP "+status);
   try(InputStream in=c.getInputStream()){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){bytes.write(b,0,n);if(bytes.size()>8*1024*1024)throw new IOException("응답 초과");}return new String(bytes.toByteArray(),StandardCharsets.UTF_8);}
  }finally{c.disconnect();}
 }
 static long time()throws Exception{return new JSONObject(read("/fapi/v1/time")).getLong("serverTime");}
 static Set<String> contracts()throws Exception{
  Set<String> out=new HashSet<>();JSONArray a=new JSONObject(read("/fapi/v1/exchangeInfo")).getJSONArray("symbols");
  for(int i=0;i<a.length();i++){JSONObject z=a.getJSONObject(i);if("TRADING".equals(z.optString("status"))&&"PERPETUAL".equals(z.optString("contractType"))&&"USDT".equals(z.optString("quoteAsset"))&&"USDT".equals(z.optString("marginAsset")))out.add(z.getString("symbol"));}
  if(out.isEmpty())throw new IOException("USDT-M 거래종목 확인 실패");return out;
 }
 static Map<String,Double> quotes()throws Exception{
  Set<String> watch=new HashSet<>(Arrays.asList(Engine.SYMBOLS));Map<String,Double> out=new HashMap<>();JSONArray a=new JSONArray(read("/fapi/v2/ticker/price"));
  for(int i=0;i<a.length();i++){JSONObject z=a.getJSONObject(i);String sym=z.getString("symbol");double p=z.getDouble("price");if(watch.contains(sym)&&Double.isFinite(p)&&p>0)out.put(sym,p);}return out;
 }
 static class Scan {String symbol;double volume,change;Scan(String s,double v){symbol=s;volume=v;}}
 /** On-demand research only. Top 150 USDT-M perpetual 24h quote volume. 15m change uses latest completed candle. */
 static List<Scan> topVolume(Set<String> available)throws Exception{
  ArrayList<Scan> out=new ArrayList<>();JSONArray a=new JSONArray(read("/fapi/v1/ticker/24hr"));for(int i=0;i<a.length();i++){JSONObject z=a.getJSONObject(i);String sym=z.getString("symbol");double v=z.optDouble("quoteVolume",0);if(available.contains(sym)&&Double.isFinite(v)&&v>0)out.add(new Scan(sym,v));}
  out.sort((x,y)->Double.compare(y.volume,x.volume));return new ArrayList<>(out.subList(0,Math.min(150,out.size())));
 }
 static double closed15Change(String sym,long cutoff)throws Exception{
  List<Engine.Bar> a=bars(sym,"15m",3,-1,cutoff);if(a.isEmpty())return Double.NaN;Engine.Bar b=a.get(a.size()-1);return 100*(b.c/b.o-1);
 }
 static double quote(String sym)throws Exception{return new JSONObject(read("/fapi/v2/ticker/price?symbol="+sym)).getDouble("price");}
 static List<Engine.Bar> bars(String sym,String interval,int limit,long start,long cutoff)throws Exception {
  String p="/fapi/v1/klines?symbol="+sym+"&interval="+interval+"&limit="+limit+(start>=0?"&startTime="+start:"");
  JSONArray js=new JSONArray(read(p));List<Engine.Bar> out=new ArrayList<>();long prev=-1;
  for(int i=0;i<js.length();i++){JSONArray a=js.getJSONArray(i);long t=a.getLong(0),close=a.getLong(6);if(close>=cutoff)continue;Engine.Bar b=new Engine.Bar(t,a.getDouble(1),a.getDouble(2),a.getDouble(3),a.getDouble(4),a.getDouble(5));if(!b.valid()||t<=prev)throw new IOException("캔들 이상");prev=t;out.add(b);}return out;
 }
 static class Funding {double rate,mark;Funding(double r,double m){rate=r;mark=m;}}
 static Map<Long,Funding> funding(String sym,long start,long end)throws Exception{
  Map<Long,Funding> out=new HashMap<>();JSONArray a=new JSONArray(read("/fapi/v1/fundingRate?symbol="+sym+"&startTime="+start+"&endTime="+end+"&limit=1000"));
  for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);long t=r.getLong("fundingTime")/60000*60000;out.put(t,new Funding(r.getDouble("fundingRate"),r.optDouble("markPrice",Double.NaN)));}return out;
 }
 static Engine.Market bootstrap(String sym,long now)throws Exception{return bootstrap(sym,now,()->{});}
 static Engine.Market bootstrap(String sym,long now,Runnable pulse)throws Exception{
  Engine.Market m=new Engine.Market(sym);
  class Seed {int tf;long end;Engine.Bar b;Seed(int tf,Engine.Bar b){this.tf=tf;this.b=b;end=b.t+tf*Engine.MIN;}}
  List<Seed> seed=new ArrayList<>();
  // 500 completed source bars to warm EMA99; cross signals replayed chronologically.
  for(int i=1;i<Engine.TF.length;i++){int tf=Engine.TF[i];List<Engine.Bar> list=bars(sym,INTERVAL[i],500,-1,now);pulse.run();
   if(list.size()<120)throw new IOException("초기 지표 데이터 부족 "+sym+" "+tf);
   long t=-1;for(Engine.Bar b:list){if(t>=0&&b.t!=t+tf*Engine.MIN)throw new IOException("초기화 봉 누락");t=b.t;seed.add(new Seed(tf,b));}
  }
  seed.sort((x,y)->x.end==y.end?Integer.compare(y.tf,x.tf):Long.compare(x.end,y.end));
  for(int i=0;i<seed.size();){long end=seed.get(i).end;boolean l=false,s=false,five=false;do{Seed z=seed.get(i++);m.f(z.tf).close(z.b);l|=z.tf==60;s|=z.tf==15;five|=z.tf==5;}while(i<seed.size()&&seed.get(i).end==end);if(l)m.longSig.eval(m,1);if(s)m.shortSig.eval(m,-1);m.r2.eval(m,s,five);}
  List<Engine.Bar> mins=bars(sym,"1m",1500,-1,now);pulse.run();if(mins.size()<500)throw new IOException("1분봉 초기화 부족");
  long last=-1;for(Engine.Bar b:mins){if(last>=0&&b.t!=last+Engine.MIN)throw new IOException("초기 1분봉 누락");m.update(b);last=b.t;}
  m.price=mins.get(mins.size()-1).c;m.quoteTime=now;m.net="준비 완료";return m;
 }
}
