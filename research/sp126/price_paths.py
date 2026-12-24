"""Public price-path cache for marked equity and funding-aware finalist replay."""
import argparse,json,pathlib,concurrent.futures,numpy as np
from backtest import load_month,ROOT
p=argparse.ArgumentParser();p.add_argument('--coins',nargs='+',required=True);a=p.parse_args()
o=pathlib.Path('prices');o.mkdir(exist_ok=True);cache=ROOT/'cache';cache.mkdir(exist_ok=True)
for coin in a.coins:
 for year in (2024,2025,2026):
  months=[f'{year-1}-12']+[f'{year}-{m:02d}' for m in range(1,13 if year<2026 else 12)]
  with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex: data=list(ex.map(lambda m:load_month(coin+'USDT',m,cache),months))
  prices=np.concatenate([x for x,_ in data])[31*1440:,[0,3]]
  np.savez_compressed(o/f'{coin}_{year}.npz',open=prices[:,0],close=prices[:,1])
  (o/f'{coin}_{year}.json').write_text(json.dumps({'months':months,'sha256':[sha for _,sha in data],'minutes':len(prices)}))
  print(coin,year,len(prices),flush=True)
 for f in cache.glob(coin+'USDT-*.zip'):f.unlink()
