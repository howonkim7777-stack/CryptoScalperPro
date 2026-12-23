package com.quantradar.gold;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static com.quantradar.gold.RadarCore.*;
public class DReplay103Test {
 public static void main(String[] args)throws Exception{
  String[] symbols={"ETHUSDT","XRPUSDT","SOLUSDT","DOGEUSDT","BNBUSDT"};
  int[] expectedEpisodes={71,74,55,76,89},expectedCross={46,44,36,46,49},expectedLead={38,37,31,42,40};
  int total=0,crosses=0,lead=0;Strategy103.Profile p=new Strategy103.Profile(3);
  for(int k=0;k<symbols.length;k++){List<Bar> bars=new ArrayList<>();byte[] zipped=Base64.getMimeDecoder().decode(Files.readAllBytes(Paths.get("radar/tests/fixtures/"+symbols[k]+".b64")));int prev=0;
   try(DataInputStream in=new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(zipped)))){for(int i=0;i<5760;i++){double[] q=new double[4];for(int j=0;j<4;j++){prev+=in.readInt();q[j]=prev/1000000.0;}bars.add(new Bar(i*MIN,q[0],q[1],q[2],q[3],1,1));}}
   Strategy103.DSeries ds=new Strategy103.DSeries(bars,p);int ep=0,co=0,le=0;
   for(int d=0;d<2;d++){Map<Integer,Integer> assigned=new HashMap<>();for(int i=1440;i<ds.n;i++)if(ds.setup(i,d,p)&&!ds.setup(i-1,d,p)){ep++;for(int j=i+1;j<ds.n&&j<=i+20;j++)if(ds.cross(j,d)){assigned.putIfAbsent(j,i);break;}}co+=assigned.size();for(Map.Entry<Integer,Integer> x:assigned.entrySet())if(x.getKey()-x.getValue()>=5)le++;}
   if(ep!=expectedEpisodes[k]||co!=expectedCross[k]||le!=expectedLead[k])throw new AssertionError(symbols[k]+": "+ep+"/"+co+"/"+le);
   System.out.println("PASS "+symbols[k]+" 3-day retrospective math: "+ep+" preparation episodes, "+co+" distinct crosses, "+le+" at least 5 minutes");total+=ep;crosses+=co;lead+=le;
  }
  System.out.println("PASS total retrospective episodes/crosses/lead: "+total+"/"+crosses+"/"+lead+"; not a real trading or notification test");
 }
}
