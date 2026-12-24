package com.quantlab.paper;
import android.content.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public final class BackupCodec {
 static final String[][] ORIGINAL={{"v071","alerts125","quant_ui_common"},{"swing_blue_v09","sb_alerts","quant_ui_common"}};
 static String[] names(int i){return ORIGINAL[i];}
 static String prefix(int i){return i==0?"sp_":"sb_";}
 public static JSONObject encode(SharedPreferences p)throws Exception{
  JSONObject o=new JSONObject();for(Map.Entry<String,?> en:p.getAll().entrySet()){Object v=en.getValue();String type=v instanceof Boolean?"b":v instanceof Integer?"i":v instanceof Long?"l":v instanceof Float?"f":v instanceof String?"s":v instanceof Set?"a":"";if(type.isEmpty())throw new IOException("지원하지 않는 설정: "+en.getKey());o.put(en.getKey(),new JSONObject().put("type",type).put("value",v instanceof Set?new JSONArray((Set<?>)v):v));}return o;
 }
 public static JSONObject full(Context c,int i)throws Exception{JSONObject groups=new JSONObject();for(String n:names(i))groups.put(n,encode(c.getSharedPreferences(prefix(i)+n,0)));return new JSONObject().put("format","QL_FULL_PREFS_1").put("module",LabRuntime.NAMES[i]).put("time",System.currentTimeMillis()).put("groups",groups);}
 static byte[] read(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1){if(b.size()+n>32*1024*1024)throw new IOException("백업 용량 초과");b.write(buf,0,n);}return b.toByteArray();}
 public static JSONObject parse(InputStream in,int i)throws Exception{JSONObject b=new JSONObject(new String(read(in),StandardCharsets.UTF_8));if(!"QL_FULL_PREFS_1".equals(b.optString("format"))||!LabRuntime.NAMES[i].equals(b.optString("module")))throw new IOException("해당 프로그램의 QL 전체 이관 백업이 아닙니다. 기존 제한형 JSON/CSV에는 설정 및 준비 신호 일부가 누락됩니다. 전용 이관 백업을 사용하세요.");
  JSONObject groups=b.getJSONObject("groups"),p=groups.getJSONObject(names(i)[0]);JSONObject state=new JSONObject(p.getJSONObject("state").getString("value"));
  validateState(state);for(String name:names(i)){JSONObject g=groups.getJSONObject(name);for(Iterator<String> it=g.keys();it.hasNext();){String k=it.next();JSONObject v=g.getJSONObject(k);String t=v.getString("type");if(!Arrays.asList("b","i","l","f","s","a").contains(t))throw new IOException("설정 타입 오류");v.get("value");}}
  return b;
 }
 static void validateState(JSONObject s)throws Exception{JSONArray t=s.getJSONArray("trades"),p=s.getJSONArray("positions");if(!s.has("cash")||!Double.isFinite(s.getDouble("cash"))||s.optInt("closed",-1)!=t.length()||t.length()>100000||p.length()>100)throw new IOException("잔고/거래 데이터 불일치");}
 static void put(SharedPreferences.Editor e,String k,JSONObject v)throws Exception{switch(v.getString("type")){case "b":e.putBoolean(k,v.getBoolean("value"));break;case "i":e.putInt(k,v.getInt("value"));break;case "l":e.putLong(k,v.getLong("value"));break;case "f":e.putFloat(k,(float)v.getDouble("value"));break;case "s":e.putString(k,v.getString("value"));break;case "a":JSONArray a=v.getJSONArray("value");Set<String> set=new HashSet<>();for(int j=0;j<a.length();j++)set.add(a.getString(j));e.putStringSet(k,set);break;default:throw new IOException("타입 오류");}}
 public static String describe(JSONObject b,int i)throws Exception{JSONObject s=new JSONObject(b.getJSONObject("groups").getJSONObject(names(i)[0]).getJSONObject("state").getString("value"));return "잔고 "+s.getDouble("cash")+" USDT · 완료 "+s.getJSONArray("trades").length()+"건 · 보유 "+s.getJSONArray("positions").length()+"개";}
 static void apply(Context c,int i,JSONObject b,boolean safe)throws Exception{
  JSONObject groups=b.getJSONObject("groups");String[] all=names(i);
  // Prepare and validate every editor before committing any preference group.
  ArrayList<SharedPreferences.Editor> edits=new ArrayList<>();
  for(String name:all){JSONObject g=groups.getJSONObject(name);SharedPreferences.Editor e=c.getSharedPreferences(prefix(i)+name,0).edit().clear();for(Iterator<String> it=g.keys();it.hasNext();){String k=it.next();put(e,k,g.getJSONObject(k));}if(safe&&name.equals(all[0])){JSONObject s=new JSONObject(g.getJSONObject("state").getString("value"));s.put("running",false).put("autoOperate",false).put("systemStopped",true).put("allowEntries",false);e.putString("state",s.toString());if(i==0){JSONObject current=new JSONObject(c.getSharedPreferences(prefix(i)+name,0).getString("state","{}"));s.put("sessionGeneration123",Math.max(current.optLong("sessionGeneration123"),s.optLong("sessionGeneration123"))+1);e.putString("state",s.toString()).putBoolean("sp128ResetDone",true);}else e.putBoolean("l2_reset_done",true).putLong("swing_epoch",System.currentTimeMillis());e.remove("manualRequest").remove("v122_close");}edits.add(e);}
  for(SharedPreferences.Editor e:edits)if(!e.commit())throw new IOException("저장 실패");
 }
 public static void restore(Context c,int i,JSONObject b)throws Exception{
  if(LabRuntime.active(i)||LabRuntime.desired(c,i))throw new IOException("엔진 완전 정지 후 이관");
  JSONObject old=full(c,i);File save=new File(LabRuntime.dir(c,"transfer"),LabRuntime.NAMES[i]+"_before_"+System.currentTimeMillis()+".json");try(FileOutputStream f=new FileOutputStream(save)){f.write(old.toString(2).getBytes(StandardCharsets.UTF_8));f.getFD().sync();}
  try{apply(c,i,b,true);JSONObject state=new JSONObject(c.getSharedPreferences(prefix(i)+names(i)[0],0).getString("state","{}"));validateState(state);}
  catch(Exception e){try{apply(c,i,old,false);}catch(Exception ignored){}throw e;}
 }
}
