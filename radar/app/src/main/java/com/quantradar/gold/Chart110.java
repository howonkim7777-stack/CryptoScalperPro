package com.quantradar.gold;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;
import static com.quantradar.gold.MainActivity.*;

/** Chart UI owns immutable snapshots; rendering and gestures never acquire the engine lock. */
final class Chart110 extends View {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static final int[] COLORS={GOLD,BLUE,0xffc38eff,0xffe3f4ff};
 static final String[] MARKS={"준비","임박","확정","취소/만료","T8","실제 진입","실제 청산","기타/레이더"};
 static final class P {final Bar b;final double[] v;final boolean live;P(Frame f,int i,boolean live){b=f.b.get(i);v=new double[]{f.e7[i],f.e20[i],f.e50[i],f.e99[i],f.dif[i],f.dea[i],f.hist[i],f.rsi6[i],f.rsi14[i],f.adx[i],f.plus[i],f.minus[i],f.atr[i]};this.live=live;}}
 static final class Mark {final long t;final int kind,color;final String desc;Mark(long t,int k,int c,String d){this.t=t;kind=k;color=c;desc=d;}}
 final MainActivity a;final RadarStore db;final int sym,tf;final boolean interactive;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final SharedPreferences pref;
 final ScaleGestureDetector pinch; final GestureDetector touch;
 volatile boolean pending;volatile long revision=-1;volatile P[] closed=new P[0];volatile P live;P[] points=new P[0];Map<Long,List<Mark>> marks=Collections.emptyMap();long markerVersion=-1;
 int count,mask;double right=-1;long picked=0,measureStart=0;boolean follow=true,measure=false,selected=false;float lastX;boolean dragging=false;TextView info,quote;double oi=Double.NaN,vwap=Double.NaN;String status="";
 Chart110(MainActivity a,RadarStore db,int s,int tf,boolean interactive){super(a);this.a=a;this.db=db;sym=s;this.tf=tf;this.interactive=interactive;pref=a.getSharedPreferences("qr110_ui",0);count=interactive?pref.getInt(key()+"_count",55):55;follow=!interactive||pref.getBoolean(key()+"_follow",true);mask=pref.getInt("marks",255);setBackgroundColor(CARD);
  pinch=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector g){if(points.length<2)return true;double f=Math.max(0,Math.min(1,g.getFocusX()/plotWidth()));double index=right-count+1+f*count;count=Math.max(12,Math.min(240,(int)Math.round(count/g.getScaleFactor())));right=index+(1-f)*count-1;follow=false;clamp();invalidate();return true;}});
  touch=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){public boolean onDown(MotionEvent e){return true;}public void onLongPress(MotionEvent e){selected=true;pick(e.getX());}public boolean onSingleTapUp(MotionEvent e){if(e.getY()<a.dp(34)){markerDetails(e.getX());return true;}selected=true;pick(e.getX());return true;}});
 }
 String key(){return "plot_"+sym+"_"+tf;}
 void bind(TextView info,TextView quote){this.info=info;this.quote=quote;}
 void refresh(){if(pending||!isAttachedToWindow()||!a.hasWindowFocus())return;pending=true;worker.execute(()->{
  P[] cp;P lp=null;Map<Long,List<Mark>> marker=null;double oi0,vw;String st;int n;
  synchronized(db){Market m=db.market[sym];Series s=m.frame(tf);long rev=s.revision();cp=closed;if(rev!=revision){Frame f=s.closedFrame();cp=new P[f.i+1];for(int i=0;i<cp.length;i++)cp[i]=new P(f,i,false);closed=cp;revision=rev;}if(s.attached()){Frame f=s.progressFrame();if(f.i>=0)lp=new P(f,f.i,true);}oi0=m.oi;vw=m.vwap(true);st=m.fresh(db.now(),db.d.settings)?"실시간":"지연";
   long ver=db.d.seq*31+db.d.events.size()*17L+db.d.trades.size()*13L+db.d.trendEvents.size();if(interactive&&ver!=markerVersion){markerVersion=ver;marker=new HashMap<>();long min=cp.length==0?0:cp[0].b.t;for(Event e:db.d.events)if(SYMBOLS[sym].equals(e.symbol)&&e.time>=min){int k=e.stage.startsWith("준비")?0:e.stage.contains("임박")?1:Review110.confirmation(e.stage)?2:e.stage.contains("취소")||e.stage.contains("만료")?3:7;add(marker,new Mark(e.time,k,k==0?GOLD:k==1?BLUE:k==3?MUTED:e.dir==0?GREEN:RED,e.models+" "+e.stage+" "+direction(e.dir)+" · "+time(e.time)+" · "+fmt(e.price)+" · "+e.note));}for(Trend105.Change t:db.d.trendEvents)if(SYMBOLS[sym].equals(t.symbol)&&t.bar>=min)add(marker,new Mark(t.bar,4,GOLD,"T8 "+Trend105.direction(t.direction)+" "+time(t.bar)));for(Trade t:db.d.trades)if(SYMBOLS[sym].equals(t.symbol)){if(t.entryTime>=min)add(marker,new Mark(t.entryTime,5,BLUE,"실제 진입 "+fmt(t.entry)+" "+time(t.entryTime)));if(t.closed&&t.exitTime>=min)add(marker,new Mark(t.exitTime,6,RED,"실제 청산 "+fmt(t.exit)+" "+time(t.exitTime)));}}
  }
  final P[] fcp=cp;final P flp=lp;final Map<Long,List<Mark>> fm=marker;post(()->{pending=false;if(!isAttachedToWindow())return;long old=points.length==0?pref.getLong(key()+"_right",0):points[Math.max(0,Math.min(points.length-1,(int)Math.round(right)))].b.t;boolean changed=points.length==0||points.length!=fcp.length+(flp==null?0:1)||points[0]!= (fcp.length==0?flp:fcp[0]);if(changed){points=Arrays.copyOf(fcp,fcp.length+(flp==null?0:1));}if(flp!=null&&points.length>0)points[points.length-1]=flp;if(fm!=null)marks=fm;oi=oi0;vwap=vw;status=st;if(follow)right=points.length-1;else if(changed)right=find(old);clamp();if(quote!=null&&points.length>0)quote.setText(SYMBOLS[sym]+"  "+fmt(points[points.length-1].b.c)+"  "+status);updateInfo();invalidate();});
 });}
 void add(Map<Long,List<Mark>> map,Mark m){long t=Math.floorDiv(m.t,tf*MIN)*tf*MIN;map.computeIfAbsent(t,k->new ArrayList<>()).add(m);}
 int find(long t){int lo=0,hi=points.length-1;while(lo<hi){int mid=(lo+hi)/2;if(points[mid].b.t<t)lo=mid+1;else hi=mid;}return lo;}
 void clamp(){right=Math.max(Math.min(count-1,points.length-1),Math.min(points.length-1,right));}
 float plotWidth(){return Math.max(1,getWidth()-a.dp(64));}
 double step(){return plotWidth()/(count+2.0);}
 float x(int i){return (float)((i-right+count-.5)*step());}
 int at(float x){return Math.max(0,Math.min(points.length-1,(int)Math.round(right-count+.5+x/step())));}
 void pick(float x){if(points.length==0)return;picked=points[at(x)].b.t;if(measure&&measureStart==0)measureStart=picked;updateInfo();invalidate();}
 void latest(){follow=true;right=points.length-1;picked=0;selected=false;measureStart=0;save();updateInfo();invalidate();}
 void measure(){measure=!measure;measureStart=0;picked=0;selected=false;updateInfo();invalidate();}
 void filters(){boolean[] b=new boolean[8];for(int i=0;i<8;i++)b[i]=(mask&(1<<i))!=0;new AlertDialog.Builder(a).setTitle("차트 표시 · 감시/알림과 독립").setMultiChoiceItems(MARKS,b,(d,i,v)->b[i]=v).setPositiveButton("적용",(d,w)->{mask=0;for(int i=0;i<8;i++)if(b[i])mask|=1<<i;pref.edit().putInt("marks",mask).apply();invalidate();}).setNegativeButton("취소",null).show();}
 void markerDetails(float x){if(points.length==0)return;List<Mark> ms=marks.get(points[at(x)].b.t);if(ms==null)return;StringBuilder b=new StringBuilder();for(Mark m:ms)if((mask&(1<<m.kind))!=0)b.append(m.desc).append("\n\n");if(b.length()>0)new AlertDialog.Builder(a).setTitle("해당 봉 기록").setMessage(b).setPositiveButton("닫기",null).show();}
 void save(){if(!interactive||points.length==0)return;pref.edit().putInt(key()+"_count",count).putBoolean(key()+"_follow",follow).putLong(key()+"_right",points[Math.max(0,Math.min(points.length-1,(int)Math.round(right)))].b.t).apply();}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();post(this::refresh);}
 @Override public boolean onTouchEvent(MotionEvent e){if(!interactive)return false;pinch.onTouchEvent(e);touch.onTouchEvent(e);switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:getParent().requestDisallowInterceptTouchEvent(true);lastX=e.getX();dragging=false;selected=false;return true;case MotionEvent.ACTION_POINTER_DOWN:dragging=true;return true;case MotionEvent.ACTION_MOVE:if(!pinch.isInProgress()&&e.getPointerCount()==1){float dx=e.getX()-lastX;if(selected)pick(e.getX());else if(dragging||Math.abs(dx)>a.dp(2)){dragging=true;follow=false;right-=dx/step();clamp();invalidate();}lastX=e.getX();}return true;case MotionEvent.ACTION_POINTER_UP:lastX=e.getX(e.getActionIndex()==0?1:0);return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);save();return true;}return true;}
 void updateInfo(){if(info==null||points.length==0)return;int i=picked==0?points.length-1:find(picked);P q=points[i];Bar b=q.b;String msg=time(b.t)+" · "+(q.live?"진행봉":"확정봉")+(measure?" · 측정 모드":"")+"\nO "+fmt(b.o)+"  H "+fmt(b.h)+"\nL "+fmt(b.l)+"  C "+fmt(b.c)+"   "+pct(Review110.candle(b))+"\n고저폭 "+pct(Review110.range(b))+" · 거래량 "+compact(b.v)+"\nEMA7 "+fmt(q.v[0])+" · 20 "+fmt(q.v[1])+"\nEMA50 "+fmt(q.v[2])+" · 99 "+fmt(q.v[3])+"\nDIF "+fmt(q.v[4])+" · DEA "+fmt(q.v[5])+" · H "+fmt(q.v[6])+"\nRSI6 "+compact(q.v[7])+" · RSI14 "+compact(q.v[8])+" · ADX "+compact(q.v[9])+"\n+DI "+compact(q.v[10])+" · −DI "+compact(q.v[11])+" · ATR "+fmt(q.v[12])+"\n"+(i==points.length-1?"현재 참고 VWAP "+fmt(vwap)+" · OI "+pct(oi):"과거 VWAP/OI 미확보 · N/A");
 if(tf==3||tf==1)msg+="\n"+(tf==3?"3m D 기준 참고":"1m D 과거 연구 참고")+" · 기본 DIF/ATR "+compact(q.v[12]>0?q.v[4]/q.v[12]:Double.NaN)+" · 가격−EMA99/ATR "+compact(q.v[12]>0?(b.c-q.v[3])/q.v[12]:Double.NaN);
 if(measureStart>0){int j=find(measureStart);msg+="\n측정 "+pct(100*(b.c/points[j].b.c-1))+" · "+dur(Math.abs(b.t-points[j].b.t)/1000)+" · "+Math.abs(i-j)+"봉";}
 if(!msg.contentEquals(info.getText()))info.setText(msg);}
 void line(Canvas c,float x,float y,float xx,float yy,int color){p.setColor(color);p.setStrokeWidth(a.dp(1));c.drawLine(x,y,xx,yy,p);}
 void label(Canvas c,String t,float x,float y,int color){p.setColor(color);p.setTextSize(a.dp(10));c.drawText(t,x,y,p);}
 @Override protected void onDraw(Canvas c){super.onDraw(c);if(points.length==0){label(c,"데이터 동기화 중",10,25,MUTED);return;}int end=Math.min(points.length-1,(int)Math.ceil(right)),start=Math.max(0,(int)Math.floor(right-count+1));float w=plotWidth(),h=getHeight(),top=a.dp(36),bot=h*.60f,vtop=bot+a.dp(10),vbot=h*.76f,mtop=vbot+a.dp(8),mbot=h-a.dp(23);double lo=Double.POSITIVE_INFINITY,hi=0,vol=1,mac=1e-10;
  for(int i=start;i<=end;i++){P q=points[i];lo=Math.min(lo,q.b.l);hi=Math.max(hi,q.b.h);vol=Math.max(vol,q.b.v);for(int j=0;j<4;j++)if(finite(q.v[j])){lo=Math.min(lo,q.v[j]);hi=Math.max(hi,q.v[j]);}for(int j=4;j<=6;j++)mac=Math.max(mac,Math.abs(q.v[j]));}double pad=Math.max((hi-lo)*.06,Math.max(hi*1e-6,1e-10));lo-=pad;hi+=pad;final double low=lo,high=hi;java.util.function.DoubleFunction<Float> y=v->(float)(bot-(v-low)/(high-low)*(bot-top));float zero=(mtop+mbot)/2;double mw=(mbot-mtop)/2/mac;
  label(c,"EMA7",4,a.dp(12),GOLD);label(c,"20",a.dp(50),a.dp(12),BLUE);label(c,"50",a.dp(76),a.dp(12),COLORS[2]);label(c,"99",a.dp(104),a.dp(12),COLORS[3]);label(c,"VOL / MACD",a.dp(135),a.dp(12),MUTED);
  for(int j=0;j<=4;j++){double v=hi-(hi-lo)*j/4;float yy=y.apply(v);line(c,0,yy,w,yy,0xff293748);label(c,fmt(v),w+2,yy+3,MUTED);}line(c,0,zero,w,zero,MUTED);label(c,"0",w+2,zero,MUTED);
  c.save();c.clipRect(0,0,w,h);float half=(float)Math.max(1,step()*.32);for(int i=start;i<=end;i++){P q=points[i];Bar b=q.b;float xx=x(i);int color=b.c>=b.o?GREEN:RED;line(c,xx,y.apply(b.h),xx,y.apply(b.l),color);p.setColor(color);float yy=y.apply(Math.max(b.o,b.c)),yb=y.apply(Math.min(b.o,b.c));c.drawRect(xx-half,yy,xx+half,Math.max(yy+1,yb),p);c.drawRect(xx-half,(float)(vbot-b.v/vol*(vbot-vtop)),xx+half,vbot,p);p.setColor(q.v[6]>=0?GREEN:RED);float mh=(float)(zero-q.v[6]*mw);c.drawRect(xx-half,Math.min(zero,mh),xx+half,Math.max(zero,mh),p);
   if(i>start){P prev=points[i-1];for(int j=0;j<4;j++)line(c,x(i-1),y.apply(prev.v[j]),xx,y.apply(q.v[j]),COLORS[j]);for(int j=4;j<6;j++)line(c,x(i-1),(float)(zero-prev.v[j]*mw),xx,(float)(zero-q.v[j]*mw),COLORS[j-4]);}
   List<Mark> ms=marks.get(b.t);if(ms!=null){int n=0;Mark first=null;for(Mark m:ms)if((mask&(1<<m.kind))!=0){if(first==null)first=m;n++;}if(first!=null){p.setColor(first.color);c.drawCircle(xx,a.dp(24),a.dp(3),p);if(n>1)label(c,""+n,xx+a.dp(3),a.dp(27),TEXT);}}
   if(i==start||i==end||i%(Math.max(1,count/3))==0)label(c,time(b.t).substring(0,11),Math.max(0,xx-a.dp(25)),h-a.dp(5),MUTED);
  }if(picked>0){int i=find(picked);if(i>=start&&i<=end){line(c,x(i),top,x(i),mbot,TEXT);line(c,0,y.apply(points[i].b.c),w,y.apply(points[i].b.c),TEXT);}}c.restore();
  double last=points[points.length-1].b.c;if(last>=lo&&last<=hi){float yy=y.apply(last);line(c,0,yy,w,yy,GOLD);label(c,fmt(last),w+2,yy,GOLD);}if(picked>0){int i=find(picked);if(i>=start&&i<=end)label(c,fmt(points[i].b.c),w+2,y.apply(points[i].b.c)+a.dp(10),TEXT);}
 }
}
