# Acceptance campaign and go / no-go

Issue #101; Plan §11 acceptance procedure, D4; Project Definition SC1–SC6.

Release candidate: `main` at `152f0e9` (after #158 and #160–#166), 3 December 2026.
First run: `6833c5b`, 27 November 2026 (conditional GO, AT-07 and AT-09 Blocked); see
the Change log at the end.
The per-test report rows for PA3 are recorded separately in the Excel test report
(#139–#142); this file records the run of AT-01–AT-22 and the team decision.

## How the tests were run

- **Automated acceptance tests.** All 76 test classes of `main` (561 test cases,
  unit and acceptance) were run with `mvn -B clean verify` on Windows 10, JDK 17.0.1,
  Maven 3.9.11, with the JaCoCo 0.8.12 agent. All passed. The same tests run in CI on
  every push (Ubuntu and Windows, JDK 17 and 21); the CI build of `152f0e9` passed on
  all four configurations.
- **Coverage and modularity.** Line and branch coverage from the JaCoCo report of that
  run; package graph from `python3 tools/package_deps.py`.
- **Campaign values.** Detection, recovery and availability bounds were also read from
  the committed 650-run campaign (`results/campaign/`, #128), which uses the same code.
- **Measurements.** AT-15, AT-18 and AT-21 are recorded in the evidence files named
  below. AT-16 was repeated on a physical laptop for #142
  (`docs/evidence/142-jmh-windows.json`).

## Results

| AT | Criterion (Plan §11) | Evidence | Measured on the release candidate | Result |
|---|---|---|---|---|
| AT-01 | 100 % of responses through the load balancer from a pooled backend | `AT01AllTrafficThroughTheBalancerTest` | SERVER_FAILURE and BURST, 5 strategies × 2 monitors: every request one response, every serving backend in the pool | Pass |
| AT-02 | RR ±1, WRR ±1 %, LC, Random, Adaptive behaviour | `AT02StrategyCorrectnessTest` | All checks pass | Pass |
| AT-03 | Failed first attempt succeeds on another backend; ≤ 3 attempts | `AT03RetryOnADifferentBackendTest` | 50 runs; no retry to a tried backend; every retried request succeeds elsewhere | Pass |
| AT-04 | All DOWN → 100 % REJECTED_NO_BACKEND, no exception | `AT04AllBackendsDownTest` | > 1 000 requests after the last DOWN event, all rejected; no exception | Pass |
| AT-05 | Runtime switch at t = 30 s | `AT05RuntimeStrategySwitchTest` | 0 requests after t by the old strategy; 0 lost; log entry present | Pass |
| AT-06 | Unknown name lists the 5 names; exit code 2 | `AT06InvalidStrategyNameTest`, `AT06InvalidStrategyExitCodeTest` | 5 invalid names × 2 option forms: exit 2, all names listed, nothing run | Pass |
| AT-07 | Detection ≤ 0.7 s polling, ≤ 1.5 s heartbeat | `AT07FailureDetectionBoundTest` (#158) | 5 strategies × 2 monitors × seeds 42–46: every detection within its bound; campaign max 442.858 ms polling, 1 442.858 ms heartbeat | Pass |
| AT-08 | 0 requests to a backend after its DOWN event | `AT08NoTrafficToDownBackendTest` | 50 runs: 0 violations | Pass |
| AT-09 | 5 failures → OPEN; 0 forwarded while OPEN; trial after 2 s; success → CLOSED | `AT09CircuitBreakerTest` (#158) | 4 tests: 5 consecutive failures open the circuit, 0 requests forwarded while OPEN, one trial after 2 s closes it, a failed trial reopens it; through the load balancer every client request still succeeds | Pass |
| AT-10 | Figure 5.2 transitions; linear slow start; recovery ≤ 10.5 s | `AT10HealthTransitionsTest` | All 7 transitions seen, no other; admission 0.1 + 0.09 k; max recovery 10 442.858 ms | Pass |
| AT-11 | Availability ≥ 99 % in SERVER_FAILURE for every strategy | `AT11AvailabilityUnderServerFailureTest` | 100.00 % for every strategy and both monitors | Pass |
| AT-12 | All scenarios run; CSV columns of SRS §5.5.4; one row per run | `AT12ExperimentCsvTest` | 5 scenarios; all 23 columns; one row per run | Pass |
| AT-13 | Byte-identical CSV for the same seed | `AT13ReproducibleCsvTest`; campaign replay (`results/README.md`) | All 17 campaign CSVs byte-identical on replay | Pass |
| AT-14 | Mean and SD equal recomputed values (±0.001) | `AT14SummaryStatisticsTest` | Within ±0.001 | Pass |
| AT-15 | 10⁶ requests in ≤ 60 s | `docs/evidence/90-performance.md` | 1.036–1.149 s per strategy | Pass, with the machine note below |
| AT-16 | `select()` ≤ 1 µs with 50 backends | `docs/evidence/90-performance.md`, `docs/evidence/142-jmh-windows.json` (JMH) | Cloud: 3.079–653.459 ns/op; laptop: 7.7–745.2 ns/op (highest upper bound 862.3 ns) | Pass |
| AT-17 | ≥ 70 % line coverage; CI green; no package cycle | JaCoCo, CI, `tools/package_deps.py` | 97.2 % line, 92.3 % branch; 4/4 CI builds green; 12 packages, no cycle | Pass |
| AT-18 | New strategy changes ≤ 2 production files | `docs/evidence/96-extensibility-security.md` | 2 production files | Pass |
| AT-19 | Same CSV under tr-TR and en-US | `AT19CsvLocaleTest` | Identical CSV | Pass |
| AT-20 | README command runs an experiment; `--help` lists every option | `AT20ReadmeCommandTest` | Command read from README.md; exit 0, summary printed; 7 options listed | Pass |
| AT-21 | No open sockets; pinned dependencies; branch protection | `docs/evidence/96-extensibility-security.md` | No application socket; dependencies pinned; protection could not be enabled | **Partial** — protection blocked by the repository plan (#96) |
| AT-22 | 0 unhandled exceptions; a failing run does not stop the others | `AT22RobustnessTest`, `AT22FailingRunIsolationTest` | 100-run matrix and 20 invalid inputs: 0 exceptions; 4 of 5 runs complete after an injected failure | Pass |

**Summary:** 21 Pass, 1 Partial (AT-21).

## Known issues

1. **AT-21 branch protection.** `main` is unprotected because the repository plan does
   not allow protection rules (#96). The review rule is kept by team practice: every
   merged PR has a teammate's approval.
2. **Reference machine for AT-15.** The run time comes from a shared cloud machine,
   not a designated reference machine; it is more than 50× below the target (1.15 s
   against 60 s), so the team accepts it as evidence for PA3. AT-16 was also measured
   on a physical laptop and stays below 1 µs there.

## Success criteria (Project Definition)

| SC | Target | Status |
|---|---|---|
| SC1 Features F1–F7 accepted | 7 / 7 | 7 / 7 |
| SC2 AT-01–AT-22 pass | 100 % | 21 / 22 Pass; 1 Partial (AT-21) |
| SC3 Availability in SERVER_FAILURE | ≥ 99 % | 100.00 % (AT-11) |
| SC4 Same seed, identical CSV | 100 % | 100 % (AT-13, 17 of 17 campaign files) |
| SC5 Line coverage | ≥ 70 % | 97.2 % |
| SC6 Use cases traced | 4 / 4 | Reviewed in #144 |

## Decision

**GO** for the PA3 delivery. No acceptance test fails on the release candidate, and
AT-07 and AT-09 now pass (#158). AT-21 and the AT-15 reference-machine note remain
known issues for the final delivery (#104).

Recorded by Alime Feyza Şahin (`afeyza`). The decision takes effect when a teammate
approves this PR.

## Change log

| Date | Commit | Change |
|---|---|---|
| 27 Nov 2026 | `6833c5b` | First run: 19 Pass, 2 Blocked (AT-07, AT-09: acceptance tests not yet on `main`), 1 Partial; conditional GO (#157) |
| 3 Dec 2026 | `152f0e9` | Rerun after #158: AT-07 and AT-09 Pass; AT-16 repeated on a laptop (#142); GO |
