# SCALPER / PRO V0.7 RED

Android Java project (paper trading only). No real orders, no API key, no live execution.

## Build and install the Android APK

The APK workflow runs for pull requests targeting `main`, relevant pushes to `main`, and manual runs. To build manually, open **Actions → Build CryptoScalper V0.7 RED APK → Run workflow**.

1. Open a successful workflow run and download **CryptoScalperPro_V0.7_RED_APK** under **Artifacts**.
2. Extract the artifact ZIP and open `app-debug.apk` on an Android 8.0 or newer phone. If Android prompts for permission, allow APK installation from the app used to open the file.

The APK is debug-signed. GitHub-hosted runners may generate a different debug key on a later run. Android requires the same signing key for an in-place update. Back up any data you need before uninstalling an older build.

For a local build, install JDK 17, Gradle 8.9, Android SDK Platform 35 and Build Tools 35.0.0, then run `gradle --no-daemon :app:lintDebug :app:assembleDebug`. The output is `app/build/outputs/apk/debug/app-debug.apk`.

## Strategy
- Binance USDⓈ-M 24h USDT quote-volume top 100 (volume means **quote turnover**, not coin quantity).
- Rank by absolute 15-minute change; analyze top 20. The 15m change is a scanner filter only, not an entry condition.
- On **closed 1m candles**: RSI(14) visited <=30 in recent 4 bars + MACD(12,26,9) DIF rounded bottom and negative histogram recovering => LONG; symmetric RSI >=70 + rounded top and positive histogram falling => SHORT.
- Place paper limit 2 estimated ticks favorable, expire after 60s. **Tick size is an estimate**; exchange symbol filters are not queried. Fills are approximated using the most recently completed 1m candle's high/low and may not reflect actual execution sequence.
- Paper leverage 3x, 20% margin per symbol, 30% total, 3 positions max. Per-position manual exit. Paper PnL includes approximate taker fee 0.05% per side on close; stop/TP are illustrative.
- Polls approximately once per minute, but scanning 100 instruments sequentially can take longer. No background service; scanning stops when Android terminates the Activity. Positions persist locally, but pending orders and active toggle do not.

## Known limitations
- Public Binance Futures endpoints can be unavailable due to regional restrictions, rate limits, or network errors.
- Simulated limit fill checks are simplified and may use price action that predates order placement; not a faithful exchange matching engine.
- No guaranteed win rate. Test signals and risk assumptions before relying on results.
- Current chart is a lightweight native plot; it is not Binance's TradingView chart.
