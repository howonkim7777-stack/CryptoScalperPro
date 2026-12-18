package com.scalper.pro;
import org.json.*;
/** Recovery for optional counters in old ledgers. Never invent fills or overwrite valid totals. */
final class SwingRiskLedger {
 static void record(JSONObject s,double net)throws JSONException{
  if(!Double.isFinite(net))throw new JSONException("청산 손익 계산 오류");
  double wins=s.optDouble("grossWins"),losses=s.optDouble("grossLosses");
  if(!Double.isFinite(wins)||!Double.isFinite(losses)||wins<0||losses<0){
   double recoveredWins=0,recoveredLosses=0;JSONArray trades=s.optJSONArray("trades");
   if(trades!=null)for(int i=0;i<trades.length();i++){
    JSONObject t=trades.optJSONObject(i);if(t==null)throw new JSONException("과거 거래 기록 오류");
    double p=t.optDouble("p");if(!Double.isFinite(p))throw new JSONException("과거 거래 손익 오류");
    if(p>0)recoveredWins+=p;else recoveredLosses-=p;
   }
   if(!Double.isFinite(wins)||wins<0)wins=recoveredWins;
   if(!Double.isFinite(losses)||losses<0)losses=recoveredLosses;
  }
  double cash=s.optDouble("cash",100);if(!Double.isFinite(cash))throw new JSONException("잔액 원장 오류");
  double nextCash=cash+net,nextWins=wins+Math.max(0,net),nextLosses=losses+Math.max(0,-net);
  if(!Double.isFinite(nextCash)||!Double.isFinite(nextWins)||!Double.isFinite(nextLosses))throw new JSONException("청산 합계 범위 오류");
  s.put("cash",nextCash);s.put("grossWins",nextWins);s.put("grossLosses",nextLosses);
  s.put("closed",s.optInt("closed",0)+1);s.put("wins",s.optInt("wins",0)+(net>0?1:0));
 }
 private SwingRiskLedger(){}
}
