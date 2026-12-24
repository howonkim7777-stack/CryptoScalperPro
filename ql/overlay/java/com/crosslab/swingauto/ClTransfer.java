package com.crosslab.swingauto;
import android.content.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
/** QL full backup adds in-app alert and UI settings around the unchanged CL state format. */
final class ClTransfer {
 static final String[] PREFS={"crosslab_watchdog","quant_ui_common"};
 static void write(Context c,Engine e,OutputStream dest)throws Exception{
  ByteArrayOutputStream state=new ByteArrayOutputStream();synchronized(e){StateTransfer.write(e,state);}
  JSONObject groups=new JSONObject();for(String name:PREFS){JSONObject prefs=new JSONObject();for(Map.Entry<String,?> ent:c.getSharedPreferences(name,0).getAll().entrySet()){Object v=ent.getValue();String t=v instanceof Boolean?"b":v instanceof Integer?"i":v instanceof Long?"l":v instanceof Float?"f":v instanceof String?"s":v instanceof Set?"a":"";if(t.isEmpty())throw new IOException("설정 타입 오류");prefs.put(ent.getKey(),new JSONObject().put("type",t).put("value",v instanceof Set?new JSONArray((Set<?>)v):v));}groups.put(name,prefs);}
  ZipOutputStream z=new ZipOutputStream(dest);z.putNextEntry(new ZipEntry("state.clstate"));state.writeTo(z);z.closeEntry();z.putNextEntry(new ZipEntry("prefs.json"));z.write(groups.toString().getBytes(StandardCharsets.UTF_8));z.closeEntry();z.finish();z.flush();
 }
 static byte[] bounded(InputStream in,int limit)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1){if(b.size()+n>limit)throw new IOException("백업 용량 초과");b.write(buf,0,n);}return b.toByteArray();}
 static void restore(Context c,InputStream in)throws Exception{
  byte[] raw=bounded(in,33*1024*1024);if(raw.length<4)throw new IOException("백업 오류");
  if(raw[0]!='P'||raw[1]!='K'){Store.replace(c,StateTransfer.read(new ByteArrayInputStream(raw)));Alerts.expected(c,false);return;}
  byte[] model=null,settings=null;try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(raw))){ZipEntry en;while((en=z.getNextEntry())!=null){if("state.clstate".equals(en.getName())&&model==null)model=bounded(z,33*1024*1024);else if("prefs.json".equals(en.getName())&&settings==null)settings=bounded(z,4*1024*1024);else throw new IOException("잘못된 백업 내용");z.closeEntry();}}
  if(model==null||settings==null)throw new IOException("백업 구성 누락");Engine next=StateTransfer.read(new ByteArrayInputStream(model));JSONObject groups=new JSONObject(new String(settings,StandardCharsets.UTF_8));ArrayList<SharedPreferences.Editor> editors=new ArrayList<>();
  for(String name:PREFS){JSONObject prefs=groups.getJSONObject(name);SharedPreferences.Editor ed=c.getSharedPreferences(name,0).edit().clear();for(Iterator<String> it=prefs.keys();it.hasNext();){String k=it.next();JSONObject v=prefs.getJSONObject(k);switch(v.getString("type")){case "b":ed.putBoolean(k,v.getBoolean("value"));break;case "i":ed.putInt(k,v.getInt("value"));break;case "l":ed.putLong(k,v.getLong("value"));break;case "f":ed.putFloat(k,(float)v.getDouble("value"));break;case "s":ed.putString(k,v.getString("value"));break;case "a":JSONArray a=v.getJSONArray("value");Set<String> arr=new HashSet<>();for(int j=0;j<a.length();j++)arr.add(a.getString(j));ed.putStringSet(k,arr);break;default:throw new IOException("설정 타입 오류");}}editors.add(ed);}
  Store.replace(c,next);for(SharedPreferences.Editor ed:editors)if(!ed.commit())throw new IOException("환경 설정 저장 실패");Alerts.expected(c,false);
 }
}
