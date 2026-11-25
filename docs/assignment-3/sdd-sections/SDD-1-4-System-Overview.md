# 1. System Overview

The Adaptive Load Balancing and Fault-Tolerant Traffic Management System is a deterministic Java simulation of a load balancer and a backend pool. It supports four core use cases: UC-01 Route Client Request, UC-02 Switch Load-Balancing Strategy at Runtime, UC-03 Detect Server Failure and Fail Over, and UC-04 Run Workload Experiment and Compare Strategies. UC-03.1 Recover Server with Slow Start extends failure recovery; UC-05 Inject Server Fault supplies optional fault actions to an experiment timeline.

The full-system design extends the PA2 strategy-switching delivery with health-aware routing, circuit breakers, retry and timeout handling, fault injection, polling and heartbeat monitoring, reproducible experiments, and CSV metrics. Routing, monitoring and failures run in one JVM against simulated backends. The application does not forward real HTTP requests or deploy a distributed load balancer.

Authorship: Umut Başer (`baseru`), PA3 section #130. This section describes the implementation in the parent delivery stack, including #128's independent monitor-phase correction. The historical PA2 section in `docs/sdd-sections/` is unchanged. Detailed architecture, components, patterns, data design and acceptance evidence belong to SDD §§5–17 and their separate section contributions.

# 2. System Context

The Operator or Experimenter invokes `com.bil482.loadbalancer.App` to choose a scenario, routing strategy, monitor, request count, seed count and output directory. `CliOptions` validates these choices, `ExperimentConfig` expands the combinations, and `ScenarioRunner` creates a fresh simulation graph for every run. `experiment.Experiments` provides the separate monitoring-interval sweep and breaker/retry grid entry points.

![Full-system context and the load-balancer boundary](context-full-system.png)

Figure 2.1 — Full-system context. The outer subject is the Simulation Framework; the inner subject is the Load Balancer under Study. Client, Timer and Backend Server are simulated actors external to the inner subject and internal to the framework, as in SRS Figure 5.1. C6 combines the Client and Timer roles in this context view. Solid arrows summarize context interactions; dashed arrows identify fault actions and event notifications. All arrows denote in-process calls, callbacks or events, not network connections. Table 2.1 supplies concrete implementation names; detailed internal collaborations belong to the later component/pattern sections.

The simulated Client is `engine.WorkloadGenerator`. It submits a `core.Request` through `core.RequestHandler`; exactly one final `core.Response` returns through `core.ResponseCallback`. The Timer is the virtual clock/event scheduler, not a wall-clock worker thread. Simulated Backend Servers queue and serve work and expose their actual operating condition to monitoring. External observable outputs are console progress/summary and CSV files on the local filesystem. `CommandLog` remains in memory; the current experiment runner does not export its entries into CSV.

Table 2.1 — Context participants and implementation ownership. Names use the prefix `com.bil482.loadbalancer`.

| Participant / component | Main implementation and responsibility |
|---|---|
| Operator / Experimenter | External human or calling script; supplies CLI configuration and reads results. |
| C1 Experiment Control | Root-package `App` / `CliOptions`, `experiment.ExperimentConfig`, `ScenarioRunner`, `Experiments` and `command` classes; validates input, constructs runs and schedules timeline actions. |
| C2 Traffic Management | `balancer.LoadBalancer`, `RetryPolicy` and `balancer.strategy`; filters candidates, samples admission, selects a backend and settles a final logical outcome. |
| C3 Backend Cluster | `server.BackendServer`, `ServerConfig`, `ServerRegistry` and `server.state`; models service queues, actual condition and observed health/admission. |
| C4 Health Monitoring | `health.HealthMonitor`, `PollingHealthMonitor`, `HeartbeatHealthMonitor`, `HealthEvent` and `EventBus`; observes backends and distributes effective health transitions. |
| C5 Resilience | `resilience.CircuitBreakerProxy`, circuit states and `FaultToleranceManager`; protects forwarding, logs failover and resets a breaker on recovery entry. |
| C6 Simulation Engine | `engine.SimulationClock`, `EventScheduler`, `RateProfile`, `WorkloadGenerator` and `core.SimulationScheduler`; orders actions and supplies seeded arrivals and completions. |
| C7 Metrics & Reporting | `metrics.MetricsCollector`, `HealthMetrics`, `RunReport`, `CsvExporter` and `experiment.Summary`; collects final outcomes and observed timings, then produces CSV and seed summaries. |

The default run wraps each backend with a circuit-breaker proxy and enables retry. The controlled policy grid can bypass the proxy or set additional retries to zero. Health monitors inspect the real backend objects, not the protection proxies. UC-05 changes actual condition immediately; UC-03 later changes observed health, which affects routing. This separation makes detection delay measurable.

# 3. Key Features and Functionality

## 3.1 Request routing and protection — UC-01

`LoadBalancer` builds candidates from backends whose observed health accepts traffic and whose circuit is not OPEN. An admission factor below one is applied as a probability using the seeded routing stream. The active `LoadBalancingStrategy` then chooses among those candidates. The five choices are ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM and ADAPTIVE; `StrategyType` creates fresh strategy instances through Factory Method.

Requests pass through `CircuitBreakerProxy` when protection is enabled. Its CLOSED, OPEN and HALF_OPEN states implement the circuit policy. A full queue, failed/refused attempt or per-attempt timeout can trigger a retry on an untried backend while attempts remain. A logical request retains its original identity, arrival time and cost across retries. Only the final response and `RequestCompletedEvent` reach the client and final-outcome metrics. If there is no eligible backend, the result is a named rejection rather than a fabricated success.

## 3.2 Runtime strategy replacement — UC-02

`SwitchStrategyCommand` resolves the requested name through `StrategyType` and replaces the active algorithm with a fresh instance. The previous strategy's subscriptions are removed; Adaptive consumes successful completion notifications, and `StrategyChangedEvent` announces the replacement. In-flight requests retain their selected backend. Requests strictly after the switch use the new strategy; equal-time arrivals follow scheduler insertion order. Re-selecting the same strategy resets its state, and an unknown name leaves the active strategy unchanged and produces a rejected command-log entry.

This programmatic command remains supported by `SimulationContext`. The current CLI has no switch-time option, and the five predefined scenario timelines do not automatically schedule strategy changes. UC-02 is not a mandatory step of every UC-04 run.

## 3.3 Failure detection and recovery — UC-03 / UC-03.1

Polling and heartbeat implement the same `HealthMonitor` contract. Polling observes each backend on probe rounds; heartbeat models arrivals from running backends and declares a backend DOWN after its last heartbeat times out. Both can detect slowdown. Effective observed-health transitions publish `HealthEvent` through the synchronous Observer event bus. Subscribers update routing, log failover, reset resilience state and measure detection/recovery.

Observed states are HEALTHY, DEGRADED, DOWN and RECOVERING. A successful observation of a DOWN backend enters RECOVERING and causes `FaultToleranceManager` to reset its breaker. Admission rises from 0.1 to 1.0 over the default ten-second slow-start window; a subsequent successful observation confirms full recovery. Another refusal returns the backend to DOWN. Degradation and recovery are distinct from the backend's actual OPERATIONAL, CRASHED or DEGRADED condition.

## 3.4 Fault injection — supporting UC-05

`ScenarioRunner` maps `experiment.TimelineEvent` data to `FailServerCommand`, `RecoverServerCommand` and `DegradeServerCommand`. `SimulationContext` schedules these commands against real `BackendServer` receivers, and `CommandLog` records APPLIED or REJECTED results. Unknown backend identifiers are rejected with valid identifiers in the message. Fault commands change actual condition; they do not directly publish observed-health transitions. A script schedules UC-05 only when its scenario requires a fault.

## 3.5 Experiments and output — UC-04

The five predefined scenarios are EQUAL, HETEROGENEOUS, HOT_SPOT, SERVER_FAILURE and BURST. The runner executes scenario × strategy × monitor × seed combinations in stable order, with fresh mutable collaborators for every run. SERVER_FAILURE and BURST accept arrivals over 100 simulated seconds and then drain accepted work; their CLI request-count option is ignored. Other scenarios use the configured count. The interval sweep varies both detectors' intervals; the heartbeat timeout scales to three times its interval. The grid crosses breaker on/off with retry on/off under polling.

`MetricsCollector` records successful-request mean/P50/P95/P99 latency, throughput, final outcome counts, availability, capacity-normalized fairness, backend outcome shares, fault timings and monitoring counts in `RunReport`. `CsvExporter` writes one row per completed run and one file per scenario; `Summary` reports mean and sample SD across seeds. Latency percentiles exclude unsuccessful outcomes, so they must be read alongside availability. A mean of per-run P99 values is not a pooled-request P99. Charts and findings are derived from CSVs by separate analysis tools.

The console displays progress, output paths, seed summaries, wall-clock duration and failed-run messages. Input errors return exit 2, and output I/O errors return exit 3. An exception within an individual run is captured and later combinations continue; that condition does not by itself change the CLI exit code from zero. Campaign completeness is therefore checked from expected results and failed-run output as well as the process code.

## 3.6 Applied patterns and scope

Strategy and Factory Method isolate routing choice and construction. Command encapsulates switch/fault actions; Observer distributes health and completion events; State models observed health and circuit state. `CircuitBreakerProxy` implements `Backend` and guards forwarding to the wrapped server. The circuit breaker is a resilience mechanism composed with State and Proxy. Detailed pattern collaborations and measured improvements belong to SDD §8. Chain of Responsibility and Builder remain future work.

# 4. Assumptions and Dependencies

## 4.1 Execution, time and reproducibility

The simulation runs on one thread in one JVM. Internal time is measured in seconds; CSV latency and fault-timing values are milliseconds. `EventScheduler` orders actions by (simulation time, insertion sequence), and `EventBus` delivers observers synchronously in subscription order. Arrivals, faults, monitor rounds, timeout callbacks and service completions share that event loop. There is no distributed clock, transport delay, parallel worker or real network timeout model.

Every run has fresh queues, strategies, breakers, subscriptions, metrics, command log and random streams. A `SplittableRandom` seeded from the run seed is split, in order, into arrival, cost, routing and monitor-phase streams. The fourth stream starts the selected monitor at a reproducible uniform phase in [0, its interval), avoiding fixed alignment with scripted failures while leaving the first three streams unchanged. The same seed provides paired phase fractions across detectors and sweep intervals. Reproducibility requires the same configuration, seed and simulator revision; it does not promise identical output between different algorithms or revisions.

Wall-clock time is used only for console duration and output filenames. CSV content contains deterministic simulation values and uses Locale.ROOT formatting, UTF-8 without BOM and CRLF records. Filename timestamps can differ while CSV bodies remain byte-identical. Seed summaries are descriptive results from the selected seeds and make no automatic significance claim.

## 4.2 Backend and resilience model

Each backend has a unique id, positive service capacity in requests/second and positive routing weight. It serves one request at a time with up to 100 waiting requests in FIFO order. Service duration is request cost × slowdown factor / capacity; an accepted request retains its computed duration. A crash fails active/queued work and refuses new work; stale completion callbacks cannot complete the same request again after restart.

A load-balancer timeout settles that attempt once but does not cancel its backend work. A late backend completion still releases the backend resource and its stale client callback is ignored. The current breaker counts backend FAILED responses; queue-full rejections and load-balancer timeouts do not increment its consecutive-failure counter. HALF_OPEN admits one trial. These simulation contracts are more specific than a generic production resilience library.

Table 4.1 — Defaults from SRS §5.5.1 and `experiment.SimulationParameters.DEFAULTS`.

| Parameter | Default |
|---|---|
| Polling probe interval / probe timeout | 0.5 s / 0.2 s |
| Heartbeat interval / heartbeat timeout | 0.5 s / 1.5 s |
| Request timeout | 2 s per attempt |
| Backend queue limit | 100 waiting requests, in addition to the in-service request |
| Retry limit | 2 additional attempts after the initial attempt |
| Breaker threshold / cool-down | 5 consecutive counted failures / 2 s |
| Slow-start window | 10 s |
| DEGRADED admission factor | 0.5 |
| RECOVERING admission factor | 0.1 initially, rising linearly to 1.0 |
| Degradation threshold | Slowdown factor above 1.0 |
| Adaptive EWMA alpha | 0.2 |
| Seeds per configuration | 5; CLI seeds start at 42 |

The CLI defaults to EQUAL, all five strategies, 100,000 requested arrivals, POLLING and the `results` directory. Configured arrival counts are bounded by 1,000,000; the limit is not a count of retry attempts. Default fields are not all generic CLI overrides. Existing backend/state/strategy implementations also read their shared class constants. The polling probe-timeout value is represented in configuration, but the current simulated backend answers or refuses immediately; the monitor does not schedule a 0.2-second network wait. Sweep/grid overrides are the explicit experiment contracts, not an assertion that every parameter can be changed through the CLI.

## 4.3 Software and interface dependencies

Table 4.2 — Required software and external boundaries.

| Dependency / interface | Assumption and boundary |
|---|---|
| Java SE 17+ and Apache Maven 3 | Build and execute the single-JVM simulator. The normal application has no third-party runtime dependency, external server or database. |
| `core` contracts | `Request`, `Response`, `Outcome`, `RequestHandler`, `ResponseCallback` and `SimulationScheduler` define in-process boundaries; engine and workload code do not depend on concrete routing implementations. |
| Local filesystem / console | A writable output directory is needed for CSV. No persistent database, network service or restartable queue/state snapshot is provided. |
| Optional performance tooling | The pinned JMH benchmark profile is build/measurement tooling. Its control socket belongs to JMH, not to the normal simulation runtime. |
| Optional analysis/document tooling | Python and pinned Matplotlib packages reproduce figures; Graphviz and python-docx build documentation previews/DOCX. They are separate from Java runtime execution. |
| Requirements baseline | SRS §§1–5.6, especially §5.5.1/§5.5.4; Architecture C1–C7 and ADR-04–ADR-09; PA3 retains UC-02 and extends to the remaining use cases. |

## 4.4 Verification and delivery boundaries

Existing unit and acceptance checks cover routing/resilience, monitor transitions, command execution and reproducibility. `AT05RuntimeStrategySwitchTest` preserves UC-02, `AT12ExperimentCsvTest` exercises the experiment/CSV boundary, and `AT13ReproducibleCsvTest` / `AT19CsvLocaleTest` check seed/locale invariance. `MonitorStartPhaseTest` checks phase variation and offered-workload independence. Exact validation evidence and current measurements belong to the evidence files, campaign manifest and test report rather than being inferred from this overview.

This section does not claim the final PA3 SDD or test workbook is assembled. SDD assembly requires the remaining section contributions; the test report uses its separately agreed workbook contract and independent recorders. Repository protection is also an outstanding administrative acceptance item in #96, even though its evidence PR has merged. Simulation performance and five-seed findings are not guarantees about deployed network systems.
