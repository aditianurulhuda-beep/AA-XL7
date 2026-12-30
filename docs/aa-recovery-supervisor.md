# Android Auto recovery supervisor (design + proposal)

Status: proposal patch, not yet merged. Target: the recurring
"stuck at Starting Android Auto" incident of 2026-12-30 05:13–05:20.

## 1. Symptom and evidence

The phone reaches "Starting Android Auto" and the head unit never shows the AA
screen. The car link itself is fine: the mirror/touch path is not involved, and
the loopback AA endpoint `127.0.0.1:5277` (the Android Auto app's developer
head-unit server) is the thing that is stuck.

From `caraalink-20261230-050217.log` (05:02–05:20), PID 2819 constant, no
process death, no force close, no FATAL/ANR:

- 05:13:11.515 the car link reset (`Connection reset` on tcp:10922, a car
  power-cycle-looking drop). The app invalidated the AA session and tore the
  probe down. The AA app's server on 5277 was not restarted by that path.
- 05:13:41–05:19:10 nine manual `ACTION_DISCONNECT` / `START_LAN` cycles. Each
  rebuilt the car link, but the loopback server stayed unusable.
- 05:19:03.883 a TCP connect succeeded; 05:19:18.784 the read died with
  `SocketException: Connection reset`. Attempts 2–7 then got `ECONNREFUSED`
  every ~150 ms from 05:19:20 to 05:19:30. The old probe loop treated any
  post-establish failure as `RESET_AND_CONTINUE` with no backoff, which produced
  the refusal storm.
- 05:19:30.834 the probe gave up (25 s first-session budget).
- 05:20:08.799 a user tapped "start connect"; a full new wireless session was
  built (new `CarSession`, new LAN discovery, new car connect at 05:20:10.707,
  TLS/SVC at 05:20:13.886, mirror 26 fps at 05:20:27.955).

Recurrence check from older logs:

- 12-23 16:15:23 reset → 16:17:09 handshake success (in-place recovery worked).
- 12-28 20:02:17 reset → 20:03:35 success, with ~40 `ECONNREFUSED`/150 ms in
  between (the same storm, recovered by luck).
- 12-30 05:13:11 reset → only a full app-level rebuild at 05:20:08 recovered.

Conclusion: the 5277 server can accept a TCP connection and then stop
answering (or refuse new connections) after an unclean session end. In-place
probe retries and manual car-link reconnects cannot clear that state; a fresh
AA session plus a fresh car link can. The supervisor must (a) stop the
refusal storm immediately, (b) rebuild the AA session before escalating, and
(c) rebuild the whole car link only when that is not enough.

## 2. Goals / non-goals

Goals:

1. Classify probe failures so a wedged 5277 is not retried in a tight loop.
2. Back off after a session was established, with a cap and an escalation.
3. Add a small, pure, unit-tested decision layer (state machine) that chooses:
   retry with delay → rebuild AA session → rebuild the whole car link → notify
   the user.
4. Make the escalation thresholds tunable per link (cable vs wireless) and log
   every decision with enough context to tune from field data.
5. Never auto-recover after an explicit user stop.

Non-goals (this patch):

- Restarting the Android Auto app process. The app does not have the
  privileges/sensors to do that safely; the final state is a clear
  "not responding, restart Android Auto / head unit" prompt.
- Changing the AA protocol, TLS stack, or the car link protocol.
- Persisting recovery history across process death (counters are per
  `CarSession`/controller; the log and metrics are the durable record).

## 3. Design

### 3.1 Recovery levels

| Level | Action | Trigger | Effect |
|---|---|---|---|
| 0 | probe retry | any failure | one probe attempt with a delay |
| 1 | AA session rebuild | wedge/“no recovery” within budget | stop probe + await teardown, invalidate stale AA, reopen AA on the same car link |
| 2 | full car-link rebuild | AA rebuild budget exhausted in a window | new wireless session (LAN discovery/hello/new `CarSession`) or new cable session (new `CarSession`) |
| 3 | notify / stop | full-rebuild budget exhausted | stop auto retries, show “not responding”, ask the user to restart AA/head unit |

Level 1 is cheap (~2 s to car connect is not needed; the AA reopen is a few
seconds) and fixes the common “our socket was stale” case. Level 2 is the
05:20:08 action and fixes the “AA app server is wedged” case. Level 3 is the
last resort because it costs the driver a manual step.

### 3.2 State machine (pure)

`AaRecoveryPolicy` (package `dev.caraalink.aa`, no Android imports) owns:

- failure windows: pre-establish failures, post-establish failures, wedge
  failures, give-ups, AA rebuilds, full rebuilds;
- `everEstablished` (a session was up at least once since the policy was
  created);
- a 60 s “healthy” timer fed by the watchdog’s AA FPS;
- cooldown timers after the last AA/full rebuild.

Input events (all carry an explicit `nowMs` in tests; production uses
`System.currentTimeMillis()`):

- `AttemptOutcome(attempt, success, postEstablish, failure, stage, elapsedMs)`
  from one `AaSessionProbe` attempt;
- `Healthy(fps)` from the watchdog (video actually flowing);
- `UserStop` from `CarSession.stop()`.

Output actions: `Continue`, `Retry(delayMs, reason)`,
`RebuildAa(reason)`, `FullRebuild(reason)`, `NotifyUser(reason)`, `Stop(reason)`.

Rules (starting defaults, to be tuned):

- Wedge = `ECONNREFUSED`, read/connect-after-TCP timeout, or an unexpected
  first reply. A connect timeout before TCP and EOF/reset are transient.
- ≥3 wedge failures in 30 s → level 1.
- After ever established: ≥3 failures in 3 min → level 1.
- Before ever established: max 8 failures or 45 s (cable) / 90 s (wireless)
  since the first failure → level 1.
- Post-establish retry backoff: 5, 10, 20, 40, 60 s (cap 60 s); pre-establish:
  2 s, then the same schedule.
- After a level-1 rebuild: min 30 s cooldown before another rebuild.
- ≤1 AA rebuild per 5 min; the next escalation is a full rebuild.
- ≤3 full rebuilds per 20 min; then notify/stop.
- Healthy for 60 s (AA FPS ≥ 15) clears failure/rebuild counters (but the
  rebuild cooldown is cleared too, so a genuinely good link can recover).

Rationale for the numbers: the incident had 6 refusals in ~10 s, so 3/30 s
fires quickly without reacting to one transient refusal. The 25 s first-session
give-up is replaced by a longer grace so a slowly starting AA server is not
declared dead; the watchdog still keeps the UI honest at 60 s. The 5/10/20/40/
60 s backoff is short enough to recover from a 30 s server blip and long
enough to avoid the observed 150 ms refusal storm. The 30 s cooldown prevents
a rebuild loop while the server is still down. The 1/5 min and 3/20 min budgets
bound the damage while still allowing a full rebuild within the ~60 s it took
the user to recover manually.

Cable vs wireless: cable grace 45 s (the cable link is local and the AA server
is the only variable); wireless grace 90 s (LAN discovery/hello can itself take
time). The full rebuild is the same operation for both: new `CarSession`/wireless
attempt. The policy exposes the grace value so tests and future tuning can
override it.

### 3.3 Failure classification

`classifyProbeFailure(Throwable, stage)` (pure):

| Exception / stage | Classification | Treated as |
|---|---|---|
| `ConnectException` (ECONNREFUSED) | `WEDGE_REFUSED` | wedge |
| `SocketTimeoutException` on CONNECT | `TRANSIENT_TIMEOUT` | transient (server starting) |
| `SocketTimeoutException` after TCP / TLS | `WEDGE_TIMEOUT` | wedge |
| `SSLException` with timeout in message | `WEDGE_TIMEOUT` | wedge |
| `SSLException` otherwise | `WEDGE_PROTOCOL` | wedge (wrong server/protocol) |
| `EOFException` / `SocketException` without reset | `TRANSIENT_EOF` | transient |
| `SocketException` with “Connection reset” | `TRANSIENT_RESET` | transient (but counts toward post-establish backoff) |
| anything else | `UNKNOWN` | transient, logged |

The key fix is that the old `RESET_AND_CONTINUE` (immediate, no delay) is gone:
post-establish failures now go through the backoff, and repeated wedge classes
escalate.

### 3.4 Wiring

`AaSessionProbe`:

- accepts a shared `AaRecoveryPolicy` (owned by `AaSessionController`, so it
  survives probe restarts);
- reports each attempt as `AttemptOutcome` (connected / VERSION_RESPONSE /
  TLS / failure / stage / elapsed) instead of a Boolean;
- uses the policy for every retry decision: `Retry` sleeps the policy delay,
  terminal actions invoke `onRecoveryAction` and stop;
- removes the old immediate `RESET_AND_CONTINUE` and the 25 s blind give-up;
  the policy owns the grace/budget;
- logs each attempt with stage/failure/elapsed and each action with the reason.

`AaSessionController`:

- owns one `AaRecoveryPolicy` per car session;
- passes it to each new `AaSessionProbe`;
- on `RebuildAa`: stops/awaits the probe, calls the existing
  `resetAfterHeadUnitRestart()`, and reopens AA (level 1);
- on `FullRebuild`: stops the probe and asks the service to rebuild the car
  link (level 2);
- on `NotifyUser`/`Stop`: stops the probe, shows “not responding”, and starts
  the existing server poll so the driver can tap (level 3);
- marks the policy stopped on explicit `CarSession.stop()` (user stop), so a
  user-initiated stop never auto-rebuilds;
- the watchdog keeps its stall/lost-server logic and feeds `Healthy(fps)` to
  the policy every tick.

`CarSession`:

- passes the full-rebuild callback to `AaSessionController`;
- calls `markUserStop()` on `stop()`.

Service:

- wireless full rebuild: close the wireless link (disconnect) and start a new
  wireless session with the same target/LAN mode (new `CarSession`, new
  discovery), which is exactly what the 05:20:08 manual tap did;
- cable full rebuild: stop the current cable session and start a new one with
  the same accessory (new `CarSession`), through the existing
  `UsbAccessoryStarter.beginSession` path, with the reconnect scheduler reset.

### 3.5 Metrics / logging

- `PerfStats` counters: `aaRecoveryActions`, `aaRebuilds`, `aaFullRebuilds`,
  `aaProbeBackoffRetries`, `aaWedgeDetections`; included in the existing HUD
  summary when non-zero.
- Log lines (tag `[aa-session]` / `[car-session]` / `[wireless]` /
  `[usb]`): attempt stage+failure+elapsed; policy action+reason+counts;
  rebuild/full rebuild with cooldown; user stop; notify.
- The diagnostic bundle already includes logs and `PerfStats` via the debug
  overlay; no new storage. If a counter is needed in the exported metrics,
  add it to `ConnectionMetrics`/bundle later — not in this patch.

### 3.6 Failure modes / safety

- False wedge from a slow server: the 3/30 s wedge rule plus 45/90 s grace
  and the 30 s cooldown mean a single slow start does not rebuild; the log
  shows the classification so field data can retune.
- Rebuild loop: budgets + cooldown + healthy reset cap it; after the budget the
  app stops and asks the user instead of looping.
- User stop: `CarSession.stop()` marks the policy stopped; watchdog-initiated
  restarts do not.
- Wireless handover: the policy lives in the `CarSession`’s AA controller; a
  LAN handover that keeps the AA session does not rebuild it (the controller
  is not recreated for a handover that reuses the session). A full car-link
  rebuild creates a new controller/policy.
- Teardown: level 1 awaits the old probe’s teardown (5 s) before opening a new
  one, avoiding the known “port refused / Already connected” race. Level 2
  stops the probe before rebuilding the car link.
- Threading: policy actions are delivered on the probe worker and applied on
  the main handler; a rebuild is guarded against concurrent `openAndroidAuto`
  calls.

### 3.7 Tests

Pure JVM (no device/emulator):

- classification table (refused/timeout/EOF/reset/SSL/unknown);
- wedge threshold and window;
- post-establish backoff sequence and cap;
- pre-establish grace and attempt budget;
- cooldown after a rebuild;
- AA rebuild budget → full rebuild;
- full rebuild budget → notify/stop;
- healthy 60 s resets counters;
- success resets failure counters;
- user stop stops recovery;
- the incident replay: 6 refusals in 10 s after an established session →
  AA rebuild, then cooldown/full rebuild sequence.

The old `AaSessionProbeRetryTest` (immediate reset after establishment) is
replaced by policy tests because that behavior is intentionally removed.

### 3.8 Rollout / tuning

- Ship with the thresholds above and log-only first if a soak test is
  desired: the policy can be put in “log” mode for one release, then enabled.
- Tune from: count of `WEDGE_REFUSED`/`WEDGE_TIMEOUT`, time-to-rebuild,
  rebuilds per 20 min, manual recovery rate, and false-positive rebuilds
  (sessions that recovered without a rebuild).
- Watch for: rebuilds during normal head-unit updates (the app should treat a
  deliberate server restart as invalidating the AA session and reset the
  policy), and cable sessions where a full rebuild is not desired (the
  thresholds are conservative; the driver can still tap manually).

## 4. Files in this patch

- `docs/aa-recovery-supervisor.md` (this doc)
- `app/src/main/kotlin/dev/caraalink/aa/AaRecoveryPolicy.kt` (new, pure)
- `app/src/main/kotlin/dev/caraalink/aa/AaSessionProbe.kt` (outcomes, policy
  wiring, classification, backoff)
- `app/src/main/kotlin/dev/caraalink/link/AaSessionController.kt` (policy
  ownership, level 1/2/3 actions, healthy feed, user stop)
- `app/src/main/kotlin/dev/caraalink/link/CarSession.kt` (callback + user stop)
- `app/src/main/kotlin/dev/caraalink/service/UsbLinkForegroundService.kt`
  (dispatch full rebuild to the right link)
- `app/src/main/kotlin/dev/caraalink/service/WirelessSessionController.kt`
  (level 2 wireless rebuild)
- `app/src/main/kotlin/dev/caraalink/service/UsbAccessoryStarter.kt`
  (level 2 cable rebuild)
- `app/src/main/kotlin/dev/caraalink/diagnostics/PerfStats.kt` (counters/HUD)
- tests: `AaRecoveryPolicyTest.kt`, classification coverage, replacing the old
  immediate-reset retry test.

## 5. Open questions for the owner

1. Is a full cable rebuild acceptable without a driver tap, or should cable
   level 2 also require a tap (wireless can self-rebuild)? The patch assumes
   yes for both, budgeted to 3/20 min.
2. Should the final notification offer a one-tap “restart connection” action,
   or reuse the existing status-ring tap? The patch reuses the existing
   “not responding” notification.
3. Do we want a log-only soak release before enabling level 2/3 automatically?