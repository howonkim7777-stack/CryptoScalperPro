package com.crosslab.swingauto;
import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;

/** Collapsible alert controls, shared across the paper-trading family. */
final class QuietAlertPanel {
 interface SettingsLink {void open(String id);}
 interface Test {boolean send(String id);}
 static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 static TextView text(Activity a,String value,int color,int size){TextView t=new TextView(a);t.setText(value);t.setTextColor(color);t.setTextSize(size);t.setPadding(dp(a,5),dp(a,4),dp(a,5),dp(a,4));return t;}
 static LinearLayout col(Activity a){LinearLayout x=new LinearLayout(a);x.setOrientation(LinearLayout.VERTICAL);return x;}
 static GradientDrawable bg(int panel,int border){GradientDrawable g=new GradientDrawable();g.setColor(panel);g.setStroke(1,border);g.setCornerRadius(10);return g;}
 static void button(Activity a,LinearLayout row,String title,Runnable fn){Button b=new Button(a);b.setText(title);b.setTextSize(11);b.setAllCaps(false);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setOnClickListener(v->fn.run());}
 static void master(Activity a,LinearLayout body,SharedPreferences p,String key,String label,int fg){Switch sw=new Switch(a);sw.setText(label);sw.setTextColor(fg);sw.setChecked(p.getBoolean(key,true));body.addView(sw);sw.setOnCheckedChangeListener((v,on)->p.edit().putBoolean(key,on).apply());}
 static void number(Activity a,LinearLayout body,SharedPreferences p,String key,String label,int fallback,int fg){
  TextView v=text(a,label+" · "+p.getInt(key,fallback)+"초",fg,12);body.addView(v);
  v.setOnClickListener(w->{EditText e=new EditText(a);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setText(Integer.toString(p.getInt(key,fallback)));new AlertDialog.Builder(a).setTitle(label).setMessage("5~3600초 · 앱 내부 상태 표시에만 사용").setView(e).setNegativeButton("취소",null).setPositiveButton("저장",(d,k)->{try{int x=Integer.parseInt(e.getText().toString());if(x<5||x>3600)throw new IllegalArgumentException();p.edit().putInt(key,x).apply();v.setText(label+" · "+x+"초");}catch(Exception ex){Toast.makeText(a,"5~3600초 범위를 입력하세요",Toast.LENGTH_SHORT).show();}}).show();});
 }
 static void add(Activity a,LinearLayout parent,SharedPreferences p,String[] ids,String[] names,boolean[] expanded,boolean permission,int panel,int edge,int fg,int muted,int green,int red,SettingsLink open,Test test){
  LinearLayout card=col(a);card.setPadding(dp(a,8),dp(a,5),dp(a,8),dp(a,5));card.setBackground(bg(panel,edge));parent.addView(card,new LinearLayout.LayoutParams(-1,-2));
  TextView head=text(a,"알림 설정 "+(expanded[0]?"▴":"▾")+" · 진입·청산만",fg,15);head.setMinHeight(dp(a,44));head.setGravity(Gravity.CENTER_VERTICAL);card.addView(head);
  LinearLayout body=col(a);card.addView(body);body.setVisibility(expanded[0]?View.VISIBLE:View.GONE);head.setOnClickListener(v->{expanded[0]=!expanded[0];body.setVisibility(expanded[0]?View.VISIBLE:View.GONE);head.setText("알림 설정 "+(expanded[0]?"▴":"▾")+" · 진입·청산만");});
  body.addView(text(a,"권한 "+(permission?"허용":"차단")+" · 진입·청산만 스마트폰 알림",permission?green:red,12));
  body.addView(text(a,"통신·엔진 장애 및 복구는 앱 내부 상태와 기록만 표시합니다. 장애 중 앱을 확인하세요.",muted,11));
  LinearLayout link=new LinearLayout(a);body.addView(link);button(a,link,"시스템 알림 카테고리",()->open.open(null));
  body.addView(text(a,"매매 알림",edge,13));master(a,body,p,"all_entry","전체 진입 알림",fg);master(a,body,p,"all_exit","전체 청산 알림",fg);
  for(int i=1;i<=7;i++){final String id=ids[i];LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);body.addView(row);
   Switch s=new Switch(a);s.setText(names[i]);s.setTextColor(fg);s.setTextSize(12);s.setChecked(p.getBoolean(id,true));row.addView(s,new LinearLayout.LayoutParams(0,-2,2));
   s.setOnCheckedChangeListener((v,on)->p.edit().putBoolean(id,on).apply());
   button(a,row,"소리",()->open.open(id));button(a,row,"TEST",()->Toast.makeText(a,test.send(id)?"TEST 알림 발송":"알림 권한/채널 확인",Toast.LENGTH_SHORT).show());
  }
  body.addView(text(a,"엔진 및 통신 · 휴대폰 알림 OFF",edge,13));
  for(int i:new int[]{0,8,9,10,11,12}){LinearLayout row=new LinearLayout(a);body.addView(row);Switch s=new Switch(a);s.setText(names[i]+(i==0?" · 서비스 무음":" · 앱 내부 전용"));s.setTextColor(muted);s.setTextSize(12);s.setChecked(false);s.setEnabled(false);row.addView(s,new LinearLayout.LayoutParams(-1,-2));}
  number(a,body,p,QuietHealth.P+"longSeconds","장기 장애 표시 기준",180,fg);number(a,body,p,QuietHealth.P+"recoverySeconds","복구 안정화 표시 기준",30,fg);
  body.addView(text(a,QuietHealth.history(p),muted,11));
  body.addView(text(a,"TEST는 모의 거래를 발생시키지 않습니다. 기존 소리와 진동 설정은 보존합니다.",muted,11));
 }
}
