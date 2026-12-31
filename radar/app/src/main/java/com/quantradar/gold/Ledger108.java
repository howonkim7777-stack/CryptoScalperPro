package com.quantradar.gold;

import java.io.Serializable;
import java.util.*;
import java.util.regex.*;
import java.text.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;

/** QR108: local import, traceable observations and independent alert permissions. */
public final class Ledger108 {
 public static final String[] ALERTS={"A 추세 돌파","B 추세 눌림목","C 초기 추세전환","D 과도 이격","Q4+ 공통지표","3분봉 EMA 교차","BTC·알트 가격 변동","T8 추세전환"};
 public static final int A=0,B=1,C=2,D=3,QG=4,EMA=5,PRICE=6,T8=7;
 public static final long DAY=86400000L;
 public static long day(long t){return Math.floorDiv(t,DAY);} // UTC midnight = 09:00 KST
 public static long next(long t){return (day(t)+1)*DAY;}
 public static final class Config implements Serializable {
  private static final long serialVersionUID=1L;
  public boolean[] groups={true,true,true,true,true,true,true,true};
  public long focusUntil=0,focusStart=0;
  public boolean qOpen=false,macdOpen=false,subOpen=false;
  public boolean ratios109=false; public double lossPct109=10,marginPct109=50,base109=Double.NaN,legacyLoss109=0,legacyMargin109=0; public long baseDay109=Long.MIN_VALUE,legacyDay109=Long.MIN_VALUE,ratioSetDay109=Long.MIN_VALUE;
  public ArrayList<Balance> balances=new ArrayList<>();
  public ArrayList<Cash> cash=new ArrayList<>();
  public ArrayList<String> audit=new ArrayList<>();
  public boolean valid(){if(groups==null||groups.length!=8||balances==null||cash==null||audit==null)return false;for(Balance b:balances)if(!b.valid())return false;for(Cash c:cash)if(!c.valid())return false;return true;}
  public void focus(long now,int minutes){focusStart=minutes>0?now:0;focusUntil=minutes>0?now+minutes*MIN:0;}
  public boolean focused(long now){return focusUntil>0&&now<focusUntil;}
  public boolean permitted(int k,long now){return !focused(now)&&(k<0||k<8&&groups[k]);}
  public void audit(String msg){audit.add(stamp(System.currentTimeMillis())+" · "+msg);}
 }
 public static final class Balance implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,time;public double amount;public String kind="WALLET",source="사진",raw="",reason=""; // single USDT-M USDT account
  public boolean valid(){return time>0&&finite(amount)&&amount>=0&&("WALLET".equals(kind)||"EQUITY".equals(kind));}
 }
 public static final class Cash implements Serializable {
  private static final long serialVersionUID=1L;
  public long id,time;public double amount;public String source="사진",raw="",externalId="";
  public boolean valid(){return time>0&&finite(amount)&&amount!=0;}
 }
 public static long time(String text)throws ParseException{
  String x=text.trim().replace('T',' ').replace('/','-');
  if(x.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"))x+=":00";
  SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);f.setLenient(false);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
  if(!x.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"))throw new ParseException(x,0);return f.parse(x).getTime();
 }
 public static String stamp(long t){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);f.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));return f.format(new Date(t));}
 public static double number(String s){return Double.parseDouble(s.trim().replace(",","").replace("−","-").replace("–","-").replace("%","").replace("+",""));}
 public static int group(int model){int f=Strategy103.family(model);return f<0?QG:f;}
 public static int channelGroup(String key){if(key.startsWith("qr105_T8"))return T8;if(key.equals("qr107_q"))return QG;if(key.equals("qr107_b"))return B;if(key.equals("qr107_d"))return D;if(key.equals("qr107_ema"))return EMA;if(key.equals("qr107_price"))return PRICE;for(int i=0;i<4;i++)if(key.startsWith("qr105_"+"ABCD".charAt(i)+"_"))return i;return -1;}
 public static int qTarget(Settings s,Config c){if(c.groups[QG]&&!s.radar.qMute)for(int k=3;k<6;k++)if(Strategy103.enabled(s,k)&&s.modelAlerts[k])return k;return Power107.qTarget(s);}
 /** Legacy manual realized is gross; imported exchange display not silently charged twice. */
 public static double pnl(Trade t){return t.pnlMode==1?t.realized:t.realized-t.fee+t.funding;}
 public static boolean uncertain(Trade t){return t.pnlMode==1&&!t.costKnown;}
 public static boolean validTrade(Trade t){return t!=null&&t.symbol!=null&&t.symbol.matches("[A-Z0-9]{2,20}USDT")&&(t.dir==1||t.dir==-1)&&t.lev>=1&&t.lev<=125&&t.entryTime>0&&t.entry>0&&finite(t.entry)&&(!t.closed||t.exitTime>=t.entryTime&&t.exit>0&&finite(t.exit)&&t.qty>0&&finite(t.qty)&&finite(t.realized));}
 static boolean close(double a,double b){return Math.abs(a-b)<=Math.max(1e-7,Math.max(Math.abs(a),Math.abs(b))*1e-5);}
 public static boolean same(Trade a,Trade b){if(a.externalId!=null&&!a.externalId.isEmpty()&&a.externalId.equals(b.externalId))return true;return a.symbol.equals(b.symbol)&&a.dir==b.dir&&Math.abs(a.entryTime-b.entryTime)<=1000&&Math.abs(a.exitTime-b.exitTime)<=1000&&close(a.entry,b.entry)&&close(a.exit,b.exit)&&close(a.qty,b.qty);}
 public static boolean same(Cash a,Cash b){return a.externalId!=null&&!a.externalId.isEmpty()&&a.externalId.equals(b.externalId)||a.time==b.time&&close(a.amount,b.amount);}
 public static boolean same(Balance a,Balance b){return a.kind.equals(b.kind)&&close(a.amount,b.amount)&&(a.time==b.time||a.raw!=null&&!a.raw.isEmpty()&&a.raw.equals(b.raw));}
 public static Trade duplicate(List<Trade> all,Trade t){for(Trade old:all)if(same(old,t))return old;return null;}
 public static long signal(List<Event> events,Trade t){long best=0,delta=Long.MAX_VALUE;for(Event e:events){if(!t.symbol.equals(e.symbol)||e.dir!=(t.dir==1?0:1)||e.time>t.entryTime||t.entryTime-e.time>20*MIN||e.models==null||!e.models.matches(".*(?:[ABCD][12]?|Q[1-6]).*"))continue;if(e.stage.contains("준비")||e.stage.contains("확정")||e.stage.contains("충족")||e.stage.contains("임박")){long d=t.entryTime-e.time;if(d<delta){delta=d;best=e.id;}}}return best;}
 public static final class Summary {
  public int count,wins,losses,flat,unknown;public double net,hold;public void add(Trade t){if(!t.closed)return;count++;double p=pnl(t);net+=p;if(p>0)wins++;else if(p<0)losses++;else flat++;if(uncertain(t))unknown++;hold+=Math.max(0,t.exitTime-t.entryTime)/(double)MIN;}
 }
 public static Summary summary(List<Trade> ts,long lo,long hi){Summary s=new Summary();for(Trade t:ts)if(t.closed&&t.exitTime>=lo&&t.exitTime<hi)s.add(t);return s;}
 public static double flows(Config c,long after,long until){double v=0;for(Cash x:c.cash)if(x.time>after&&x.time<=until)v+=x.amount;return v;}
 public static Balance latest(Config c,String kind,long until,boolean strict){Balance b=null;for(Balance x:c.balances)if(x.kind.equals(kind)&&(strict?x.time<until:x.time<=until)&&(b==null||x.time>b.time||x.time==b.time&&x.id>b.id))b=x;return b;}
 public static double estimate(Data d,long until,boolean strict){Balance b=latest(d.ledger,"WALLET",until,strict);if(b==null)return Double.NaN;double v=b.amount+flows(d.ledger,b.time,until);for(Trade t:d.trades)if(t.closed&&t.exitTime>b.time&&t.exitTime<=until)v+=pnl(t);return v;}
 public static double difference(Data d,Balance b){if(b==null||!"WALLET".equals(b.kind))return Double.NaN;double previous=estimate(d,b.time,true);return finite(previous)?b.amount-previous:Double.NaN;}
 public static ArrayList<Asset> curve(Data d){TreeMap<Long,Double> delta=new TreeMap<>();TreeMap<Long,Balance> anchors=new TreeMap<>();for(Balance b:d.ledger.balances)if(b.kind.equals("WALLET")){Balance prev=anchors.get(b.time);if(prev==null||b.id>prev.id)anchors.put(b.time,b);delta.putIfAbsent(b.time,0.0);}for(Trade t:d.trades)if(t.closed)delta.merge(t.exitTime,pnl(t),Double::sum);for(Cash c:d.ledger.cash)delta.merge(c.time,c.amount,Double::sum);ArrayList<Asset> a=new ArrayList<>();double value=Double.NaN;for(Map.Entry<Long,Double> e:delta.entrySet()){Balance b=anchors.get(e.getKey());if(b!=null)value=b.amount;else if(finite(value))value+=e.getValue();if(finite(value))a.add(new Asset(stamp(e.getKey()).substring(0,10),value,0));}if(a.size()<=240)return a;ArrayList<Asset> small=new ArrayList<>();for(int j=0;j<240;j++)small.add(a.get((int)((long)j*(a.size()-1)/239)));return small;}
 public static double opening(Data d,long at){double n=estimate(d,at-1,false);if(finite(n))return n;Balance b=latest(d.ledger,"WALLET",at,false);return b!=null&&b.time==at?b.amount:Double.NaN;}
 public static double mdd(List<Balance> bs,Config c){ArrayList<Balance> a=new ArrayList<>();for(Balance b:bs)if("WALLET".equals(b.kind))a.add(b);a.sort(Comparator.comparingLong(b->b.time));if(a.size()<2)return Double.NaN;double eq=a.get(0).amount,peak=eq,mdd=0;for(int i=1;i<a.size();i++){Balance b=a.get(i),p=a.get(i-1);eq+=b.amount-p.amount-flows(c,p.time,b.time);peak=Math.max(peak,eq);if(peak>0)mdd=Math.max(mdd,100*(peak-eq)/peak);}return mdd;}
 static final Pattern SYMBOL=Pattern.compile("\\b([A-Z0-9]{2,20}USDT)\\b",Pattern.CASE_INSENSITIVE);
 static final Pattern DATE=Pattern.compile("\\d{4}[-/]\\d{2}[-/]\\d{2} [0-2]\\d:[0-5]\\d(?::[0-5]\\d)?");
 static final String N="[-+−–]?\\s*\\d[\\d,]*(?:\\.\\d+)?";
 static final Pattern NUM=Pattern.compile(N);
 static ArrayList<Double> numbers(String x){ArrayList<Double> a=new ArrayList<>();Matcher m=NUM.matcher(x);while(m.find())try{a.add(number(m.group().replace(" ","")));}catch(Exception ignored){}return a;}
 static String section(String x,String start,String end){int a=x.toLowerCase(Locale.US).indexOf(start.toLowerCase(Locale.US));if(a<0)return "";int b=end==null?-1:x.toLowerCase(Locale.US).indexOf(end.toLowerCase(Locale.US),a+start.length());return x.substring(a+start.length(),b<0?x.length():b);}
 static Double valueAfter(String x,String regex){Matcher m=Pattern.compile(regex+"[\\s:()≈~]*("+N+")",Pattern.CASE_INSENSITIVE).matcher(x);return m.find()?number(m.group(1).replace(" ","")):null;}
 /** Row-normalized screenshot text: labels followed by values. No guessed missing prices/time. */
 public static ArrayList<Trade> positions(String input){
  ArrayList<Trade> out=new ArrayList<>();String text=input.replace('−','-').replace('–','-').replaceAll("[\\t ]+"," ");Matcher sm=SYMBOL.matcher(text);ArrayList<Integer> starts=new ArrayList<>();ArrayList<String> names=new ArrayList<>();while(sm.find()){int a=text.lastIndexOf('\n',sm.start())+1;starts.add(a);names.add(sm.group(1).toUpperCase(Locale.US));}
  for(int i=0;i<starts.size();i++)try{String x=text.substring(starts.get(i),i+1<starts.size()?starts.get(i+1):text.length());if(!x.toLowerCase(Locale.US).contains("closed"))continue;Trade t=new Trade();t.symbol=names.get(i);String head=x.substring(0,x.indexOf('\n')>=0?x.indexOf('\n'):x.length());Matcher lev=Pattern.compile("(\\d+)\\s*[xX]\\b").matcher(x);if(!lev.find())continue;t.lev=Integer.parseInt(lev.group(1));String upper=x.toUpperCase(Locale.US);boolean buy=Pattern.compile("\\b(?:B|BUY|LONG)\\b").matcher(head.toUpperCase(Locale.US)).find(),sell=Pattern.compile("\\b(?:S|SELL|SHORT)\\b").matcher(head.toUpperCase(Locale.US)).find();if(buy==sell)continue;t.dir=buy?1:-1;t.marginMode=upper.contains("ISOLATED")?"Isolated":upper.contains("CROSS")?"Cross":"미확인";
   String pnl=section(x,"Realized PNL","Avg. Entry Price");String price=section(x,"Avg. Entry Price","Opened");
   // Row grouping avoids digits in date or the symbol/labels.
   ArrayList<Double> pn=numbers(pnl),pr=numbers(price);if(pn.size()<3||pr.size()<2)continue;t.realized=pn.get(0);t.roi=pn.get(1);t.qty=pn.get(2);t.entry=pr.get(0);t.exit=pr.get(1);t.maxOi=pr.size()>2?pr.get(2):Double.NaN;
   Matcher dates=DATE.matcher(x);ArrayList<Long> dt=new ArrayList<>();while(dates.find())dt.add(time(dates.group()));if(dt.size()<2)continue;t.entryTime=dt.get(dt.size()-2);t.exitTime=dt.get(dt.size()-1);t.closed=true;t.pnlMode=1;t.costKnown=false;t.margin=t.entry*t.qty/t.lev;t.source="PHOTO";t.raw=x.trim();if(validTrade(t))out.add(t);
  }catch(Exception ignored){}
  return out;
 }
 public static ArrayList<Balance> balances(String raw,long now){ArrayList<Balance> out=new ArrayList<>();String[] labels={"(?:Wallet Balance|지갑 잔고|지갑 잔액)","(?:Total Equity|Margin Balance|Total Balance|Estimated Balance|총자산|총 자산|마진 잔고|총잔고)"};for(int k=0;k<labels.length;k++){Double v=valueAfter(raw,labels[k]+"(?:\\s*\\(USDT\\))?");if(v==null)continue;Balance b=new Balance();b.kind=k==0?"WALLET":"EQUITY";b.amount=v;b.time=now;Matcher dt=DATE.matcher(raw);if(dt.find())try{b.time=time(dt.group());}catch(Exception ignored){}b.raw=raw;if(b.valid())out.add(b);}return out;}
 public static ArrayList<Cash> cash(String text){ArrayList<Cash> out=new ArrayList<>();Pattern dir=Pattern.compile("(?i)\\b(Deposit|Withdrawal|Transfer In|Transfer Out)\\b|입금|출금");Matcher m=dir.matcher(text);ArrayList<Integer> a=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();while(m.find()){a.add(m.start());labels.add(m.group());}for(int i=0;i<a.size();i++)try{String x=text.substring(a.get(i),i+1<a.size()?a.get(i+1):text.length());Matcher date=DATE.matcher(x);if(!date.find())continue;long ts=time(date.group());Double amount=valueAfter(x,"(?:Amount|금액)");if(amount==null){Matcher usdt=Pattern.compile("("+N+")\\s*USDT",Pattern.CASE_INSENSITIVE).matcher(x);if(usdt.find())amount=number(usdt.group(1).replace(" ",""));}if(amount==null)continue;String label=labels.get(i).toLowerCase(Locale.US);Cash c=new Cash();c.time=ts;c.amount=Math.abs(amount)*((label.contains("withdraw")||label.contains("out")||label.equals("출금"))?-1:1);c.raw=x;c.source="PHOTO";if(c.valid())out.add(c);}catch(Exception ignored){}return out;}
 /** RFC4180-style CSV incl. quotes, newline and BOM. Columns must be clear position summary fields. */
 public static List<List<String>> csv(String text){List<List<String>> rows=new ArrayList<>();List<String> row=new ArrayList<>();StringBuilder s=new StringBuilder();boolean q=false;for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c=='\ufeff'&&i==0)continue;if(c=='"'){if(q&&i+1<text.length()&&text.charAt(i+1)=='"'){s.append('"');i++;}else q=!q;}else if(!q&&(c==','||c=='\n'||c=='\r')){if(c=='\r'&&i+1<text.length()&&text.charAt(i+1)=='\n')i++;row.add(s.toString().trim());s.setLength(0);if(c!=','){rows.add(row);row=new ArrayList<>();}}else s.append(c);}if(q)throw new IllegalArgumentException("CSV quote");if(s.length()>0||!row.isEmpty()){row.add(s.toString().trim());rows.add(row);}return rows;}
 static String col(List<String> row,List<String> heads,String... aliases){for(String a:aliases){int i=heads.indexOf(a.toLowerCase(Locale.US).replaceAll("[^a-z0-9]",""));if(i>=0&&i<row.size())return row.get(i);}return "";}
 static long csvTime(String x)throws Exception{if(x.matches("\\d{13}"))return Long.parseLong(x);return time(x);}
 public static ArrayList<Trade> csvPositions(String text){ArrayList<Trade> out=new ArrayList<>();List<List<String>> rows=csv(text);if(rows.isEmpty())return out;List<String> h=new ArrayList<>();for(String x:rows.get(0))h.add(x.toLowerCase(Locale.US).replaceAll("[^a-z0-9]",""));for(int i=1;i<rows.size();i++)try{List<String> r=rows.get(i);Trade t=new Trade();t.symbol=col(r,h,"symbol","pair").toUpperCase(Locale.US);String side=col(r,h,"side","direction","position side").toUpperCase(Locale.US);t.dir=Arrays.asList("LONG","BUY","B","1").contains(side)?1:Arrays.asList("SHORT","SELL","S","-1").contains(side)?-1:0;t.lev=(int)number(col(r,h,"leverage","lev").replace("x",""));t.entry=number(col(r,h,"avg entry price","entry price","entry"));t.exit=number(col(r,h,"avg close price","close price","exit"));t.qty=number(col(r,h,"closed vol","closed volume","qty","quantity"));t.entryTime=csvTime(col(r,h,"opened","open time","entry_time"));t.exitTime=csvTime(col(r,h,"closed","close time","exit_time"));t.realized=number(col(r,h,"realized pnl","realized pnl usdt","realized","closing pnl"));t.closed=true;t.pnlMode=1;t.source="CSV";t.externalId=col(r,h,"position id","positionid");t.marginMode=col(r,h,"margin mode");t.margin=t.entry*t.qty/t.lev;String roi=col(r,h,"roi","roi percent");if(!roi.isEmpty())t.roi=number(roi);String fee=col(r,h,"fee","commission","commission fee"),fund=col(r,h,"funding","funding fee");if(!fee.isEmpty()&&!fund.isEmpty()){t.fee=Math.abs(number(fee));t.funding=number(fund);t.costKnown=true;}String mode=col(r,h,"pnl mode","pnlmode");if("0".equals(mode)){t.pnlMode=0;}t.raw=String.join(",",r);if(validTrade(t))out.add(t);}catch(Exception ignored){}return out;}
 public static ArrayList<Cash> csvCash(String text){ArrayList<Cash> out=new ArrayList<>();List<List<String>> rows=csv(text);if(rows.isEmpty())return out;List<String> h=new ArrayList<>();for(String x:rows.get(0))h.add(x.toLowerCase(Locale.US).replaceAll("[^a-z0-9]",""));for(int i=1;i<rows.size();i++)try{List<String> r=rows.get(i);String kind=col(r,h,"type","income type","transaction type","operation").toLowerCase(Locale.US).replace('_',' '),asset=col(r,h,"asset","coin","currency");if(!asset.isEmpty()&&!asset.equalsIgnoreCase("USDT"))continue;double amount=number(col(r,h,"amount","income","change"));if(kind.equals("deposit")||kind.equals("transfer in"))amount=Math.abs(amount);else if(kind.equals("withdrawal")||kind.equals("withdraw")||kind.equals("transfer out"))amount=-Math.abs(amount);else if(!kind.equals("transfer")&&!kind.equals("internal transfer"))continue;Cash c=new Cash();c.amount=amount;c.time=csvTime(col(r,h,"time","date","date(utc)","timestamp","date time"));c.source="CSV";c.raw=String.join(",",r);c.externalId=col(r,h,"tran id","transaction id","id");if(c.valid())out.add(c);}catch(Exception ignored){}return out;}

}
