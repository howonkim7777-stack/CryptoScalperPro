# SCALPER PRO V0.7 — paper-trading source

Based on the supplied V0.63 RED source. The code has not been compiled or validated on an Android device in this environment. No real exchange orders are sent.

Changes: 24h quote-volume top 100 USDT perpetual altcoin contracts; 15m absolute-movement top 20 scanner; 5m completed-candle RSI/MACD turning-point confirmation; 15m soft trend filter, ADX >= 15 and 5m volume confirmation; maximum three positions and 30% combined simulated margin; separate application ID; 2-tick passive limit simulation and 60-second expiry; separate position closing and dual indicator panels retained from source.

Caveats: 15m change ranking warms up for approximately 15 minutes. A simulated fill is inferred from a price tick and is NOT proof of an executable bid/ask fill. Fees are approximated; funding, slippage, order-book depth and latency are not fully modeled. Risk thresholds are hypotheses, not tested improvements. Confirm the exact behavior on a device before relying on the statistics.

## Build
Upload the contents of this archive into the root of a new GitHub repository (preserving `.github/workflows/build.yml`). In Actions select `Build CryptoScalper V0.7 APK` and `Run workflow`. After success, download `CryptoScalperPro_V07_APK` artifact. It contains `app-debug.apk`.
