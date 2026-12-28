package com.crosslab.swingauto;
import android.content.*;
import java.io.*;
import com.quantlab.paper.*;
public final class Bridge {
 public static boolean desired(Context c){Engine e=Store.model(c);synchronized(e){return e.settings.live;}}
 public static void channels(Context c){Alerts.channels(c);}
 public static void bypass(Context c,boolean value){Engine e=Store.model(c);synchronized(e){e.settings.bypass=value;Store.get(c).save(e);}}
 public static void control(Context c,int mode){Engine e=Store.model(c);synchronized(e){if(mode==1){e.settings.live=true;e.settings.entry=true;}else if(mode==0)e.settings.entry=false;else{e.settings.live=false;e.settings.entry=false;}Store.get(c).save(e);}Alerts.expected(c,mode==1||mode==0&&desired(c));}
 public static ModuleSnapshot snapshot(Context c,int index){Engine e=Store.model(c);synchronized(e){Engine.Account a=e.accounts[index];ModuleSnapshot s=new ModuleSnapshot("CL "+Engine.ACC[index]);s.initial=a.initial(e.settings.initial);s.equity=a.equity(e.settings.initial,e.markets);s.net=a.net;s.profit=a.profit;s.loss=a.loss;s.mdd=a.dd/s.initial;s.positions=a.pos.size();s.closed=a.trades.size();s.wins=a.wins;s.last=e.lastRx;for(Engine.Position p:a.pos.values()){Engine.Market m=e.markets.get(p.symbol);if(m==null||System.currentTimeMillis()-m.quoteTime>90000)s.fresh=false;}s.desired=e.settings.live;s.active=PaperService.active;s.ready=true;s.entry=e.settings.entry;s.status=e.status;s.day=a.dayNet;for(Engine.Trade t:a.trades){if(!Double.isFinite(t.pnl))continue;ModuleSnapshot.Trade r=new ModuleSnapshot.Trade(t.symbol,t.d>0?"LONG":"SHORT",Engine.source(t.entrySource),t.reason,t.x,t.pnl);
 r.entryTime=t.t;r.entryPrice=t.e>0?t.e:Double.NaN;r.exitPrice=t.p>0?t.p:Double.NaN;r.margin=t.margin>0?t.margin:Double.NaN;r.leverage=t.lev>0?t.lev:Double.NaN;r.roePct=t.margin>0?100*t.pnl/t.margin:Double.NaN;r.fees=t.commission;r.funding=t.funding;r.peakNetPct=t.peakRoe;r.regime=t.regimeAtEntry;r.flag=t.flag;s.trades.add(r);}for(java.util.Map.Entry<Long,Double> d:a.dailyEquity.entrySet())s.assets.add(new double[]{d.getKey()*86400000L,d.getValue()});return s;}}
 public static void backup(Context c,OutputStream out)throws Exception{Engine e=Store.model(c);synchronized(e){ClTransfer.write(c,e,out);}}
 public static void restore(Context c,InputStream in)throws Exception{if(PaperService.active||desired(c))throw new IOException("CL 엔진 정지 후 이관");ClTransfer.restore(c,in);}
}
