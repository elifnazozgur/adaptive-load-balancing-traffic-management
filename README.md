# Adaptive Load Balancing and Fault-Tolerant Traffic Management System

A deterministic Java simulation for comparing load-balancing strategies, health
monitoring and resilience under controlled workloads. Backends and requests are
simulated; no real HTTP/TCP service is required.

Course project for **BIL 482/582 Design Patterns**, TOBB ETÜ, Fall 2026.
The CLI replaces the PA2 demo entry point. The historical demo remains in
[src/test/java/com/bil482/loadbalancer/Uc02Demo.java](src/test/java/com/bil482/loadbalancer/Uc02Demo.java).
The historical PA2 contribution matrix is [docs/TASK_MATRIX.md](docs/TASK_MATRIX.md).
The separate [PA3 task matrix](docs/assignment-3/TASK_MATRIX.md) records the full-system implementation, SDD sections and test-report ownership (#143).

## Build and run

Install **JDK 17 or newer** and **Maven 3.6.3 or newer**. From the repository root:

```sh
mvn clean verify
java -jar target/adaptive-load-balancer.jar --scenario HETEROGENEOUS --strategy ALL --requests 100000 --seeds 5
```

The second line is one command after the build: it runs all five strategies, prints
progress and a mean ± sample-standard-deviation summary, and writes a scenario CSV
under `results/`. The simulator has no third-party runtime dependencies, database or
service setup. Linux/Windows × Java 17/21 are checked by GitHub Actions.

For a short first run and the complete option reference:

```sh
java -jar target/adaptive-load-balancer.jar --scenario EQUAL --strategy ROUND_ROBIN --requests 1000 --seeds 1
java -jar target/adaptive-load-balancer.jar --help
```

## Command-line options

Names are case-insensitive. Options accept `--name value` or `--name=value`.
An option may appear once.

| Option | Allowed values | Default |
|---|---|---|
| `--scenario` | `EQUAL`, `HETEROGENEOUS`, `HOT_SPOT`, `SERVER_FAILURE`, `BURST`, `ALL` | `EQUAL` |
| `--strategy` | `ROUND_ROBIN`, `WEIGHTED_ROUND_ROBIN`, `LEAST_CONNECTIONS`, `RANDOM`, `ADAPTIVE`, `ALL` | `ALL` |
| `--requests` | Integer 1–1,000,000 for each non-fixed run | `100000` |
| `--seeds` | Integer 1–1000; seeds start at 42 and increase by one | `5` |
| `--monitor` | `POLLING`, `HEARTBEAT`, `ALL` | `POLLING` |
| `--out` | Writable output-directory path; created if missing | `results` |
| `--help` | Prints options, values, defaults and exit codes | — |

`ALL` takes the Cartesian product of the selected scenarios, strategies, monitors
and seeds. SERVER_FAILURE and BURST always accept arrivals for **100 simulated
seconds** and then drain accepted requests; `--requests` is ignored for them, with
a console note. Other scenarios finish after the requested workload completes.

Exit codes are 0 for a completed invocation, 2 for invalid options (nothing runs)
and 3 for an unwritable output destination (the summary still prints). Individual
simulation exceptions appear as `FAILED run:` entries and remaining runs continue;
the invocation may still return 0. The full-campaign tool below validates that every
expected run produced a row, in addition to checking the process exit code.

## Output and reproducibility

Each scenario gets `results/<timestamp>_<SCENARIO>.csv`, with one row per run.
`--out` changes the directory. Timestamps use the JVM's default timezone; for explicit
Istanbul timestamps place `-Duser.timezone=Europe/Istanbul` before `-jar`.

The CSV is UTF-8 with a comma separator, period decimal separator, header and CRLF
records. It contains scenario/strategy/monitor, seed/request count, successful
latency mean/P50/P95/P99 in milliseconds, successful throughput, final outcome counts,
availability, capacity-normalized fairness, detection/recovery times, failed-before-
detection count, monitoring-message count and backend shares. Backend shares count
all final outcomes attributed to that backend, not intermediate retry attempts.
Fault timings are empty when no failure occurred. Times have three decimals, rates
and percentages two, and fairness four. Wall-clock run time appears only on the console.

Fresh simulations split each seed into independent arrival, request-cost and routing
streams. A fourth independent stream chooses the monitor start phase in [0, interval),
avoiding alignment with a scenario's fixed failure time without changing those three
streams. Repeating options/seeds reproduces CSV contents across locales; output
filenames can differ because they include the start time.

The committed full campaign and charts are in:

- [results/README.md](results/README.md): exact commands, 650-run matrix and full replay evidence.
- [results/campaign/manifest.json](results/campaign/manifest.json): source/JAR provenance and all 17 CSV hashes.
- [results/FINDINGS.md](results/FINDINGS.md): all five prior hypotheses assessed, plus sweep/grid figures and measurement limits.

Reproduce all runs and replay them byte for byte using Python 3 (standard library only):

```sh
python3 tools/run_campaign.py --out results/reproduced --verify-replay
```

The destination must be new or empty. Plot regeneration uses the separately pinned
Python environment described in [results/FINDINGS.md](results/FINDINGS.md#reproduce-charts).

## Sweep and breaker/retry grid

These use a separate entry point so the main CLI retains its documented options:

```sh
java -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments sweep --seeds 5 --out results/sweep
java -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments grid --seeds 5 --out results/grid
```

The sweep runs SERVER_FAILURE at 0.25/0.5/1/2-second polling and heartbeat intervals,
with five strategies and both detectors. Heartbeat timeout scales at 3× interval.
The grid crosses breaker on/off with retry on/off for SERVER_FAILURE and BURST,
using polling and the same seeds. Both default to five seeds and `results`; each
variant has its own CSV so interval and policy choices are identifiable.

## Tests, coverage and performance

```sh
mvn test
mvn verify
```

Acceptance tests carry their AT identifier in the class name. `verify` packages the
JAR and generates [target/site/jacoco/index.html](target/site/jacoco/index.html).
The current acceptance evidence includes AT-12/13/14/19 in
[docs/evidence/94-experiment-csv.md](docs/evidence/94-experiment-csv.md).

AT-15 times whole one-million-request processes; AT-16 measures `select()` with 50
backends. To reproduce these optional measurements (Python 3 needed for the timing tool):

```sh
python3 tools/measure_runtime.py
mvn -Pbenchmarks -DskipTests package
java -jar target/adaptive-load-balancer-0.1.0-SNAPSHOT-benchmarks.jar DispatchBenchmark -jvmArgs '-Xms128m -Xmx512m' -rf json -rff docs/evidence/90-jmh.json
```

JMH 1.37, its annotation processor and packaging plugins are pinned and only enabled
by the benchmark profile. JMH uses a local control socket between measurement JVMs.
The normal simulator JAR needs only Java SE. Machine details, raw results, commands
and reference-machine limitations are in
[docs/evidence/90-performance.md](docs/evidence/90-performance.md).
Build normally again with `mvn clean verify` after using the benchmark profile.

AT-18's two-file dummy-strategy experiment and AT-21's runtime/dependency inspection
are in [docs/evidence/96-extensibility-security.md](docs/evidence/96-extensibility-security.md).
**AT-21 remains incomplete:** GitHub reported `main` unprotected and a plan restriction
for rulesets. A repository owner must resolve protection; this documentation does not
claim it is enforced. The inspection also distinguishes transient JVM socket probes
from application network endpoints. Issue #96 stays open for that external action.

## Use cases, patterns and architecture

| Use case | Behavior | Main patterns |
|---|---|---|
| UC-01 | Filter candidates, select a backend, retry/timeout and complete once | Strategy, Proxy, State |
| UC-02 | Change the strategy on the simulation timeline | Strategy, Factory Method, Command, Observer |
| UC-03 / UC-03.1 | Observe failures/degradation and ramp recovery admission | Observer, State, Proxy |
| UC-04 | Build fresh seeded runs, execute scenarios, export/compare reports | Command, Observer, Factory Method |
| UC-05 | Inject fail/recover/degrade commands | Command |

The circuit breaker combines State and Proxy; Builder and Chain of Responsibility
remain outside scope. The application is a layered modular monolith with an internal
synchronous event bus:

| Layer | Components |
|---|---|
| Control | C1 Experiment Control: CLI, runner and commands |
| Traffic and resilience | C2 Traffic Management, C4 Health Monitoring, C5 Resilience |
| Domain | C3 Backend Cluster |
| Infrastructure | C6 Simulation Engine, C7 Metrics and Reporting |

## Repository and conventions

- `src/main/java/`: production packages; `src/test/java/`: unit and AT acceptance checks.
- `src/jmh/java/`: optional dispatch benchmark; `tools/`: reproduction/analysis utilities.
- `docs/evidence/`: issue-specific validation; `docs/sdd-sections/`: historical PA2 SDD sections.
- `docs/assignment-3/`: PA3 section sources, the separate task matrix and later assembled deliverables.
- `docs/assignment-1/`: Project Definition, Plan, SRS, Architecture and Pattern Mapping.
- `results/`: full campaign, provenance, charts and findings.

Use `<issue>-<short-name>` branches, one PR per issue and issue-referencing commits.
Each PR needs teammate review before merging. Stacked PRs name their parent and merge
order; retarget to `main` after the parent merges. GitHub protection is an outstanding
administrative check, not a reason to bypass the review policy.

Traceability comments use `// UC-02 step 4` where that step executes. Classes with a
pattern role describe its name/role, intent, motivation, improvement and measurable
benefit. A new strategy should require at most two production files; a new listener
should require no publisher changes. Follow existing source comments and tests.

The PA2 Software Design Document is available as
[docs/SoftwareDesignDocument.pdf](docs/SoftwareDesignDocument.pdf) and
[docs/SoftwareDesignDocument.docx](docs/SoftwareDesignDocument.docx). The full-system PA3 SDD sections and assembly are tracked in #130–#138; the PA2
documents and task matrix stay unchanged. See the [PA3 matrix](docs/assignment-3/TASK_MATRIX.md)
for contribution/status details. The final report remains tracked in #102. Release/presentation work remains tracked in
#103/#104.

## Team

| Member | GitHub | Role |
|---|---|---|
| Alime Feyza Şahin | `afeyza` | Requirements and quality |
| Elif Naz Özgür | `elifnazozgur` | Project and architecture |
| Umut Başer | `baseru` | Simulation and metrics |
