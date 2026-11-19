# 6.5 Fault Tolerance and Health Components (C3, C4, C5)

This part of Section 6 describes the components that make UC-01 fault tolerant and implement UC-03 and UC-03.1: the backend servers and their observed health (C3, packages `server` and `server.state`), health monitoring (C4, package `health`) and the circuit breaker with the fault-tolerance manager (C5, package `resilience`). UC-05 is the supporting use case: its commands change the actual condition of a server, and this part shows how that change is observed. Sections 6.1–6.4 (#133) cover C1, C2 and C7.

Authorship: Alime Feyza Şahin (`afeyza`), PA3 section #132. Package prefix below is `com.bil482.loadbalancer`. The baseline is `main` after #116–#127. Class and method names are taken from the code; the PA2 section in `docs/sdd-sections/` is unchanged.

## 6.5.1 C3 Backend Cluster: actual condition

Table 6.5.1 — C3 Backend Cluster (attributes of the design review checklist, SAO §7).

| Attribute | Description |
|---|---|
| Identification | Package `server`: `Backend`, `BackendServer`, `ServerConfig`, `ServerRegistry`, `OperatingCondition` |
| Type | Domain model |
| Purpose | SRS CO-5, CO-7, §5.5.1, §5.6; UC-01 step 5, 5a, 5b; UC-05 step 3 |
| Function | Serves one request at a time with a FIFO queue of at most 100 waiting requests (`QUEUE_LIMIT`). The service time is `cost / capacity * slowdownFactor`, fixed when the request is admitted. A full queue answers `REJECTED_QUEUE_FULL` at once; a crashed server answers `FAILED` at once. |
| Dependencies | Uses `core` (Request, Response, SimulationScheduler port) and `server.state`. Used by C2 through `Backend`, by C4 (probes and state changes) and by C1 commands (crash, restart, slowdown). |
| Processing | `crash()` fails the request in service and every waiting request, then refuses new ones; `restart()` makes the server operational with slowdown 1.0; `setSlowdownFactor(f)` changes the speed of later admissions. None of them changes observed health. |
| Data | `ServerConfig` (id, capacity, weight), `OperatingCondition`, slowdown factor, queue, current `ServerState` |

The server keeps two separate kinds of state (SRS §5.6). The actual condition, `OperatingCondition` (OPERATIONAL, CRASHED, DEGRADED), is what fault injection changes. The observed health, a `ServerState`, changes only when a monitor applies the result of a probe or heartbeat. A crash at t = 30 s is therefore invisible to routing until the monitor detects it; this gap is what UC-03 measures as detection time and what the circuit breaker covers.

`BackendServer` is the RealSubject of the Proxy pattern (the `Backend` interface is the Subject) and the Context of the server State pattern: `status()`, `acceptsTraffic()` and `admissionFactor()` are delegated to the current state at the current simulation time. `changeState(next)` stores the new state and returns the previous status, which the monitor needs for its HealthEvent. `probe()` returns `false` only for a crashed server.

## 6.5.2 Observed health: package `server.state`

`ServerState` is a sealed interface with four immutable records, one per `HealthStatus`. Every event method returns the next state instead of changing the server, so all transitions of SRS Figure 5.2 are inside these four classes, and neither the server nor the monitors contain a condition on the health status. Figure 6.5.1 shows the classes.

![Server and observed-health classes](class-server-state.png)

Figure 6.5.1 — C3 classes. `BackendServer` (Context) holds one `ServerState`; the monitors call `changeState` with the state returned by the event methods.

Table 6.5.2 — Observed-health states and their transitions (SRS Figure 5.2, UC-03, UC-03.1).

| State | `admissionFactor` | `onProbeSuccess` | `onProbeFailure` | `onDegradationSignal(s)` |
|---|---|---|---|---|
| `HealthyState` | 1.0 | stays | → DOWN | s > 1 → DEGRADED |
| `DegradedState` | 0.5 (UC-03 2a) | → HEALTHY | → DOWN | s = 1 → HEALTHY |
| `DownState` | 0 (out of admission) | → RECOVERING(t) | stays | stays |
| `RecoveringState(startedAt)` | 0.1 + 0.9 · min(1, (t − startedAt) / 10) | → HEALTHY once t − startedAt ≥ 10 s, else stays | → DOWN (UC-03.1 R3a) | stays |

A monitor calls `onProbeSuccess` and then `onDegradationSignal` on the result, so an answered probe of a slow server gives HEALTHY → DEGRADED. RECOVERING ignores the slowdown; when its window ends the same probe gives RECOVERING → HEALTHY followed by HEALTHY → DEGRADED. Figure 5.2 has no RECOVERING → DEGRADED edge, and none is produced (AT-10). `acceptsTraffic(t)` is `admissionFactor(t) > 0`; the load balancer keeps a candidate with factor f < 1 with probability f (§6.2, C2).

## 6.5.3 C4 Health Monitoring

Table 6.5.3 — C4 Health Monitoring.

| Attribute | Description |
|---|---|
| Identification | Package `health`: `EventBus`, `EventListener`, `SystemEvent`, `HealthEvent`, `RequestCompletedEvent`, `StrategyChangedEvent`, `HealthMonitor`, `PollingHealthMonitor`, `HeartbeatHealthMonitor` |
| Type | Infrastructure (publish/subscribe) and monitoring service |
| Purpose | SRS PF-3; UC-03 steps 1–5, 2a–2c; UC-03.1 R1, R3a, R4; ADR-05, ADR-06 |
| Function | Checks every backend once per interval, turns the result into the next `ServerState`, and publishes one `HealthEvent` per changed Figure 5.2 step. Counts monitoring messages for the CSV (§5.5.4). |
| Dependencies | Uses `core` (SimulationScheduler) and `server`/`server.state`. Subscribers: LoadBalancer (pool), FaultToleranceManager, MetricsCollector/HealthMetrics. The monitors know only the bus, not the subscribers. |
| Processing | A round is scheduled every interval from `start()`; `stop()` sets a flag that is checked before every backend and before the next round is scheduled. |
| Data | Interval, timeout (heartbeat), last heartbeat time per backend, message counter |

The `EventBus` delivers an event synchronously, in subscription order, to the subscribers of its exact type, before `publish` returns (SRS PF-6). Its Subject role, the `EventListener` Observer role and the events are the PA2 design (§6.2 C4); PA3 adds `HealthEvent(backend, from, to, time)`, which rejects `from == to`. Figure 6.5.2 shows the classes.

![Health monitoring classes](class-health.png)

Figure 6.5.2 — C4 classes. Both monitors implement `HealthMonitor` and publish `HealthEvent` through the bus; they drive the server State pattern as its client.

Table 6.5.4 — The two monitors (SRS §5.5.1, §5.5.3; ADR-06). They differ only in detection rule, detection time and message count.

| | `PollingHealthMonitor` | `HeartbeatHealthMonitor` |
|---|---|---|
| Default interval | 0.5 s (`PROBE_INTERVAL`) | 0.5 s (`HEARTBEAT_INTERVAL`) |
| Check per backend and round | Probe: `probe()` answered → success; refused → failure | A running server sends a heartbeat; a crashed one sends none |
| Failure rule | One refused probe → DOWN | No heartbeat by `lastHeartbeat + timeout` (1.5 s) → DOWN, compared as a deadline |
| Messages | 2 per probe (probe and reply or refusal) | 1 per heartbeat |
| Success path | `onProbeSuccess`, then `onDegradationSignal(slowdownFactor)` | same, the heartbeat carries the slowdown factor |
| Expected detection after a crash | at most one interval | between timeout − interval and timeout |

Both monitors use the same apply rule. If the last step has the status the server started with, the state is stored without an event (for example a RECOVERING state that is still inside its window). Otherwise every step whose status differs from the previous one is applied with `changeState` and published, so a round publishes zero, one or two events. The probe timeout of SRS §5.5.1 (0.2 s) is not simulated: a backend answers or refuses at once.

## 6.5.4 C5 Resilience

Table 6.5.5 — C5 Resilience.

| Attribute | Description |
|---|---|
| Identification | Package `resilience`: `CircuitBreakerProxy`, `CircuitState`, `ClosedState`, `OpenState`, `HalfOpenState`, `CircuitStatus`, `CircuitBreakerConfig`, `FaultToleranceManager` |
| Type | Protection proxy and event-driven coordinator |
| Purpose | SRS PF-4; UC-01 4a, 5a, 5b, step 6; UC-03 step 6; UC-03.1 R2; ADR-04 |
| Function | Wraps every backend at start-up. Rejects requests while the circuit is OPEN, counts outcomes in CLOSED, lets one trial through in HALF_OPEN. The manager logs every failover and closes the circuit of a backend that starts recovering. |
| Dependencies | Uses `server` (Backend), `core`, `health` (HealthEvent). Used by C2 only through `Backend` (Architecture C5) and by C1, which wires and subscribes the manager. |
| Processing | Cool-down is evaluated lazily from the clock; an outcome is counted only by the state that admitted the request. |
| Data | `CircuitBreakerConfig` (failureThreshold 5, coolDown 2.0 s), current `CircuitState`, consecutive failures, trial flag, failover list |

`CircuitBreakerProxy` implements `Backend`, so the load balancer and the strategies do not know whether a backend is wrapped. `id`, `weight`, `capacity`, `activeConnections`, `status` and `admissionFactor` are forwarded to the target. `acceptsTraffic()` is `target.acceptsTraffic() && state.admitsTraffic()`, which is how an OPEN circuit leaves the candidate list. `handle` asks the current state `allowsRequest(now)`; on no it completes the request at once with `REJECTED_CIRCUIT_OPEN` and `servedBy = null`, because the backend never saw it. Figure 6.5.3 shows the classes.

![Resilience classes](class-resilience.png)

Figure 6.5.3 — C5 classes. The proxy is both the Proxy (Subject `Backend`, RealSubject `BackendServer`) and the Context of the circuit State pattern. The manager is an Observer of `HealthEvent`.

Table 6.5.6 — Circuit states and transitions (SRS Figure 5.3). Outcome mapping: SUCCESS → `onSuccess`, FAILED → `onFailure`, every other outcome (full queue, and the load balancer's timeout, which the proxy never sees) → `onNeutral`.

| State | `allowsRequest` | `admitsTraffic` | `onSuccess` | `onFailure` | `onNeutral` | `refresh(now)` |
|---|---|---|---|---|---|---|
| `ClosedState` | true | true | count := 0 | count + 1; 5th → OPEN | stays | stays |
| `OpenState(openedAt)` | false | false | ignored | ignored | stays | → HALF_OPEN at openedAt + 2 s |
| `HalfOpenState` | true once (uses the permit) | while no trial is in flight | → CLOSED | → OPEN (new cool-down) | new permit | stays |

`FaultToleranceManager` implements `EventListener<HealthEvent>`. Every event to DOWN, from any state, is a failover and is stored (UC-03 step 6, UC-03.1 R3a). On DOWN → RECOVERING it calls `reset()` on the backend's proxy, so slow-start traffic is not rejected by a circuit that opened while the backend was failing (UC-03.1 R2). With the breaker switched off there is no proxy and nothing to reset. The composition root subscribes the manager; its constructor has no side effects.

## 6.5.5 Interfaces

Table 6.5.7 — Operations of C3, C4 and C5 used by other components.

| Operation | Pre | Post |
|---|---|---|
| `Backend.handle(request, callback)` | request has arrived (`arrivalTime ≤ now`) | callback called exactly once, later or at once (FAILED, REJECTED_QUEUE_FULL, REJECTED_CIRCUIT_OPEN) |
| `Backend.acceptsTraffic()`, `admissionFactor()` | — | observed state at `now`, and for a proxy also the circuit |
| `BackendServer.crash()`, `restart()`, `setSlowdownFactor(f ≥ 1)` | — | actual condition changed; observed health unchanged |
| `BackendServer.probe()` | — | `false` only when crashed |
| `BackendServer.changeState(next)` | next is valid at `now` | returns the previous status |
| `ServerState.onProbeSuccess/onProbeFailure/onDegradationSignal(…, t)` | t finite, ≥ 0, and for RECOVERING ≥ startedAt | returns the next state; the receiver is unchanged |
| `HealthMonitor.start()` | not started before | first round at now + interval |
| `HealthMonitor.stop()` | — | no event and no new round after the current check |
| `HealthMonitor.messagesExchanged()` | — | messages so far (2 per probe, 1 per heartbeat) |
| `EventBus.subscribe/unsubscribe/publish` | exact event class | synchronous, ordered delivery; duplicate subscription has no effect |
| `CircuitBreakerProxy.circuitStatus()` | — | CLOSED, OPEN or HALF_OPEN at `now` |
| `CircuitBreakerProxy.reset()` | — | CLOSED with a fresh count; earlier admissions are not counted |
| `FaultToleranceManager.onEvent(event)`, `failovers()` | subscribed to `HealthEvent` | failover stored for every event to DOWN; unmodifiable list in order |

## 6.5.6 Design Decisions

Table 6.5.8 — Decisions recorded in the code and in the issues.

| Decision | Reason | Where |
|---|---|---|
| Event methods of both State patterns return the next state | all transitions in the state classes; the Context only stores the result | #75, #76 |
| Circuit cool-down is checked lazily (`refresh`) | routing skips OPEN backends, so no request would arrive to trigger the transition | CircuitState |
| Outcomes count only for the state that admitted the request | a late success must not close the circuit without a trial; a late failure must not reopen a reset circuit | CircuitBreakerProxy |
| Timeouts are neutral for the breaker | the 2 s timeout is measured by the load balancer (#85), the proxy never sees it | CircuitBreakerProxy |
| Monitors probe the real servers, not the proxies | observed health belongs to the server; the circuit is a separate concern | PollingHealthMonitor |
| One event per changed step, two at the end of a slow recovery | Figure 5.2 has no R → Dg; every published event is a Figure 5.2 edge | #80, #81, #117 |
| `stop()` is a flag checked before every backend | the scheduler cannot cancel actions; a subscriber may stop the monitor during a round | #112, #117 |
| Heartbeat timeout compared as a deadline | the difference of two rounded times can fall just below the timeout | #117 |
| Heartbeat timeout is a constructor parameter, 3 × interval in the sweep | a fixed 1.5 s timeout would make every interval detect after 1.5 s | #81, #124 |
| The monitor starts at a seeded phase in [0, interval) | with t = 0 every probe coincides with the failure at t = 30 s | #128 |

Known limitation. `RecoveringState.onProbeSuccess` compares the elapsed time `t − startedAt ≥ 10` directly. With a non-zero monitor phase the round times are sums of rounded values, the difference can be just below 10, and recovery then ends one round later (up to 10.83 s instead of at most 10.5 s in SERVER_FAILURE). The same deadline comparison as in the heartbeat monitor fixes it; it is reported on #128.
