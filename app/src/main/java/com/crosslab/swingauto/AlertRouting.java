package com.crosslab.swingauto;
/** Pure classification; does not affect order, position or balance. */
final class AlertRouting {
 static String channel(Engine.FillEvent ev){
  if(!ev.exit)return ev.d>0?"fill_long":"fill_short";
  String r=ev.reason==null?"":ev.reason;
  if(r.contains("수동"))return "exit_manual";
  if(r.contains("비상"))return "exit_emergency";
  if(r.contains("손절"))return "exit_loss";
  if(r.contains("익절"))return "exit_profit";
  if((r.contains("트레일링")||r.contains("보호"))&&ev.pnl>0)return "exit_profit";
  return "exit_other";
 }
 static String id(Engine.FillEvent ev){return ev.account+":"+ev.symbol+":"+ev.d+":"+ev.barTime+":"+ev.seq+":"+(ev.exit?"out":"in");}
 static boolean recent(Engine.FillEvent e,long now){return !e.replay&&e.at>0&&now>=e.at-60000&&now-e.at<=600000;}
 private AlertRouting(){}
}
