# 5. Architectural Design

This section describes the architecture of the full system as implemented on `main` for UC-01 Route Request with Fault Tolerance, UC-03 Detect Failure and Recover (with UC-03.1 slow start) and UC-04 Run Experiment, with UC-05 Inject Fault as the supporting use case of UC-04. UC-02 (PA2) is unchanged and runs inside the same architecture. The section is derived from the Software Architecture Overview (BIL482-ALB-SAO v1.1, §3, §4, §6, §13) and updates PA2 SDD §5, which described UC-02 only.

Authorship: Alime Feyza Şahin (`afeyza`), PA3 section #131. Package prefix below is `com.bil482.loadbalancer`. Class and package names are taken from the code. The PA2 section in `docs/sdd-sections/` is unchanged.

Table 5.1 — Components of the architecture and their role in PA3.

| Component | Layer | Packages | Role in UC-01, UC-03, UC-04 | Issues |
|---|---|---|---|---|
| C1 Experiment Control | Control | `App`, `CliOptions`, `experiment`, `command` | CLI and composition root: builds a fresh object graph for every run, turns the scenario timeline into UC-05 commands, runs the scenario × strategy × monitor × seed matrix and writes the results | #73, #77, #87, #88, #89 |
| C2 Traffic Management | Traffic and resilience | `balancer`, `balancer.strategy` | LoadBalancer: candidate filtering (pool, circuit, admission), strategy selection, retry on an untried backend, 2 s attempt timeout | #84, #85 |
| C3 Backend Cluster | Domain | `server`, `server.state` | Simulated servers with an actual condition (crash, restart, slowdown) and an observed health state (HEALTHY, DEGRADED, DOWN, RECOVERING) | #72, #75, #82 |
| C4 Health Monitoring | Traffic and resilience | `health` | Polling and heartbeat monitors behind HealthMonitor; HealthEvent on the internal EventBus | #80, #81 |
| C5 Resilience | Traffic and resilience | `resilience` | CircuitBreakerProxy around every backend; FaultToleranceManager logs failovers and resets the breaker on recovery | #76, #83 |
| C6 Simulation Engine | Infrastructure | `engine`, `core` | Virtual clock, (time, sequence)-ordered event scheduler, seeded workload generator | PA2 |
| C7 Metrics and Reporting | Infrastructure | `metrics` | MetricsCollector and HealthMetrics fed by events; RunReport; CsvExporter (SRS §5.5.4) | #78, #79, #86 |

Every component of the SAO is now implemented; §6 describes them in detail (§6.1–6.4 for C1, C2, C6 and C7, §6.5 for C3, C4 and C5).

## 5.1 System Architecture Diagram (High-Level)

![High-level architecture](arch-full-system.png)

Figure 5.1 — High-level architecture of the full system. Solid arrows are calls, dashed arrows are events on the EventBus. Labels name the interface through which the call goes.

Compared with PA2 Figure 5.1, the grey components are now real: the load balancer dispatches to a CircuitBreakerProxy instead of directly to the backend (ADR-04), the health monitors probe the backends and publish HealthEvent (ADR-06), and C7 receives RequestCompletedEvent and HealthEvent. The proxy and the server implement the same `Backend` interface, so adding the proxy changed no strategy and no line of the PA2 routing loop.

Module rules (SAO §8.4, ADR-09). The 12 packages form an acyclic graph, which `tools/package_deps.py` checks in CI (#74): `core` and `server.state` depend on nothing; `engine` depends only on `core`; `server` uses `core` and `server.state`; `health`, `resilience` and `metrics` use `server` and the event types of `health`; `balancer` uses `server`, `health` and `server.state`; only `experiment` and `App` see every package. The dependencies of `metrics` and `resilience` on `health` are on the event types and the bus, not on the monitors.

How UC-01 runs through the architecture (Figure 5.2).

![UC-01 data flow](flow-uc01.png)

Figure 5.2 — UC-01 data flow: one request, with filtering, circuit breaker, retry and timeout. Numbers are the order of the steps; the UC-01 step is in brackets.

1. The WorkloadGenerator (C6) submits a Request to the LoadBalancer (C2) through `RequestHandler` (UC-01 step 1).
2. The load balancer builds the candidate list: backends in the routing pool, with `acceptsTraffic()` true (observed health and circuit), each kept with probability equal to its admission factor, drawn from the seeded routing stream (step 2, 2a).
3. The active strategy selects one candidate (step 3). No candidate on the first attempt gives REJECTED_NO_BACKEND (2a).
4. The CircuitBreakerProxy (C5) forwards the request if its state allows it; an OPEN circuit answers REJECTED_CIRCUIT_OPEN at once (step 4, 4a).
5. The BackendServer (C3) queues and serves the request, or answers REJECTED_QUEUE_FULL or, when crashed, FAILED (step 5, 5a, 5b). Its completion is an event on the scheduler.
6. The proxy counts the outcome in the circuit state and returns the response (step 6).
7. A failure, a rejection by the circuit or a full queue, or a 2 s timeout, sends the request to a backend it has not tried, at most 2 retries (6a). The last outcome is final (6b).
8. The load balancer publishes one RequestCompletedEvent and calls the client callback for the final outcome (UC-01 step 7). The adaptive strategy and C7 receive the event.

How UC-03 and UC-03.1 run through the architecture (Figure 5.3).

![UC-03 data flow](flow-uc03.png)

Figure 5.3 — UC-03 and UC-03.1 data flow: a crash, its detection, failover, restart and slow start.

1. A FailServerCommand (UC-05) crashes S2 at its scheduled time; requests in service fail, and the actual condition becomes CRASHED. Observed health does not change yet.
2. The health monitor (C4) checks every backend once per interval: the polling monitor's probe is refused, or the heartbeat monitor misses heartbeats for the timeout (UC-03 steps 1–2).
3. The monitor asks the current ServerState for the next state and stores it (State pattern), then publishes HealthEvent(S2, HEALTHY, DOWN) (steps 3–4).
4. The bus delivers the event in subscription order: the LoadBalancer removes S2 from the routing pool (step 5), the FaultToleranceManager logs the failover (step 6) and HealthMetrics records the detection time (step 7).
5. A RecoverServerCommand restarts S2. The next successful check gives DOWN → RECOVERING; S2 returns to the pool and the manager resets its circuit (UC-03.1 R1, R2).
6. During the 10 s slow-start window the admission factor rises from 0.1 to 1.0, so the load balancer sends S2 a growing share (R3). A crash in this window gives RECOVERING → DOWN (R3a).
7. The first successful check after the window gives RECOVERING → HEALTHY, and HealthMetrics records the recovery time (R4).

How UC-04 runs through the architecture (Figure 5.4).

![UC-04 data flow](flow-uc04.png)

Figure 5.4 — UC-04 data flow: from the command line to the CSV files and the summary.

1. `App` parses the options with CliOptions; an invalid option prints the valid values and exits with 2 (UC-04 steps 1–2, 2a).
2. ExperimentConfig expands scenarios × strategies × monitors × seeds into RunSpec values, in that order (step 3).
3. For every RunSpec, ScenarioRunner builds a fresh object graph: one SplittableRandom from the seed, split into the arrival, cost and routing streams (with #128 a fourth stream gives the monitor start phase); backends wrapped in proxies; load balancer; monitor; FaultToleranceManager; MetricsCollector; and the scenario timeline as UC-05 commands (steps 3–4).
4. The scheduler runs the simulation; a run that throws is recorded as failed and the others continue (step 4, 4a).
5. MetricsCollector turns the events of the run into a RunReport (step 5).
6. CsvExporter writes one file per scenario, `<out>/<timestamp>_<scenario>.csv`; an unwritable directory exits with 3 after the summary (step 6, 6a).
7. Summary prints mean ± sample standard deviation over the seeds per configuration (step 7).

## 5.2 Architectural Patterns and Styles

The architecture combines the same four styles as in PA2 [1]. Table 5.2 shows where each one appears in the full system.

Table 5.2 — Architectural styles and where they appear in the PA3 code.

| Style | What it means here | Where it appears in PA3 |
|---|---|---|
| Layered architecture | Four layers: control; traffic and resilience; domain; infrastructure. A layer may use the layers below it; the package graph is acyclic. | `experiment`/`App` (C1) → `balancer`, `resilience`, `health` (C2, C5, C4) → `server`, `server.state` (C3) → `engine`, `core` (C6). Checked by `tools/package_deps.py` in CI. |
| Modular monolith | One Java program in one JVM; each component is a package that talks to the others only through interfaces. | One Maven artifact with no runtime dependency. Extension points: `RequestHandler`, `Backend`, `LoadBalancingStrategy`, `HealthMonitor`, `EventListener`, `Command`. |
| Publish/subscribe (internal event bus) | Components announce what happened as events; the publisher does not know who listens. The bus is synchronous and ordered (ADR-05). | Monitors publish HealthEvent; the load balancer publishes RequestCompletedEvent and StrategyChangedEvent. Subscribers: LoadBalancer (pool), FaultToleranceManager, MetricsCollector/HealthMetrics, AdaptiveStrategy. |
| Discrete-event simulation | A virtual clock and a single-threaded loop that executes the earliest event (ADR-02) [2]. | Arrivals, service completions, attempt timeouts, monitor rounds and UC-05 commands are all scheduler events; same-time events run in insertion order. |

The load balancer still follows the reverse-proxy idea of ADR-03, and C5 adds a second proxy layer: the CircuitBreakerProxy implements the same `Backend` interface as the server it protects (ADR-04), so the load balancer does not know whether a backend is wrapped.

## 5.3 Rationale for Architectural Decisions

Decisions follow the course's quality-driven framework [3]: quality factor → target value → architectural mechanism → style → design pattern. Table 5.3 shows the chain for the quality factors of UC-01, UC-03 and UC-04, with the acceptance test that checks each target.

Table 5.3 — Quality-driven decision chain for UC-01, UC-03 and UC-04 (from SAO §3).

| Quality factor | Target value | Architectural mechanism | Pattern | Checked by |
|---|---|---|---|---|
| Availability | ≥ 99 % in SERVER_FAILURE; 0 requests to a DOWN backend | Health monitoring, failover, retry on an untried backend, circuit breaking, slow start | Observer, State (×2), Proxy | AT-08, AT-09, AT-11 |
| Failure detection | ≤ 0.7 s with polling, ≤ 1.5 s with heartbeat; recovery ≤ 10.5 s | Two monitors behind one interface, same event type | Observer, State | AT-07, AT-10 |
| Reproducibility | Byte-identical CSV for the same seed; identical CSV under tr-TR | Virtual clock, single-threaded loop, seeded split streams, (time, sequence) ordering, Locale.ROOT | Command (scripted timeline) | AT-13, AT-19 |
| Observability | 100 % of the SRS §5.5.4 columns in every run | Central metrics sink fed by events | Observer | AT-12, AT-14 |
| Robustness of the tool | 0 unhandled exceptions; exit codes 0/2/3; a failing run does not stop the others | Failures as Outcome values; runner isolates runs | — | AT-06, AT-22 |
| Performance of the simulator | ≤ 1 µs per routing decision; ≤ 60 s per 10⁶ requests | In-process calls, no I/O on the request path | Strategy (no reflection) | #90: slowest strategy 653 ns/op; 10⁶ requests in 1.04–1.15 s |
| Maintainability | ≤ 2 files per new strategy; ≥ 70 % line coverage; 0 package cycles | Interface-based extension points, layered packages, composition root | Strategy, Factory Method, Observer, Command | AT-18, JaCoCo and `package_deps.py` in CI |

Choice of architecture style (ADR-01). The style decision matrix of SAO §4 (PA2 Table 5.4) is unchanged: option A, the layered modular monolith with an internal event bus, scored 75 of 80. The full system confirms the choice for the remaining use cases:

- UC-03 must measure detection time exactly. With a virtual clock the crash, every probe and the HealthEvent have exact times, so detection time is a property of the run, not of thread scheduling.
- UC-01 retry and timeout and UC-03.1 slow start are timers; in the discrete-event loop they are ordinary scheduler events and cannot race with service completions.
- UC-04 runs hundreds of configurations. Each run is one object graph in the same JVM, discarded afterwards, so a run needs no deployment and a failing run cannot affect the next one.

Architecture decision records applied in PA3.

Table 5.5 — Architecture decision records (SAO §13) and their effect on the PA3 implementation.

| ADR | Decision | Rationale | Consequence in PA3 |
|---|---|---|---|
| ADR-01 | Layered modular monolith with an internal event bus | Highest score in the style matrix (75/80) | All five use cases run in one process; the acceptance tests drive complete runs in JUnit. |
| ADR-02 | Discrete-event simulation with a virtual clock [2] | Reproducibility (NFR-R1), speed (NFR-P1) | Timeouts, probe rounds, heartbeats, slow start and UC-05 commands are scheduler events; with #128 the monitor start phase is a seeded value, so probes do not coincide with the fault timeline. |
| ADR-03 | Load balancer implements RequestHandler (reverse proxy) | Clients are independent of routing (SRS PF-1) | The WorkloadGenerator is unchanged from PA2; retries are invisible to it, and it receives one final response per request. |
| ADR-04 | Circuit breaker as a protection proxy per backend | Transparent to strategies; per-backend state | CircuitBreakerProxy wraps every BackendServer in ScenarioRunner; no strategy changed. The extra call per request stays below 1 µs per decision (#90). |
| ADR-05 | Synchronous, ordered EventBus with sealed event types | Determinism, decoupling, type safety | HealthEvent joins the sealed SystemEvent type; three subscribers react to it in a fixed order, before the monitor continues. |
| ADR-06 | Polling and heartbeat detectors behind HealthMonitor | Compare detection time and monitoring cost | `--monitor` takes POLLING, HEARTBEAT or ALL; both produce the same Figure 5.2 transitions and differ only in detection time and message count (§6.5.3). |
| ADR-07 | Factory method via enum StrategyType | One place for creation and name validation | Reused by the CLI for `--strategy`; an unknown name lists the five names and exits with 2 (AT-06). |
| ADR-08 | Request failures as Outcome values, not exceptions | Hot-path performance, explicit retry logic | FAILED, TIMEOUT, REJECTED_* drive retry and the circuit; exceptions are left for programming errors, which the runner reports as a failed run. |
| ADR-09 | Engine and experiment split; acyclic packages checked by a script | Modularity, no package cycles | `tools/package_deps.py` runs in CI: 12 packages, no cycle (#74). |
| ADR-10 | Builder and Chain of Responsibility out of scope | Avoid pattern overuse | Scenarios are plain records; request pre-processing is not implemented. Remains future work (§17). |

References used in this section

[1] Bass, L., Clements, P., & Kazman, R. (2021). Software architecture in practice (4th ed.). Addison-Wesley.

[2] Law, A. M. (2015). Simulation modeling and analysis (5th ed.). McGraw-Hill Education.

[3] BIL482/582 course material. (2026). Architecture decision framework; Quality-driven software architecture and design pattern selection. Course documents.
