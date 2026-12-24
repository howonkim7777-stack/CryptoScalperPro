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
  TextView title=new TextView(this);title.setText("SCALPER PRO #128 · 백업 복원");title.setTextSize(21);layout.addView(title);
  status=new TextView(this);status.setText("JSON 또는 기존 XML 백업을 선택하고 내용을 확인한 뒤 복원하세요. 현재 기록도 별도 백업합니다. 자동운영은 정지 상태로 복원합니다.");status.setTextSize(15);layout.addView(status);
  Button choose=new Button(this);choose.setText("JSON / XML 백업 파일 선택");layout.addView(choose);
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
   if(count<0||count>100000||open>100)throw new IOException("거래 건수가 유효하지 않습니다.");
   double cash=state.getDouble("cash");if(Double.isNaN(cash)||Double.isInfinite(cash))throw new IOException("잔액이 올바르지 않습니다.");
   state.put("running",false);state.put("autoOperate",false);state.put("systemStopped",true);state.put("allowEntries",false);
   values.put("state",state.toString());
   String info="완료 "+count+"건 / 보유 "+open+"건 / 잔액 "+String.format(java.util.Locale.US,"%.4f",cash)+" USDT";
   status.setText("백업 확인: "+info+"\n복원 시 현재 테스트 앱의 데이터는 덮어씁니다.");
   new AlertDialog.Builder(this).setTitle("복원 전 최종 확인").setMessage(info+"\n\n현재 모의계좌 데이터를 별도 백업 후 교체합니다. 자동운영은 정지 상태로 유지됩니다.")
    .setNegativeButton("취소",null).setPositiveButton("복원", (d,w)->restore(values,info)).show();
  }catch(Exception e){status.setText("백업 검사 실패: "+e.getMessage());}
 }
 void restore(Map<String,Object> values,String info){
  try{
   stopService(new Intent(this,AnalysisService.class));
   synchronized(Upgrade122.class){
   SharedPreferences p=getSharedPreferences("v071",0);JSONObject current=Upgrade122.state(p);
   JSONObject diag=new JSONObject();for(Map.Entry<String,?> e:p.getAll().entrySet())if(!"state".equals(e.getKey())&&(e.getKey().startsWith("v122_")||e.getKey().startsWith("v124_")||e.getKey().startsWith("lock_")||e.getKey().startsWith("ban_")||e.getKey().startsWith("loss_")))diag.put(e.getKey(),e.getValue());
   File file=new File(getFilesDir(),"ScalperBeforeRestore128_"+System.currentTimeMillis()+".json");
   try(FileOutputStream out=new FileOutputStream(file)){out.write(new JSONObject().put("state",current).put("diagnostics",diag).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}
   JSONObject incoming=new JSONObject((String)values.get("state"));
   incoming.put("sessionGeneration123",Math.max(current.optLong("sessionGeneration123"),incoming.optLong("sessionGeneration123"))+1);
   if(current.has("backup128"))incoming.put("backup128",current.getString("backup128"));
   if(incoming.has("strategy123")&&incoming.has("entryMode124"))incoming.put("schema123",1).put("schema124",1);
   incoming.put("running",false).put("systemStopped",true).put("allowEntries",false).put("autoOperate",false);
   values.put("state",incoming.toString());
   boolean json=Boolean.TRUE.equals(values.remove("__backup_json128"));
   android.content.SharedPreferences.Editor edit=p.edit();if(!json)edit.clear();
   else for(String k:p.getAll().keySet())if(k.startsWith("ban_")||k.startsWith("loss_")||k.startsWith("manual")||k.equals("v122_close")||k.startsWith("readonlyMarket"))edit.remove(k);
   for(Map.Entry<String,Object> e:values.entrySet()){
    Object v=e.getValue();String k=e.getKey();
    if(v instanceof String)edit.putString(k,(String)v);
    else if(v instanceof Boolean)edit.putBoolean(k,(Boolean)v);
    else if(v instanceof Integer)edit.putInt(k,(Integer)v);
    else if(v instanceof Long)edit.putLong(k,(Long)v);
    else if(v instanceof Float)edit.putFloat(k,(Float)v);
   }
   edit.putBoolean("sp128ResetDone",true).remove("manualRequest").remove("v122_close");
   if(!edit.commit())throw new IOException("기록 저장 실패");
   }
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
   ByteArrayOutputStream buffer=new ByteArrayOutputStream();byte[] chunk=new byte[16384];int n;
   while((n=in.read(chunk))!=-1){if(buffer.size()+n>32*1024*1024)throw new IOException("백업 파일이 너무 큽니다.");buffer.write(chunk,0,n);}
   byte[] bytes=buffer.toByteArray();int total=bytes.length;
   String raw=new String(bytes,java.nio.charset.StandardCharsets.UTF_8).trim();
   if(raw.startsWith("{")){
    JSONObject obj=new JSONObject(raw);JSONObject state=obj.optJSONObject("state");if(state==null)throw new IOException("JSON state 항목이 없습니다.");
    out.put("state",state.toString());out.put("__backup_json128",true);
    JSONObject d=obj.optJSONObject("diagnostics");if(d!=null){Iterator<String> keys=d.keys();while(keys.hasNext()){String k=keys.next();Object value=d.opt(k);
     // Restore only preferences with known types. Keep current settings when diagnostics are absent.
     if(k.startsWith("lock_")&&value instanceof Boolean)out.put(k,value);
     else if(k.startsWith("ban_")&&value instanceof Number)out.put(k,((Number)value).longValue());
     else if(k.startsWith("loss_")&&value instanceof Number)out.put(k,((Number)value).intValue());
     else if(k.startsWith("v122_")||k.startsWith("v124_")){
      Object before=getSharedPreferences("v071",0).getAll().get(k);
      if(value instanceof Number){Number num=(Number)value;if(before instanceof Float)out.put(k,num.floatValue());else if(before instanceof Integer)out.put(k,num.intValue());else if(before instanceof Long)out.put(k,num.longValue());}
      else if(value instanceof Boolean||value instanceof String)out.put(k,value);
     }
    }}
    return out;
   }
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

