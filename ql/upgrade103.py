from pathlib import Path
def apply(dst):
 p=dst/'java/com/quantlab/sb/AnalysisService.java'
 s=p.read_text()
 def rep(a,b):
  nonlocal s
  assert a in s,a
  s=s.replace(a,b,1)
 rep('volatile long lastCompleteScan=0;volatile boolean completeScan=false;','volatile long lastCompleteScan=0;volatile boolean completeScan=false;long ql103FullMinute=-1,ql103FullEpoch=-1;boolean ql103FullOi=false;')
 rep('boolean oiEnabled=initial.optBoolean("oiEnabled",false);','boolean oiEnabled=initial.optBoolean("oiEnabled",false);if(ql103FullMinute==minuteClose&&ql103FullEpoch==epoch&&ql103FullOi==oiEnabled)return;')
 rep('if(analyzed==WATCH.length)pref.edit()','if(analyzed==WATCH.length){ql103FullMinute=minuteClose;ql103FullEpoch=epoch;ql103FullOi=oiEnabled;}if(analyzed==WATCH.length)pref.edit()')
 rep('if(!Upgrade122.state(p).optBoolean("running"))return;for(String n:WATCH)', 'JSONObject state=Upgrade122.state(p);if(!state.optBoolean("running")||!state.optBoolean("oiEnabled",false))return;for(String n:WATCH)')
 rep('p.put("peakRoe",Math.max(finiteOr(p.optDouble("peakRoe",0),0),roe));','p.put("peakRoe",Math.max(finiteOr(p.optDouble("peakRoe",0),0),roe));p.put("ql103Mae",Math.min(p.optDouble("ql103Mae",0),roe));')
 rep('JSONArray trades=getArray(s,"trades"),next=', 'if(p.has("ql103Cap"))t.put("ql103Cap",p.optDouble("ql103Cap"));t.put("peakRoe",p.optDouble("peakRoe",0));if(p.has("ql103Mae"))t.put("maeGrossPct",100*p.optDouble("ql103Mae"));t.put("activeStop",p.optDouble("stop"));t.put("stopGrossRoe",direction(p)*(p.optDouble("stop")-entry)/entry*Math.max(1,p.optInt("entryLeverage",2)));JSONArray trades=getArray(s,"trades"),next=')
 rep('static String entryBlock(','''static double protectedMargin(JSONObject s,JSONArray ps,int dir,double price,double atr){
  double max=margin(s,ps);if(!s.optBoolean("ql103Protected",true))return max;
  if(!(price>0&&atr>0))return 0;int lev=Math.max(1,s.optInt("leverage",2));double cap=Lab103Risk.cap(s.optDouble("ql103Cap",.03)),entry=SwingRisk.marketEntry(price,dir);
  double stop=Lab103Risk.tighter(dir,entry-dir*3*atr,Lab103Risk.stop(dir,entry,lev,cap));
  double exposure=0;for(int i=0;i<ps.length();i++){JSONObject p=ps.optJSONObject(i);if(p==null)continue;double ep=p.optDouble("e"),mark=p.optDouble("lastLiveQuote",ep),qty=p.optDouble("q"),z=p.optDouble("stop",p.optDouble("l2Stop"));int d=direction(p);if(!(ep>0&&mark>0&&qty>0&&z>0))return 0;exposure+=Math.max(0,d*(mark-z)*qty)+qty*mark*.0007;}
  return Lab103Risk.sized(max,equity(s,ps),exposure,Lab103Risk.estimatedLoss(entry,stop,dir,lev));
 }
 static String entryBlock(''')
 rep('p.put("entryTime",time);p.put("entryLeverage",lev);','if(s.optBoolean("ql103Protected",true))p.put("ql103Cap",Lab103Risk.cap(s.optDouble("ql103Cap",.03)));p.put("entryTime",time);p.put("entryLeverage",lev);')
 rep('if(s.optBoolean("emergencyStop",false)){double z=', 'if(p.has("ql103Cap"))stop=Lab103Risk.tighter(dir,stop,Lab103Risk.stop(dir,entry,lev,p.optDouble("ql103Cap")));\n  if(s.optBoolean("emergencyStop",false)){double z=')
 rep('if(p.has("l2Stop")&&L2Signal.triggered', 'if(p.has("ql103Cap")&&Lab103Risk.hit(dir,mark,entry,Math.max(1,p.optInt("entryLeverage",2)),p.optDouble("ql103Cap")))return "QL 보호손절";\n  if(p.has("l2Stop")&&L2Signal.triggered')
 rep('double m=margin(s,ps);String block=!mode(s).equals("MANUAL")','double m=protectedMargin(s,ps,dir,quote.price,atr);String block=!mode(s).equals("MANUAL")')
 rep('double m=margin(s,ps);String strategy=a.state==2?', 'double m=protectedMargin(s,ps,a.dir,d.price,a.atr);String strategy=a.state==2?')
 rep('L2Signal.Decision a=d.decision;\n     if(d.display','L2Signal.Decision a=d.decision;\n     if(s.optBoolean("ql103ResearchEnabled",true)){try{Lab103Research.sample(s,name,d);}catch(Exception ex){s.put("ql103ResearchError",ex.toString());}}\n     if(d.display')
 rep('if(pos.optBoolean("pendingChannel")){if(L2Signal.F>0&&a.exitAt==d.minute&&a.exit==-dir&&d.minuteClose==System.currentTimeMillis()/L2Signal.M*L2Signal.M){updateMark(pos,d.price,d.minuteClose);close(s,ps,pos,d.price,d.minuteClose,"4h 역방향 10봉 채널 청산",false,pref);st.put("last1",d.minute);c.put("why","채널 청산 완료");pos=null;}else c.put("why","채널 청산 대기 · 최신 시장가");}', 'if(pos.optBoolean("pendingChannel"))c.put("why","채널 청산 대기 · 최신 시장가");')
 p.write_text(s)
 p=dst/'java/com/quantlab/sb/L2Market.java';s=p.read_text()
 rep('static final Map<String,JSONArray> oiCache=', '''static final Map<String,L2Signal.Frame> frameCache=new java.util.concurrent.ConcurrentHashMap<>();
 static final Map<String,Data> dataCache=new java.util.concurrent.ConcurrentHashMap<>();
 static L2Signal.Frame cachedFrame(Context ctx,String name,String interval,long tf,String prefix)throws Exception{
  String key=name+":"+interval;long now=System.currentTimeMillis(),end=now/tf*tf;L2Signal.Frame old=frameCache.get(key);
  if(old!=null&&old.end(old.time.length-1)==end)return old;
  L2Signal.Frame fresh=frame(BinanceNetwork.klines(ctx,name,interval,501,prefix),tf,System.currentTimeMillis());frameCache.put(key,fresh);return fresh;
 }
 static final Map<String,JSONArray> oiCache=''')
 rep('JSONArray r4=BinanceNetwork.klines(ctx,name,"4h",501,prefix),r1=BinanceNetwork.klines(ctx,name,"1h",501,prefix),r15=BinanceNetwork.klines(ctx,name,"15m",501,prefix);','String key=name+":"+oiRequired;Data same=dataCache.get(key);if(same!=null&&same.minuteClose==began/M*M)return same;\n  L2Signal.Frame f=cachedFrame(ctx,name,"4h",F,prefix),h=cachedFrame(ctx,name,"1h",H,prefix),q=cachedFrame(ctx,name,"15m",Q,prefix);')
 rep('Data d=new Data(frame(r4,F,now),frame(r1,H,now),frame(r15,Q,now),one,o,now);d.analysisMs=now-began;return d;','if(f.end(f.time.length-1)!=now/F*F||h.end(h.time.length-1)!=now/H*H||q.end(q.time.length-1)!=now/Q*Q)throw new IOException("확정봉 경계 변경 · 재검증");\n  Data d=new Data(f,h,q,one,o,now);d.analysisMs=now-began;dataCache.put(key,d);return d;')
 p.write_text(s)

 p=dst/'java/com/quantlab/sp/AnalysisService.java';s=p.read_text()
 rep('if(!Strategy123.ready(c,System.currentTimeMillis())||!entryCurrent(pref,revision,generation,false)||pref.getBoolean("lock_"+name,false))continue;','if(!Strategy123.ready(c,System.currentTimeMillis())||!entryCurrent(pref,revision,generation,false)||pref.getBoolean("lock_"+name,false))continue;\n if(pref.getBoolean("ql103Quality",false)){double dir="LONG".equals(side)?1:-1,atr=c.optDouble("atr15"),e=c.optDouble("ema20_15"),slope=c.optDouble("slope123"),adx=c.optDouble("adx");if(!(atr>0&&Double.isFinite(e)&&dir*slope>=.25&&adx>=25&&Math.abs(mark-e)/atr<=1.5)){blockCross(s,c,"QL 품질 필터");continue;}}')
 p.write_text(s)
