package com.crosslab.swingauto;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/** Presentation only: never changes a saved setting until Apply is pressed. */
final class QuantSettingsUi {
 static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 static String fmt(double n){if(!Double.isFinite(n))return "—";return java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();}
 static TextView text(Activity a,String s,int size,int color){TextView v=new TextView(a);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(dp(a,4),dp(a,3),dp(a,4),dp(a,3));return v;}
 static LinearLayout col(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
 static Button button(Activity a,String x){Button b=new Button(a);b.setText(x);b.setTextSize(12);b.setAllCaps(false);b.setMinHeight(0);b.setMinimumHeight(0);return b;}
 static LinearLayout fold(Activity a,LinearLayout parent,String name,String key,int accent,boolean initial){
  LinearLayout shell=col(a);parent.addView(shell,new LinearLayout.LayoutParams(-1,-2));
  TextView h=text(a,name,14,accent);h.setTypeface(null,Typeface.BOLD);h.setMinimumHeight(dp(a,38));shell.addView(h);
  LinearLayout body=col(a);body.setPadding(dp(a,6),0,dp(a,6),dp(a,5));shell.addView(body);
  android.content.SharedPreferences prefs=a.getSharedPreferences("quant_ui_common",0);
  boolean open=prefs.getBoolean(key,initial);body.setVisibility(open?View.VISIBLE:View.GONE);h.setText((open?"▾ ":"▸ ")+name);
  h.setOnClickListener(v->{boolean next=body.getVisibility()!=View.VISIBLE;body.setVisibility(next?View.VISIBLE:View.GONE);h.setText((next?"▾ ":"▸ ")+name);prefs.edit().putBoolean(key,next).apply();});
  return body;
 }
 static void guide(Activity a,LinearLayout parent,int accent,String[][] sections){
  LinearLayout box=fold(a,parent,"프로그램 사용 설명서","guide",accent,false);
  for(int i=0;i<sections.length;i++){LinearLayout b=fold(a,box,sections[i][0],"help"+i,accent,false);b.addView(text(a,sections[i][1],13,0xffe0e8f0));}
  box.addView(text(a,"색상 안내: 녹색=검증된 유효구간, 주황=주의구간, 빨강=극단구간. 현재는 독립 검증 데이터가 없어 회색(미검증)으로 표시합니다. 기준값은 최초 설계 기준이며 수익 보장이나 안전 구간이 아닙니다.",12,0xffb9c4ce));
 }
 static double center(double min,double max,double ref){return Double.isFinite(ref)&&ref>min&&ref<max?ref:min+(max-min)*.5;}
 static double from(int p,double min,double max,double ref,int dir){
  if(dir<0)p=1000-p;double c=center(min,max,ref);return p<=500?min+(c-min)*p/500.0:c+(max-c)*(p-500)/500.0;
 }
 static int to(double v,double min,double max,double ref,int dir){
  double c=center(min,max,ref);v=Math.max(min,Math.min(max,v));int p=(int)Math.round(v<=c?500*(v-min)/(c-min):500+500*(v-c)/(max-c));return dir<0?1000-p:p;
 }
 static double snap(double v,double min,double max,double step){if(step<=0)return v;double n=Math.max(min,Math.min(max,min+Math.round((v-min)/step)*step));return Math.round(n*1e9)/1e9;}
 static void add(Activity a,LinearLayout parent,String label,double saved,double min,double max,double step,double reference,int dir,int accent,DoubleConsumer setter){
  boolean baseline=Double.isFinite(reference)&&reference>=min&&reference<=max;
  final double ref=baseline?reference:Double.NaN;
  LinearLayout box=fold(a,parent,label+"  ·  "+fmt(saved),"parameter:"+label,accent,false);
  TextView note=text(a,baseline?"고정 설계 기준: "+fmt(reference)+" (권장 성과 미검증)":"고정 설계 기준 미확인 · 범위만 표시",12,0xffb9c4ce);box.addView(note);
  SeekBar bar=new SeekBar(a);bar.setMax(1000);bar.setProgressTintList(ColorStateList.valueOf(0xff87939d));bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xff65717d));bar.setThumbTintList(ColorStateList.valueOf(accent));
  LinearLayout ends=new LinearLayout(a);
  String left=dir==0?"작게":"약화",right=dir==0?"크게":"강화";
  ends.addView(text(a,left+" "+fmt(dir<0?max:min),11,0xffccd6df),new LinearLayout.LayoutParams(0,-2,1));
  TextView mid=text(a,baseline&&reference>min&&reference<max?fmt(reference):"중앙",11,0xffccd6df);mid.setGravity(17);ends.addView(mid,new LinearLayout.LayoutParams(0,-2,1));
  TextView rt=text(a,right+" "+fmt(dir<0?min:max),11,0xffccd6df);rt.setGravity(5);ends.addView(rt,new LinearLayout.LayoutParams(0,-2,1));box.addView(ends);box.addView(bar);
  EditText value=new EditText(a);value.setTextColor(0xfff4f8fc);value.setTextSize(15);value.setSingleLine(true);value.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);value.setText(fmt(saved));box.addView(value,new LinearLayout.LayoutParams(-1,dp(a,46)));bar.setProgress(to(saved,min,max,ref,dir));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){} public void onProgressChanged(SeekBar s,int p,boolean user){if(user){double n=p==0?(dir<0?max:min):p==1000?(dir<0?min:max):p==500&&baseline&&reference>min&&reference<max?reference:snap(from(p,min,max,ref,dir),min,max,step);value.setText(fmt(n));}}});
  LinearLayout buttons=new LinearLayout(a);box.addView(buttons);
  Button minus=button(a,"−"),plus=button(a,"+"),reset=button(a,"기준값"),apply=button(a,"적용");
  for(Button b:new Button[]{minus,plus,reset,apply})buttons.addView(b,new LinearLayout.LayoutParams(0,dp(a,42),1));
  reset.setEnabled(baseline);reset.setOnClickListener(v->{value.setText(fmt(reference));bar.setProgress(to(reference,min,max,ref,dir));});
  DoubleConsumer change=n->{double q=snap(Math.max(min,Math.min(max,n)),min,max,step);value.setText(fmt(q));bar.setProgress(to(q,min,max,ref,dir));};
  minus.setOnClickListener(v->{try{change.accept(Double.parseDouble(value.getText().toString())-step);}catch(Exception ex){value.setError("숫자를 입력하세요");}});
  plus.setOnClickListener(v->{try{change.accept(Double.parseDouble(value.getText().toString())+step);}catch(Exception ex){value.setError("숫자를 입력하세요");}});
  apply.setOnClickListener(v->{try{double n=Double.parseDouble(value.getText().toString());if(!Double.isFinite(n)||n<min||n>max)throw new IllegalArgumentException();if(step==1&&n!=Math.rint(n))throw new IllegalArgumentException();setter.accept(n);}catch(Exception ex){value.setError("허용 범위 또는 설정 제약을 확인하세요");}});
 }
}
