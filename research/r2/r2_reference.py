#!/usr/bin/env python3
"""Reproducible research, archived Binance USD-M klines. No live trading."""
from pathlib import Path
from zipfile import ZipFile
from io import BytesIO
import argparse,json, hashlib, random, itertools
import numpy as np
import pandas as pd

PARSER=argparse.ArgumentParser()
PARSER.add_argument('--btc',type=Path,required=True)
PARSER.add_argument('--alts',type=Path,required=True)
PARSER.add_argument('--funding',type=Path,required=True)
PARSER.add_argument('--out',type=Path,required=True)
args=PARSER.parse_args(); args.out.mkdir(parents=True,exist_ok=True)
COL=['open_time','open','high','low','close','volume','close_time','quote_volume','count','taker_buy_volume','taker_buy_quote_volume','ignore']
MARGIN=1000.;LEV=3.;INIT=10000.;FEE=.0005;SLIP=.0002;SL_ATR=3.;ACT_ATR=5.;GIVE_ATR=2.;MAXH=72;WINDOW=20;VOL_RATIO=1.5;VWAP_H=4;EXPIRY=60
START=pd.Timestamp('2026-01-01',tz='UTC'); COMMON=pd.Timestamp('2026-09-01',tz='UTC');END=pd.Timestamp('2026-12-19',tz='UTC')
META=[]

def load_klines(path,symbol,gran,start_min):
    frames=[]; members=[]
    with ZipFile(path) as z:
        for n in z.namelist():
            base=Path(n).name
            if not base.startswith(f'{symbol}USDT-{gran}m-') or not n.endswith('.zip'):continue
            date=base.removeprefix(f'{symbol}USDT-{gran}m-').removesuffix('.zip')
            t=pd.Timestamp(date,tz='UTC')
            if t<start_min or t>=END:continue
            with ZipFile(BytesIO(z.read(n))) as iz:
                with iz.open(iz.namelist()[0]) as f:
                    q=pd.read_csv(f,header=None,names=COL,usecols=range(8),low_memory=False)
            q=q[pd.to_numeric(q.open_time,errors='coerce').notna()].copy()
            q=q.astype(float); q['open_time']=pd.to_datetime(q.open_time.astype('int64'),unit='ms',utc=True)
            frames.append(q.set_index('open_time').drop(columns=['close_time']));members.append(n)
    x=pd.concat(frames).sort_index()
    assert not x.index.duplicated().any(),symbol
    assert (np.diff(x.index.asi8)==gran*60*10**9).all(),('gaps',symbol)
    assert (x.high>=x[['open','close','low']].max(axis=1)).all() and (x.low<=x[['open','close','high']].min(axis=1)).all()
    assert (x[['open','close','high','low']]>0).all().all()
    assert (x.volume>=0).all() and (x.quote_volume>=0).all()
    META.append({'symbol':symbol,'interval':gran,'source':path.name,'members':len(members),'rows':len(x),'first':str(x.index[0]),'last':str(x.index[-1]),'missing_bars':0})
    return x

def funding(symbol):
    records=[]
    path=args.btc if symbol=='BTC' else args.funding
    with ZipFile(path) as z:
        for n in z.namelist():
            if symbol=='BTC':yes='funding_api/' in n and n.endswith('.json') and 'BTCUSDT' in n
            else:yes=Path(n).name==f'{symbol}_funding.json'
            if yes:records += json.loads(z.read(n))
    f=pd.DataFrame(records); f['t']=pd.to_datetime(f.fundingTime.astype('int64'),unit='ms',utc=True).dt.floor('min'); f['rate']=pd.to_numeric(f.fundingRate); f['mark']=pd.to_numeric(f.markPrice,errors='coerce')
    f=f.sort_values('t').drop_duplicates('t'); return f.set_index('t')[['rate','mark']]

AGG={'open':'first','high':'max','low':'min','close':'last','volume':'sum','quote_volume':'sum'}
def agg(x,interval,gran):
    rule=f'{interval}min'; y=x.resample(rule).agg(AGG); c=x.close.resample(rule).count();return y[c==interval//gran]

# NEW Bollinger/RSI range-reversion. 15m triggers; 5m confirmation (3m reference only).
PROFILES={'R1':(20,30,70),'R2':(25,35,65),'R3':(30,40,60)}
# exit mode, stop ATR, fixed TP or trailing activation ATR, giveback ATR
EXITS={'C0':('trail',3,5,2),'F1':('fixed',2,2,0),'F2':('fixed',2,3,0),
       'F3':('fixed',3,2,0),'F4':('fixed',3,3,0),'F5':('fixed',3,4,0),
       'T1':('trail',3,3,1.5),'T2':('trail',2,3,1.5),'M1':('middle',2,0,0)}
def utc(s):return pd.Timestamp(s,tz='UTC')
def period(y):return utc(f'{y}-01-01'), END if y==2026 else utc(f'{y+1}-01-01')

def wilder(x,n=14):
    a=np.asarray(x,dtype=float);out=np.full(len(a),np.nan);valid=np.flatnonzero(np.isfinite(a))
    if len(valid)<n:return out
    first=valid[0];i=first+n-1
    if not np.isfinite(a[first:i+1]).all():raise ValueError('noncontinuous warmup')
    out[i]=a[first:i+1].mean()
    for j in range(i+1,len(a)):out[j]=(out[j-1]*(n-1)+a[j])/n
    return out

def atr(q):
    pc=q.close.shift();tr=pd.concat([q.high-q.low,(q.high-pc).abs(),(q.low-pc).abs()],axis=1).max(axis=1)
    return wilder(tr)
def adx(q):
    up=q.high.diff();down=-q.low.diff()
    dmplus=np.where((up>down)&(up>0),up,0.);dmminus=np.where((down>up)&(down>0),down,0.)
    at=atr(q);p=100*wilder(dmplus)/at;n=100*wilder(dmminus)/at
    dx=np.divide(100*np.abs(p-n),p+n,out=np.full(len(p),np.nan),where=(p+n)>0)
    return wilder(dx)
def rsi(close):
    d=close.diff().to_numpy();u=wilder(np.maximum(d,0));v=wilder(np.maximum(-d,0));return np.divide(100*u,u+v,out=np.full(len(u),np.nan),where=(u+v)>0)

def signals(x,gran,confirm):
    q=agg(x,15,gran);q.index+=pd.Timedelta(minutes=15)
    h=agg(x,60,gran);h.index+=pd.Timedelta(minutes=60);h['adx']=adx(h)
    q['adx']=h.adx.reindex(q.index,method='ffill');q['rsi']=rsi(q.close)
    q['mid']=q.close.rolling(20).mean();sd=q.close.rolling(20).std(ddof=0);q['bandpos']=(q.close-(q.mid-2*sd))/(4*sd);q['atr']=atr(q)
    q['prior_rsi']=q.rsi.shift(1)
    c=agg(x,confirm,gran);c.index+=pd.Timedelta(minutes=confirm)
    dirs=np.select([c.close>c.high.shift(1),c.close<c.low.shift(1)],[1,-1],0)
    co=pd.DataFrame({'confirm_time':c.index,'cross':dirs,'confirm_close':c.close.to_numpy()});co=co[co.cross!=0]
    out={}
    for name,(cap,lo,hi) in PROFILES.items():
        long=(q.adx<=cap)&(q.prior_rsi<=lo)&(q.rsi>lo)&(q.bandpos<=.35)
        short=(q.adx<=cap)&(q.prior_rsi>=hi)&(q.rsi<hi)&(q.bandpos>=.65)
        dr=np.select([long,short],[1,-1],0)
        setup=pd.DataFrame({'setup_time':q.index,'direction':dr,'rsi':q.rsi.to_numpy(),'adx':q.adx.to_numpy(),'bandpos':q.bandpos.to_numpy()})
        setup=setup[setup.direction!=0]
        s=pd.merge_asof(co,setup,left_on='confirm_time',right_on='setup_time',direction='backward',allow_exact_matches=False,tolerance=pd.Timedelta(minutes=15))
        s=s[s.cross==s.direction].drop_duplicates('setup_time',keep='first')
        s=pd.merge_asof(s,q[['mid','atr']].reset_index(names='atr_time'),left_on='confirm_time',right_on='atr_time',direction='backward').dropna(subset=['atr','mid'])
        assert (s.confirm_time>s.setup_time).all() and (s.atr_time<=s.confirm_time).all()
        out[name]=s
    return out

def simulate_r(x,gran,sig,fund,start,end,exit, cost=1):
    z=x[(x.index>=start)&(x.index<end)];ix=z.index;b=z[['open','high','low','close']].to_numpy()
    sf=sig[(sig.confirm_time>=start)&(sig.confirm_time<end)]
    fund=fund[(fund.index>=start)&(fund.index<end)]
    fidx={}
    for time,r in fund.iterrows():
        k=ix.get_indexer([time.floor(f'{gran}min')])[0]
        if k>=0:fidx.setdefault(k,[]).append((r.rate,r.mark))
    fee=FEE*cost;slip=SLIP*cost
    mode,sl,act,give=EXITS[exit];last=-1;trades=[];net=peak=dd=eqpeak=eqdd=0.;blocked=invalid=marks=fundcount=0
    for r in sf.itertuples():
        i=ix.get_indexer([r.confirm_time])[0]
        if i<0:continue
        if i<=last:blocked+=1;continue
        d=int(r.direction);raw=b[i,0];entry=raw*(1+d*slip);a=r.atr;q=MARGIN*LEV/entry
        target=(r.mid if mode=='middle' else entry+d*act*a)
        if mode=='middle' and d*(target-entry)<=0: invalid+=1;continue
        stop=entry-d*sl*a;arm=False;best=entry;funding_pnl=0.;bestroe=0.
        deadline=min(i+MAXH*60//gran-1,len(b)-1)
        for k in range(i,deadline+1):
            o,h,l,c=b[k]
            if k>i and k in fidx:
                for rate,mark in fidx[k]:
                    if not np.isfinite(mark):mark=o;marks+=1
                    funding_pnl-=d*q*rate*mark;fundcount+=1
            adverse=l if d==1 else h;fav=h if d==1 else l;why=None
            # Unresolved intrabar order: stop before take-profit, and trail updates effective next bar.
            if d*(adverse-stop)<=0:
                rawexit=min(o,stop) if d==1 else max(o,stop);why='TRAIL' if arm else 'SL'
            elif mode!='trail' and d*(fav-target)>=0:
                rawexit=target;why='MID' if mode=='middle' else 'TP'
            else:
                best=max(best,fav) if d==1 else min(best,fav)
                p=fav*(1-d*slip);bestroe=max(bestroe,100*(d*(p-entry)*q-(entry+p)*q*fee+funding_pnl)/MARGIN)
                if mode=='trail':
                    if d*(fav-target)>=0:arm=True
                    if arm:
                        newstop=best-d*give*a;stop=max(newstop,stop) if d==1 else min(newstop,stop)
                if k==deadline:rawexit=c;why='END' if k==len(b)-1 else 'MAX_HOLD'
            if why:
                xp=rawexit*(1-d*slip);comm=(entry+xp)*q*fee;slipp=(abs(entry-raw)+abs(xp-rawexit))*q
                pnl=d*(xp-entry)*q-comm+funding_pnl;net+=pnl;peak=max(peak,net);dd=max(dd,peak-net);eqpeak=max(eqpeak,net);eqdd=max(eqdd,eqpeak-net)
                trades.append({'entry_time':str(ix[i]),'exit_time':str(ix[k]),'setup_time':str(r.setup_time),'side':'LONG' if d==1 else 'SHORT','entry':entry,'exit':xp,'atr':a,'rsi':r.rsi,'adx':r.adx,'bandpos':r.bandpos,'pnl':pnl,'roe':100*pnl/MARGIN,'fee':comm,'slippage':slipp,'funding':funding_pnl,'exit_reason':why,'peak_roe':bestroe,'holding_minutes':(k-i)*gran,'trail_armed':arm})
                last=k;break
            p=c*(1-d*slip);equity=net+d*(p-entry)*q-(entry+p)*q*fee+funding_pnl
            eqpeak=max(eqpeak,equity);eqdd=max(eqdd,eqpeak-equity)
    out=pd.DataFrame(trades,columns=['entry_time','exit_time','setup_time','side','entry','exit','atr','rsi','adx','bandpos','pnl','roe','fee','slippage','funding','exit_reason','peak_roe','holding_minutes','trail_armed'])
    def stats(t):
        n=len(t);g=t.pnl[t.pnl>0].sum();loss=-t.pnl[t.pnl<0].sum()
        return dict(trades=n,net=t.pnl.sum(),win_rate=100*(t.pnl>0).mean() if n else np.nan,pf=g/loss if loss>0 else np.nan,average=t.pnl.mean() if n else np.nan,fee=t.fee.sum(),slippage=t.slippage.sum(),funding=t.funding.sum())
    res=stats(out);res.update(realized_mdd=dd,equity_close_mdd=eqdd,confirmed=len(sf),blocked_while_holding=blocked,invalid_mid_target=invalid,funding_records=len(fund),funding_applied=fundcount,funding_marks_estimated=marks)
    sides=[dict(side=d,**stats(out[out.side==d])) for d in ['LONG','SHORT']]
    return res,sides,out

btc=load_klines(args.btc,'BTC',1,utc('2026-08-01'))
btc3=agg(btc[btc.index>=utc('2026-08-30')],3,1)
rows=[]
for sym in ['BTC','ETH','XRP','SOL']:
    x=btc3 if sym=='BTC' else load_klines(args.alts,sym,3,utc('2026-08-31'))
    f=funding(sym);s=signals(x,3,3)['R2']
    for exit in EXITS:
        a,di,t=simulate_r(x,3,s,f,COMMON,END,exit)
        b,_,_=simulate_r(x,3,s,f,COMMON,END,exit,2)
        rows.append(dict(symbol=sym,profile='R2',exit=exit,**a,stress_net=b['net']))
        if exit=='C0':t.to_csv(args.out/f'R2_C0_{sym}_3m_trades.csv',index=False)
    print(sym,[(r['exit'],round(r['net'],2),r['trades']) for r in rows if r['symbol']==sym],flush=True)
pd.DataFrame(rows).to_csv(args.out/'R2_common_3m_exit_comparison.csv',index=False)
pd.DataFrame(META).to_csv(args.out/'R2_coverage.csv',index=False)
