package com.scalper.pro;
import java.util.*;
import org.json.*;
/** Observability only: L2Signal remains the sole entry authority. */
final class L2Diagnostics {
 static void number(JSONObject o,String k,double v)throws JSONException{if(Double.isFinite(v))o.put(k,v);}
 static boolean check(JSONArray out,String key,String label,boolean ok,long bar,String actual,String threshold)throws JSONException{
  JSONObject x=new JSONObject();x.put("key",key);x.put("label",label);x.put("ok",ok);x.put("bar",bar);x.put("actual",actual);x.put("threshold",threshold);out.put(x);return ok;
 }
 static String n(double v){return Double.isFinite(v)?String.format(Locale.US,"%.4f",v):"--";}
 static String dir(int d){return d>0?"LONG":d<0?"SHORT":"중립";}
 static void annotate(JSONObject o,L2Signal.Frame f,L2Signal.Frame h,L2Signal.Frame q,L2Signal.Decision d,long t)throws JSONException{
  int a=f.at(t),b=h.at(t),c=q.at(t);long fa=f.end(a),hb=h.end(b),qc=q.end(c);
  o.put("ema4Dir",f.trend[a]);o.put("ema1Dir",h.trend[b]);o.put("ema15Dir",q.trend[c]);o.put("bar4",fa);o.put("barHour",hb);o.put("barQuarter",qc);
  number(o,"ema20",f.e20[a]);number(o,"ema50",f.e50[a]);number(o,"close4",f.c[a]);number(o,"kUpper",q.hi3[c]);number(o,"kLower",q.lo3[c]);number(o,"jUpper",f.hi20[a]);number(o,"jLower",f.lo20[a]);
  number(o,"kNextUpper",L2Signal.ext(q.h,c+1,3,true));number(o,"kNextLower",L2Signal.ext(q.l,c+1,3,false));
  number(o,"jNextUpper",L2Signal.ext(f.h,a+1,20,true));number(o,"jNextLower",L2Signal.ext(f.l,a+1,20,false));
  JSONArray k=new JSONArray(),j=new JSONArray();o.put("kChecks",k);o.put("jChecks",j);
  double ratio=f.atr[a]/f.medianAtr[a];int strong=f.di[a],latest=0;long confirm=0;
  for(int i=h.at(t-1);i>=0&&t-h.end(i)<=4*L2Signal.H;i--){if(t-h.end(i)<L2Signal.Q)continue;int ix=f.at(h.end(i)-1);if(h.ed[i]&&ix>=0&&f.prepared(ix)>0){latest=h.di[i];confirm=h.end(i);break;}}
  o.put("confirmDir",latest);o.put("confirmAt",confirm);o.put("confirmUntil",confirm==0?0:confirm+4*L2Signal.H);
  check(k,"K1 ATR 수축 미충족","4h ATR 수축 (현재)",ratio<=.8,fa,n(100*ratio)+"%","≤80%");
  check(k,"K1 ADX 미충족","4h ADX (현재)",f.adx[a]<=25,fa,n(f.adx[a]),"≤25");
  check(k,"K1 4h 채널 돌파","4h 채널 내부 (현재)",L2Signal.breakDir(f.c[a],f.hi20[a],f.lo20[a])==0,fa,n(f.c[a]),n(f.lo20[a])+" ~ "+n(f.hi20[a]));
  check(k,"K1 유효 준비 없음","최근 3개 4h 준비",d.prep>0,fa,d.prep>0?"유효":"없음","ATR·ADX·채널 동시 충족");
  check(k,"1시간봉 방향 확인 미충족","1h ED 및 유효시간",confirm>0,hb,dir(latest),"15~240분 이전 유효 ED");
  check(k,"K1 1시간 정렬 미충족","1h 기존 방향 유지",latest!=0&&h.aligned(b,latest)&&!(h.ed[b]&&h.di[b]!=latest),hb,dir(h.di[b])+" / EMA "+dir(h.trend[b]),dir(latest));
  check(k,"15분봉 돌파 미충족","15m 3봉 종가 돌파",latest!=0&&L2Signal.breakDir(q.c[c],q.hi3[c],q.lo3[c])==latest,qc,n(q.c[c]),n(q.lo3[c])+" / "+n(q.hi3[c]));
  check(k,"K1 15분 정렬 미충족","15m DI·종가·몸통",latest!=0&&q.di[c]==latest&&q.price[c]==latest&&latest*(q.c[c]-q.o[c])>0,qc,dir(q.di[c])+" / "+dir(q.price[c]),dir(latest));
  check(k,"K1 ATR 이격도 미충족","15m EMA20 이격",latest!=0&&latest*(q.c[c]-q.e20[c])<=2*q.atr[c],qc,n(latest==0?Double.NaN:latest*(q.c[c]-q.e20[c])/q.atr[c])+" ATR","≤2 ATR");
  check(j,"J1 ATR 확대 미충족","4h ATR 비율",ratio>=1,fa,n(100*ratio)+"%","≥100%");
  check(j,"J1 ADX 미충족","4h ADX",f.adx[a]>=20,fa,n(f.adx[a]),"≥20");
  check(j,"DI 방향 미충족","4h DI",strong!=0,fa,dir(strong),"LONG 또는 SHORT");
  check(j,"EMA 방향 정렬 미충족","4h EMA20/50",strong!=0&&f.trend[a]==strong,fa,dir(f.trend[a]),dir(strong));
  check(j,"종가 위치 미충족","4h 종가 vs EMA20",strong!=0&&f.price[a]==strong,fa,n(f.c[a])+" / "+n(f.e20[a]),dir(strong));
  check(j,"채널 돌파 미충족","4h 20봉 종가 돌파",strong!=0&&L2Signal.breakDir(f.c[a],f.hi20[a],f.lo20[a])==strong,fa,n(f.c[a]),n(f.lo20[a])+" / "+n(f.hi20[a]));
  check(j,"ATR 이격도 미충족","4h EMA20 이격",strong!=0&&strong*(f.c[a]-f.e20[a])<=3*f.atr[a],fa,n(strong==0?Double.NaN:strong*(f.c[a]-f.e20[a])/f.atr[a])+" ATR","≤3 ATR");
  JSONArray ratios=new JSONArray();for(int i=Math.max(0,f.time.length-120);i<f.time.length;i++){double r=100*f.atr[i]/f.medianAtr[i];if(Double.isFinite(r)){JSONObject x=new JSONObject();x.put("t",f.end(i));x.put("v",r);ratios.put(x);}}o.put("atrRatioSeries",ratios);
 }
 static void blocks(android.content.SharedPreferences p,String name,JSONObject snapshot)throws JSONException{
  String state=snapshot.optString("state");for(String key:new String[]{"kChecks","jChecks"}){
   if(state.equals("K1 준비")&&!key.equals("kChecks")||state.equals("J1 추세")&&!key.equals("jChecks"))continue;
   JSONArray a=snapshot.optJSONArray(key);if(a==null)continue;
   for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);if(!x.optBoolean("ok")){
     // Historical K1 prep remains valid even when the current 4h condition has already widened.
     if(key.equals("kChecks")&&snapshot.optLong("prepAt")>0&&i<4)continue;
     Upgrade122.blocked(p,name,x.optLong("bar"),x.optString("key"));
   }}
  }
 }
 static void trace(JSONObject s,String name,L2Market.Data d,String result,String reason,long when)throws JSONException{
  JSONObject counts=AnalysisService.getObject(s,"signalCounts131");String key=result;
  counts.put(key,counts.optLong(key)+1);
  if(d!=null){long delay=Math.max(0,when-d.minuteClose);counts.put("delaySumMs",counts.optLong("delaySumMs")+delay);counts.put("delayMaxMs",Math.max(counts.optLong("delayMaxMs"),delay));}
  JSONArray a=AnalysisService.getArray(s,"signalLog131");JSONObject x=new JSONObject();x.put("symbol",name);x.put("result",result);x.put("reason",reason);x.put("processedAt",when);
  if(d!=null){x.put("strategy",d.decision.state==L2Signal.K1?"K1":"J1");x.put("direction",dir(d.decision.dir));x.put("signalAt",d.minute);x.put("minuteClose",d.minuteClose);x.put("analysisAt",d.analyzedAt);x.put("analysisMs",d.analysisMs);x.put("delayMs",Math.max(0,when-d.minuteClose));JSONObject indicators=d.snapshot(name);for(String field:new String[]{"atrRatioSeries","adxSeries","oiSeries"})indicators.remove(field);x.put("indicators",indicators);if(result.equals("filled"))x.put("fillProcessedAt",when);}
  a.put(x);if(a.length()>300){JSONArray z=new JSONArray();for(int i=a.length()-300;i<a.length();i++)z.put(a.get(i));s.put("signalLog131",z);}
 }
 private L2Diagnostics(){}
}
