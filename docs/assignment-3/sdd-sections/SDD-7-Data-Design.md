# 7. Data Design

This section covers the implemented request, fault/health and experiment data for UC-01, UC-03 (including UC-03.1) and UC-04, retaining UC-02 strategy replacement and UC-05 fault injection as supporting timeline behavior. The application is a single-JVM simulation: there is no persistent database or real network request schema. Records carry values; mutable queues, strategies, breakers and collectors belong to one fresh run.

Authorship: Umut Başer (`baseru`), PA3 section #134. Package prefix below is `com.bil482.loadbalancer`. The implementation baseline is the reviewed delivery stack through #146; runtime prerequisites #118–#124 are merged, while #125's small fixed-window throughput correction is included in the parent stack. This section is merged only after its parent PRs. The PA2 section in `docs/sdd-sections/` is unchanged. No §1–4 content or context diagram is edited by this issue.

## 7.1 Data Model

Figure 7.1 shows selected records and references; Table 7.1 supplies the wider data dictionary. Relationships represent stored values/references, not a database schema. Backend identifiers join records/events to the run-local registry; an event does not retain a mutable BackendServer object.

![Selected records and references](data-model-full-system.png)

Figure 7.1 — Full-system data model. Fields are excerpts; immutable configuration lists preserve declared order. A Scenario holds backend configurations and an ordered fault timeline. ExperimentConfig expands ScenarioType, strategy, monitor and seed choices into RunSpec values; RunResult carries either the report or an error.

Table 7.1 — Data dictionary and package ownership.

| Data / package | Stored values and meaning |
|---|---|
| `Request` / `core` | `id`, `arrivalTime` (s), `attempt` (starts at 1), `cost`. `nextAttempt()` preserves logical identity, original arrival and cost; latency includes retries. |
| `Response` / `core` | `request`, `outcome`, `servedBy` (nullable backend id), `completionTime` (s); `latency()` is completion minus original arrival. SUCCESS requires a backend id. |
| `Outcome` / `core` | SUCCESS, FAILED, TIMEOUT, REJECTED_NO_BACKEND, REJECTED_CIRCUIT_OPEN, REJECTED_QUEUE_FULL. These are normal routing results, not programming exceptions. |
| `ServerConfig` / `server` | Unique backend `id`, positive `capacity` (req/s), positive routing `weight`. Capacity is service rate, not worker count. |
| `Scenario` / `experiment` | `name`, ordered `backends`, `arrivals` (RateProfile), `cost` (CostModel), ordered `timeline`, optional `duration` (s). Fixed duration ignores the requested count. |
| `TimelineEvent` / `experiment` | `time` (s), `action` (FAIL, RECOVER, DEGRADE), `backendId`, `slowdownFactor`; the runner maps plain data to UC-05 commands. It is not an observed-health event. |
| `ExperimentConfig` / `experiment` | Distinct nonempty ordered lists `scenarios`, `strategies`, `monitors`, `seeds`; `requests`; `parameters`. Its Cartesian product defines run order. |
| `SimulationParameters` / `experiment` | Probe/heartbeat intervals and timeouts, request timeout, queue limit, max retries, breaker configuration, slow-start window/admission factors, EWMA alpha and default seed count. Table 7.2 gives the defaults. |
| `RunSpec` / `experiment` | One `scenario`, `strategy`, `monitor`, `seed`, `requests`, `parameters`, plus `circuitBreaker` and `retry` flags for the grid. |
| `RunResult` / `experiment` | `spec` and exactly one of `Optional<RunReport> report` or `Optional<String> error`. A failed run produces an error message, not a fabricated CSV row. |
| `HealthEvent` / `health` | `backend`, `from`, `to`, `time` (s). One observed HealthStatus transition; a probe can publish two same-time events when a recovery-window completion and degradation coincide. |
| `RequestCompletedEvent` / `health` | `time`, nullable `backendId`, end-to-end `latency` (s), final `outcome`. Published once per logical request; intermediate retry attempts are excluded. |
| `StrategyChangedEvent` / `health` | Transition time and old/new strategy names, delivered synchronously to observers. |
| `RunReport` / `metrics` | Configuration labels, seed/request count, latency mean/percentiles, successful throughput, conserved outcome counts, availability, fairness, optional fault timings, failure/monitoring counters, ordered `backendShares`. It is an immutable snapshot, not a mutable collector. |
| `CommandLog.Entry` / `command` | `time` (s), readable `description`, `result` (APPLIED/REJECTED), nullable rejection `reason`. Entries retain execution order; the exposed list is unmodifiable. |

The actual `OperatingCondition`, observed `HealthStatus` (HEALTHY/DEGRADED/DOWN/RECOVERING) and `CircuitStatus` (CLOSED/OPEN/HALF_OPEN) are separate concepts. A UC-05 crash changes operating condition; the monitor later publishes an observed transition. A recovery event resets the breaker through FaultToleranceManager. The routing pool, trial-in-flight flag and admission ramp remain run-local mutable state, not fields added to Request or HealthEvent.

Table 7.2 — SRS §5.5.1 defaults represented by SimulationParameters.

| Field | Default and unit |
|---|---|
| `probeInterval` | 0.5 s |
| `probeTimeout` | 0.2 s in the SRS. Simulated probes return immediately. |
| `heartbeatInterval`, `heartbeatTimeout` | 0.5 s and 1.5 s |
| `requestTimeout` | 2 s per attempt |
| `queueLimit`, `maxRetries` | 100 waiting requests; 2 additional attempts |
| `circuitBreaker` | CircuitBreakerConfig: `failureThreshold=5`, `coolDown=2.0` s |
| `slowStartWindow` | 10 s |
| `degradedAdmission` | 0.5 |
| `recoveringInitialAdmission` | 0.1, rising to 1.0 |
| `ewmaAlpha` | 0.2 |
| `seedsPerConfiguration` | 5 |

These values do not imply a generic CLI override for every field: the CLI exposes scenario/strategy/requests/seeds/monitor/out/help. Several domain algorithms read their shared class constants; DEFAULTS reads those same constants. The sweep explicitly replaces probe and heartbeat intervals and sets heartbeatTimeout to three times interval (0.75/1.5/3/6 s). The grid uses RunSpec's breaker/retry flags. It does not turn a timeout into a breaker-counted failure.

## 7.2 Data Storage and Output

### 7.2.1 Run-local state and logs

Each run owns a clock, stable event queue, backend queues and callbacks, strategy state, event subscriptions, breaker state, command log and metrics. Immutable input records can be reused, but mutable components and random streams cannot. EventScheduler orders actions by (simulation time, insertion sequence). Backend queues are FIFO with one in-service request plus at most 100 waiting requests.

CommandLog appends APPLIED or REJECTED after command execution. Rejection records carry a reason, and equal-time commands follow insertion order. The current ScenarioRunner creates the log internally; it does not serialize entries into CSV or expose the log in RunResult. HealthMetrics separately records actual failure/restart ground truth and observed detection/recovery times. Its fault timings summarize completed observations; absent or incomplete timings stay empty.

A timeout settles the load-balancer attempt once. A late backend completion is ignored by the load balancer but still releases its backend connection; the timed-out backend work is not cancelled by the current contract. At most two retries use other, untried candidates. Only the final logical outcome reaches the client and RequestCompletedEvent/metrics.

### 7.2.2 CSV schema

CsvExporter writes UTF-8 without a byte-order mark, comma separators, quoted/escaped fields when necessary, a header, CRLF records and one row per successful RunResult. Its output follows SRS §5.5.4. One file contains one scenario with a stable backend set; mixed scenarios/backend order are rejected. Normal filenames are `results/<timestamp>_<scenario>.csv`, with `yyyy-MM-dd'T'HH-mm-ss` timestamp format for Windows-safe names. `--out` changes the directory. Timestamp timezone is the JVM default; it does not enter CSV cells.

Table 7.3 — CSV columns in exact order; backend columns follow configured backend order.

| Columns | Type, unit and representation |
|---|---|
| `scenario`, `strategy`, `monitor` | Text configuration labels. |
| `seed`, `requests` | Integer seed and number of final logical outcomes. |
| `avg_ms`, `p50_ms`, `p95_ms`, `p99_ms` | Successful-request latency in ms, 3 decimals; percentiles use nearest rank. |
| `throughput_rps` | Successful requests per simulated second, 2 decimals, including drain time. In the parent correction, fixed runs use at least the full 100 s horizon. |
| `succeeded`, `failed`, `timed_out`, `rejected` | Integer final outcome counts; their sum equals `requests`. Rejected combines the three rejection outcomes. |
| `availability_pct` | 100 × succeeded / all outcomes, 2 decimals (zero for an empty report). |
| `fairness` | Jain index of capacity-normalized backend outcome load, 4 decimals. |
| `detection_ms`, `recovery_ms` | Optional timing means in ms, 3 decimals; empty when no completed observation exists. Recovery ends at full observed admission. |
| `failed_before_detection`, `monitoring_msgs` | Integer counters. The former counts final attributable failures in the ground-truth/observed-DOWN interval; retries can hide failed attempts from this logical-outcome count. |
| `share_S1` … `share_Sn` | 100 × all final outcomes attributed to that backend / all outcomes, 2 decimals. Intermediate attempts are excluded; unrouted rejections can make shares sum below 100%. |

The five predefined scenarios have three backends, so their files contain 20 fixed columns plus share_S1/share_S2/share_S3 (23 total). Numeric formatting uses Locale.ROOT. Successful latency alone does not describe availability; rejected/failed/timed-out requests are counted separately.

### 7.2.3 Results layout and persistence boundary

The simulator persists CSVs, not backend queues, scheduler actions, circuit state or CommandLog. The console prints progress, mean ± sample SD across seeds and wall-clock duration; wall-clock duration is never a CSV cell. Unexpected run exceptions are listed as FAILED run entries, and remaining runs continue. A nonzero output-path error returns exit 3 after the summary; invalid options return exit 2 without runs. Individual failed runs may coexist with process exit 0, so campaign validation checks expected rows as well.

The committed campaign uses `results/campaign/base/`, `sweep/` and `grid/`, with console transcripts and a manifest containing exact source/JAR provenance and CSV hashes. Base files cover the five scenarios; sweep files append interval labels to the scenario filename; grid files append breaker/retry policy labels. `results/charts/` and `results/FINDINGS.md` are derived analysis, not another simulator storage format. The parent campaign contains 250 base + 200 sweep + 200 grid runs, seeds 42–46, and a byte-identical full replay. It was regenerated after the independent monitor-phase correction; all 650 offered request counts remained unchanged. Root-level ad-hoc CSVs are ignored by Git; the curated campaign subdirectories are committed explicitly.

## 7.3 Data Flow Across Use Cases

![Configuration, requests, health events and report output](data-flow-full-system.png)

Figure 7.2 — Full-system value/event flow. EventBus delivery and callbacks occur on the same simulation thread; the diagram shows data dependencies, not network connections.

UC-04 validates CLI values into ExperimentConfig, expands ordered ScenarioType × StrategyType × MonitorType × seed combinations and creates a fresh graph for each RunSpec. Lists preserve configured order and seed varies fastest. A run seed is split, in order, into independent arrival, cost and routing streams. A fourth split stream chooses the selected monitor's start phase uniformly in [0, its interval), avoiding alignment with the fixed failure timeline without changing the first three streams. The same seed supplies a paired phase fraction across detector types and intervals. Changing a strategy or monitor does not consume the arrival/cost streams or change the offered workload.

For UC-01, WorkloadGenerator creates an immutable Request. LoadBalancer filters by observed health, circuit admissibility and seeded admission sampling, delegates selection to its active Strategy and forwards through CircuitBreakerProxy to BackendServer. Failure/refusal/timeout may create nextAttempt(), retaining original identity/time/cost and excluding tried backend ids. Exactly one final Response and RequestCompletedEvent are produced. MetricsCollector records successful latency plus all final outcome counters; Adaptive consumes successful final completion notifications.

For UC-05, plain TimelineEvent values become FailServerCommand, RecoverServerCommand or DegradeServerCommand. The runner schedules failure ground truth immediately before the crash command and restart ground truth immediately after recovery, with stable same-time insertion order. Actual operating condition remains independent from observed HealthStatus. UC-03 monitors publish HealthEvent to the load balancer, FaultToleranceManager and metrics; UC-03.1 uses DOWN → RECOVERING and the slow-start ramp before full recovery is observed.

UC-02 remains a timeline operation: SwitchStrategyCommand validates through StrategyType, creates a fresh algorithm, removes the previous listener, replaces it and publishes StrategyChangedEvent. In-flight requests retain their originally selected backend; arrivals strictly after the switch use the new strategy, and equal-time arrivals follow event insertion order.

After the arrival window/count and drain complete, MetricsCollector creates RunReport. RunResult holds that snapshot or a run error. CsvExporter serializes completed reports in stable run order; Summary groups scenario × strategy × monitor and computes the mean and sample SD across seeds. A single-seed SD is zero. All of these boundaries are in-process Java contracts.

## 7.4 Validation and Determinism

Table 7.4 — Principal validation boundaries.

| Boundary | Guarantee |
|---|---|
| Request / Response | Nonblank ids, positive finite cost, finite nonnegative original arrival, positive attempt; response completion is finite and not earlier than arrival. nextAttempt checks overflow. |
| Scenario / TimelineEvent | Nonempty backends with distinct ids; ordered timeline; known target ids; finite nonnegative event times; DEGRADE factor >1, otherwise 1. Fixed duration is positive and finite. |
| ExperimentConfig / RunSpec | Required references; distinct nonempty lists; 1–1,000,000 requested arrivals. Parameters validate positive finite timing fields, nonnegative retries, positive queue/seed counts and fractions in (0,1]. |
| HealthEvent | Required backend/statuses, nonblank id, distinct from/to, nonnegative non-NaN time; scheduler-generated event times are finite. |
| RunResult / RunReport | Exactly one report/error; nonnegative finite metrics and counts; outcome sum equals requests; availability ≤100 and fairness ≤1; ordered immutable backend-share map. |
| CsvExporter | One scenario and stable backend ids/order per file; safe scenario filename characters; UTF-8, fixed decimals and escaping; file I/O errors returned to the CLI boundary. |
| Repeated runs | Fresh mutable objects and independent seeded streams, stable event/list/backend/run order, no wall time in metrics, Locale.ROOT formatting. Filename timestamps can differ while CSV bytes stay identical. |

The request limit bounds configured arrivals, not the total number of backend attempts including retries. Fixed scenarios accept arrivals before t=100 s and then drain accepted work. The workload/event queues are not persisted for restart. There is no database transaction or cross-process concurrency protocol.

## 7.5 Traceability

| Requirement / use case | Data and implementation evidence |
|---|---|
| UC-01 / PF-1 / PF-4 | core.Request/Response/Outcome; balancer.LoadBalancer and RetryPolicy; resilience.CircuitBreakerProxy; per-attempt timeout and final-outcome event. |
| UC-03 / UC-03.1 | health.HealthEvent and monitor counters; server.state health states; metrics.HealthMetrics ground truth/timing; resilience.FaultToleranceManager. |
| UC-04 / PF-5 / PF-6 | experiment.Scenario/TimelineEvent/ExperimentConfig/SimulationParameters/RunSpec/RunResult/ScenarioRunner; metrics.RunReport/CsvExporter; experiment.Summary. |
| UC-02 / UC-05 | command.ScheduledCommand/CommandLog and concrete commands; health.StrategyChangedEvent; engine.EventScheduler insertion order. |
| SRS §5.5.1 / §5.5.4 | Tables 7.2/7.3; parameter defaults, ordered CSV columns, explicit units and precision, results directory conventions. |
| NFR-R1 / NFR-PO1 | AT13ReproducibleCsvTest, AT19CsvLocaleTest and full campaign replay in the parent stack; timestamp-independent content comparison. |

Figure sources are `data-model-full-system.mmd` and `data-flow-full-system.mmd`. Editable DOT layouts and PNG/SVG previews are also retained. The build helper regenerates previews with Graphviz from those equivalent DOT layouts and constructs the DOCX from this section's Markdown using the PA2 §7 styles. Final SDD assembly (#138) remains separate and depends on all section issues; this section does not author the paused #130 content.
