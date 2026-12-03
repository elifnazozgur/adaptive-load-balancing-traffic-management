# 8. Design Patterns

This section describes the design patterns of the full system as implemented on `main` for UC-01 Route Request with Fault Tolerance, UC-03 Detect Failure and Recover (with UC-03.1) and UC-04 Run Experiment, with UC-05 Inject Fault as the supporting use case of UC-04. It is derived from the Pattern–Use Case Mapping (BIL482-ALB-PUM v1.1, §2, §4.1, §4.3, §4.4, §5 and §8) and extends PA2 SDD §8, which covered UC-02.

Authorship: Elif Naz Özgür (`elifnazozgur`), PA3 section #135. Package prefix below is `com.bil482.loadbalancer`. Class names are taken from the code.

Numbering in SDD v2.0. Table 8.1 and Table 8.5 replace the PA2 tables of the same number and now cover all use cases. PA2 §8.2.1–8.2.3 (Strategy, Factory Method and Command for UC-02, Tables 8.2–8.4, Figures 8.1–8.3) and §8.3 (UC-02 sequence, Figure 8.4) are kept unchanged. The new parts continue the numbering: §8.2.4–8.2.8, Tables 8.6–8.10, Figures 8.5–8.13.

## 8.1 Applied Design Patterns

All six GoF patterns required by the Pattern Mapping (§9) are implemented. UC-01 uses Proxy and Strategy; UC-03 uses Observer, State and Proxy; UC-04 uses Command, Observer and Factory Method, with UC-05 supplying its fault commands. The Circuit Breaker resilience pattern is built from State and Proxy.

Table 8.1 — Applied design patterns and their participants in the full system.

| Pattern | Category | Participants → classes | Use cases (steps) | Package |
|---|---|---|---|---|
| Strategy | Behavioral | Context → `LoadBalancer`; Strategy → `LoadBalancingStrategy`; ConcreteStrategy → the five strategies | UC-01 (3), UC-02 | `balancer`, `balancer.strategy` |
| Factory Method | Creational | Creator → `StrategyType` (abstract `create`); ConcreteCreator → each enum constant; Product → `LoadBalancingStrategy` | UC-02 (2, 3, 2a), UC-04 (3, 2a) | `balancer.strategy` |
| Proxy (reverse proxy) | Structural | Subject → `RequestHandler`; Proxy → `LoadBalancer`; RealSubject → the backends in the pool; Client → `WorkloadGenerator` | UC-01 (1, 4, 7) | `core`, `balancer` |
| Proxy (protection proxy) | Structural | Subject → `Backend`; Proxy → `CircuitBreakerProxy`; RealSubject → `BackendServer`; Client → `LoadBalancer` | UC-01 (4, 4a, 5), UC-03 | `resilience`, `server` |
| State (server health) | Behavioral | Context → `BackendServer`; State → `ServerState`; ConcreteState → `HealthyState`, `DegradedState`, `DownState`, `RecoveringState` | UC-03 (2–4), UC-03.1 | `server`, `server.state` |
| State (circuit breaker) | Behavioral | Context → `CircuitBreakerProxy`; State → `CircuitState`; ConcreteState → `ClosedState`, `OpenState`, `HalfOpenState` | UC-01 (4a, 5b), UC-03.1 R2 | `resilience` |
| Observer | Behavioral | Subject → `EventBus`; Observer → `EventListener<E>`; ConcreteObserver → `LoadBalancer`, `FaultToleranceManager`, `MetricsCollector`, `HealthMetrics`, `AdaptiveStrategy`; events → `HealthEvent`, `RequestCompletedEvent`, `StrategyChangedEvent`; publishers → `PollingHealthMonitor`, `HeartbeatHealthMonitor`, `LoadBalancer` | UC-03 (4–7), UC-04 (5), UC-01 (7) | `health`, `metrics`, `resilience`, `balancer` |
| Command | Behavioral | Command → `Command`; ConcreteCommand → `FailServerCommand`, `RecoverServerCommand`, `DegradeServerCommand`, `SwitchStrategyCommand`; Invoker → `SimulationContext` (scheduled by `ScenarioRunner`); Receiver → `BackendServer`, `LoadBalancer`; Client → `ScenarioRunner` | UC-04 (3), UC-05 (1–5, 1a, 3a), UC-02 | `command`, `experiment` |

The patterns meet in one request path and one fault path. On the request path the `LoadBalancer` (reverse proxy and Strategy context) forwards to a `CircuitBreakerProxy` (protection proxy and circuit State context), which forwards to a `BackendServer`. On the fault path a UC-05 command (Command) changes the `BackendServer`, the monitor drives its `ServerState` (State) and publishes a `HealthEvent` (Observer) to the load balancer, the fault-tolerance manager and the metrics.

## 8.2 Context and Justification

§8.2.1 Strategy, §8.2.2 Factory Method and §8.2.3 Command are the PA2 subsections and are unchanged. Two facts are new for UC-01: the strategies now receive only the filtered candidates (§6.2), so no strategy contains a health or circuit check, and a run creates its strategy with the factory once per run (§8.2.8).

### 8.2.4 Proxy

Table 8.6 — Proxy: context and justification.

| Item | Content |
|---|---|
| Problem / context | A request must reach a backend only through the load balancer (UC-01, AT-01), and a backend that keeps failing before the monitor detects it must stop receiving requests at once (UC-01 4a, fail fast, SRS PF-4). Neither the client, the strategies nor the load balancer should change for this. |
| Intent | Provide a surrogate or placeholder for another object to control access to it [1]. |
| Motivation (why this pattern) | Reverse proxy: `LoadBalancer` implements `RequestHandler`, the same interface the client would use for a server; it chooses the backend and returns the response through the callback. Protection proxy: `CircuitBreakerProxy` implements `Backend`, the interface of `BackendServer`. It answers `REJECTED_CIRCUIT_OPEN` at once while its circuit is OPEN, and otherwise forwards the request and counts its outcome. Its `acceptsTraffic()` also reports the circuit, so an OPEN backend is not even a candidate. |
| Alternatives considered | Pattern Mapping §5.5: protection proxy per backend 19, checks inside LoadBalancer 11, Decorator 16. The proxy is transparent, expresses "may refuse access" and keeps the breaker state per backend. |
| How it improves the implementation | The breaker was added in #76 as 7 new files in `resilience` and 0 changed files elsewhere; the runner wraps each server at start-up. The load balancer and the five strategies still see only `Backend`. Fault commands and monitors use the real server, so the proxy never hides the actual or observed condition. |
| Measurable metric | 0 requests reach a backend while its circuit is OPEN (AT-09); changes in request callers to add the proxy: 0; failed requests before detection with the breaker vs. without (§5.5.3 grid). See §8.4. |
| Consequences / trade-offs | One more object per backend and one indirection per attempt. The circuit and the observed health are two separate states, so `acceptsTraffic()` combines them (§6.5.4). |

![Proxy](pattern-proxy.png)

Figure 8.5 — Proxy class diagram. `LoadBalancer` is a reverse proxy behind `RequestHandler`; each backend in its registry is a `CircuitBreakerProxy`, a protection proxy behind `Backend` with `BackendServer` as the RealSubject.

### 8.2.5 State

Table 8.7 — State: context and justification.

| Item | Content |
|---|---|
| Problem / context | A backend has four observed health states and a circuit has three (SRS Figures 5.2 and 5.3). The same event means different things in each state: a successful probe keeps HEALTHY, ends DOWN and may end RECOVERING; a failure is counted in CLOSED, ignored in OPEN and reopens the circuit in HALF_OPEN. Only the transitions of the figures may occur (AT-10). |
| Intent | Allow an object to alter its behaviour when its internal state changes; the object will appear to change its class [1]. |
| Motivation (why this pattern) | Server health: `BackendServer` (Context) delegates `status()`, `acceptsTraffic()` and `admissionFactor()` to its `ServerState`. The four states are immutable records; `onProbeSuccess`, `onProbeFailure` and `onDegradationSignal` return the next state, which the monitor stores with `changeState`. `RecoveringState` also carries the slow-start ramp (UC-03.1). Circuit: `CircuitBreakerProxy` (Context) delegates to `CircuitState`; `refresh(now)` turns OPEN into HALF_OPEN after the 2 s cool-down without a timer. |
| Alternatives considered | Pattern Mapping §5.4: State 16, enum + switch in every method 13, boolean flags 8. |
| How it improves the implementation | Every transition is inside the state classes, and each state has its own tests. The contexts and the monitors contain no `if` or `switch` on the status. Illegal transitions cannot be expressed: there is no method that turns RECOVERING into DEGRADED. |
| Measurable metric | `if`/`switch` on `HealthStatus` in `BackendServer` and on `CircuitStatus` in `CircuitBreakerProxy`: 0; transitions observed only from Figure 5.2, all 7 reached (AT-10); a new state is 1 new class. See §8.4. |
| Consequences / trade-offs | Seven small classes instead of two enums. The server health records are immutable. `HalfOpenState` tracks whether the circuit has already admitted its trial. |

![State, server health](pattern-state-server.png)

Figure 8.6 — State class diagram, server health. `BackendServer` is the Context; the monitors are the clients that apply the result of a check.

![State, circuit breaker](pattern-state-circuit.png)

Figure 8.7 — State class diagram, circuit breaker. `CircuitBreakerProxy` is the Context; `CircuitBreakerConfig` holds the threshold of 5 and the 2 s cool-down.

### 8.2.6 Observer

Table 8.8 — Observer: context and justification.

| Item | Content |
|---|---|
| Problem / context | A health change must reach the load balancer (remove from or return to the pool, UC-03 step 5), the fault-tolerance manager (failover log and breaker reset, UC-03 step 6, UC-03.1 R2) and the metrics (detection and recovery times, UC-03 step 7). Completed requests must reach the metrics (UC-04 step 5) and the adaptive strategy. The monitors and the load balancer must not know these consumers (SRS PF-3, PF-5). |
| Intent | Define a one-to-many dependency between objects so that when one object changes state, all its dependents are notified [1]. |
| Motivation (why this pattern) | The PA2 `EventBus` (Subject) is reused unchanged. PA3 adds `HealthEvent(backend, from, to, time)`, published by both monitors for every changed Figure 5.2 step. Subscribers in a run, in subscription order: `LoadBalancer`, `FaultToleranceManager`, `HealthMetrics` for `HealthEvent`; `AdaptiveStrategy` and `MetricsCollector` for `RequestCompletedEvent`. Delivery is synchronous and ordered, so runs stay deterministic (PF-6). |
| Alternatives considered | Pattern Mapping §5.2: Observer (EventBus) 27, direct calls from the monitor to each component 23, each component polls the server status 20. |
| How it improves the implementation | The two monitors, the metrics, the fault-tolerance manager and the pool update were added without changing the publisher interface: the `health` package imports nothing from `balancer`, `resilience` or `metrics`. Because consumers learn of a failure only through the monitor's event, the detection time stays a real measurement (Pattern Mapping §9). |
| Measurable metric | Changes in a publisher to add a subscriber: 0; subscribers of `HealthEvent`: 3; detection time per monitor within its bound (AT-07). See §8.4. |
| Consequences / trade-offs | Order of subscription matters (the pool is updated before the failover is logged); the composition root fixes it. A synchronous bus is simple and deterministic but runs every subscriber inside the monitor's round. |

![Observer](pattern-observer.png)

Figure 8.8 — Observer class diagram. `EventBus` is the Subject; the monitors and the load balancer publish; five ConcreteObservers subscribe by event type.

### 8.2.7 Command (extended for UC-04 and UC-05)

Table 8.9 — Command: extension for UC-04 and UC-05.

| Item | Content |
|---|---|
| Problem / context | A scenario contains a fault timeline such as "at t = 30 s fail S2, at t = 60 s recover S2" (SRS §5.5.2). The actions must be defined as data, executed at a simulation time, and logged with their result; an unknown server id must be rejected without stopping the run (UC-05 1a), and an action that changes nothing must be logged as such (3a). |
| Intent | Encapsulate a request as an object, so that it can be parameterized, queued, logged and executed later [1]. |
| Motivation (why this pattern) | `FailServerCommand`, `RecoverServerCommand` and `DegradeServerCommand` implement the PA2 `Command` interface; their Receiver is the `BackendServer`, reached through `SimulationContext.server(id)`. `ScenarioRunner` (Client) turns every `TimelineEvent` into a command and schedules it as a `ScheduledCommand`; `SimulationContext` (Invoker) runs it at its time and writes one `CommandLog` entry. The same invoker runs the PA2 `SwitchStrategyCommand`. |
| Alternatives considered | Pattern Mapping §5.6: Command objects 18, lambdas 14, hard-coded `if (t == 30)` in the runner 8. |
| How it improves the implementation | The three fault types were added in #77 as 3 new classes and one receiver lookup in `SimulationContext`; its `schedule` and `run` methods are unchanged. Scenarios stay declarative (`TimelineEvent` is plain data), and a test can execute a single command directly. |
| Measurable metric | `CommandLog` entries per executed command: 1; new classes per fault type: 1; changes to the invoker's run logic: 0. See §8.4. |
| Consequences / trade-offs | One class per fault type. A command changes only the actual condition; the observed health follows through the monitor, which keeps the detection-time research question meaningful (Pattern Mapping §9). |

![Command](pattern-command.png)

Figure 8.9 — Command class diagram for UC-04/UC-05. `ScenarioRunner` is the Client, `SimulationContext` the Invoker, `BackendServer` the Receiver of the fault commands and `LoadBalancer` the Receiver of the strategy switch.

### 8.2.8 Factory Method in UC-04

Table 8.10 — Factory Method: use in UC-04.

| Item | Content |
|---|---|
| Problem / context | UC-04 runs every selected strategy by name (`--strategy ALL`) and every seed in a fresh simulation. Each run needs a new strategy wired to that run's seeded routing stream and bus, or runs would share state and stop being reproducible (PF-6). |
| Intent | Define an interface for creating an object, but let subclasses decide which class to instantiate [1]. |
| Motivation (why this pattern) | The PA2 creator is reused unchanged. `CliOptions` resolves names with `StrategyType.fromName` (2a: the error lists the five names, exit code 2); `ScenarioRunner` calls `spec.strategy().create(dependencies)` once per run with that run's `StrategyDependencies`. |
| Alternatives considered | Pattern Mapping §5.7: Factory Method (enum) 19, `new` at each call site 13, reflection 11. |
| How it improves the implementation | The runner and the command line contain no strategy class name; adding a strategy adds it to `--strategy ALL`, the help text and the CSV without changing C1. |
| Measurable metric | Strategy objects created per run: 1; C1 files changed to add a strategy: 0 (AT-18). See §8.4. |
| Consequences / trade-offs | None beyond PA2: creation happens once per run, never per request. |

![Factory Method in UC-04](pattern-factory-uc04.png)

Figure 8.10 — Factory Method in UC-04. `CliOptions` and `ScenarioRunner` are clients of the creator `StrategyType`.

## 8.3 Pattern Collaboration

PA2 §8.3 (UC-02, Figure 8.4) is unchanged. The sequence diagrams below show how the patterns work together in the three PA3 use cases.

### 8.3.1 UC-01 Route Request with Fault Tolerance

![UC-01 sequence](seq-uc01.png)

Figure 8.11 — Sequence diagram of UC-01, with the main flow, the retry of 6a and the OPEN circuit of 4a.

- Step 1 (Proxy, reverse). The workload generator calls `LoadBalancer.handle`, the `RequestHandler` interface.
- Step 2. The load balancer keeps the backends in the pool whose proxies accept traffic and admits each with probability f (§6.2). No candidate gives `REJECTED_NO_BACKEND` (2a).
- Step 3 (Strategy). The active strategy selects one candidate.
- Step 4 (Proxy, protection; State). The `CircuitBreakerProxy` asks its `CircuitState`; OPEN answers `REJECTED_CIRCUIT_OPEN` at once (4a), otherwise the request is forwarded.
- Step 5. The `BackendServer` serves or queues the request; a full queue gives `REJECTED_QUEUE_FULL` (5a), a crashed server `FAILED` (5b). The proxy reports the outcome to its state, and the fifth consecutive failure opens the circuit.
- Step 6. The proxy records a successful response and returns it. A failed or timed-out attempt is retried on an untried candidate (6a). After 3 attempts or with no untried candidate the last failure is final (6b). An attempt without an answer after 2 s is a TIMEOUT.
- Step 7 (Observer). The load balancer publishes one `RequestCompletedEvent` (metrics, adaptive strategy) and invokes the client callback for the final outcome.

### 8.3.2 UC-03 Detect Failure and Recover

![UC-03 sequence](seq-uc03.png)

Figure 8.12 — Sequence diagram of UC-03 and UC-03.1: crash, detection, failover, restart and slow start.

- UC-05 step 3 (Command). At t = 30 s `FailServerCommand` crashes S2; only its actual condition changes. Requests already sent to S2 fail and are retried elsewhere; after 5 failures its circuit opens.
- Steps 1–3 (State). The next probe is refused (or the heartbeat deadline passes); `HealthyState.onProbeFailure` returns `DownState` and the monitor stores it.
- Step 4 (Observer). The monitor publishes `HealthEvent(S2, HEALTHY, DOWN)`. Step 5: the load balancer removes S2 from the pool. Step 6: the fault-tolerance manager logs the failover. Step 7: `HealthMetrics` records the detection time.
- UC-03.1 R1 (Command, State, Observer). At t = 60 s `RecoverServerCommand` restarts S2. The next successful probe gives `RecoveringState`; the event DOWN → RECOVERING returns S2 to the pool, and the manager resets its circuit (R2). Admission rises from 0.1 to 1.0 over 10 s; the probe after the window gives HEALTHY and `HealthMetrics` records the recovery time (R4).

### 8.3.3 UC-04 Run Experiment

![UC-04 sequence](seq-uc04.png)

Figure 8.13 — Sequence diagram of UC-04, with the failed run of 4a.

- Steps 1–2 (Factory Method). `App` parses the options; unknown names are rejected with the valid names and exit code 2 (2a).
- Step 3 (Factory Method, Command). For each run, `ScenarioRunner` builds a fresh object graph, creates the strategy with `StrategyType.create`, and schedules the timeline as UC-05 commands through `SimulationContext`.
- Steps 4–5 (Observer). The simulation runs; `MetricsCollector` and `HealthMetrics` receive the events and `report` gives the `RunReport`. An exception inside a run gives a failed `RunResult`, and the next run starts (4a).
- Steps 6–7. `CsvExporter` writes one file per scenario (6a: not writable → exit code 3), and `Summary` prints mean ± SD over the seeds.

## 8.4 Measurable Improvement

The metrics are counted by tests, by inspecting the code on `main`, or measured in the committed experiment campaign (`results/campaign/`, 650 runs, #128; 5 strategies × 5 seeds per cell). The same metrics appear in the pattern comments in the code.

Table 8.5 — Pattern metrics (full system).

| Pattern | Metric | Target (source) | Measured | How measured |
|---|---|---|---|---|
| Strategy | Production files changed to add a strategy | ≤ 2 (NFR-M1, AT-18) | 2 | `docs/evidence/96-extensibility-security.md` |
| Factory Method | Constants for a new strategy; unknown names rejected with the 5 valid names; strategies created per run | 1; 100 %; 1 (AT-06, PF-6) | 1; 100 %; 1 | `StrategyTypeTest`, AT-06 tests, `ScenarioRunner.Run` |
| Command (UC-02) | Log entries per switch; requests after t routed by the new strategy; lost in-flight requests | 1; 100 %; 0 (AT-05) | 1; 100 %; 0 | `AT05RuntimeStrategySwitchTest` |
| Command (UC-04/UC-05) | Log entries per executed command; new classes per fault type; changes to the invoker's run logic | 1; 1; 0 (PUM §4.4) | 1; 1; 0 | `SimulationContextTest`, command tests; #77 diff |
| Proxy | Requests reaching a backend while its circuit is OPEN; files changed outside `resilience` to add the breaker | 0; 0 (PF-4, AT-09) | 0; 0 | `AT09CircuitBreakerTest`; #76 diff (7 new files) |
| Proxy (benefit) | Failed requests before detection per SERVER_FAILURE run, retry off: breaker off vs. on | fewer with the breaker (§5.5.3) | 22.4 → 5.0 (−78 %); availability 99.875 % → 99.970 % | `results/campaign/grid/` |
| State | `if`/`switch` on the status in the Context classes; Figure 5.2 transitions reached / illegal ones seen | 0; 7 / 0 (AT-10) | 0; 7 / 0 | code inspection; `AT10HealthTransitionsTest` |
| State (slow start) | Admission ramp and recovery time | 0.1 → 1.0 linearly over 10 s; ≤ 10.5 s (AT-10) | 0.1 + 0.09 k; max 10 442.858 ms | `AT10HealthTransitionsTest` and base campaign SERVER_FAILURE at default probe intervals |
| Observer | Changes in a publisher to add a subscriber; `HealthEvent` subscribers | 0 (PUM §4.3) | 0; 3 | `health` imports nothing from `balancer`, `resilience`, `metrics`; `EventBusTest` |
| Observer (detection) | Detection time in SERVER_FAILURE, polling / heartbeat | ≤ 0.7 s / ≤ 1.5 s (AT-07) | mean 274.6 / 1 274.6 ms, max 442.9 / 1 442.9 ms | `AT07FailureDetectionBoundTest` and base campaign SERVER_FAILURE at default probe intervals |
| All (UC-01) | Availability in SERVER_FAILURE, every strategy | ≥ 99 % (AT-11, SC3) | 100.00 % | `AT11AvailabilityUnderServerFailureTest`; campaign |

References used in this section

[1] Gamma, E., Helm, R., Johnson, R., & Vlissides, J. (1994). Design patterns: Elements of reusable object-oriented software. Addison-Wesley.
