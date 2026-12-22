import pandas as pd,numpy as np,sys,pathlib,zipfile,json
# Reuse existing verified archives, not included in APK.
sym=sys.argv[1]; p=pathlib.Path(sys.argv[2]); out=pathlib.Path(sys.argv[3]); start=pd.Timestamp(sys.argv[4],tz='UTC').value//10**6;end=pd.Timestamp(sys.argv[5],tz='UTC').value//10**6
funds={}
for f in (p/'funding_api').glob(f'{sym}*json'):
 for x in json.loads(f.read_text()):
  t=int(x['fundingTime'])//60000*60000
  try:mark=float(x.get('markPrice',''))
  except (ValueError,TypeError):mark=float('nan')
  funds[t]=(float(x['fundingRate']),mark)
files=sorted((p/'candles').glob(f'{sym}-1m-*.zip'))
frames=[]
for f in files:
 with zipfile.ZipFile(f) as z:
  name=next(n for n in z.namelist() if n.endswith('.csv'))
  with z.open(name) as s:line=s.readline().decode('utf-8-sig')
  with z.open(name) as s:c=pd.read_csv(s,header=None if line.split(',')[0].isdigit() else 0,usecols=range(6))
  c.columns=['t','o','h','l','c','v'];c=c[(c.t>=start)&(c.t<end)]
  if not c.empty:frames.append(c)
c=pd.concat(frames,ignore_index=True).sort_values('t')
t=c.t.to_numpy(dtype='int64')
assert t[0]==start and t[-1]==end-60000 and np.all(np.diff(t)==60000), 'Missing or duplicate candles'
x=np.empty(len(t),dtype=[('t','>i8')]+[(k,'>f8') for k in ['o','h','l','c','v','fund']]);x['t']=t
for k in ['o','h','l','c','v']:x[k]=c[k].to_numpy()
x['fund']=0
for i in np.flatnonzero(np.isin(t,list(funds))):
 rate,mark=funds[t[i]];x['fund'][i]=rate*(mark if np.isfinite(mark) else x['o'][i])
with out.open('wb') as w:w.write(x.tobytes())
print(sym,len(t))
