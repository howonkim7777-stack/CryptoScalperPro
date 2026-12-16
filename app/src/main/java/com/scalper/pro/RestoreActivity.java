package com.scalper.pro;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;
import java.io.*;
import java.util.*;

public class RestoreActivity extends Activity {
 static final int PICK=714;
 TextView status;
 @Override public void onCreate(Bundle b) {
  super.onCreate(b);
  LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(24,40,24,24);
  TextView title=new TextView(this);title.setText("V0.85 BLUE · 백업 복원 테스트");title.setTextSize(21);layout.addView(title);
  status=new TextView(this);status.setText("기존 #97은 유지됩니다. XML을 선택한 뒤 기록을 확인하고 복원하세요. 복원 후 자동운영은 정지 상태입니다.");status.setTextSize(15);layout.addView(status);
  Button choose=new Button(this);choose.setText("FINAL2.xml 백업 파일 선택");layout.addView(choose);
  choose.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);});
  Button back=new Button(this);back.setText("돌아가기");layout.addView(back);back.setOnClickListener(v->finish());
  setContentView(layout);
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null)return;
  try {
   Map<String,Object> values=parse(data.getData());
   Object raw=values.get("state");
   if(!(raw instanceof String))throw new IOException("state 항목이 없습니다.");
   JSONObject state=new JSONObject((String)raw);
   JSONArray trades=state.optJSONArray("trades"),positions=state.optJSONArray("positions");
   if(trades==null||positions==null||!state.has("cash")||!state.has("closed"))throw new IOException("거래 데이터가 누락되었습니다.");
   int count=trades.length(),open=positions.length(),closed=state.getInt("closed");
   if(count!=closed)throw new IOException("완료 거래 수가 일치하지 않습니다.");
   if(count<1||count>100000||open>100)throw new IOException("거래 건수가 유효하지 않습니다.");
   double cash=state.getDouble("cash");if(Double.isNaN(cash)||Double.isInfinite(cash))throw new IOException("잔액이 올바르지 않습니다.");
   state.put("running",false);state.put("autoOperate",false);state.put("systemStopped",true);state.put("allowEntries",false);
   values.put("state",state.toString());
   String info="완료 "+count+"건 / 보유 "+open+"건 / 잔액 "+String.format(java.util.Locale.US,"%.4f",cash)+" USDT";
   status.setText("백업 확인: "+info+"\n복원 시 현재 테스트 앱의 데이터는 덮어씁니다.");
   new AlertDialog.Builder(this).setTitle("복원 전 최종 확인").setMessage(info+"\n\n테스트 앱의 현재 데이터만 교체합니다. #97은 변경하지 않습니다. 자동운영은 정지 상태로 유지됩니다.")
    .setNegativeButton("취소",null).setPositiveButton("복원", (d,w)->restore(values,info)).show();
  }catch(Exception e){status.setText("백업 검사 실패: "+e.getMessage());}
 }
 void restore(Map<String,Object> values,String info){
  try{
   stopService(new Intent(this,AnalysisService.class));
   android.content.SharedPreferences.Editor edit=getSharedPreferences("v071",0).edit().clear();
   for(Map.Entry<String,Object> e:values.entrySet()){
    Object v=e.getValue();String k=e.getKey();
    if(v instanceof String)edit.putString(k,(String)v);
    else if(v instanceof Boolean)edit.putBoolean(k,(Boolean)v);
    else if(v instanceof Integer)edit.putInt(k,(Integer)v);
    else if(v instanceof Long)edit.putLong(k,(Long)v);
    else if(v instanceof Float)edit.putFloat(k,(Float)v);
   }
   if(!edit.commit())throw new IOException("기록 저장 실패");
   JSONObject verify=new JSONObject(getSharedPreferences("v071",0).getString("state","{}"));
   if(verify.getJSONArray("trades").length()!=verify.getInt("closed")||!verify.getBoolean("systemStopped"))throw new IOException("복원 검증 실패");
   new AlertDialog.Builder(this).setTitle("복원 완료").setMessage(info+"\n자동운영 정지 상태입니다.")
    .setCancelable(false).setPositiveButton("확인",(d,w)->{Intent i=new Intent(this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);startActivity(i);finish();}).show();
  }catch(Exception e){status.setText("복원 오류: "+e.getMessage());}
 }
 Map<String,Object> parse(Uri uri)throws Exception{
  Map<String,Object> out=new HashMap<>();
  try(InputStream in=getContentResolver().openInputStream(uri)){
   if(in==null)throw new IOException("파일을 읽을 수 없습니다.");
   byte[] bytes=new byte[1024*1024+1];int total=0,n;
   while(total<bytes.length&&(n=in.read(bytes,total,bytes.length-total))!=-1)total+=n;
   if(total==bytes.length)throw new IOException("백업 파일이 너무 큽니다.");
   XmlPullParser p=Xml.newPullParser();
   p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,false);
   p.setInput(new ByteArrayInputStream(bytes,0,total),"UTF-8");
   int event=p.getEventType();boolean root=false;
   while(event!=XmlPullParser.END_DOCUMENT){
    if(event==XmlPullParser.DOCDECL)throw new IOException("DOCTYPE은 허용하지 않습니다.");
    if(event==XmlPullParser.START_TAG){
     String tag=p.getName();
     if(!root){if(!"map".equals(tag))throw new IOException("XML 형식 오류");root=true;}
     else if("string".equals(tag)||"int".equals(tag)||"long".equals(tag)||"boolean".equals(tag)||"float".equals(tag)){
      String key=p.getAttributeValue(null,"name");if(key==null||key.length()>200)throw new IOException("키 형식 오류");
      Object val;
      if("string".equals(tag))val=p.nextText();
      else {String v=p.getAttributeValue(null,"value");if(v==null)throw new IOException("값 누락");
       if("int".equals(tag))val=Integer.parseInt(v);
       else if("long".equals(tag))val=Long.parseLong(v);
       else if("float".equals(tag))val=Float.parseFloat(v);
       else {if(!"true".equals(v)&&!"false".equals(v))throw new IOException("불리언 값 오류");val=Boolean.parseBoolean(v);}
      }
      out.put(key,val);
     }else if(!"map".equals(tag))throw new IOException("지원하지 않는 XML 항목: "+tag);
    }
    event=p.next();
   }
  }
  return out;
 }
}
