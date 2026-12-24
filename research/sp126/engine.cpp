#include <cmath>
#include <algorithm>
extern "C" void run_grid(int n,const double* o,const double*h,const double*l,const double*c,const double* ema,const double* macd,const double* atr,const int* t,const int* side,int ns,const double* x,int nx,double fee,double slip,double* out){
 // Outputs: row, rule, entry, exit, signed ROE, gross ROE, reason, MFE, MAE
 for(int s=0;s<ns;s++){
  int a=t[s],d=side[s]; if(a<1||a>=n)continue;
  double ap=atr[a],en=o[a]*(1+d*slip);
  for(int k=0;k<nx;k++){
   const double* p=x+8*k;double lev=p[0],tp=p[1],sl=p[2],am=p[3],trail=p[4],em=p[5],mac=p[6],closefill=p[7];
   double stop=sl>0?en*(1-d*sl/lev):0,take=tp>0?en*(1+d*tp/lev):0;
   if(am>0&&ap>0){double as=en-d*am*ap,at=en+d*am*2*ap;if(stop==0||d*(as-stop)>0)stop=as;if(take==0||d*(at-take)<0)take=at;}
   double peak=en,mae=0,mfe=0,px=c[n-1],gross=0;int exit=n-1,why=5;bool exact=false;
   for(int j=a;j<n;j++){
    double bad=d==1?l[j]:h[j],good=d==1?h[j]:l[j],mark=c[j];
    // Stop-first if same candle has both touches; no favorable sequence assumption.
    bool st=stop>0&&d*(bad-stop)<=0,tk=take>0&&d*(good-take)>=0;
    if(st||tk){why=st?1:2;exit=j;double trg=st?stop:take;px=closefill?mark:(st?(d==1?std::min(o[j],trg):std::max(o[j],trg)):trg);mfe=std::max(mfe,d*(mark-en)/en*lev);mae=std::min(mae,d*(bad-en)/en*lev);break;}
    // On normal complete candles, observed high/low only for surviving full bars.
    mfe=std::max(mfe,d*(good-en)/en*lev);mae=std::min(mae,d*(bad-en)/en*lev);
    if(d*(good-peak)>0)peak=good;
    if(trail&&ap>0&&d*(peak-en)>=2.5*ap&&d*(peak-mark)>=2*ap){exit=j;px=mark;why=3;break;}
    if(j>a&&((em&&d*ema[j-1]>=0&&d*ema[j]<0)||(mac&&d*macd[j-1]>=0&&d*macd[j]<0))){exit=j;px=mark;why=4;exact=true;break;}
   }
   double ex=px*(exact?1:1-d*slip);gross=d*(ex-en)/en*lev;double net=gross-fee*(en+ex)/en*lev;
   double* r=out+9*(s*nx+k);r[0]=s;r[1]=k;r[2]=a;r[3]=exit;r[4]=net;r[5]=gross;r[6]=why;r[7]=mfe;r[8]=mae;
  }
 }
}
