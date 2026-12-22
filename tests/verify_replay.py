"""Compare independently run Java engine with frozen CrossLab 0.7/0.8 artifacts."""
import csv,json,pathlib,sys
root=pathlib.Path(__file__).resolve().parents[1]
ref=root/'research'/'reference'
with (ref/'all_symbol_summary.csv').open(encoding='utf-8-sig') as f:
 base={(r['symbol'],r['year'],r['strategy']):r for r in csv.DictReader(f)}
recent=json.loads((ref/'dev_recent.json').read_text())['choices']
early=json.loads((ref/'independent.json').read_text())['choices']
with (root/'research'/'replay_results.csv').open() as f: rows=list(csv.DictReader(f))
n=0
with (root/'research'/'regression_checks.csv').open('w',newline='') as f:
 w=csv.writer(f);w.writerow(['symbol','year','profile','reference_trades','actual_trades','reference_net','actual_net','difference','pass'])
 for r in rows:
  sym,y,p=r['symbol'],r['year'],int(r['profile'])
  if p==2 or p==3 and y in ('2022','2023'):continue
  if sym=='SOLUSDT':c=early if int(y)<2024 else recent; z=c[{0:'fixed10',1:'selected_auto',3:'exploratory_2026_auto'}[p]]['normal'][y]
  else:z=base[sym,y,'trail' if sym in ('BTCUSDT','ETHUSDT') else 'fixed']
  net=float(r['net']);delta=net-float(z['pnl']);ok=int(r['trades'])==int(z['trades']) and abs(delta)<1e-6 and abs(float(r['pf'])-float(z['pf']))<1e-6 and abs(float(r['realized_dd'])-float(z['dd']))<1e-6
  w.writerow([sym,y,p,z['trades'],r['trades'],z['pnl'],net,delta,ok]);assert ok,(r,z,delta);n+=1
print(f'PASS: {n} matching symbol/year/profile cases (trade count, net P&L, PF, realized drawdown).')
