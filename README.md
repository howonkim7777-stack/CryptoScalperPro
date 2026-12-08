# SCALPER / PRO V0.7 RED

Android Java project (paper trading only). No real orders, no API key, no live execution.

## Build on GitHub
1. Open your GitHub repository. Remove obsolete root-level `Build.yml`, `build.yml`, `build_v063_red.yml` and obsolete workflows inside `.github/workflows/` (keep only the new `.github/workflows/build.yml`).
2. Extract this ZIP. Upload the **contents** (not the enclosing folder and not the ZIP itself) to the repository root. Confirm `settings.gradle`, `build.gradle`, `app/build.gradle`, `app/src/main/AndroidManifest.xml`, and `.github/workflows/build.yml` exist at these exact paths.
3. GitHub > Actions > Build CryptoScalper V0.7 RED APK > Run workflow.
4. On success open the workflow run > Artifacts > `CryptoScalperPro_V0.7_RED_APK` > download the ZIP containing `app-debug.apk`.

## Strategy
- Binance USDⓈ-M 24h USDT quote-volume top 100 (volume means **quote turnover**, not coin quantity).
- Rank by absolute 15-minute change; analyze top 20. The 15m change is a scanner filter only, not an entry condition.
- On **closed 1m candles**: RSI(14) visited <=30 in recent 4 bars + MACD(12,26,9) DIF rounded bottom and negative histogram recovering => LONG; symmetric RSI >=70 + rounded top and positive histogram falling => SHORT.
- Place paper limit 2 estimated ticks favorable, expire after 60s. **Tick size is an estimate**; exchange symbol filters are not queried. Fills are approximated using the most recently completed 1m candle's high/low and may not reflect actual execution sequence.
- Paper leverage 3x, 20% margin per symbol, 30% total, 3 positions max. Per-position manual exit. Paper PnL includes approximate taker fee 0.05% per side on close; stop/TP are illustrative.
- Polls approximately once per minute, but scanning 100 instruments sequentially can take longer. No background service; scanning stops when Android terminates the Activity. Positions persist locally, but pending orders and active toggle do not.

## Known limitations
- This is an initial rebuild and has **not been compiled or tested on a real Android device** in this environment. Check GitHub Actions logs for compiler errors.
- Public Binance Futures endpoints can be unavailable due to regional restrictions, rate limits, or network errors.
- Simulated limit fill checks are simplified and may use price action that predates order placement; not a faithful exchange matching engine.
- No guaranteed win rate. Test signals and risk assumptions before relying on results.
- Current chart is a lightweight native plot; it is not Binance's TradingView chart.


## Packaging / build status (2026-12-08)
- Project folders restored and GitHub Actions workflow included.
- This archive contains source code, **not a built APK**.
- Compilation and device testing have not been verified.
- GitHub repository write access via ChatGPT currently returns HTTP 403; upload manually.
- Scanner performs sequential HTTP requests, so updates may take longer than 60 seconds.
- Order fill simulation and candle timing are approximations; paper PnL must not be treated as live-executable performance.
