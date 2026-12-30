# XL7 Assistant — Optimization Status

*Last updated: 2026-12-30. Replaces `docs/OPTIMIZATION_ANALYSIS.md`. Snapshot:
`main` @ `7538d0b` (PR #268 merged), CI green, latest release/changelog 2.4.6.*

> This file is a status and decision log, not a backlog. "Rejected" items were
> deliberately declined by the owner on 2026-12-16 unless noted otherwise. Do
> not re-propose them without new evidence.

## Current state

- **Build/tooling:** Gradle 8.10.2, AGP 8.7.3, Kotlin 2.0.21, Compose BOM
  2024.09.03. Configuration cache, parallel execution, and the local build
  cache are enabled. CI runs parallel jobs (Assemble Debug, Unit Tests, Lint,
  Detekt, Offline Resolution) behind a `build` gate, and caches the Robolectric
  `android-all` artifact.
- **Tests:** 120 test files total — 83 pure-JVM files in `app/src/test`
  plus 37 Robolectric/Compose UI files in `app/src/testDebug` (580 `@Test`
  methods total); there is no `androidTest` source set. Hardware-only paths
  remain manual: AA audio/video, head-unit rendering, Wi-Fi P2P/mDNS, USB
  accessory transport, and ADB/USB diagnostics.
- **Release:** latest is 2.4.6 (2026-12-30). PR #268
  (`Adjust speedometer cruise control threshold and icon visibility`) was merged on
  2026-12-30 and is included in changelog 2.4.6.

## Implemented

| Area | Status | Notes |
|---|---|---|
| Video pipeline | Done | Callback-based `AaVideoDecoder` input (#27); 500 ms repeated static frame (#28). Dynamic I-frame interval stays fixed (see rejected). |
| Wireless discovery | Done | Rescan backoff 8 → 16 → 32 s (#28). LAN address moves are handled by `CarAddressCache` + `NetworkWatcher` (#33), with no continuous background mDNS listener. |
| Maintainability | Done | `HomeScreen.kt` split into seven files (423 lines). Later refactors covered QDLink handlers, thread helpers, and long methods through #254. |
| Build/CI | Done | Configuration cache, parallel builds, and local build cache (#32); parallel CI jobs and the `build` gate (#26/#29); offline-resolution and Robolectric-cache jobs. |
| State | Done | `ConnectionStateHolder` migrated to `MutableStateFlow` (#41). |
| Foreground service | Done | Microphone type is declared only while an AA session is up; location only for wireless scanning (SDK ≤ S_V2 + runtime permission). Standby, wireless search, and USB diagnostics do not request the microphone. |
| Home polling | Done | Server poll backs off 2 → 10 s after 30 s; connectivity is event-driven via `NetworkCallback` plus AP/Bluetooth broadcasts. |
| AA session recovery | Done | Automatic recovery supervisor for wedged 5277 sessions detects stalled handshakes and restarts the session without manual intervention (#266). |
| Setup / battery | Done | Optional battery-optimization step in the setup flow, with status refreshed on resume (#267). |
| Release tooling | Done | Seamless changelog handling in `release.sh`: auto-create entries and validate agent-written JSON (#264, #265). |
| Diagnostics | Done | `DiagnosticLogger` keeps the last 500 lines in a ring buffer. This is consumed by `DeveloperToolsScreen` in debug builds; the old "no UI consumer yet" note is stale. |
| QDLink | Quarantined | QDLink cable is out of focus. #254 extracted `buildBinHeader` from `binFrame`; continue only for a concrete QDLink bug. |

## Deliberately not doing

| Item | Decision | Reason |
|---|---|---|
| Reduce `LanLink` subnet probe pool 8 → 4 | Rejected | 254 / 4 × 400 ms ≈ 25.4 s worst case, past the 20 s latch; tail-of-subnet hosts would go unprobed on the mDNS fallback, for negligible battery savings. |
| Pause `WirelessLink` scanning while backgrounded | Rejected | Breaks the core flow (tap Connect → lock phone → car connects via the foreground service). Rescan already backs off. |
| Share one `NsdManager` between LAN and Wi-Fi Direct | Rejected | `lanMode` is exclusive per attempt, so the two discoveries never overlap. |
| Dynamic `KEY_I_FRAME_INTERVAL` | Rejected | Fixed 3 s plus the 500 ms static-frame repeat is sufficient; OEM `setParameters` support varies. Do not re-add `KEY_PRIORITY`/`KEY_OPERATING_RATE`: 1.2.0 encoders produced no frames and the car hung. |
| Callback chain → coroutines `Channel`/`Flow` | Rejected | Session critical path; refactor risk with hardware-only validation and no user benefit. |
| Protobuf `Wire`/Protobuf Lite migration | Deferred | Small 108-line parser; discovery build is a once-per-session cold path; wire-compatibility risk. Revisit only if wire bugs recur. |
| Screenshot tests (Paparazzi/PixelPerfect) | Not planned | Low value for a utility app with smoke coverage. |
| Chaos testing (network drop, car power cycle) | Not planned | Device/manual territory; unit reconnect/watchdog tests cover the logic. |
| Remote HTTP build-cache server | Deferred | Wiring exists (`BUILD_CACHE_URL`), but no server is provisioned. Only do it if CI time becomes a proven pain. |
| Unused `internal`/`public` detection | Not planned | `detektMain` private-member rules plus lint unused-resource checks are sufficient at this size. |
| Audio over the CarbitLink wire | Blocked — do not retry | The CarbitLink mirror wire carries no audio; AA audio uses Bluetooth A2DP when preferred. |
| KMP shared logic, Rust TLS/protobuf, OTA delta patches, headless pcap CI | Out of scope | Recorded options considered on 2026-12-16. Pcap replay is the one retained test investment below. |

## Retained / worth doing (not scheduled)

- **pcap replay/handshake test for the AA session:** highest-value gap; catches
  protocol regressions without a head unit. Needs recorded pcaps and a harness;
  not started.
- **`WirelessLink` tests with fake `NsdManager`/`WifiP2pManager`:** the wireless
  paths are otherwise hardware-only; valuable for discovery, hello, and
  reconnect logic.
- **Metrics:** p99 frame time, touch latency, reconnect success rate, and
  battery/hour. `PerfStats`/`ConnectionMetrics` already cover fps/kbps/drops/
  reconnects/decoder misses and attempts/retries/streaming; instrument only
  when real reports show a problem.
- **Hardware validation matrix:** real XL7 units across production-date
  variations, cable vs LAN/hotspot, standby/auto-start, and recovery after a
  power cycle or network change. Manual only.

## Security

See [`docs/THREAT_MODEL.md`](THREAT_MODEL.md). Summary: cleartext mirror
channels are accepted on USB/local LAN only; aasdk TLS certificates are not
pinned or rotated because a wrong pin breaks head-unit compatibility; release
signing is guarded; the committed debug keystore is an intentional shared
signature. The security summary previously recorded in the optimization
analysis is superseded by this section and the threat model.
