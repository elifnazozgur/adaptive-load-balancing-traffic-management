# 14. Design for Testability

Testability was one of the criteria used to choose the architecture style (§5.3). This section describes the design mechanisms that make the full system testable, the test levels, the acceptance tests of Plan §11 with their status on `main`, and the coverage gate. It updates PA2 SDD §14, which covered UC-02 only.

Authorship: Alime Feyza Şahin (`afeyza`), PA3 section #137. Package prefix below is `com.bil482.loadbalancer`. Class names and figures are taken from `main` after #150–#155; the PA2 section in `docs/sdd-sections/` is unchanged.

## 14.1 Testability Mechanisms

The PA2 mechanisms (discrete-event simulation, seeded streams, composition root, interfaces as seams, synchronous event bus, outcomes as values, CommandLog, fail-fast records) still apply. Table 14.1 lists the mechanisms the remaining use cases added or rely on most.

Table 14.1 — Testability mechanisms used by UC-01, UC-03 and UC-04.

| Mechanism | How it works | What it makes testable |
|---|---|---|
| Virtual time for every timer | Attempt timeouts, probe rounds, heartbeats, slow start, cool-down and UC-05 commands are scheduler events (ADR-02). | Detection and recovery times are exact values of a run: AT-07 and AT-10 compare them with fixed bounds, not with wall-clock tolerances. |
| One seed, split streams | ScenarioRunner splits the run seed into arrival, cost and routing streams, and a fourth stream for the monitor start phase (#128). | The same seed gives byte-identical CSV (AT-13); changing the monitor or strategy does not change the offered workload (MonitorStartPhaseTest). |
| `Backend` as the seam for wrappers | CircuitBreakerProxy and the test-only recording decorator implement the same interface as BackendServer. | `ScriptedBackend` scripts outcomes for the circuit tests; `AcceptanceHarness` records every dispatch the load balancer makes without changing production code. |
| Actual condition separate from observed health | UC-05 commands change the server's condition; only a monitor changes its `ServerState`. | Tests inject a crash at an exact time and measure when it is observed; AT-08 can define "after the DOWN event" precisely. |
| Every HealthEvent on a synchronous bus | Monitors publish each Figure 5.2 step; subscribers react before `publish` returns. | A test subscriber sees every transition in order (AT-10) and the pool view at each dispatch (AT-08). |
| `App.run(args, out, err, clock)` | `main` only passes the result of `run` to `System.exit`. | CLI tests check exit codes and both streams in-process (AT-06, AT-20, AT-22) with a fixed clock for file names. |
| Runner test seam | ScenarioRunner accepts the function that executes one RunSpec (package-private constructor). | AT-22 makes one run throw and checks that the other runs still execute real simulations. |
| Deadline comparisons | Heartbeat timeout and slow-start end compare `now >= start + window` instead of a difference of rounded times (#117, #128). | Boundary tests at one ulp before and at the deadline; recovery stays within 10.5 s for every phase. |

## 14.2 Test Levels

- Unit tests for every production class, named after the class (for example `HeartbeatHealthMonitorTest`). Each code issue was done only when its unit tests passed.
- Acceptance tests carry the AT ID of Plan §11 in their class name (for example `AT10HealthTransitionsTest`). They run complete simulations through `AcceptanceHarness`, `ScenarioRunner` or `App.run`, so they check the system at the boundary where the Plan states the criterion. Tests are written by a team member other than the author of the code they mainly check.
- Evidence files: criteria that need a separate measurement or an external setting are recorded in `docs/evidence/` (AT-15, AT-16, AT-18, AT-21) and the full campaign is replayed byte for byte by `tools/run_campaign.py`.
- Continuous integration: GitHub Actions runs `mvn -B verify` on every push and pull request on Ubuntu and Windows with JDK 17 and 21; the build fails below 70 % line coverage. One job also runs `tools/package_deps.py`, which fails on a package cycle (ADR-09). A pull request is merged when all builds pass and a teammate has approved it.

## 14.3 Acceptance Tests

Table 14.2 — Acceptance tests of Plan §11 and where each is checked on `main`.

| AT | Criterion (short) | Checked by | Status on `main` |
|---|---|---|---|
| AT-01 | Every response through the load balancer from a pooled backend | `AT01AllTrafficThroughTheBalancerTest` | Automated |
| AT-02 | Strategy correctness | `balancer.strategy.AT02StrategyCorrectnessTest` | Automated (PA2) |
| AT-03 | Failed first attempt succeeds on another backend; ≤ 3 attempts | `AT03RetryOnADifferentBackendTest` | Automated |
| AT-04 | All backends DOWN → 100 % REJECTED_NO_BACKEND, no exception | `AT04AllBackendsDownTest` | Automated |
| AT-05 | Runtime strategy switch | `command.AT05RuntimeStrategySwitchTest` | Automated (PA2) |
| AT-06 | Unknown name lists the five names; exit code 2 | `command.AT06InvalidStrategyNameTest`, `AT06InvalidStrategyExitCodeTest` | Automated |
| AT-07 | Detection ≤ 0.7 s (polling), ≤ 1.5 s (heartbeat) | #93 | Not yet on `main` |
| AT-08 | 0 requests to a backend after its DOWN event | `AT08NoTrafficToDownBackendTest` | Automated |
| AT-09 | Circuit breaker states and trial | #93 | Not yet on `main` |
| AT-10 | Figure 5.2 transitions; linear slow start; recovery ≤ 10.5 s | `AT10HealthTransitionsTest` | Automated |
| AT-11 | Availability ≥ 99 % in SERVER_FAILURE for every strategy | `AT11AvailabilityUnderServerFailureTest` | Automated |
| AT-12 | All scenarios run; CSV columns; one row per run | `AT12ExperimentCsvTest` | Automated |
| AT-13 | Byte-identical CSV for the same seed | `AT13ReproducibleCsvTest`; campaign replay | Automated |
| AT-14 | Mean and SD equal recomputed values (±0.001) | `experiment.AT14SummaryStatisticsTest` | Automated |
| AT-15 | 10⁶ requests in ≤ 60 s | `docs/evidence/90-performance.md` | Measured: 1.04–1.15 s per strategy |
| AT-16 | `select()` ≤ 1 µs with 50 backends | `docs/evidence/90-performance.md` (JMH) | Measured: 3–653 ns/op |
| AT-17 | ≥ 70 % line coverage; CI green; no package cycle | CI (`jacoco:check`, `package_deps.py`) | Enforced on every build (§14.4) |
| AT-18 | New strategy changes ≤ 2 production files | `docs/evidence/96-extensibility-security.md` | Measured: 2 files |
| AT-19 | Same CSV under tr-TR and en-US | `AT19CsvLocaleTest` | Automated |
| AT-20 | README command runs an experiment; `--help` lists every option | `AT20ReadmeCommandTest` | Automated |
| AT-21 | No open sockets; pinned dependencies; branch protection | `docs/evidence/96-extensibility-security.md` | Partly: protection blocked (§17.2) |
| AT-22 | 0 unhandled exceptions; a failing run does not stop the others | `AT22RobustnessTest`, `experiment.AT22FailingRunIsolationTest` | Automated |

Each automated test was checked against a deliberately broken version of the code during review: AT-08 fails when the candidate filter is removed, AT-10 when the slow-start ramp is not linear. The final pass/fail decision for every AT is made in #101 and recorded in the test report.

## 14.4 Coverage

Every build creates a JaCoCo report (`target/site/jacoco/index.html`), and `jacoco:check` fails the build below 70 % line coverage (AT-17, Project Definition SC5; #74). Table 14.3 shows the line coverage of `main` by package.

Table 14.3 — Line coverage on `main` (JaCoCo 0.8.12).

| Package | Classes | Lines covered / total | Line coverage | Branch coverage |
|---|---:|---:|---:|---:|
| (root) — `App`, `CliOptions` | 2 | 101 / 108 | 93.5 % | 88.5 % |
| `balancer` | 2 | 113 / 115 | 98.3 % | 96.6 % |
| `balancer.strategy` | 12 | 104 / 104 | 100.0 % | 100.0 % |
| `command` | 9 | 109 / 109 | 100.0 % | 98.1 % |
| `core` | 3 | 30 / 30 | 100.0 % | 100.0 % |
| `engine` | 6 | 123 / 123 | 100.0 % | 100.0 % |
| `experiment` | 17 | 405 / 442 | 91.6 % | 84.0 % |
| `health` | 6 | 166 / 166 | 100.0 % | 100.0 % |
| `metrics` | 7 | 257 / 259 | 99.2 % | 89.0 % |
| `resilience` | 8 | 107 / 107 | 100.0 % | 97.3 % |
| `server` | 5 | 122 / 123 | 99.2 % | 96.7 % |
| `server.state` | 6 | 54 / 54 | 100.0 % | 100.0 % |
| **Total** | **83** | **1691 / 1740** | **97.2 %** | **92.3 %** |

Line coverage is 97.2 %, well above the 70 % gate. The figures were measured on `main` at `6833c5b` by running all 74 test classes (555 test cases) with the JaCoCo 0.8.12 agent; the CI build applies the same JaCoCo version and fails if the total drops below 70 %. The lowest packages are `experiment` (91.6 %) and the root package (93.5 %): most uncovered lines are in `experiment.Experiments` (29 of 37 missed lines in the package): the sweep summary table and the paths for an unwritable directory and a failed run, which the tests check only through the main CLI. In the root package they are `App.main`, which only passes the result of `run` to `System.exit`, and the error texts for a missing value after `--scenario`, `--strategy`, `--monitor` or `--out`.

# 15. Deployment and Installation Design

The system is still a single Java program that runs on the user's computer. It needs no server, database, network connection or open port (SAO §8.3). PA3 replaces the PA2 demo with a command-line interface.

## 15.1 Environment Configuration

Table 15.1 — Required environment.

| Item | Requirement |
|---|---|
| Java | JDK 17 or newer. CI tests JDK 17 and 21 (Eclipse Temurin). |
| Build tool | Apache Maven 3.6.3 or newer |
| Operating system | Windows, macOS or Linux. CI tests Ubuntu and Windows. |
| Configuration | Command-line options only; no configuration file or environment variable. Defaults follow SRS §5.5.1 (Table 4.1 of §4). |
| Output | A writable directory for CSV files, `results/` by default (`--out`). |
| Encoding and locale | Sources and CSV are UTF-8; numbers use Locale.ROOT, so a Turkish-locale machine writes the same CSV (AT-19). |
| Optional tools | Python 3 for `tools/` (campaign replay, package check, runtime timing); a pinned Matplotlib environment for charts; Graphviz and python-docx for the SDD section builders. None is needed to build or run the simulator. |

## 15.2 Packaging and Dependencies

- Package: one JAR, `adaptive-load-balancer.jar`, with the main class `App` in its manifest.
- Runtime dependencies: none beyond the Java SE standard library.
- Test dependency: JUnit Jupiter (test scope only, not in the JAR).
- Benchmark profile: JMH 1.37 is enabled only by `mvn -Pbenchmarks`; it builds a separate benchmarks JAR and does not change the normal one.
- Every plugin version is fixed in `pom.xml`.

Table 15.2 — Build plugins.

| Plugin | Version | Purpose |
|---|---|---|
| maven-compiler-plugin | 3.13.0 | Compiles for Java release 17 |
| maven-surefire-plugin | 3.5.2 | Runs the JUnit tests |
| maven-jar-plugin | 3.4.2 | Builds the JAR and sets the main class |
| jacoco-maven-plugin | 0.8.12 | Coverage report and the 70 % line-coverage check |
| build-helper-maven-plugin | 3.6.0 | Adds the JMH sources (benchmarks profile only) |
| maven-shade-plugin | 3.6.0 | Builds the benchmarks JAR (benchmarks profile only) |

## 15.3 Installation and Running

```
git clone https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management.git
cd adaptive-load-balancing-traffic-management
mvn clean verify
java -jar target/adaptive-load-balancer.jar --scenario HETEROGENEOUS --strategy ALL --requests 100000 --seeds 5
```

The last line is the one command after the build that AT-20 checks: it runs all five strategies with five seeds, prints a mean ± sample SD summary and writes `results/<timestamp>_HETEROGENEOUS.csv`. `--help` lists every option. Exit codes are 0 (completed), 2 (invalid option, nothing runs) and 3 (output directory not writable, summary still printed). The monitoring-interval sweep and the breaker/retry grid use the second entry point `experiment.Experiments` (`sweep` or `grid`). The same build runs in GitHub Actions (`.github/workflows/ci.yml`) on every push and pull request.

# 16. Change Log

Changes to the design and to the Assignment 1 documents made during PA3, following the change process of the Project Plan (§9). CR-01–CR-04 are in the PA2 SDD.

Table 16.1 — Changes in PA3.

| ID | Date | Change | Affects | Reason |
|---|---|---|---|---|
| CR-05 | 2026-11-17 | The 0.2 s probe timeout of SRS §5.5.1 is kept as a parameter but not simulated: a backend answers or refuses at once. | SRS §5.5.1, SDD §6.5 | Simulated backends have no network delay; #80 |
| CR-06 | 2026-11-18 | The CLI replaces the PA2 demo main; the demo moves to the tests (`Uc02Demo`). | SDD §15, README | UC-04; agreed in #88 |
| CR-07 | 2026-11-18 | SERVER_FAILURE and BURST accept arrivals for 100 simulated seconds and ignore `--requests`; the other scenarios use the requested count. | SRS §5.5.2 scenarios, CLI help | Fixed fault timeline; #87 |
| CR-08 | 2026-11-18 | Sweep and grid get their own entry point `experiment.Experiments`; the main CLI keeps the options of SRS UI-1. | SRS UI-1, README | #89 |
| CR-09 | 2026-11-18 | In the interval sweep the heartbeat timeout scales to 3 × interval instead of staying at 1.5 s. | SRS §5.5.3 | A fixed timeout made every interval detect after 1.5 s; #124 |
| CR-10 | 2026-11-18 | Acceptance tests are assigned so that no member tests their own code; AT-07 moved from #92 to #93. | Project Plan §11 | Independent verification; PA3 issue plan |
| CR-11 | 2026-11-26 | The monitor starts at a seeded phase in [0, interval) from a fourth split stream; the first three streams are unchanged. | SRS PF-6, §5.5.1 | Probes coincided with the failure at t = 30 s; #128 |
| CR-12 | 2026-11-26 | Slow start ends when `now >= startedAt + 10 s` (deadline comparison), as the heartbeat timeout already did. | SDD §6.5 | Rounded probe times delayed recovery to 10.83 s; #128 |

Table 16.2 — Document versions.

| Version | Date | Description |
|---|---|---|
| 1.0 | 2026-11-08 | First version, submitted with Project Assignment 2 (UC-02) |
| 2.0 | 2026-12-05 | Full system (UC-01, UC-03, UC-03.1, UC-04, UC-05), submitted with Project Assignment 3 |

# 17. Future Work / Open Issues

## 17.1 Future Work

Every item of PA2 Table 17.1 is now implemented. Table 17.1 shows where each one went; Table 17.2 lists the work that remains.

Table 17.1 — PA2 future work, now done.

| PA2 item | Use case | Done in |
|---|---|---|
| Health states, polling and heartbeat monitors, HealthEvent | UC-03, UC-03.1 | #75, #80, #81, #82 |
| Circuit breaker proxy, fault-tolerance manager, retry policy | UC-01, UC-03 | #76, #83, #85 |
| Fault-injection commands (fail, recover, degrade) | UC-05 | #77 |
| Metrics, run report and CSV export | UC-04 | #78, #79, #86 |
| Command-line interface, scenario runner, multi-seed runs | UC-04 | #87, #88, #89 |
| Performance measurement with JMH | — | #90 |
| Automated package-cycle check | — | #74 |

Table 17.2 — Remaining future work.

| Item | How it would fit the design |
|---|---|
| Chain of Responsibility for request pre-processing (ADR-10) | A chain of handlers in front of the load balancer, each implementing `RequestHandler`; no change to routing or strategies. |
| Builder for scenarios (ADR-10) | A builder that produces the existing `Scenario` record; today the five scenarios are plain constants. |
| Time-bucketed metrics | A subscriber that counts outcomes per second; needed to test the temporal BURST hypothesis, which aggregate CSV rows cannot show (FINDINGS). |
| Simulated probe delay | A probe that answers after a delay and times out at 0.2 s, so that slow backends can also fail a probe (CR-05). |
| Strategy switch from the CLI | An option that schedules `SwitchStrategyCommand` during a run; UC-02 is supported in `SimulationContext` but not exposed by the CLI. |

## 17.2 Open Issues

- AT-07 and AT-09 are not on `main` yet (#93); until they merge, their criteria are covered only by unit tests (`HeartbeatHealthMonitorTest`, `CircuitBreakerProxyTest`) and by the campaign detection times.
- AT-21 is incomplete: branch protection on `main` could not be enabled because of a plan restriction of the private repository (#96). The review rule is kept by team practice.
- AT-15 and AT-16 were measured on a shared cloud machine, not a designated reference machine (`docs/evidence/90-performance.md`); #101 decides whether this is accepted.
- Five seeds per configuration give descriptive results only; FINDINGS makes no significance claim.
