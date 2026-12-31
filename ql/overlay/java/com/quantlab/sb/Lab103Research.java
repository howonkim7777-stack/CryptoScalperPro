package com.quantlab.sb;
import org.json.*;
/** Independent, never sends orders or modifies operational account. Minute samples only. */
final class Lab103Research {
 static JSONObject object(JSONObject x,String k)throws JSONException{JSONObject v=x.optJSONObject(k);if(v==null){v=new JSONObject();x.put(k,v);}return v;}
 static JSONArray array(JSONObject x,String k)throws JSONException{JSONArray v=x.optJSONArray(k);if(v==null){v=new JSONArray();x.put(k,v);}return v;}
 static void sample(JSONObject state,String name,L2Market.Data d)throws JSONException{
  JSONObject book=object(state,"ql103Research");
  if(d.minuteClose!=System.currentTimeMillis()/L2Signal.M*L2Signal.M)return;
  JSONObject seen=object(book,"seen");if(seen.optLong(name)>=d.minuteClose)return;seen.put(name,d.minuteClose);
  int[] sig=Lab103Signal.evaluate(d.f,d.h,d.q,d.minute);int a=d.f.at(d.minute);
  if(a<0||!Double.isFinite(d.f.atr[a])||d.f.atr[a]<=0)return;double atr=d.f.atr[a],mark=d.price;
  for(int j=0;j<sig.length;j++){
   JSONObject account=object(book,""+j),positions=object(account,"positions"),p=positions.optJSONObject(name);
   double cash=account.optDouble("cash",100),equity=cash,used=0,exposure=0;
   for(java.util.Iterator<String> it=positions.keys();it.hasNext();){JSONObject z=positions.optJSONObject(it.next());if(z!=null){equity+=z.optDouble("unrealized",0);used+=z.optDouble("margin");exposure+=z.optDouble("risk",0);}}
   if(p!=null){
    int dir=p.optInt("dir");double entry=p.optDouble("entry"),qty=p.optDouble("qty"),margin=p.optDouble("margin"),rr=dir*(mark-entry)/entry*2;
    double peak=Math.max(rr,p.optDouble("peak",0)),ext=dir>0?Math.max(mark,p.optDouble("extreme",entry)):Math.min(mark,p.optDouble("extreme",entry));p.put("peak",peak).put("extreme",ext).put("unrealized",dir*(mark-entry)*qty);
    boolean adverse=false;for(int i=a;i>=0&&d.f.end(i)>p.optLong("last4");i--)if(L2Signal.breakDir(d.f.c[i],d.f.hi10[i],d.f.lo10[i])==-dir)adverse=true;p.put("last4",d.f.end(a));
    double stop=p.optDouble("stop");String reason=L2Signal.triggered(dir,mark,stop)?"STOP":adverse?"CHANNEL":p.optBoolean("k1")&&d.minuteClose-p.optLong("time")>=96*L2Signal.H?"TIME":"";
    if(j>0&&Lab103Risk.hit(dir,mark,entry,2,.03))reason="CAP";
    if(j>0&&peak>=.04&&peak-rr>=.02)reason="PROTECT";
    if(!reason.isEmpty()){
     double exit=SwingRisk.marketExit(mark,dir),fee=(entry+exit)*qty*.0005,net=dir*(exit-entry)*qty-fee;
     account.put("cash",cash+net).put("closed",account.optInt("closed")+1).put("wins",account.optInt("wins")+(net>0?1:0)).put("grossWin",account.optDouble("grossWin",0)+Math.max(0,net)).put("grossLoss",account.optDouble("grossLoss",0)+Math.max(0,-net));
     JSONObject t=new JSONObject().put("symbol",name).put("direction",dir).put("entryTime",p.optLong("time")).put("time",d.minuteClose).put("entry",entry).put("exit",exit).put("margin",margin).put("net",net).put("reason",reason).put("peakGrossRoe",peak);
     array(account,"trades").put(t);positions.remove(name);
    }else if(p.optBoolean("armed")||dir*(ext-entry)>=3*p.optDouble("atr")){p.put("armed",true).put("stop",L2Signal.trail(dir,stop,ext,atr));}
   }else if(sig[j]!=0&&equity>0){
    int dir=sig[j];double entry=SwingRisk.marketEntry(mark,dir),stop=entry-dir*3*atr,margin=Math.min(equity*.10,Math.max(0,Math.min(equity*.8,cash)-used));
    if(j>0){stop=Lab103Risk.tighter(dir,stop,Lab103Risk.stop(dir,entry,2,.03));margin=Lab103Risk.sized(margin,equity,exposure,Lab103Risk.estimatedLoss(entry,stop,dir,2));}
    if(margin>0&&stop>0){positions.put(name,new JSONObject().put("dir",dir).put("entry",entry).put("qty",margin*2/entry).put("margin",margin).put("risk",margin*Lab103Risk.estimatedLoss(entry,stop,dir,2)).put("time",d.minuteClose).put("atr",atr).put("stop",stop).put("extreme",entry).put("peak",0).put("unrealized",dir*(mark-entry)*margin*2/entry).put("last4",d.f.end(a)).put("k1",j==1||(j==0&&d.decision.state==2)));account.put("entries",account.optInt("entries")+1);}
   }
   double eq=account.optDouble("cash",100);for(java.util.Iterator<String> it=positions.keys();it.hasNext();){JSONObject z=positions.optJSONObject(it.next());if(z!=null)eq+=z.optDouble("unrealized",0)-z.optDouble("qty",0)*z.optDouble("entry",0)*.0005;}
   double high=Math.max(account.optDouble("high",100),eq);account.put("equity",eq).put("high",high).put("mdd",Math.max(account.optDouble("mdd",0),high>0?(high-eq)/high:0));
  }
 }
}
