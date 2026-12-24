package com.quantlab.paper;
public class MarketHubTest {
 public static void main(String[] a)throws Exception{
  String x=MarketHub.key("/fapi/v1/klines?symbol=BTCUSDT&interval=15m&limit=200"),y=MarketHub.key("/fapi/v1/klines?limit=200&interval=15m&symbol=BTCUSDT");
  if(!x.equals(y))throw new AssertionError("query canonicalization");
  if(x.equals(MarketHub.key("/fapi/v1/klines?limit=500&interval=15m&symbol=BTCUSDT")))throw new AssertionError("different windows must remain distinct");
  try{MarketHub.key("/fapi/v1/order");throw new AssertionError("order allowed");}catch(java.io.IOException expected){}
  System.out.println("PASS QL public endpoint whitelist and exact-query isolation");
 }
}
