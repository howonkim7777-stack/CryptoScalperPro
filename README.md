# SCALPER / PRO V0.71 RED — experimental paper-trading source

This is a new V0.71 source prototype, not a verified APK. It has not been compiled in this environment. The GitHub Actions workflow must complete before installing.

## Core rules
- Binance USDT perpetual futures, BTC and eligible altcoins. The scanner rotates through up to 35 contracts per minute, analyzing up to 20 movers in each batch. **This is not full simultaneous monitoring of every altcoin.**
- 30m and 1h SMA25 slopes (last two confirmed candles) must both point up for LONG, both down for SHORT.
- Last confirmed 1m RSI(14) <=23 LONG, >=75 SHORT; MACD does not gate entry.
- Paper-only market price proxy, 0.02% adverse entry/exit slippage, 0.05% taker fee per side (assumptions, not live exchange execution).
- Defaults: 2x leverage, 20% margin/position, 80% aggregate, 4 positions, +2%/-1.5% ROE take/stop.
- Four consecutive stop exits pause new entries for 15 minutes; daily 09:00 Asia/Seoul equity drawdown -10% blocks new entries until next 09:00.
- Manual close, settings persistence, records, entry notifications, chart touch readout, basic MA/EMA overlay.

## Known limitations / verification needed
- Android build and device tests not performed. App does not have a foreground service; screen-off and process-kill continuous scanning are **not** supported. Opening app again is needed to resume after process death.
- MA, EMA and Bollinger (25, 2σ) overlays are present; Bollinger bands may clip at the chart boundaries because price-axis autoscaling uses candles. Swipe changes visible window but is not a complete pinch-to-zoom chart.
- Scanner performs many public API requests, may be rate-limited; robust retries, incremental data caching, and exchange-wide complete scans need further work.
- The market-price proxy is based on last confirmed candle, not a real-time executable bid/ask. Fees and slippage are estimates.
- Position monitoring occurs during scans, not at tick speed. TP/SL may be skipped in gaps; closed-candle pricing is not realistic fill simulation.
- State persistence has no background service; settings changes affect newly opened positions, not existing stop/take levels.
- Full strategy backtesting, loss streak and daily lockout test cases, chart UX, and all-altcoin coverage remain unverified.

## GitHub upload
Upload the *contents* of this folder to the repository root, keeping `.github/workflows/build.yml` and `app/src/main/java/com/scalper/pro/MainActivity.java` paths. This replaces files with the same paths. Back up V0.7 before overwriting `main`.
