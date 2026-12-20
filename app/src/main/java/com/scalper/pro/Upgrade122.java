package com.scalper.pro;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
final class Upgrade122 {
 static final String P="v122_";
 static boolean enabled(SharedPreferences p,String k,boolean d){return p.getBoolean(P+k,d);}
 static double num(SharedPreferences p,String k,double d){return p.getFloat(P+k,(float)d);}
 static JSONObject state(SharedPreferences p){try{return new JSONObject(p.getString("state","{}"));}catch(Exception e){return new JSONObject();}}
 static boolean entryAllowed(SharedPreferences p){JSONObject s=state(p);return p.getBoolean("l2_reset_done",false)&&s.optBoolean("running")&&!s.optBoolean("systemStopped")&&s.optBoolean("allowEntries",true)&&(!p.getBoolean("networkSafetyPause",false)||enabled(p,"bypass",false));}
 static String risk(SharedPreferences p,JSONArray positions,String side,double equity,double margin){
  String mode=p.getString(P+"risk","B");int count=0,positive=0,armed=0;double sum=0,net=0;long now=System.currentTimeMillis();
  for(int i=0;i<positions.length();i++){JSONObject x=positions.optJSONObject(i);if(x==null||!side.equals(x.optString("s")))continue;count++;sum+=x.optDouble("m",0);double v=x.optDouble("unrealized",0);net+=v;if(v>0&&now-x.optLong("lastMarkTime",0)<90000)positive++;if(x.optBoolean("trailArmed")&&now-x.optLong("lastMarkTime",0)<90000)armed++;}
  if("B".equals(mode)&&count>=num(p,"maxSame",2))return "동일 방향 종목 한도";
  if("D".equals(mode)&&count+1>=num(p,"gateNth",3)){String g=p.getString(P+"gate","합산 수익");boolean ok="합산 수익".equals(g)?net>0&&positive>0:"모두 수익".equals(g)?positive==count:"트레일링 하나".equals(g)?armed>0:armed==count;if(!ok)return "동일 방향 수익 보호";}
  if("C".equals(mode)||("D".equals(mode)&&enabled(p,"gateCap",false))){String seq=p.getString(P+"cap","20/20/15/10");String[] a=seq.split("/");double limit=equity*.65;try{int n=Math.min(count,a.length-1);double rate=Double.parseDouble(a[n])/100;limit=equity*rate;if(margin>limit+.001)return "동일 방향 증거금 비율";}catch(Exception ignored){}if(sum+margin>equity*.65+.001)return "동일 방향 총 증거금";}
  return "";
 }
 static double directionalMargin(SharedPreferences p,JSONArray positions,String side,double equity,double margin){String mode=p.getString(P+"risk","B");if(!"C".equals(mode)&&!("D".equals(mode)&&enabled(p,"gateCap",false)))return margin;int n=0;double sum=0;for(int i=0;i<positions.length();i++){JSONObject x=positions.optJSONObject(i);if(x!=null&&side.equals(x.optString("s"))){n++;sum+=x.optDouble("m",0);}}double[] rates={.2,.2,.15,.1};return Math.max(0,Math.min(margin,Math.min(equity*rates[Math.min(n,3)],equity*.65-sum)));}
 static void blocked(SharedPreferences p,String name,long bar,String reasons){if(reasons.isEmpty())return;SharedPreferences.Editor e=p.edit();for(String r:reasons.split(" · ")){String k=P+"block_"+r,seen=P+"seen_"+name+"_"+r;if(p.getLong(seen,-1)!=bar){e.putLong(seen,bar).putLong(k,p.getLong(k,0)+1);}}e.apply();}
 static boolean marksFresh(JSONArray ps,long now){for(int i=0;i<ps.length();i++){JSONObject p=ps.optJSONObject(i);if(p==null||!SwingRisk.quoteFresh(p.optLong("lastMarkTime",0),now))return false;}return true;}
 static void asset(JSONObject s,JSONArray ps,long now,long day,double eq)throws JSONException{
  JSONArray a=s.optJSONArray("asset122");if(a==null)a=new JSONArray();
  JSONObject last=a.optJSONObject(a.length()-1);if(last==null||now-last.optLong("time")>=300000){
   boolean fresh=marksFresh(ps,now);JSONObject x=new JSONObject();x.put("time",now);x.put("equity",eq);x.put("cash",s.optDouble("cash",100));x.put("fresh",fresh);a.put(x);s.put("asset122",a);
  }
  JSONObject rows=s.optJSONObject("daily122");if(rows==null)rows=new JSONObject();String key=String.valueOf(day);JSONObject row=rows.optJSONObject(key);if(row==null){row=new JSONObject();row.put("day",day);if(now-day<=300000&&marksFresh(ps,now)){row.put("base",eq);row.put("baseTime",now);}rows.put(key,row);}if(marksFresh(ps,now)){row.put("last",eq);row.put("lastTime",now);}s.put("daily122",rows);
 }
}
