# QUANT RADAR (GOLD) V1.0 — initial standalone build 101

Android native read-only trading research guide. No account keys, order endpoints, trading permissions or automatic order management. Build independently with `gradle -p radar :app:assembleDebug`. CI signs the result with the existing persistent repository signing key. Unique package `com.quantradar.gold`. The existing CrossLab source is untouched, and the separate module runs independently.

## Scope of initial implementation
- 12 public futures markets, 1/3/5/15/60-minute candles, market WebSocket, REST history repair, freshness and contiguous-history gates, 20 conditions and independent Q/A/B/C models.
- Preliminary, near and confirmed events with recorded notification issuance and true elapsed lead-time; predictions are not guaranteed. No retrospective alerts after gaps. Distinct notification channels and foreground monitoring.
- Market default, home, detail, chart, records, assets, settings; independent simulated event tracking (one selected exit profile per model), actual manual trade inputs and dated asset observations, CSV exports. Local atomic persisted Java state.
- Initial default values are research settings, not a recommendation or validated profitable strategy. Simulated PnL is fee/slippage-adjusted **before unknown funding**; the app cannot represent actual fills.
- CI tests check arithmetic, indicator sanity, OI availability, stale guard, stop priority and isolation. Android device, exchange connectivity, notification delivery, prolonged satellite network, live UI and data migration require separate physical-device testing.

## Remaining work / limitations of build 101
- Not full production sign-off: exchange public endpoint availability, background OS constraints and real-device transitions unverified.
- Funding history attribution, full parallel parameter matrix, full comparison aggregation and replay parity against archived research not implemented. Explicitly do not use the simulated net as complete cost-adjusted PnL.
- Advanced chart markers / crosshair / all overlay panels, comprehensive record filters and backup/restore/migration workflow remain incomplete; basic local persistence and CSV exist.
- MACD lead estimates and strategy candidates are an initial implementation; no guarantee of a 5-minute warning. Confirmation is independent of prep time; priority filter can suppress notifications. A full strategy/condition parity review and historical replay must precede claims of matching the archived research.
- Reconnect is implemented, but BYPASS is a keep-running label (stale gates are always active); network/OS restrictions can prevent service operation. No automatic execution or actual exit enforcement.

## Build 102 — monitoring and app integration
- Same package, serialized data schema, storage file, and persistent signing key as #101. No trading-strategy or stale-data-gate changes.
- Normal foreground service uses a separate silent LOW channel (status icon visibility remains subject to Android/One UI). No hidden/invalid icon or foreground service bypass.
- Health notifications: initial 90s grace; 60s continuous data-not-ready before an alert, then at most once each hour while still bad; 30s healthy before a single recovery. Unexpected engine exception alerts immediately and is de-duplicated. Only one health notification visible; old #101 health alerts cleared once. All-off/stop resets health. Strict checks still block stale signals independently.
- Home green active start button; stopped red button; engine state and network quality shown separately.
- Binance button tries the installed official package with the selected futures URL, then opens its launcher, then web only if app launch unavailable. Exact futures screen depends on the installed Binance version.
- Settings provide direct per-channel sound and vibration controls, including optional common signal sound shared only by Radar; existing individual channels and app alert switches are retained. Fault/recovery are separately configurable.
