# 6. Component Design

This section describes the components of the full system as implemented on `main` for UC-01 Route Request with Fault Tolerance, UC-03 Detect Failure and Recover (with UC-03.1 slow start) and UC-04 Run Experiment, with UC-05 Inject Fault as the supporting use case of UC-04. It updates PA2 SDD §6, which covered UC-02 only, and narrows the component specifications of the Software Architecture Overview (SAO §7, §8.4). §6.1–6.4 cover the modules and C2 Traffic Management, C1 Experiment Control, C6 Simulation Engine and C7 Metrics and Reporting; §6.5 (#132) covers C3, C4 and C5.

Authorship: Elif Naz Özgür (`elifnazozgur`), PA3 section #133. Package prefix below is `com.bil482.loadbalancer`. Class and method names are taken from the code; the PA2 section in `docs/sdd-sections/` is unchanged.

## 6.1 Subsystems and Modules

Each component of the architecture is one or more Java packages (modules). In PA2, five of the twelve packages were empty; all twelve are now implemented. Table 6.1 lists every module, its classes and the issues that implemented them.

Table 6.1 — Modules of the full system.

| Package (module) | Component | Classes | Issues |
|---|---|---|---|
| (root) | C1 Experiment Control | `App`, `CliOptions` | #88 |
| `experiment` | C1 Experiment Control | `Scenario`, `ScenarioType`, `TimelineEvent`, `CostModel`, `SimulationParameters`, `MonitorType`, `ExperimentConfig`, `RunSpec`, `RunResult`, `ScenarioRunner`, `Summary`, `Experiments` | #73, #87, #88, #89, #128 |
| `command` | C1 Experiment Control | `Command`, `ScheduledCommand`, `SimulationContext`, `CommandLog`, `SwitchStrategyCommand` (PA2), `FailServerCommand`, `RecoverServerCommand`, `DegradeServerCommand` | PA2, #77 |
| `balancer` | C2 Traffic Management | `LoadBalancer`, `RetryPolicy` | PA2, #84, #85 |
| `balancer.strategy` | C2 Traffic Management | `LoadBalancingStrategy`, five strategies, `StrategyType`, `StrategyDependencies` | PA2 |
| `server` | C3 Backend Cluster | `Backend`, `BackendServer`, `ServerConfig`, `ServerRegistry`, `OperatingCondition` | PA2, #72 |
| `server.state` | C3 Backend Cluster | `ServerState`, `HealthStatus`, four state records | #75 |
| `health` | C4 Health Monitoring | `EventBus`, `EventListener`, events, `HealthMonitor`, `PollingHealthMonitor`, `HeartbeatHealthMonitor` | PA2, #80, #81 |
| `resilience` | C5 Resilience | `CircuitBreakerProxy`, `CircuitState` and three states, `CircuitStatus`, `CircuitBreakerConfig`, `FaultToleranceManager` | #76, #83 |
| `metrics` | C7 Metrics and Reporting | `MetricsCollector`, `HealthMetrics`, `LatencyRecorder`, `FairnessIndex`, `RunReport`, `CsvExporter` | #78, #79, #86 |
| `engine` | C6 Simulation Engine | `SimulationClock`, `EventScheduler`, `WorkloadGenerator`, `RateProfile` | PA2 |
| `core` | Shared types | `Request`, `Response`, `Outcome`, `RequestHandler`, `ResponseCallback`, `SimulationScheduler` | PA2 |

Module structure:

```
src/main/java/com/bil482/loadbalancer/
├── App.java, CliOptions.java   C1  command line (UC-04, UI-1–UI-5)
├── experiment/                 C1  scenarios, ScenarioRunner (composition root), Summary, Experiments
├── command/                    C1  Command, SimulationContext (Invoker), CommandLog, 4 commands
├── balancer/                   C2  LoadBalancer, RetryPolicy
│   └── strategy/               C2  LoadBalancingStrategy, 5 strategies, StrategyType
├── server/                     C3  Backend, BackendServer, ServerRegistry, ServerConfig
│   └── state/                  C3  ServerState and 4 health states
├── health/                     C4  EventBus, events, polling and heartbeat monitors
├── resilience/                 C5  CircuitBreakerProxy, circuit states, FaultToleranceManager
├── metrics/                    C7  MetricsCollector, HealthMetrics, RunReport, CsvExporter
├── engine/                     C6  SimulationClock, EventScheduler, WorkloadGenerator
└── core/                       --  Request, Response, Outcome, ports
```

Module rules (SAO §8.4, ADR-09; §5.1). The package graph is acyclic and `tools/package_deps.py` checks it in CI (#74). The PA2 rules still hold: `core` and `engine` depend on nothing above them, `server` reaches the engine only through the `SimulationScheduler` port, and no module depends on `App`. PA3 adds three rules:

- `balancer` sees health and the circuit only through the `Backend` interface; it does not import `resilience`.
- `metrics` and `resilience` depend on the event types and the bus of `health`, never on a monitor class.
- Only `experiment.ScenarioRunner`, `experiment.Experiments` and `App` know the concrete classes of every package; they are the composition roots (SAO §10).

## 6.2 C2 Traffic Management

Table 6.2 — C2 Traffic Management (attributes of the design review checklist, SAO §7).

| Attribute | Description |
|---|---|
| Identification | Packages `balancer` (`LoadBalancer`, `RetryPolicy`) and `balancer.strategy` |
| Type | Control component (request routing) |
| Purpose | SRS PF-1, PF-2, PF-4; UC-01 steps 1–6, 2a, 4a, 5a, 5b, 6a, 6b; UC-03 step 5; UC-02 (PA2) |
| Function | Receives every request, builds the candidate list, lets the active strategy choose, forwards the request to the chosen backend (a circuit-breaker proxy) and retries a failed attempt on a backend the request has not tried. Publishes one `RequestCompletedEvent` per final response. |
| Dependencies | Uses `core`, `server` (`Backend`, `ServerRegistry`), `server.state` (`HealthStatus`), `health` (bus, events) and `SimulationScheduler` for timeouts. Called by C6 through `RequestHandler`; commands of C1 call `setStrategy`. |
| Processing | Per attempt: candidates → `strategy.select` → `Backend.handle` with a 2 s timeout → SUCCESS completes, any other outcome retries or completes with the last failure. |
| Data | Active strategy, routing pool (ids removed by DOWN events), `RetryPolicy` (2 retries, 2 s), seeded routing stream |

**Candidate filtering (UC-01 step 2, #84).** For every attempt the load balancer walks the registry in order and keeps a backend when three conditions hold:

1. it is in the routing pool. The load balancer subscribes to `HealthEvent` in its constructor; an event to DOWN removes the backend and the event that leaves DOWN (to RECOVERING) puts it back (UC-03 step 5, UC-03.1 R1);
2. `acceptsTraffic()` is true. The registry holds `CircuitBreakerProxy` objects, so this is false when the observed health is DOWN or the circuit is OPEN, or HALF_OPEN with its trial in flight (§6.5.4);
3. the admission draw passes. A backend with admission factor f < 1 (DEGRADED 0.5, RECOVERING 0.1 → 1.0) is kept with probability f, using one number from the seeded routing stream. A backend at f = 1 uses no random number, so runs without DEGRADED or RECOVERING backends consume the routing stream exactly as in PA2.

If no backend is left on the first attempt, the request ends with `REJECTED_NO_BACKEND` (2a). On a retry, backends the request has already tried are also removed (6a).

**Retry and timeout (UC-01 6a, 6b, #85; team decision 17 Nov 2026).** `RetryPolicy.DEFAULT` allows 2 retries (3 attempts) and a 2 s timeout per attempt, measured from the moment the attempt is forwarded. `FAILED`, `TIMEOUT`, `REJECTED_CIRCUIT_OPEN` and `REJECTED_QUEUE_FULL` are failures for retry. A retry is sent at once, with no back-off, to an untried candidate; when no attempt or no untried candidate is left, the request ends with the outcome of its last attempt. A timed-out attempt is not cancelled: the backend still serves it and frees its connection, but its late response is ignored (a `settled` flag per attempt). Latency is measured from the original arrival, so it includes every attempt. Timeouts are not reported to the circuit breaker, which sees only the backend's own outcome.

**Strategies (UC-01 step 3, UC-02).** The five strategies and `StrategyType` are unchanged from PA2 §6.2 and §8.2.1–8.2.2. The adaptive strategy chooses the lowest `score = EWMA latency × (active connections + 1) ÷ weight` with α = 0.2. Strategies receive only the filtered candidates, so none of them contains a health or circuit check.

![C2 classes](class-balancer.png)

Figure 6.1 — C2 Traffic Management classes. `LoadBalancer` is the Strategy context, a `RequestHandler`, and an Observer of `HealthEvent`. It sees backends only through `Backend`; in a run these are `CircuitBreakerProxy` objects (§6.5).

Table 6.3 — Operations of C2 used by other components.

| Operation | Pre | Post |
|---|---|---|
| `LoadBalancer.handle(request, callback)` | request has arrived | callback called exactly once with the final response; one `RequestCompletedEvent` published just before it; at most `maxAttempts()` attempts, each on a different backend |
| `LoadBalancer.setStrategy(strategy)` | — | next request uses the new strategy; in-flight requests keep their backend; `StrategyChangedEvent` published (UC-02) |
| `LoadBalancer.retryPolicy()` | — | the retry limit and attempt timeout of this run |
| `RetryPolicy(maxRetries ≥ 0, attemptTimeout > 0)`, `withoutRetries()` | — | immutable policy; `withoutRetries()` keeps the timeout (SRS §5.5.3 grid) |
| `StrategyType.create(dependencies)`, `fromName(name)` | known name, case-insensitive | a new strategy; an unknown name lists the five valid names (UC-02 2a, UC-04 2a) |

## 6.3 C1 Experiment Control

C1 has three parts: the command line (`App`, `CliOptions`), the experiment runner (`experiment`) and the fault-injection commands of UC-05 (`command`).

Table 6.4 — C1 Experiment Control.

| Attribute | Description |
|---|---|
| Identification | Root classes `App`, `CliOptions`; packages `experiment` and `command` |
| Type | Control component and composition root |
| Purpose | SRS PF-5, PF-6, UI-1–UI-5, NFR-U1, NFR-U2, NFR-R3; UC-04 steps 1–7, 2a, 4a, 6a; UC-05 steps 1–5, 1a, 3a; UC-02 (PA2) |
| Function | Parses and validates the options, expands them into runs (scenario × strategy × monitor × seed), builds a fresh object graph for each run, schedules the scenario timeline as UC-05 commands, collects one `RunResult` per run, writes the CSV files and prints the summary table. |
| Dependencies | Knows every package (composition root). Nothing depends on C1. |
| Processing | `App.run` → `CliOptions.parse` → `ExperimentConfig` → `ScenarioRunner.run` (one `Run` per `RunSpec`) → `CsvExporter.write` per scenario → `Summary.format` |
| Data | `ExperimentConfig`, `RunSpec`, `SimulationParameters` (SRS §5.5.1 defaults), `ScenarioType` (the five scenarios of §5.5.2), `CommandLog` per run |

**Command line (UC-04 steps 1–2, 7; #88).** Options are parsed by hand, with no library (team decision 17 Nov 2026): `--scenario`, `--strategy`, `--requests`, `--seeds`, `--monitor`, `--out` and `--help`, as `--name value` or `--name=value`, option names and enum selectors are case-insensitive. `ALL` is accepted by `--scenario`, `--strategy` and `--monitor`. Defaults are `EQUAL`, `ALL`, 100 000 requests, 5 seeds (42, 43, …), `POLLING` and `results`. An invalid option names the value and lists the valid ones and exits with code 2 before anything runs (2a). `App.run(args, out, err, clock)` returns the exit code instead of calling `System.exit`, so tests can call it.

**Runs (UC-04 steps 3–5; #73, #87).** `ExperimentConfig` holds the selected lists and the seeds; `runCount()` is their product. `ScenarioRunner.run(config)` creates one `RunSpec` per combination, seeds varying fastest, prints a progress line per run (UI-5) and calls `runOne`. `runOne` builds a private `Run` object, which is the composition root of one simulation:

1. one `SplittableRandom` from the seed is split, in this order, into the arrival, cost, routing and monitor-phase streams (PF-6);
2. one `BackendServer` per `ServerConfig`, each wrapped in a `CircuitBreakerProxy`, in a `ServerRegistry`;
3. the `LoadBalancer` with the strategy from `StrategyType.create`, the routing stream and `RetryPolicy`;
4. the selected monitor, a `FaultToleranceManager` and a `MetricsCollector`, all on the run's `EventBus`;
5. the timeline: each `TimelineEvent` becomes a fail, recover or degrade command scheduled through `SimulationContext`; the actual failure time is given to the metrics just before the crash and the restart time just after it;
6. the monitor starts at a seeded phase in [0, interval) (#128), the workload starts, and the run is driven until every accepted request has its final response.

SERVER_FAILURE and BURST accept arrivals for 100 simulated seconds and ignore `--requests`. An exception inside a run is caught in `runOne` and becomes a failed `RunResult` with its message; the next run starts with a fresh simulation (4a, NFR-R3). A run that has not finished one simulated hour after its last arrival is aborted the same way.

**Fault-injection commands (UC-05; #77).** `FailServerCommand`, `RecoverServerCommand` and `DegradeServerCommand` are ConcreteCommands with the `BackendServer` as Receiver. `SimulationContext` (Invoker) runs each at its time and writes one `CommandLog` entry: applied, or rejected with the reason when `execute` throws `IllegalArgumentException` (unknown id, 1a; invalid factor; degrading a crashed server). A command that finds the server already in the target condition is logged as applied with "(no effect: …)" (3a). The commands change only the actual condition; the observed health changes later through the monitor (UC-05 step 5). The context gets the real servers, not the proxies, so a fault command does not pass through the circuit breaker.

**Summary and experiments (UC-04 steps 6–7; #88, #89).** `Summary` groups the completed runs by scenario × strategy (× monitor) and prints mean ± sample standard deviation over the seeds; failed runs are listed under the table. `Experiments` is a separate entry point for the two experiments of SRS §5.5.3 (`sweep` of the monitoring interval, `grid` of breaker × retry), so the main command line keeps exactly the options of UI-2 (team decision 17 Nov 2026).

![C1 classes](class-experiment.png)

Figure 6.2 — C1 Experiment Control classes. `App` and `Experiments` use `ScenarioRunner`; each run turns the scenario timeline into UC-05 commands run by `SimulationContext`.

Table 6.5 — Operations of C1.

| Operation | Pre | Post |
|---|---|---|
| `App.run(args, out, err, clock)` | — | exit code 0, 2 (invalid option, nothing run) or 3 (CSV not writable; summary still printed) |
| `ScenarioRunner.run(config)` | valid `ExperimentConfig` | one `RunResult` per run, in run order; one progress line per run |
| `ScenarioRunner.runOne(spec)` | — | completed result with a `RunReport`, or failed result with the message; never throws for a simulation error |
| `SimulationContext.schedule(scheduled)` | time ≥ now | the command runs at its time and adds exactly one `CommandLog` entry |
| `Command.execute(context)` / `description()` | — | receiver changed, or `IllegalArgumentException` and nothing changed |
| `ScenarioType.fromName`, `CliOptions.monitor` | known name | the scenario or monitor. These parsers handle case and list valid names on an error. |
| `Experiments.run(args, out, err, clock)` | `sweep` or `grid`, optional `--seeds`, `--out` | one CSV per variant, a result table, exit code 0, 2 or 3 |

## 6.4 C6 Simulation Engine and C7 Metrics and Reporting

### 6.4.1 C6 Simulation Engine

C6 is unchanged from PA2 §6.2. `EventScheduler` runs actions in (simulation time, insertion sequence) order, which makes same-time actions deterministic: for example the failure time is recorded before the crash command scheduled at the same instant. `WorkloadGenerator` draws Poisson arrivals and costs from their own streams and keeps one future arrival in the queue. PA3 uses the engine without changing it: backends, monitors, the circuit cool-down check and the load balancer's timeouts all schedule through the `SimulationScheduler` port.

### 6.4.2 C7 Metrics and Reporting

Table 6.6 — C7 Metrics and Reporting.

| Attribute | Description |
|---|---|
| Identification | Package `metrics`: `MetricsCollector`, `HealthMetrics`, `LatencyRecorder`, `FairnessIndex`, `RunReport`, `CsvExporter` |
| Type | Infrastructure (observer of events and exporter) |
| Purpose | SRS PF-5, §5.5.4; UC-04 steps 5–6, 6a; UC-03 step 7, UC-03.1 R4; NFR-R1, NFR-PO1 |
| Function | Counts final outcomes, latency percentiles, throughput, availability, Jain fairness and per-backend shares; measures detection and recovery times, failures before detection and monitoring messages; writes one CSV row per run. |
| Dependencies | Subscribes to `RequestCompletedEvent` and `HealthEvent` on the bus; reads `Backend.id()`/`capacity()` and `HealthMonitor.messagesExchanged()`. Fault times come from C1. No component depends on C7 except C1. |
| Processing | Events are counted as they arrive; `report(...)` takes a snapshot at the end of the run; `CsvExporter.write` formats the rows. |
| Data | Outcome counts, successful latencies, requests per backend, failure and restart episodes per backend |

`MetricsCollector` is the Observer of `RequestCompletedEvent`; it creates a `HealthMetrics`, the Observer of `HealthEvent`, and subscribes both in its constructor; `close()` detaches them. Only final responses are counted, so a request that succeeds after a retry counts once as SUCCESS. Latency percentiles use successful requests only (`LatencyRecorder`). Availability is SUCCESS ÷ all final outcomes. Fairness is Jain's index over requests per backend divided by capacity (`FairnessIndex`).

`HealthMetrics` measures UC-03 with two clocks: the actual failure and restart times, which the runner records around the fault commands, and the observed times of the HealthEvents. Detection time is DOWN event − actual failure; recovery time is the event to HEALTHY − actual restart; failed-before-detection counts FAILED final outcomes of the affected backend between the failure and its DOWN event. With several faults in one run, the cell holds the mean of the completed observations.

`CsvExporter` writes RFC 4180 UTF-8 with a header, CRLF line endings and numbers formatted with `Locale.ROOT`, one file `<out>/<timestamp>_<scenario>.csv` per scenario. The 20 fixed columns of SRS §5.5.4 (`scenario` … `monitoring_msgs`) are followed by one `share_<backend>` column per backend. Wall-clock time appears only in the file name, so the same seed gives a byte-identical file under any locale and OS (AT-13, AT-19).

![C7 classes](class-metrics.png)

Figure 6.3 — C7 Metrics and Reporting classes. Both collectors are Observers on the run's `EventBus`; `RunReport` is the CSV row.

Table 6.7 — Operations of C7.

| Operation | Pre | Post |
|---|---|---|
| `new MetricsCollector(bus, backends, monitor)` | unique ids, positive capacities | subscribed to both event types |
| `recordFailure(id, t)` / `recordRestart(id, t)` | called just before the crash / just after the restart | starts or ends a fault episode; publishes nothing |
| `report(scenario, strategy, monitor, seed, duration)` | duration ≥ 0 | immutable `RunReport`; empty detection/recovery when the run had no complete fault |
| `close()` | — | unsubscribed; monitoring-message count frozen |
| `CsvExporter.write(file, reports)` | one scenario, same backends | file written, or `IOException` (UC-04 6a, exit code 3) |

### 6.4.3 Design Decisions

Table 6.8 — Decisions of C1, C2 and C7 recorded in the code and in the issues.

| Decision | Reason | Where |
|---|---|---|
| Candidates filtered for every request, not kept as a copied pool | a DOWN backend leaves routing at the moment of its event; no copy can drift | #84 |
| Admission draw only for f < 1, from the routing stream | runs without DEGRADED/RECOVERING use the stream as in PA2 (PF-6) | #84 |
| Timeout per attempt from forwarding; latency from arrival | a timed-out attempt can still be retried; latency covers every attempt | #85 |
| Retry at once, never to a tried backend; end with the last failure | §5.5.1 defines no back-off; 6a requires a different backend | #85 |
| Timeouts are not counted by the circuit breaker | the proxy never sees the load balancer's timeout (§6.5.6) | #85 |
| Timeline is data (`TimelineEvent`), turned into commands by the runner | scenarios do not depend on command classes and can be compared | #73 |
| One fresh object graph per run; exceptions caught per run | a failing run cannot affect the next one (4a, NFR-R3) | #87 |
| Monitor starts at a seeded phase | with t = 0 every probe coincides with the failure at 30 s | #128 |
| Hand-written option parser; sweep and grid in a separate entry class | no third-party dependency (AT-21); UI-2 keeps its options | #88, #89 |
| One CSV per scenario, `Locale.ROOT`, CRLF | `share_*` columns depend on the scenario; byte-identical files (AT-13, AT-19) | #79 |
