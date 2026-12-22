package com.crosslab.swingauto;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** User-selected backup file, no keys. Restrict deserialization to state/data classes; verify checksum. */
final class StateTransfer {
 static final int MAGIC=0x434c5332,MAX=32*1024*1024;
 static byte[] serialize(Engine e)throws IOException{ByteArrayOutputStream raw=new ByteArrayOutputStream();try(ObjectOutputStream o=new ObjectOutputStream(raw)){o.writeObject(e);}if(raw.size()>MAX)throw new IOException("백업 크기 한도");return raw.toByteArray();}
 static byte[] sha(byte[] b)throws Exception{return MessageDigest.getInstance("SHA-256").digest(b);}
 static void write(Engine e,OutputStream raw)throws Exception{byte[] b=serialize(e);DataOutputStream o=new DataOutputStream(raw);o.writeInt(MAGIC);o.writeInt(b.length);o.write(sha(b));o.write(b);o.flush();}
 static boolean allowed(String n){
  while(n.startsWith("["))n=n.substring(1);if(n.length()==1)return "ZBCSIJFD".contains(n);if(n.startsWith("L")&&n.endsWith(";"))n=n.substring(1,n.length()-1);
  return n.equals("com.crosslab.swingauto.Engine")||n.startsWith("com.crosslab.swingauto.Engine$")||Arrays.asList("java.util.ArrayList","java.util.LinkedHashMap","java.util.HashMap","java.util.TreeMap","java.lang.String","java.lang.Integer","java.lang.Long","java.lang.Double","java.lang.Number","java.lang.Boolean","java.lang.Object").contains(n);
 }
 static Engine read(InputStream raw)throws Exception{
  DataInputStream in=new DataInputStream(raw);if(in.readInt()!=MAGIC)throw new IOException("CrossLab 백업 형식 아님");int n=in.readInt();if(n<1||n>MAX)throw new IOException("백업 크기 오류");byte[] h=new byte[32],b=new byte[n];in.readFully(h);in.readFully(b);
  if(in.read()!=-1||!MessageDigest.isEqual(h,sha(b)))throw new IOException("백업 무결성 오류");
  try(ObjectInputStream o=new ObjectInputStream(new ByteArrayInputStream(b)){
   @Override protected Class<?> resolveClass(ObjectStreamClass d)throws IOException,ClassNotFoundException{if(!allowed(d.getName()))throw new InvalidClassException("허용하지 않는 백업 클래스",d.getName());return super.resolveClass(d);}
   @Override protected Class<?> resolveProxyClass(String[] names)throws IOException,ClassNotFoundException{throw new InvalidClassException("proxy 금지");}
  }){
   Object v=o.readObject();if(!(v instanceof Engine))throw new IOException("모델 오류");Engine e=(Engine)v;
   if(e.accounts==null||e.accounts.length!=6||e.settings==null||e.markets==null||!finite(e.settings.margin,e.settings.initial,e.settings.leverage)||e.settings.margin<=0||e.settings.initial<=0||e.settings.leverage<=0)throw new IOException("계좌 설정 오류");
   for(int i=0;i<6;i++){Engine.Account a=e.accounts[i];if(a==null||a.id!=i||a.pos==null||a.trades==null)throw new IOException("계좌 데이터 오류");for(Engine.Position p:a.pos.values())if(!e.markets.containsKey(p.symbol)||!finite(p.e,p.margin,p.qty,p.atr)||p.e<=0||p.margin<=0||p.qty<=0||p.atr<=0||Math.abs(p.d)!=1)throw new IOException("포지션 데이터 오류");for(Engine.Trade t:a.trades)validate(t);}
   e.settings.live=false;e.running=false;e.status="백업 복구 · 엔진 중지";e.events.clear();e.offlineSince=0;return e;
  }
 }
 static boolean finite(double... x){for(double v:x)if(!Double.isFinite(v))return false;return true;}
 static void validate(Engine.Trade t)throws IOException{if(!Arrays.asList(Engine.SYMBOLS).contains(t.symbol)||Math.abs(t.d)!=1||t.t<0||t.x<t.t||!finite(t.e,t.p,t.atr,t.pnl,t.commission,t.slip,t.funding,t.margin,t.qty)||t.e<=0||t.p<=0||t.atr<=0||t.margin<=0||t.qty<=0||t.commission<0||t.slip<0)throw new IOException("거래 데이터 오류");}
 static List<String> row(String line)throws IOException{
  ArrayList<String> a=new ArrayList<>();StringBuilder f=new StringBuilder();boolean q=false;
  for(int i=0;i<line.length();i++){char c=line.charAt(i);if(c=='"'){if(q&&i+1<line.length()&&line.charAt(i+1)=='"'){f.append('"');i++;}else q=!q;}else if(c==','&&!q){a.add(f.toString());f.setLength(0);}else f.append(c);}if(q)throw new IOException("CSV 따옴표 오류");a.add(f.toString());return a;
 }
 static String cell(Map<String,Integer> h,List<String> a,String k,String fallback){Integer i=h.get(k);return i==null||i>=a.size()?fallback:a.get(i);}
 static double num(Map<String,Integer> h,List<String>a,String k,String fallback){return Double.parseDouble(cell(h,a,k,fallback));}
 static long date(String s){return s.isEmpty()?-1:LocalDateTime.parse(s,DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss",Locale.US)).atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli();}
 static String key(Engine.Trade t){return t.symbol+"|"+t.d+"|"+t.t+"|"+t.x+"|"+t.e+"|"+t.p;}
 static int importCSV(Engine.Account a,InputStream in)throws Exception{
  ArrayList<Engine.Trade> rows=new ArrayList<>();Set<String> seen=new HashSet<>();for(Engine.Trade t:a.trades)seen.add(key(t));
  try(BufferedReader br=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
   String head=br.readLine();if(head==null)throw new IOException("빈 CSV");List<String> columns=row(head.replace("\uFEFF",""));Map<String,Integer> h=new HashMap<>();for(int i=0;i<columns.size();i++)h.put(columns.get(i),i);
   for(String k:new String[]{"symbol","direction","entry_KST","exit_KST","entry_price","exit_price","ATR","pnl","fee","slippage","funding","margin","quantity"})if(!h.containsKey(k))throw new IOException("CrossLab CSV 필드 누락: "+k);
   String line;int count=0;while((line=br.readLine())!=null){if(line.trim().isEmpty())continue;if(++count>100000||line.length()>16384)throw new IOException("CSV 크기 한도");List<String> v=row(line);Engine.Trade t=new Engine.Trade();
    t.symbol=cell(h,v,"symbol","");String d=cell(h,v,"direction","");t.d=d.equals("LONG")?1:d.equals("SHORT")?-1:0;t.t=date(cell(h,v,"entry_KST",""));t.x=date(cell(h,v,"exit_KST",""));t.e=num(h,v,"entry_price","NaN");t.p=num(h,v,"exit_price","NaN");t.atr=num(h,v,"ATR","NaN");t.pnl=num(h,v,"pnl","NaN");t.commission=num(h,v,"fee","NaN");t.slip=num(h,v,"slippage","NaN");t.funding=num(h,v,"funding","NaN");t.margin=num(h,v,"margin","NaN");t.qty=num(h,v,"quantity","NaN");t.lev=t.e*t.qty/t.margin;t.reason=cell(h,v,"reason","이관");t.style=cell(h,v,"style","");t.flag="CSV 이관 · "+cell(h,v,"fill_type","");t.entrySource=Engine.source(cell(h,v,"entry_source","EMA"));t.sw=date(cell(h,v,"switch_KST",""));t.switchMetrics=cell(h,v,"switch_metrics","");t.selected=(int)num(h,v,"selected_engine",a.id<4?Integer.toString(a.id):"-1");if(t.selected< -1||t.selected>3)t.selected=-1;t.selection=cell(h,v,"selection","CSV 이관");t.peakRoe=num(h,v,"peak_roe","0");t.regimeAtEntry=cell(h,v,"regime","");t.atrRatio=num(h,v,"atr_ratio","0");
    validate(t);if(seen.add(key(t)))rows.add(t);
   }
  }
  // Commit only when entire file validated.
  a.trades.addAll(rows);ResearchStats.rebuild(a);return rows.size();
 }
}
