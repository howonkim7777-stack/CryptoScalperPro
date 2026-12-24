package com.quantlab.paper;
import org.json.*;
import java.util.*;
public final class ModuleSnapshot {
 public String id,status="대기"; public double initial,equity,net,profit,loss,mdd,day;
 public int positions,closed,wins;public boolean desired,active,entry,ready,fresh=true;public long last;
 public final ArrayList<Trade> trades=new ArrayList<>();public final ArrayList<double[]> assets=new ArrayList<>();
 public ModuleSnapshot(String id){this.id=id;}
 public static class Trade{public String symbol,side,strategy,reason; public long time;public double pnl;public Trade(String n,String s,String st,String r,long t,double p){symbol=n;side=s;strategy=st;reason=r;time=t;pnl=p;}}
 public static ModuleSnapshot from(String id,JSONObject state){
  ModuleSnapshot s=new ModuleSnapshot(id);s.initial=state.optDouble("initialEquity",100);s.equity=state.optDouble("cash",s.initial);
  JSONArray ps=state.optJSONArray("positions"),ts=state.optJSONArray("trades"),as=state.optJSONArray("asset122");s.positions=ps==null?0:ps.length();if(ps!=null)for(int i=0;i<ps.length();i++){JSONObject p=ps.optJSONObject(i);if(p!=null){s.equity+=p.optDouble("unrealized",0);if(System.currentTimeMillis()-p.optLong("lastMarkTime",0)>90000)s.fresh=false;}}
  if(ts!=null)for(int i=0;i<ts.length();i++){JSONObject t=ts.optJSONObject(i);if(t!=null)s.trades.add(new Trade(t.optString("n"),t.optString("s"),t.optString("strategy123",t.optString("strategy","")),t.optString("r"),t.optLong("time"),t.optDouble("p",0)));}
  if(as!=null)for(int i=0;i<as.length();i++){JSONObject a=as.optJSONObject(i);if(a!=null&&a.optBoolean("fresh",true)&&a.has("equity"))s.assets.add(new double[]{a.optLong("time"),a.optDouble("equity")});}
  s.closed=state.optInt("closed",s.trades.size());s.wins=state.optInt("wins",0);s.profit=state.optDouble("grossWins",0);s.loss=Math.abs(state.optDouble("grossLosses",0));s.net=s.profit-s.loss;s.mdd=state.optDouble("maxDrawdown",0);s.day=s.equity-state.optDouble("dayStartEquity",s.initial);s.desired=state.optBoolean("running")&&!state.optBoolean("systemStopped");s.entry=state.optBoolean("allowEntries");s.ready=state.has("cash");return s;
 }
}
