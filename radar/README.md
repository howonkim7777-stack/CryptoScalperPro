# QUANT RADAR (GOLD) V1.0 — initial standalone build 100

Android native read-only trading research guide. No account keys, order endpoints, trading permissions or automatic order management. Build independently with `gradle -p radar :app:assembleDebug`. CI signs the result with the existing persistent repository signing key. Unique package `com.quantradar.gold`. The existing CrossLab source is untouched, and the separate module runs independently.

## Scope of initial implementation
- 12 public futures markets, 1/3/5/15/60-minute candles, market WebSocket, REST history repair, freshness and contiguous-history gates, 20 conditions and independent Q/A/B/C models.
- Preliminary, near and confirmed events with recorded notification issuance and true elapsed lead-time; predictions are not guaranteed. No retrospective alerts after gaps. Distinct notification channels and foreground monitoring.
- Market default, home, detail, chart, records, assets, settings; independent simulated event tracking (one selected exit profile per model), actual manual trade inputs and dated asset observations, CSV exports. Local atomic persisted Java state.
- Initial default values are research settings, not a recommendation or validated profitable strategy. Simulated PnL is fee/slippage-adjusted **before unknown funding**; the app cannot represent actual fills.
- CI tests check arithmetic, indicator sanity, OI availability, stale guard, stop priority and isolation. Android device, exchange connectivity, notification delivery, prolonged satellite network, live UI and data migration require separate physical-device testing.

## Remaining work / limitations of build 100
- Not full production sign-off: exchange public endpoint availability, background OS constraints and real-device transitions unverified.
- Funding history attribution, full parallel parameter matrix, per-settings comparison keys and replay parity against archived research not implemented. Explicitly do not use the simulated net as complete cost-adjusted PnL.
- Advanced chart markers / crosshair / all overlay panels, graphical equity chart, detailed asset weekly/monthly metrics, comprehensive record filters and backup/restore/migration workflow remain incomplete; basic local persistence and CSV exist.
- MACD lead estimates and strategy candidates are an initial implementation; no guarantee of a 5-minute warning. Confirmation is independent of prep time; priority filter can suppress notifications. A full strategy/condition parity review and historical replay must precede claims of matching the archived research.
- Reconnect is implemented, but BYPASS is a keep-running label (stale gates are always active); network/OS restrictions can prevent service operation. No automatic execution or actual exit enforcement.
