package com.quantradar.gold;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static com.quantradar.gold.MainActivity.*;
final class AssetPlot110 extends View{
 final MainActivity a;final List<Review110.Pt> data;final TextView readout;final Paint p=new Paint(3);double low,high;long first,last;int selected=-1;
 AssetPlot110(MainActivity a,List<Review110.Pt> all,long from,TextView readout){super(a);this.a=a;this.readout=readout;data=new ArrayList<>();for(Review110.Pt x:all)if(x.t>=from)data.add(x);if(data.isEmpty())return;first=data.get(0).t;last=data.get(data.size()-1).t;low=Double.POSITIVE_INFINITY;high=Double.NEGATIVE_INFINITY;for(Review110.Pt x:data){low=Math.min(low,x.value);high=Math.max(high,x.value);}double pad=Math.max(.01,(high-low)*.1);low-=pad;high+=pad;}
 float x(long t){return a.dp(4)+(getWidth()-a.dp(68))*(float)((t-first)/(double)Math.max(1,last-first));}
 float y(double v){return a.dp(12)+(getHeight()-a.dp(44))*(float)((high-v)/(high-low));}
 void label(Canvas c,String v,float x,float y,int color){p.setColor(color);p.setTextSize(a.dp(10));c.drawText(v,x,y,p);}
 @Override protected void onDraw(Canvas c){if(data.isEmpty()){label(c,"기간 내 자료 없음",8,28,MUTED);return;}float w=getWidth()-a.dp(59);for(int i=0;i<=4;i++){double v=high-(high-low)*i/4;float yy=y(v);p.setColor(0xff304052);c.drawLine(0,yy,w,yy,p);label(c,money(v),w+3,yy,MUTED);}Review110.Pt prev=null;for(Review110.Pt q:data){float xx=x(q.t),yy=y(q.value);if(prev!=null&&Review110.compatible(prev,q)&&q.t-prev.t<=Review110.DAY*2){p.setColor(GOLD);p.setStrokeWidth(a.dp(1.5f));p.setPathEffect(q.actual&&prev.actual?null:new DashPathEffect(new float[]{5,5},0));c.drawLine(x(prev.t),y(prev.value),xx,yy,p);p.setPathEffect(null);}p.setColor(q.actual?GOLD:BLUE);c.drawCircle(xx,yy,a.dp(q.actual?2.8f:1.6f),p);prev=q;}label(c,time(first).substring(0,11),4,getHeight()-a.dp(10),MUTED);label(c,time(last).substring(0,11),Math.max(4,w-a.dp(85)),getHeight()-a.dp(10),MUTED);if(selected>=0){Review110.Pt q=data.get(selected);p.setColor(TEXT);c.drawLine(x(q.t),0,x(q.t),getHeight()-a.dp(26),p);c.drawCircle(x(q.t),y(q.value),a.dp(4),p);}}
 @Override public boolean onTouchEvent(MotionEvent e){if(data.isEmpty())return false;long t=first+(long)((last-first)*Math.max(0,Math.min(1,(e.getX()-a.dp(4))/Math.max(1,getWidth()-a.dp(68)))));int lo=0,hi=data.size()-1;while(lo<hi){int m=(lo+hi)/2;if(data.get(m).t<t)lo=m+1;else hi=m;}if(lo>0&&Math.abs(data.get(lo-1).t-t)<Math.abs(data.get(lo).t-t))lo--;selected=lo;Review110.Pt q=data.get(lo);readout.setText(time(q.t)+" · "+money(q.value)+" USDT · "+q.kind+" · "+(q.actual?"확인":"추정"));invalidate();return true;}
}
