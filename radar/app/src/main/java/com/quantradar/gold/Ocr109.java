package com.quantradar.gold;

import java.util.*;
import java.util.regex.*;
import static com.quantradar.gold.RadarCore.*;
import static com.quantradar.gold.RadarStore.*;

/** Spatial card OCR parser. Never infer side from PNL, or fill missing financial values. */
final class Ocr109 {
 static final Pattern HEADER=Pattern.compile("(?i)\\b([A-Z0-9]{2,21}USDT)\\b");
 static final Pattern LEV=Pattern.compile("(?i)(\\d+)\\s*[x×](?!\\d)");
 static final Pattern DATE=Pattern.compile("\\d{4}[-/]\\d{2}[-/]\\d{2}\\s+[0-2]\\d:[0-5]\\d(?::[0-5]\\d)?");
 static final Pattern OPEN=Pattern.compile("(?im)^\\s*Opened\\b");
 static final Pattern CLOSE=Pattern.compile("(?im)^\\s*Closed\\s*\\(");
 static final Pattern PNL=Pattern.compile("(?i)Realized\\s*PN[Ll]");
 static final Pattern PRICE=Pattern.compile("(?i)Avg\\.?\\s*Entry\\s*Price");
 static final class Result {
  final ArrayList<Trade> trades=new ArrayList<>();
  int expected;
  int complete(){int n=0;for(Trade t:trades)if(Ledger108.validTrade(t))n++;return n;}
 }
 static String symbol(String row){Matcher m=HEADER.matcher(row);if(!m.find())return "";String s=m.group(1).toUpperCase(Locale.US);if(Arrays.asList(SYMBOLS).contains(s))return s;if((s.startsWith("B")||s.startsWith("S"))&&Arrays.asList(SYMBOLS).contains(s.substring(1)))return s.substring(1);return s;}
 static int side(String row){Matcher m=HEADER.matcher(row);if(!m.find())return 0;String tok=m.group(1).toUpperCase(Locale.US),s=symbol(row);if(!tok.equals(s))return tok.startsWith("B")?1:-1;String h=row.substring(0,m.start()).toUpperCase(Locale.US);boolean b=Pattern.compile("\\b(?:B|BUY|LONG)\\b").matcher(h).find(),a=Pattern.compile("\\b(?:S|SELL|SHORT)\\b").matcher(h).find();return b==a?0:b?1:-1;}
 static int color(int r,int g,int b){return g>r+35&&g>b+10?1:r>g+45&&r>b+20?-1:0;}
 static int badge(int green,int red){return green>=15&&green>4*red?1:red>=15&&red>4*green?-1:0;}
 static String withSide(String row,int pixel){if(pixel==0)return row;int text=side(row);if(text==0)return (pixel>0?"B ":"S ")+row;if(text==pixel)return row;Matcher m=HEADER.matcher(row);if(!m.find())return row;return symbol(row)+row.substring(m.end());}
 static int count(Pattern p,String s){int n=0;Matcher m=p.matcher(s);while(m.find())n++;return n;}
 static String part(String x,Pattern start,Pattern end){Matcher a=start.matcher(x);if(!a.find())return "";Matcher b=end.matcher(x);return x.substring(a.end(),b.find(a.end())?b.start():x.length());}
 static long date(String x,Pattern start){Matcher a=start.matcher(x);if(!a.find())return 0;Matcher b=DATE.matcher(x.substring(a.end()));if(!b.find())return 0;try{return Ledger108.time(b.group().replaceAll("\\s+"," "));}catch(Exception ex){return 0;}}
 static Trade card(String x){Trade t=new Trade();t.symbol="";t.dir=0;t.lev=0;t.entry=t.exit=t.qty=t.realized=t.margin=t.roi=t.maxOi=Double.NaN;t.closed=true;t.pnlMode=1;t.source="PHOTO";t.raw=x.trim();
  String head=x.split("\\n",2)[0];t.symbol=symbol(head);t.dir=side(head);Matcher lev=LEV.matcher(head);if(lev.find())try{t.lev=Integer.parseInt(lev.group(1));}catch(Exception ignored){}String upper=head.toUpperCase(Locale.US);t.marginMode=upper.contains("ISOLATED")?"Isolated":upper.contains("CROSS")?"Cross":"미확인";
  ArrayList<Double> p=Ledger108.numbers(part(x,PNL,PRICE)),v=Ledger108.numbers(part(x,PRICE,OPEN));
  if(p.size()==3){t.realized=p.get(0);t.roi=p.get(1);t.qty=p.get(2);}
  if(v.size()==2||v.size()==3){t.entry=v.get(0);t.exit=v.get(1);if(v.size()==3)t.maxOi=v.get(2);}
  t.entryTime=date(x,OPEN);t.exitTime=date(x,CLOSE);if(t.lev>0&&t.entry>0&&t.maxOi>0)t.margin=t.entry*t.maxOi/t.lev;return t;
 }
 static Result parse(String input){String s=input.replace('−','-').replace('–','-').replaceAll("[\\t ]+"," ");String[] rows=s.split("\\r?\\n");ArrayList<Integer> heads=new ArrayList<>();for(int i=0;i<rows.length;i++)if(!symbol(rows[i]).isEmpty())heads.add(i);Result r=new Result();r.expected=Math.max(heads.size(),Math.max(count(OPEN,s),Math.max(count(CLOSE,s),count(PNL,s))));
  int first=heads.isEmpty()?rows.length:heads.get(0);String prefix=join(rows,0,first);if(count(OPEN,prefix)>0||count(CLOSE,prefix)>0||count(PNL,prefix)>0)r.trades.add(card("\n"+prefix));
  for(int i=0;i<heads.size();i++){String x=join(rows,heads.get(i),i+1<heads.size()?heads.get(i+1):rows.length);r.trades.add(card(x));}r.expected=Math.max(r.expected,r.trades.size());while(r.trades.size()<r.expected)r.trades.add(card(""));return r;}
 static String join(String[] a,int lo,int hi){StringBuilder s=new StringBuilder();for(int i=lo;i<hi;i++)s.append(a[i]).append('\n');return s.toString();}
 static boolean identity(Trade a,Trade b){return a.entryTime>0&&b.entryTime==a.entryTime&&a.exitTime>0&&b.exitTime==a.exitTime&&(a.symbol.isEmpty()||b.symbol.isEmpty()||a.symbol.equals(b.symbol));}
 static int quality(Trade t){return (Ledger108.validTrade(t)?100:0)+(t.dir!=0?1:0)+(t.lev>0?1:0)+(!t.symbol.isEmpty()?1:0)+(t.entryTime>0?1:0)+(t.exitTime>0?1:0)+(finite(t.entry)?1:0)+(finite(t.exit)?1:0)+(finite(t.qty)?1:0)+(finite(t.realized)?1:0);}
 static Trade better(Trade a,Trade b){if(a.dir!=0&&b.dir!=0&&a.dir!=b.dir&&identity(a,b)){Trade t=quality(a)>=quality(b)?a:b;t.dir=0;return t;}if(identity(a,b)&&Ledger108.validTrade(a)&&Ledger108.validTrade(b)){if(!Ledger108.close(a.entry,b.entry))a.entry=Double.NaN;if(!Ledger108.close(a.exit,b.exit))a.exit=Double.NaN;if(!Ledger108.close(a.qty,b.qty))a.qty=Double.NaN;if(!Ledger108.close(a.realized,b.realized))a.realized=Double.NaN;if(a.lev!=b.lev)a.lev=0;return a;}return quality(b)>quality(a)?b:a;}
}
