# 9. Implementation Notes

This section describes what PA3 implements for UC-01 Route Request with Fault Tolerance, UC-03 Detect Failure and Recover (with UC-03.1) and UC-04 Run Experiment, with UC-05 Inject Fault as the supporting use case. It traces each use-case step to code and tests, records the implementation decisions that the Assignment 1 documents leave open, and lists where the code differs from them. It updates PA2 SDD §9–13; UC-02 (PA2 Table 9.1) is unchanged.

Authorship: Elif Naz Özgür (`elifnazozgur`), PA3 section #136. Package prefix below is `com.bil482.loadbalancer`. Class and method names are taken from the code on `main`.

## 9.1 Implemented Scope and Traceability

All components C1–C7 are now implemented (§6). The step numbers below appear in the code as comments of the form `// UC-01 step 2`, `// UC-03.1 R2` or `// UC-05 3a`.

Table 9.1 — Traceability from UC-01 steps to code and tests.

| UC-01 step | Requirement | Class / method | Test (AT ID) |
|---|---|---|---|
| 1 Request arrives | PF-1 | `WorkloadGenerator` → `LoadBalancer.handle` (`RequestHandler`) | AT01AllTrafficThroughTheBalancerTest (AT-01) |
| 2 Candidates filtered | PF-1, PF-3 | `LoadBalancer.candidates`: pool, `Backend.acceptsTraffic`, admission draw | CandidateFilteringTest, AT08NoTrafficToDownBackendTest (AT-08) |
| 2a No backend available | PF-1, NFR-R2 | `REJECTED_NO_BACKEND` on the first attempt | AT04AllBackendsDownTest (AT-04) |
| 3 Strategy selects | PF-2 | `LoadBalancingStrategy.select` | AT02StrategyCorrectnessTest (AT-02) |
| 4, 4a Circuit check | PF-4 | `CircuitBreakerProxy.handle` → `CircuitState.allowsRequest`; `REJECTED_CIRCUIT_OPEN` | AT09CircuitBreakerTest (AT-09), CircuitBreakerProxyTest |
| 5, 5a, 5b Backend serves | PF-1 | `BackendServer.handle`: FIFO, `REJECTED_QUEUE_FULL`, `FAILED` when crashed | BackendServerTest, BackendFaultTest |
| 6 Success recorded and returned | PF-4 | `CircuitBreakerProxy` records the successful result and returns it | CircuitBreakerProxyTest, AT09CircuitBreakerTest (AT-09) |
| 6a Retry on another backend, timeout | PF-4 | `LoadBalancer.attempt`/`afterFailure`, `RetryPolicy.DEFAULT` (2 retries, 2 s) | RetryAndTimeoutTest, AT03RetryOnADifferentBackendTest (AT-03) |
| 6b Retries exhausted | PF-4 | last failure is the final outcome | RetryAndTimeoutTest, AT11AvailabilityUnderServerFailureTest (AT-11) |
| 7 Final outcome published and returned | PF-1, PF-5 | `LoadBalancer.complete` publishes `RequestCompletedEvent` and invokes the callback once | LoadBalancerTest, AT01AllTrafficThroughTheBalancerTest (AT-01) |

Table 9.2 — Traceability from UC-03 and UC-03.1 steps to code and tests.

| Step | Requirement | Class / method | Test (AT ID) |
|---|---|---|---|
| UC-03 1–2 Check every backend | PF-3 | `PollingHealthMonitor` (probe), `HeartbeatHealthMonitor` (deadline) | PollingHealthMonitorTest, HeartbeatHealthMonitorTest |
| 2a–2c Slowdown, no transition, or restored speed | PF-3 | `ServerState.onDegradationSignal` and `onProbeSuccess` | ServerStateTest, PollingHealthMonitorTest, HeartbeatHealthMonitorTest, AT10HealthTransitionsTest (AT-10) |
| 3 State changes | PF-3 | `ServerState.onProbeFailure` → `BackendServer.changeState` | ServerStateTest, BackendHealthTest |
| 4 HealthEvent published | PF-3 | `EventBus.publish(HealthEvent)` | AT07FailureDetectionBoundTest (AT-07) |
| 5 Removed from the pool | PF-3 | `LoadBalancer.onHealthEvent` | AT08NoTrafficToDownBackendTest (AT-08) |
| 6 Failover logged | PF-4 | `FaultToleranceManager.onEvent` | FaultToleranceManagerTest |
| 7 Detection and failed-before-detection count | PF-5 | `HealthMetrics.onEvent` (DOWN − actual failure) and `HealthMetrics.onCompletion` | HealthMetricsTest, AT07FailureDetectionBoundTest (AT-07) |
| 8, 5a Route to remaining backends or reject | PF-1, PF-3 | `LoadBalancer.candidates` and `REJECTED_NO_BACKEND` | AT08NoTrafficToDownBackendTest (AT-08), AT04AllBackendsDownTest (AT-04) |
| UC-03.1 R1 Back to the pool | PF-3 | DOWN → RECOVERING event; `LoadBalancer.onHealthEvent` | AT08 (AT-08), AT10 (AT-10) |
| R2 Circuit reset | PF-4 | `FaultToleranceManager` → `CircuitBreakerProxy.reset` | FaultToleranceManagerTest |
| R3 Slow start | PF-3 | `RecoveringState.admissionFactor` (0.1 → 1.0 over 10 s) | RecoveringStateTest, AT10 (AT-10) |
| R3a Fails again while recovering | PF-3 | `RecoveringState.onProbeFailure` → DOWN | ServerStateTest, AT10 (AT-10) |
| R4 Recovery measured | PF-5 | `HealthMetrics` (HEALTHY − actual restart) | HealthMetricsTest, AT10 (AT-10) |

Table 9.3 — Traceability from UC-04 and UC-05 steps to code and tests.

| Step | Requirement | Class / method | Test (AT ID) |
|---|---|---|---|
| UC-04 1–2 Options given and checked | UI-1, UI-2, NFR-U1 | `App.run`, `CliOptions.parse` | CliOptionsTest, AppTest, AT20ReadmeCommandTest (AT-20) |
| 2a Invalid option → exit 2 | UI-4, NFR-U1 | `IllegalArgumentException` message, `App.INVALID_OPTION` | AT06InvalidStrategyExitCodeTest (AT-06), AT22RobustnessTest (AT-22) |
| 3 Runs built | PF-5, PF-6 | `ScenarioRunner.run`, `Run.execute`, `StrategyType.create` | ScenarioRunnerTest, AT12ExperimentCsvTest (AT-12) |
| 4 Simulation runs, progress line | UI-5 | `ScenarioRunner.run` progress consumer | ScenarioRunnerTest |
| 4a A run fails | NFR-R3 | `ScenarioRunner.runOne` → `RunResult.failed` | AT22FailingRunIsolationTest (AT-22) |
| 5 Metrics collected | PF-5 | `MetricsCollector.report` | MetricsCollectorTest, AT14SummaryStatisticsTest (AT-14) |
| 6 CSV written | PF-5, NFR-R1, NFR-PO1 | `CsvExporter.write` | CsvExporterTest, AT12 (AT-12), AT13ReproducibleCsvTest (AT-13), AT19CsvLocaleTest (AT-19) |
| 6a Output not writable → exit 3 | UI-4 | `App.OUTPUT_NOT_WRITABLE` | AppTest |
| 7 Summary printed | UI-3 | `Summary.format` | SummaryTest, AT14 (AT-14) |
| UC-05 1–3 Fault executed | PF-5 | `FailServerCommand`, `RecoverServerCommand`, `DegradeServerCommand` via `SimulationContext` | command tests, SimulationContextTest |
| 4 Record the command and time | PF-5 | `SimulationContext` records one `CommandLog` entry | CommandLogTest, SimulationContextTest |
| 1a Unknown backend id | NFR-R2 | `SimulationContext.server` lists valid IDs and the context logs the rejection | SimulationContextTest |
| 3a Already in that condition | — | logged as applied, "(no effect: …)" | FailServerCommandTest, RecoverServerCommandTest, DegradeServerCommandTest |
| 5 Observed only after detection | PF-3 | commands change `OperatingCondition` only | BackendFaultTest, AT07 (AT-07) |

## 9.2 Implementation Decisions

The Assignment 1 documents leave several details open. The team decided them on 17 and 18 November 2026; each decision is also written in the Javadoc of the class named.

- **Retry and timeout model (`RetryPolicy`, `LoadBalancer`, #85).** The 2 s timeout is per attempt, counted from forwarding, so a timed-out attempt can still be retried. A retry is sent at once with no back-off and never to a backend the request has already tried; with no untried candidate the request ends with its last failure (FAILED or TIMEOUT). A timed-out attempt keeps being served and frees its connection when done, but its late response is ignored. Latency is measured from the first arrival. Timeouts are not counted by the circuit breaker.
- **Admission draw (`LoadBalancer.candidates`, #84).** A candidate with admission factor f < 1 is kept with probability f, one number from the seeded routing stream per such candidate and attempt, in registry order. Backends at f = 1 draw nothing, so runs without DEGRADED or RECOVERING backends give the same routing as in PA2.
- **Heartbeat timeout (`HeartbeatHealthMonitor`, #81, #117).** A backend is DOWN when no heartbeat arrives by `lastHeartbeat + timeout` (1.5 s by default). The comparison is a deadline (`now ≥ deadline`), not `now − last ≥ timeout`, because the difference of two rounded simulation times can fall just below the timeout. In the interval sweep the timeout is 3 × the interval.
- **Recovery deadline (`RecoveringState`, #128).** The end of slow start is also compared as a deadline, `t ≥ startedAt + 10 s`, for the same reason; recovery in SERVER_FAILURE now takes at most 10 442.858 ms (AT-10).
- **Monitor phase (`ScenarioRunner`, #128).** The monitor starts at a time drawn from a fourth seeded stream in [0, interval); with t = 0 every probe would coincide with the failure at 30 s and detection would always be the same value.
- **Fault times for the metrics (`ScenarioRunner`, #86).** The runner records the actual failure in the same simulation event just before the crash, and the actual restart just after it, so detection and recovery are measured from the true fault times.
- **Options (`CliOptions`, #88).** Hand-written parser, `--name value` and `--name=value`, case-insensitive names, `ALL`; seeds 42, 43, … The two experiments of SRS §5.5.3 have their own entry class `experiment.Experiments` (`sweep`, `grid`), so the main command line keeps the six options of UI-2 plus `--help`.

Pattern comments follow the PA2 convention (PA2 §9.2): every class with a pattern role names the pattern, its role, intent, motivation, improvement and metric; secondary roles refer to the main class. #145 checked these comments for the PA3 classes.

## 9.3 Deviations from the Assignment 1 Design

Table 9.4 — Differences between the PA3 code and the Assignment 1 documents.

| Area | Assignment 1 design | PA3 implementation | Reason |
|---|---|---|---|
| Command invoker | `ScenarioRunner` executes the commands (SAO Figure 8.1, PUM §4.4) | `ScenarioRunner` is the Client that builds and schedules the commands; `SimulationContext` stays the Invoker that runs and logs them | Keeps one invoker for UC-02 and UC-05, so every command is logged the same way (PA2 §8.2.3) |
| Fault-injection receiver | Commands act on "the backend" | `SimulationContext` holds the real `BackendServer`s separately from the registry of proxies | A fault changes the actual condition; it must not pass through the circuit breaker (#77) |
| Timeouts and the breaker | SRS Figure 5.3 does not say whether a timeout is a failure | Timeouts are neutral for the breaker | The timeout is measured by the load balancer; the proxy never sees it (#85) |
| Experiments of §5.5.3 | Not assigned to an interface | Separate entry class `Experiments` (`sweep` or `grid`), one CSV per variant | The CSV of §5.5.4 has no interval, breaker or retry column; UI-2 keeps its options (#89) |
| Heartbeat timeout in the sweep | 1.5 s fixed (§5.5.1) | 3 × interval | A fixed timeout would make every interval detect after 1.5 s (#89, team decision 18 Nov) |
| Monitor start | At t = 0 | Seeded phase in [0, interval) | Avoids a fixed alignment with the fault timeline (#128) |
| `--seeds` | Number of seeds | Seeds 42 … 42 + n − 1 | Matches the console example of SRS §7.1 (#88) |
| Branch protection (AT-21) | `main` protected | Not available on the repository plan; every PR is still reviewed | #96 |

# 10. User Interface Design

The system has no graphical interface. The experimenter uses the command line of UC-04 (SRS UI-1–UI-5). All text is English and all numbers use `Locale.ROOT`, so a Turkish-locale machine prints the same output (NFR-PO1).

## 10.1 UI Mockups or Wireframes

The real output of the built jar is shown below. `--help` (UI-1) lists every option with its valid values and default:

```
$ java -jar target/adaptive-load-balancer.jar --help
Usage: java -jar adaptive-load-balancer.jar [options]

Runs every scenario x strategy x monitor x seed and writes one CSV row per run to
<out>/<timestamp>_<scenario>.csv, then prints a summary table.

Options:
  --scenario NAME   EQUAL, HETEROGENEOUS, HOT_SPOT, SERVER_FAILURE, BURST or ALL (default: EQUAL)
  --strategy NAME   ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE or ALL (default: ALL)
  --requests N      requests per run, 1 to 1000000 (default: 100000);
                    SERVER_FAILURE and BURST always run 100 s of simulated time
  --seeds N         seeds per configuration, 1 to 1000 (default: 5); seeds 42, 43, ...
  --monitor NAME    POLLING, HEARTBEAT or ALL (default: POLLING)
  --out DIR         output directory for the CSV files (default: results)
  --help            prints this text

Exit codes: 0 success, 2 invalid option, 3 output directory not writable.
```

A run prints one progress line per run (UI-5), then the summary table, mean ± sample standard deviation over the seeds (UI-3), and the CSV path. The monitor column appears only when more than one monitor is selected:

```
$ java -jar target/adaptive-load-balancer.jar --scenario SERVER_FAILURE --strategy ADAPTIVE --seeds 2 --monitor ALL
Note: SERVER_FAILURE and BURST run for 100 s of simulated time; --requests is ignored for them.
run 1/4  SERVER_FAILURE  ADAPTIVE  POLLING  seed 42
run 2/4  SERVER_FAILURE  ADAPTIVE  POLLING  seed 43
run 3/4  SERVER_FAILURE  ADAPTIVE  HEARTBEAT  seed 42
run 4/4  SERVER_FAILURE  ADAPTIVE  HEARTBEAT  seed 43

Scenario        Strategy              Monitor    Avg ms                P95 ms                Thr req/s             Failed %          Fairness
SERVER_FAILURE  ADAPTIVE              POLLING    20.039 +/- 2.788      63.605 +/- 17.944     180.97 +/- 0.01       0.00 +/- 0.00     0.9474 +/- 0.0008
SERVER_FAILURE  ADAPTIVE              HEARTBEAT  20.039 +/- 2.788      63.605 +/- 17.944     180.97 +/- 0.01       0.00 +/- 0.00     0.9474 +/- 0.0008
Results written to results/2026-12-02T14-16-49_SERVER_FAILURE.csv
Wall-clock time: 0.4 s
```

An invalid value is named and the valid values are listed; nothing runs and the exit code is 2 (UI-4, NFR-U1):

```
$ java -jar target/adaptive-load-balancer.jar --strategy FASTEST
Unknown strategy 'FASTEST'. Valid values: ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE, ALL
```

The two monitors give the same latency and throughput here because the circuit breaker opens before either monitor detects the failure, so routing is the same; they differ in detection time and monitoring messages, which are in the CSV (§11.2).

# 11. External Interfaces

## 11.1 APIs

The runtime still uses only the Java SE 17 standard library. Table 11.1 adds the APIs PA3 uses to PA2 Table 11.1.

Table 11.1 — Java SE APIs used (additions in PA3).

| API | Used for |
|---|---|
| `java.util.SplittableRandom` | One seed split into the arrival, cost, routing and monitor-phase streams (PF-6) |
| `java.nio.file.Files`, `Path` | Creating the output directory and writing the CSV files in UTF-8 |
| `java.time.Clock`, `LocalDateTime` | Time stamp in the CSV file name and the console wall-clock time only; never in the CSV content |
| `java.util.OptionalDouble`, `Optional` | Empty detection/recovery cells; completed or failed run results |
| `java.lang` sealed interfaces and records | `ServerState` and its four states; `RunReport`, `RunSpec`, `HealthEvent` and other value types |

The public programming interfaces between components are listed in §6.2–6.4 and §6.5.5. The command line (§10) and the CSV files (§11.2) are the only interfaces to the user.

## 11.2 Output Files and Experiment Entry Point

**CSV files (UC-04 step 6, SRS §5.5.4).** One file per scenario, `<out>/<yyyy-MM-ddTHH-mm-ss>_<scenario>.csv` (hyphens instead of colons, which Windows does not allow). RFC 4180, UTF-8, comma separator, header row, CRLF line endings. Columns: `scenario, strategy, monitor, seed, requests, avg_ms, p50_ms, p95_ms, p99_ms, throughput_rps, succeeded, failed, timed_out, rejected, availability_pct, fairness, detection_ms, recovery_ms, failed_before_detection, monitoring_msgs`, then one `share_<backend>` per backend. Times have three decimals, rates and percentages two, fairness four; `detection_ms` and `recovery_ms` are empty when the run had no failure. The same configuration and seed give byte-identical files on any OS and locale (AT-13, AT-19).

**Experiments of SRS §5.5.3 (#89).** Started separately:

```
java -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments sweep [--seeds N] [--out DIR]
java -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments grid  [--seeds N] [--out DIR]
```

`sweep` runs SERVER_FAILURE with probe and heartbeat intervals of 0.25, 0.5, 1.0 and 2.0 s for all strategies and both monitors, and prints detection time and monitoring messages per simulated second. `grid` runs SERVER_FAILURE and BURST with circuit breaker on/off × retry on/off and prints failed requests, failed-before-detection and availability. Every variant gets its own CSV in the §5.5.4 format, for example `<timestamp>_SERVER_FAILURE_interval-250ms.csv` or `<timestamp>_BURST_breaker-off_retry-on.csv`. The committed campaign (`results/campaign/`, #97, #128) was produced this way.

## 11.3 Third-party Systems

There are still no third-party systems at runtime and no runtime dependency. Build and test tools: Apache Maven, JUnit Jupiter 5.11.4, JaCoCo 0.8.12 (line coverage gate ≥ 70 %, #74), GitHub Actions (Ubuntu and Windows × JDK 17 and 21), Python 3 for `tools/` (package graph check, campaign and timing scripts), and JMH 1.37 only in the optional `benchmarks` Maven profile (§12).

# 12. Performance Considerations

## 12.1 Performance Requirements

Both performance requirements are now measured (#90, `docs/evidence/90-performance.md`).

Table 12.1 — Performance requirements and measured values.

| NFR | Requirement | Target | Measured |
|---|---|---|---|
| NFR-P1 (AT-15) | A 1,000,000-request run of EQUAL completes within the time budget | Wall-clock ≤ 60 s | 1.036–1.149 s per strategy, including JVM start and CSV output (`tools/measure_runtime.py`, 512 MiB heap) |
| NFR-P2 (AT-16) | The strategy decision adds negligible cost per request | Mean `select()` ≤ 1 µs with 50 backends | 3.079 ns (Round Robin) to 653.459 ns (Weighted Round Robin) per call, JMH 1.37 |

Table 12.2 — JMH `select()` results with 50 candidates (mean ± error, ns/op) and 1,000,000-request run time.

| Strategy | `select()` ns/op | 1M requests (s) |
|---|---|---|
| ROUND_ROBIN | 3.079 ± 0.163 | 1.036 |
| WEIGHTED_ROUND_ROBIN | 653.459 ± 20.508 | 1.149 |
| LEAST_CONNECTIONS | 48.007 ± 2.959 | 1.082 |
| RANDOM | 4.861 ± 0.096 | 1.089 |
| ADAPTIVE | 444.829 ± 26.200 | 1.053 |

Method. JMH: one thread, three 1-second warm-ups, five 1-second measurements, two fresh JVM forks per strategy; each trial has its own strategy, seeded stream and bus, and the Adaptive strategy receives latency samples first. Health filtering, forwarding and events are outside this microbenchmark. Run time: each strategy separately, EQUAL, seed 42, polling. Machine: shared cloud Linux x86_64, AMD EPYC 9V74, OpenJDK 17.0.21, 4-core quota. On this machine the slowest 1,000,000-request run took 1.149 s of the 60 s budget. The slowest strategy mean was 653.459 ns of the 1,000 ns budget. The full-run timing is cloud evidence. The separate Windows laptop JMH run is recorded in the test report (AT-16).

Reproduce:

```
mvn clean verify
python3 tools/measure_runtime.py
mvn -Pbenchmarks -DskipTests package
java -jar target/adaptive-load-balancer-1.0.0-benchmarks.jar DispatchBenchmark -rf json -rff docs/evidence/90-jmh.json
```

## 12.2 Scalability and Optimization Strategies

The PA2 strategies still hold (single thread per run, no I/O on the request path, synchronous events, no real waiting). PA3 adds:

- **Candidate filter without copies.** `LoadBalancer.candidates` returns the registry's immutable list when every backend passes at full admission and copies only from the first excluded backend.
- **Lazy circuit cool-down.** `OpenState.refresh(now)` turns OPEN into HALF_OPEN when it is next asked; no timer event is scheduled per circuit.
- **Bounded memory per run.** Requests are generated one arrival ahead; each backend queues at most 100 requests; `LatencyRecorder` keeps only successful latencies and sorts once per report.
- **Fixed-duration runs.** SERVER_FAILURE and BURST stop accepting arrivals after 100 simulated seconds and drain the accepted requests, so a run's cost does not depend on `--requests`.
- **Monitoring cost is measured, not hidden.** `monitoring_msgs` counts every probe (request and reply) and heartbeat; the sweep reports messages per simulated second for each interval.

# 13. Error Handling and Logging

## 13.1 Exception Management

The three kinds of PA2 (SAO §10, ADR-08) still apply; PA3 adds the boundaries of UC-04 and UC-05.

- **Request failures are values.** Every request ends with one `Outcome`: SUCCESS, FAILED, TIMEOUT, REJECTED_NO_BACKEND, REJECTED_CIRCUIT_OPEN or REJECTED_QUEUE_FULL. Retry, the breaker and the metrics read these values; no exception is thrown on the request path (NFR-R2, AT-04).
- **Invalid command-line input → exit code 2.** `CliOptions.parse` throws `IllegalArgumentException` with a message that names the invalid value and lists the valid ones; `App` prints it on standard error and returns 2 before any run starts (UC-04 2a, AT-06, AT-22).
- **Output not writable → exit code 3.** If a CSV cannot be written, the summary is still printed, the error names the directory, and `App` returns 3 (UC-04 6a). `Experiments` uses the same codes.
- **A failing run does not stop the experiment.** `ScenarioRunner.runOne` catches any `RuntimeException` inside a run, returns a failed `RunResult` with the exception class and message, and the next run starts in a fresh simulation. Failed runs are left out of the means and listed under the summary table; the exit code stays 0 (UC-04 4a, NFR-R3, AT-22). A run that has not drained one simulated hour after its last arrival is failed the same way.
- **Invalid commands are logged, not thrown.** A command whose `execute` throws `IllegalArgumentException` (unknown backend id, UC-05 1a; slowdown factor ≤ 1; degrading a crashed server) changes nothing and is logged as rejected with the reason; the simulation continues.
- **Programming errors fail fast.** Records reject invalid values in their constructors (for example a `HealthEvent` with from = to, a negative time, a duplicate backend id), and `EventScheduler.schedule` rejects a time in the past.

Table 13.1 — Exit codes of `App` and `Experiments`.

| Code | Meaning | Use-case flow |
|---|---|---|
| 0 | Success; also when some runs failed (listed under the summary) | UC-04 main flow, 4a |
| 2 | Invalid option or value; nothing was run | UC-04 2a |
| 3 | Output directory not writable; summary printed | UC-04 6a |

## 13.2 Logging Mechanisms

- **CommandLog.** Every executed command of a run, PA2 strategy switches and UC-05 faults alike, adds exactly one `Entry(time, description, result, reason)`: for example `fail server S2`, `recover server S2`, `degrade server S2 x1.67`, with APPLIED, or REJECTED and the reason. A fault that changes nothing is logged as APPLIED with "(no effect: already CRASHED)" (UC-05 3a).
- **Failover log.** `FaultToleranceManager.failovers()` keeps every `HealthEvent` to DOWN in order (UC-03 step 6).
- **Console.** Progress lines, the summary table, failed runs with their message, the CSV paths and the wall-clock time; errors go to standard error. Wall-clock time never enters the CSV, so results stay reproducible.
- **CSV.** The CSV files are the permanent record of every completed run (§11.2).

## 13.3 Other Cross-Cutting Concerns

Table 13.2 — Cross-cutting concerns.

| Concern | How it is handled |
|---|---|
| Initialization and reset | `ScenarioRunner` builds a fresh object graph per run (servers, proxies, load balancer, monitor, metrics, bus, context); there is no static mutable state. The monitor is stopped and the collector closed at the end of each run. |
| Determinism | One seed per run, split into independent streams; the scheduler orders events by (time, sequence); the bus delivers synchronously in subscription order (PF-6, AT-13). |
| Memory management | All objects live for one run; per-backend queues are bounded at 100. |
| Concurrency | One thread per run; no locks (SAO §10). |
| Security | No sockets are opened at runtime and no runtime dependency is used; plugins and test dependencies are pinned (AT-21, `docs/evidence/96-extensibility-security.md`). |
| Internationalization | English text, `Locale.ROOT` numbers, UTF-8, CRLF in CSV on every OS (NFR-PO1, AT-19). |
| Built-in help | `--help` (UI-1); every error lists the valid values (NFR-U1). |
| Built-in test facilities | Seeds, the deterministic scheduler, `App.run` and `Experiments.run` returning exit codes, the `ScenarioRunner` test seam, the CommandLog and the failover log; see §14. |
