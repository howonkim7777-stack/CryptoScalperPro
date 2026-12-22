# Swing Blue V0.9 — incremental build
독립 Android 모의투자 앱. 실제 거래 주문 및 API 키 사용 없음. 앱 ID com.swingblue.paper, versionName 0.9, versionCode 11. 설정 정보의 #번호는 GitHub Actions 실행 번호. 동일 서명 및 SharedPreferences 이름 유지.
- 6종목 BTC/ETH/XRP/BNB/SOL/TRX 기본 EMA20 이격률 0.10/0.15/0.02/0.075/0.02/0.02%. 사용자 설정 보존, 기본값 복원 가능.
- 확정 5m EMA20/99 교차 진입·청산 고정, 장중 범위 이격 밴드 도달 후 1m 확정 종가. 교차 이후 신호는 반대교차 또는 체결까지 유지. 수신 누락 구간 최대 30일 EMA 재검증, 과거 1m 소급 체결하지 않음. 30일 초과 데이터 복구 필요 시 준비 신호 보존 및 오류 표시.
- 반대 교차 및 동일 1m 조건 충족 시 정상 청산 후 신규 진입 위험 한도 재확인 같은 확정가 스위칭, 차단 시 기존 포지션 청산은 유지.
- 시장탭 이격률/진입중지/Manual Long/Manual Short. 수동 진입·청산은 별도 작업자로 최신 ticker 확인, 짧은 동일 원장 락에서 중복 방지/제한 재확인. 실제 주문 없음. 수동 모의청산 가능: 분석 중지. 위험 보호 청산은 정기 ticker 분석 시 기준.
- 시장/보유 종목 터치: #124와 같은 Binance 앱 선물 URL 연계, 앱 버전에 따라 차트 직접 링크 미지원 시 앱 열고 수동 선택 안내. 자체 차트 유지, EMA 밴드 가격 계산 표시.
- 고정 ROE TP/SL 독립 OFF 기본, 0~50%(0 미사용), #124 기본 2/1.5%; 트레일링 OFF 기본, 활성 4%, 반납 2%p; ATR14 5m 평균 TR 기준 (#124), 독립 익절 4배/손절 2배 OFF. 기존 보유 포지션의 ATR 참조 없으면 최초 정상 조회값. 수수료 편도 0.05%, 자동 확정종가, 수동/보호 0.02% 불리한 모의 슬리피지.
- 기존 계좌, 포지션, 자산, 기록, 설정 유지. 버전코드만 증가. 데이터 수신 및 UI 상태는 기기/통신 환경에 의존.
- CI: SwingSignal/SwingRisk 순수 단위테스트, Android lintDebug/assembleDebug, 기존 영속 서명 fingerprint 확인, 업로드 APK 재다운로드 및 바이너리 일치 확인.

# 보호 청산 안정화
- 누락된 누적 손익 필드 초기화 및 기존 거래 기록 기반 복원; 손절 제한과 거래 원장 동시 저장.
- Binance USD-M ticker V2 최신 거래 시각 검증(30초), 보유 시세를 별도 3초 지연 주기에서 감시. EMA 시장 분석 지연과 분리. 네트워크/OS에 따라 실제 주기는 늘어날 수 있으며 체결가 보장은 없음.
- 수동청산 전용 작업자, 수동진입 전 보유 시세 새로 확인 및 안전 제한 유지. 기존 앱 ID/서명/원장 유지.
- ETH 1428.31 숏 포지션의 6% ROE 경계, 첫 청산 누적 손익 누락, 수동 청산 및 지연 시세 회귀검사.

## #131 upgrade
- Baseline commit 3d0b83b855fc0aa48f93ea9b25df17732a0be33d. L2Signal.java is byte-identical and CI checks its blob hash. Package com.swingblue.paper, versionCode 13, persistent certificate fingerprint unchanged.
- Six bounded concurrent symbol reads with a common confirmed minute and 25s maximum collection window (or before minute rollover). Same-minute available candidates retain descending strategy ADX. If data is incomplete it is not treated as a known missed signal. Stale or late data cannot be filled retroactively. OI display sampling is outside the hot path when disabled.
- AUTO is the backward-compatible default; MANUAL selected explicitly. Both preserve existing positions and protection. Manual entry still obeys risk and enabled OI.
- Reset backs up state and preserves user configuration; explicit reset stops the engine. Normal update does not invoke reset.
- New conditions/diagnostics and 4h ratio chart. Detailed signal logs are bounded to 300 recognized signals; cumulative fill/block counts and delay totals remain. Old counters are preserved; #131 specific counters start from zero. Outage means incomplete six-symbol analysis (including initial warmup); AUTO available time is sampled only with complete fresh analysis and the global entry gate open, not actual signal opportunities.
- Test coverage: original strategy tests plus Upgrade131Test (cache gaps/age, exact minute, settings retention, default and explicit mode, ratio and channels). The installed-device and satellite-network performance checks require a real Android test; source/CI checks are not a substitute.


## V0.9 UI/alerts upgrade (versionCode 14)
Based on #131 8ca71be; SP reference #125 92ed506. L2Signal and all risk, network, reset and persistence rules remain original. Market UI uses confirmed diagnostic snapshots and exact OI decision value; no additional strategy filter.
SB icons and seven original short PCM WAV notification motifs; thirteen stable independent Android channels. Old channels are not deleted or reset. Existing channel sound is OS-controlled; new channels receive SB sounds. The original service-only channel may still appear in system settings. Service notification remains silent at LOW importance (OS can show status icon).
Independent watchdog checks every 2 seconds; initial grace 120s, full API scan freshness 90s, committed strategy cycle 120s, position risk scan 90s (including empty positions). Errors trigger at detection, not at absence of trades. OS inexact alarm fallback: at most five-minute planned check or next hour (actual timing can be delayed by Android); repeat once per hour during outage. Full post-fault scan and fresh risk confirmation required for recovery. Force-stop/power-off/system permissions may prevent notifications. Network is REST-based, not a WebSocket feed. 
Trade event outbox is stored in the same preferences commit as the ledger, then claimed before posting (at-most-once dispatch; crash between claim and notification can lose an alert). No retrospective notification for historical fills; stale queued events discarded after 10 minutes. TEST notifications never modify account state.
