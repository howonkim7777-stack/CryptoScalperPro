"""SP126/next research, closed-candle signal replay of public Binance USD-M data.
Screening model: next minute open; stop-first; known compromises in README.
No order/API credentials. Never substitute artificial prices for missing archives.
"""
import argparse,calendar,concurrent.futures,ctypes as ct,hashlib,io,json,os,pathlib,subprocess,time,urllib.request,zipfile
import numpy as np,pandas as pd
SYMBOLS='BTC ETH XRP SOL BNB DOGE ADA LINK AVAX LTC TRX XLM'.split()
ROOT=pathlib.Path(__file__).resolve().parent
# id, strong, weak, ema proximity, pullback, validity, ADX, pullback gate, recover, min advance
C=[
 ('old_loss',.15,.05,.25,1.5,240,20,'or','dir',.5),
 ('current',.25,.12,.11,1.8,300,21,'or','dir',.5),
 ('robust_ref',.30,99,.25,1.25,240,25,'atr','ema',.5),
 ('robust_or',.30,99,.25,1.25,240,25,'or','dir',.5),
 ('robust_dual',.30,.10,.25,1.25,240,25,'or','dir',.5),
 ('robust_dual_strict',.30,.15,.25,1.25,240,25,'or','dir',.5),
 ('A025_B10',.25,.10,.25,1.5,240,20,'or','dir',.5),
 ('A025_B05',.25,.05,.25,1.5,240,20,'or','dir',.5),
 ('A025_only',.25,99,.25,1.5,240,20,'or','dir',.5),
 ('A0275_only',.275,99,.25,1.25,240,20,'atr','ema',.5),
 ('A030_B10_ADX20',.30,.10,.25,1.25,240,20,'or','dir',.5),
 ('A030_B10_ADX30',.30,.10,.25,1.25,240,30,'or','dir',.5),
 ('approach10',.30,.10,.10,1.25,240,25,'or','dir',.5),
 ('approach40',.30,.10,.40,1.25,240,25,'or','dir',.5),
 ('atr_only',.30,.10,.25,1.25,240,25,'atr','dir',.5),
 ('ema_only',.30,.10,.25,1.25,240,25,'ema','dir',.5),
 ('atr_and_ema',.30,.10,.25,1.25,240,25,'and','dir',.5),
 ('depth10',.30,.10,.25,1.,240,25,'or','dir',.5),
 ('depth15',.30,.10,.25,1.5,240,25,'or','dir',.5),
 ('window120',.30,.10,.25,1.25,120,25,'or','dir',.5),
 ('window300',.30,.10,.25,1.25,300,25,'or','dir',.5),
 ('recovery_ema',.30,.10,.25,1.25,240,25,'or','ema',.5),
 ('recovery_2',.30,.10,.25,1.25,240,25,'or','two',.5),
 ('advance075',.30,.10,.25,1.25,240,25,'or','dir',.75),
 ('advance100',.30,.10,.25,1.25,240,25,'or','dir',1.),
 ('slope_off',0,99,.25,1.25,240,25,'or','dir',.5),
]
# lev, TP ROE, SL ROE, ATR multiplier, ATR trail, EMA20/50, MACD, use 1m close for touches
X={
 'current_exit':[3,0,.03,2,1,1,0,1],
 'current_exit2x':[2,0,.03,2,1,1,0,1],
 'fixed_5_3':[2,.05,.03,0,0,0,0,0],
 'fixed_6_2.5':[2,.06,.025,0,0,0,0,0],
 'fixed_6_3':[2,.06,.03,0,0,0,0,0],
 'fixed_5_3_ema':[2,.05,.03,0,0,1,0,0],
 'fixed_5_3_macd':[2,.05,.03,0,0,0,1,0],
 'fixed_5_3_close':[2,.05,.03,0,0,0,0,1],
 'atr_2':[2,0,.03,2,0,0,0,0],
 'atr_trail':[2,0,.03,2,1,0,0,0],
}
def public_zip(sym,month,kind,cache):
 path=cache/f'{sym}-{kind}-{month}.zip'
 name=f'{sym}-{kind}-{month}.zip'
 segment='klines/'+sym+'/1m' if kind=='1m' else 'fundingRate/'+sym
 url=f'https://data.binance.vision/data/futures/um/monthly/{segment}/{name}'
 if not path.exists():
  for attempt in range(3):
   try:
    with urllib.request.urlopen(url+'.CHECKSUM',timeout=20) as resp: expected=resp.read().decode().split()[0]
    with urllib.request.urlopen(url,timeout=75) as resp: data=resp.read()
    if hashlib.sha256(data).hexdigest()!=expected:raise ValueError('checksum mismatch')
    path.write_bytes(data);break
   except Exception as e:
    if attempt==2:raise RuntimeError(f'{sym} {month} {kind}: {e}') from e
    time.sleep(1+attempt)
 data=path.read_bytes()
 with zipfile.ZipFile(io.BytesIO(data)) as z:
  files=[i for i in z.namelist() if i.endswith('.csv')]
  if len(files)!=1:raise ValueError(name)
  raw=z.read(files[0])
 return raw,hashlib.sha256(data).hexdigest()
def load_month(sym,month,cache):
 raw,sha=public_zip(sym,month,'1m',cache)
 f=pd.read_csv(io.BytesIO(raw),header=None,usecols=[0,1,2,3,4],dtype=str)
 f=f.apply(pd.to_numeric,errors='coerce').dropna()
 ar=f.to_numpy(np.float64);t=ar[:,0].astype(np.int64)
 if t[0]>10**14:t//=1000
 exp=pd.date_range(month+'-01',periods=calendar.monthrange(*map(int,month.split('-')))[1]*1440,freq='min',tz='UTC').as_unit('ms').asi8
 if len(t)!=len(exp) or not np.array_equal(t,exp):raise ValueError(f'noncontiguous/missing data {sym} {month}: {len(t)} vs {len(exp)}')
 if not np.isfinite(ar[:,1:]).all() or (ar[:,1:]<=0).any():raise ValueError('bad OHLC')
 if not ((ar[:,2]>=np.maximum(ar[:,1],ar[:,4]))&(ar[:,3]<=np.minimum(ar[:,1],ar[:,4]))).all():raise ValueError('bad OHLC range')
 return ar[:,1:],sha
def candles(ar,m):
 r=ar.reshape(-1,m,4);return np.column_stack((r[:,0,0],r[:,:,1].max(1),r[:,:,2].min(1),r[:,-1,3]))
def ewm(x,alpha,mins=1):return pd.Series(x).ewm(alpha=alpha,adjust=False,min_periods=mins).mean().to_numpy()
def ema(x,n):return ewm(x,2/(1+n))
def indicators(a):
 h,l,c=a[:,1],a[:,2],a[:,3];prev=np.r_[c[0],c[:-1]]
 tr=np.maximum(h-l,np.maximum(abs(h-prev),abs(l-prev)))
 u=np.r_[0,np.diff(h)];d=np.r_[0,-np.diff(l)]
 at=ewm(tr,1/14,14);pp=ewm(np.where((u>d)&(u>0),u,0),1/14,14);mm=ewm(np.where((d>u)&(d>0),d,0),1/14,14)
 dx=100*abs(pp-mm)/np.maximum(pp+mm,1e-15)
 return at,ewm(dx,1/14,14)
def signals(ar,start_t,end_t):
 a5=candles(ar,5);a15=candles(ar,15)
 e20=ema(a15[:,3],20);e99=ema(a15[:,3],99);atr,adx=indicators(a15);atr5,_=indicators(a5);e5=ema(a5[:,3],20)
 slope=np.r_[np.full(4,np.nan),(e99[4:]-e99[:-4])/atr[4:]]
 d=np.sign(e20-e99);cross=np.flatnonzero(d[1:]!=d[:-1])+1
 result=[[] for _ in C]
 for i,ci in enumerate(cross):
  if ci<300 or not np.isfinite(atr[ci]) or d[ci]==0:continue
  direction=int(d[ci]);cross_t=(ci+1)*15;last=min(cross_t+300,(cross[i+1]+1)*15-1 if i+1<len(cross) else len(ar)-1,end_t-1)
  if last<start_t or cross_t>=end_t:continue
  peak=a15[ci,3];depth=0.;near=np.inf;found=np.zeros(len(C),dtype=bool);ref=a15[ci,3]
  for t in range(cross_t+5,last+1,5):
   j=t//5-1;k=t//15-1;hi=a5[j,1] if direction==1 else a5[j,2];low=a5[j,2] if direction==1 else a5[j,1];amp=direction*(peak-ref)/atr[ci]
   if amp>=.5:
    depth=max(depth,direction*(peak-low)/atr[ci]);dist=max(0,a5[j,2]-e5[j],e5[j]-a5[j,1])/atr5[j];near=min(near,dist)
    cur=direction*slope[k];prev=direction*slope[k-1];recover=direction*(a5[j,3]-a5[j-1,3])>0
    for ii,q in enumerate(C):
     if found[ii] or t<start_t or t-cross_t>q[5] or amp<q[9] or adx[k]<q[6]:continue
     strong,weak=q[1:3];slp=(q[0]=='slope_off') or cur>=strong or (cur>=weak and cur>prev)
     p=depth>=q[4];m=near<=q[3];gate={'or':p or m,'and':p and m,'atr':p,'ema':m}[q[7]]
     rec=recover and (q[8]=='dir' or (q[8]=='ema' and direction*(a5[j,3]-e5[j])>0) or (q[8]=='two' and direction*(a5[j-1,3]-a5[j-2,3])>0))
     if slp and gate and rec:
      result[ii].append((t,direction,t-cross_t,atr[k]));found[ii]=True
   if direction*(hi-peak)>0:peak=hi;depth=0;near=np.inf
   if found.all():break
 # At minute j close, provisional 15m EMA values use only prior closed 15m.
 base=(np.arange(len(ar))//15)-1;prev=np.maximum(0,base);cl=ar[:,3]
 e50=ema(a15[:,3],50);e12=ema(a15[:,3],12);e26=ema(a15[:,3],26)
 def prov(e,n):return e[prev]+2/(n+1)*(cl-e[prev])
 pro=prov(e20,20)-prov(e50,50);mac=prov(e12,12)-prov(e26,26)
 atl=np.r_[atr[0],atr][np.arange(len(ar))//15] # current minute prior confirmed 15m ATR
 return result,pro,mac,atl
def run_coin(coin,year,cache,out,lib):
 sym=coin+'USDT';months=[f'{year-1}-12']+[f'{year}-{m:02d}' for m in range(1,13 if year<2026 else 12)]
 with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex: data=list(ex.map(lambda m:load_month(sym,m,cache),months))
 ar=np.concatenate([a for a,sha in data]);start=31*1440;end=len(ar)
 sig,pro,mac,at=signals(ar,start,end)
 ix=np.asarray(list(X.values()),dtype='double');rows=[];base=pd.Timestamp(f'{year-1}-12-01',tz='UTC').value//60_000_000_000
 def ptr(x):return np.ascontiguousarray(x,dtype='double')
 o,h,l,c=[ptr(ar[:,i]) for i in range(4)];pro,mac,at=map(ptr,(pro,mac,at))
 for ci,ss in enumerate(sig):
  if not ss:continue
  t=np.array([x[0] for x in ss],np.int32);d=np.array([x[1] for x in ss],np.int32)
  for slip in [.0002,.0005]:
   result=np.zeros((len(t),len(X),9),dtype='double')
   lib.run_grid(len(ar),o,h,l,c,pro,mac,at,t,d,len(t),ix,len(X),.0005,slip,result)
   for xj,xname in enumerate(X):
    # keep all opportunities for cross-coin portfolio replay; position duplication is blocked downstream
    for si,r in enumerate(result[:,xj,:]):
     rows.append((year,coin,C[ci][0],xname,slip,int(base+r[2]),int(base+r[3]+1),int(d[si]),ss[si][2],r[4],r[5],int(r[6]),r[7],r[8]))
 p=out/f'{coin}_{year}.csv.gz';pd.DataFrame(rows,columns='year coin entry exit slip entry_min exit_min dir delay roe gross reason mfe mae'.split()).to_csv(p,index=False,compression='gzip')
 (out/f'{coin}_{year}_source.json').write_text(json.dumps({'months':months,'sha256':[sha for _,sha in data],'rows_1m':len(ar),'signals':{q[0]:len(ss) for q,ss in zip(C,sig)},'funding':'not included in screening; must add before approval'},indent=2))
 print(coin,year,len(rows),flush=True)
def replay(g,margin=.33,total=1,maxopen=3):
 import heapq
 cash=100.;openq=[];active=set();positions=0;used=0.;peak=100.;dd=0.;startday=None;dayeq=100.;blocked=False;pnls=[];holds=[];delays=[]
 def close_one(z):
  nonlocal cash,used,peak,dd,blocked
  _,coin,m,pnl,hold,delay,_,_=z;cash+=pnl;used-=m;active.remove(coin);pnls.append(pnl);holds.append(hold);delays.append(delay);peak=max(peak,cash);dd=max(dd,(peak-cash)/peak if peak else 0);blocked|=cash<=dayeq*.9
 for row in g.sort_values(['entry_min','coin']).itertuples():
  day=row.entry_min//1440 # 09:00 KST = 00:00 UTC
  while openq and openq[0][0]<=row.entry_min:
   z=heapq.heappop(openq);d=z[0]//1440
   if d!=startday:startday=d;dayeq=cash;blocked=False
   close_one(z)
  if day!=startday:startday=day;dayeq=cash;blocked=False
  if blocked or row.coin in active or len(openq)>=maxopen:continue
  m=min(cash*margin,cash-used,cash*total-used)
  if m<=0:continue
  active.add(row.coin);used+=m;heapq.heappush(openq,(row.exit_min,row.coin,m,m*row.roe,(row.exit_min-row.entry_min)/60,row.delay,row.dir,row.entry_min))
 while openq:close_one(heapq.heappop(openq))
 a=np.array(pnls);w=a[a>0].sum();loss=-a[a<0].sum()
 return dict(trades=len(a),net=cash-100,win=100*(a>0).mean() if len(a) else 0,pf=w/loss if loss else None,mdd_realized=100*dd,mean_hold_h=np.mean(holds) if holds else 0,mean_delay=np.mean(delays) if delays else 0)
def aggregate(folder,out):
 files=sorted(folder.rglob('*.csv.gz'));frames=[pd.read_csv(p) for p in files];df=pd.concat(frames,ignore_index=True);rows=[]
 for key,g in df.groupby(['year','entry','exit','slip']):
  row=dict(zip(['year','entry','exit','slip'],key));row.update(replay(g));rows.append(row)
 r=pd.DataFrame(rows);r.to_csv(out/'summary.csv',index=False);print(r.shape,flush=True)
 # No ranking of incomplete or different symbol-years.
 expected={(s,y) for s in SYMBOLS for y in (2024,2025,2026)}
 got={(p.stem.split('_')[0],int(p.stem.split('_')[1].split('.')[0])) for p in files}
 (out/'coverage.json').write_text(json.dumps({'expected':sorted(expected),'received':sorted(got),'missing':sorted(expected-got),'funding':'not included','mdd':'realized, not mark-to-market','portfolio':'first qualified entry per cross; blocked signal not retried; daily loss guard realized-equity approximation'},indent=2))
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--coins',nargs='+',default=SYMBOLS);p.add_argument('--years',nargs='+',type=int,default=[2024,2025,2026]);p.add_argument('--output',default='results');p.add_argument('--merge');a=p.parse_args();out=pathlib.Path(a.output);out.mkdir(parents=True,exist_ok=True)
 if a.merge:aggregate(pathlib.Path(a.merge),out);raise SystemExit
 cache=ROOT/'cache';cache.mkdir(exist_ok=True)
 subprocess.run(['g++','-O3','-shared','-fPIC',str(ROOT/'engine.cpp'),'-o',str(ROOT/'engine.so')],check=True)
 lib=ct.CDLL(str(ROOT/'engine.so'));D=np.ctypeslib.ndpointer(np.float64,flags='C_CONTIGUOUS');I=np.ctypeslib.ndpointer(np.int32,flags='C_CONTIGUOUS')
 lib.run_grid.argtypes=[ct.c_int,D,D,D,D,D,D,D,I,I,ct.c_int,D,ct.c_int,ct.c_double,ct.c_double,D];lib.run_grid.restype=None
 failures=[]
 for coin in a.coins:
  for y in a.years:
   try:run_coin(coin,y,cache,out,lib)
   except Exception as e:
    failures.append({'coin':coin,'year':y,'error':str(e)});print('FAILED',coin,y,str(e),flush=True)
  # discard cached large raw files for this coin only
  for f in cache.glob(coin+'USDT-*.zip'):f.unlink()
 (out/'failures.json').write_text(json.dumps(failures,indent=2))
 if failures:print('INCOMPLETE DATA; DO NOT SELECT OPTIMUM',flush=True)
