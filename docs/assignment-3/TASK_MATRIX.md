# PA3 Task Matrix

Project Assignment 3 extends the PA2 UC-02 implementation to the remaining use cases: UC-01, UC-03 (including UC-03.1), UC-04 and supporting UC-05. This matrix records implementation, SDD sections, test-report ownership and review work without changing the historical PA2 matrix at `docs/TASK_MATRIX.md`.

Snapshot: 19 November 2026, Europe/Istanbul. “Merged” means the delivery PR has merged; “PR open” does not mark its issue done. This matrix is not evidence that every acceptance requirement has passed. Issue #96 retains its repository-protection blocker, and #130 was explicitly resumed by the user on 19 November.

## Team

| Member | GitHub |
|---|---|
| Alime Feyza Şahin | `afeyza` |
| Elif Naz Özgür | `elifnazozgur` |
| Umut Başer | `baseru` |

## Remaining-use-case implementation

These are the explicitly requested final-code issues #72–#90, including the performance/CI infrastructure that validates the implementation.

| Issue | Work | Responsible | Size | Delivery PR(s) | Status |
|---|---|---|---|---|---|
| [#72](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/72) | server: actual operating condition (crash, restart, slowdown) | `baseru` | M | [#105](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/105) | Merged |
| [#73](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/73) | experiment: Scenario, ExperimentConfig and the five predefined scenarios | `elifnazozgur` | M | [#115](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/115) | Merged |
| [#74](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/74) | ci: coverage threshold and package-cycle check | `elifnazozgur` | S | [#116](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/116) | Merged |
| [#75](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/75) | server.state: observed health states (State pattern) | `baseru` | L | [#107](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/107) | Merged |
| [#76](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/76) | resilience: CircuitBreakerProxy and circuit states | `afeyza` | L | [#109](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/109) | Merged |
| [#77](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/77) | command: fail-server, recover-server and degrade-server commands | `afeyza` | M | [#110](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/110) | Merged |
| [#78](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/78) | metrics: MetricsCollector, LatencyRecorder, FairnessIndex, RunReport | `baseru` | L | [#106](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/106) | Merged |
| [#79](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/79) | metrics: CsvExporter | `afeyza` | M | [#111](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/111) | Merged |
| [#80](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/80) | health: HealthEvent and PollingHealthMonitor | `afeyza` | M | [#112](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/112) | Merged |
| [#81](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/81) | health: HeartbeatHealthMonitor | `afeyza` | M | [#117](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/117) | Merged |
| [#82](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/82) | server.state: slow start in RECOVERING (UC-03.1) | `baseru` | M | [#108](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/108) | Merged |
| [#83](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/83) | resilience: FaultToleranceManager | `afeyza` | S | [#114](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/114) | Merged |
| [#84](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/84) | balancer: candidate filtering by health, circuit and admission factor | `elifnazozgur` | M | [#118](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/118) | Merged |
| [#85](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/85) | balancer: retry policy and request timeout | `elifnazozgur` | M | [#119](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/119) | Merged |
| [#86](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/86) | metrics: detection, recovery and monitoring metrics | `baseru` | M | [#113](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/113) | Merged |
| [#87](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/87) | experiment: ScenarioRunner | `elifnazozgur` | L | [#120](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/120), [#123](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/123) | Merged |
| [#88](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/88) | cli: command-line interface replaces the demo main | `elifnazozgur` | L | [#121](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/121) | Merged |
| [#89](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/89) | experiment: monitoring interval sweep and breaker/retry grid | `elifnazozgur` | M | [#122](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/122), [#124](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/124) | Merged |
| [#90](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/90) | perf: JMH dispatch benchmark and 1,000,000-request run time | `baseru` | M | [#126](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/126) | Merged |

## PA3 documentation, report and review work

The SDD section files and eventual assembled version2.0 document belong under `docs/assignment-3/`. PA2 files in `docs/` and `docs/sdd-sections/` stay unchanged.

| Issue | Work | Responsible | Size | Delivery PR(s) | Status |
|---|---|---|---|---|---|
| [#130](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/130) | sdd: §1–4 System Overview, Context, Key Features, Assumptions for the full system | `baseru` | S | [#149](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/149) | PR open |
| [#131](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/131) | sdd: §5 Architectural Design for the full system | `afeyza` | M | [#155](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/155) | PR open |
| [#132](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/132) | sdd: §6 Component Design: server.state, resilience, health | `afeyza` | M | [#154](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/154) | PR open |
| [#133](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/133) | sdd: §6 Component Design: balancer, metrics, experiment, CLI | `elifnazozgur` | M | — | Open |
| [#134](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/134) | sdd: §7 Data Design for the full system | `baseru` | M | [#147](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/147) | PR open |
| [#135](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/135) | sdd: §8 Design Patterns for UC-01, UC-03 and UC-04 | `elifnazozgur` | L | — | Open |
| [#136](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/136) | sdd: §9–13 Implementation Notes, UI, External Interfaces, Performance, Error Handling | `elifnazozgur` | M | — | Open |
| [#137](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/137) | sdd: §14–17 Testability, Deployment, Change Log, Future Work | `afeyza` | M | — | Open |
| [#138](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/138) | sdd: assemble the PA3 Software Design Document (DOCX and PDF) | `baseru` | M | — | Blocked: missing #133/#135/#136/#137; #130/#131/#132/#134 have section PRs |
| [#139](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/139) | test: Excel test report template and unit-test summary | `elifnazozgur` | M | — | Open |
| [#140](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/140) | test: test report rows for UC-01 and the CSV rows of UC-04 | `baseru` | M | — | Blocked: #139 template; #84/#85 are merged |
| [#141](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/141) | test: test report rows for UC-03 (and UC-03.1) and UC-05 | `elifnazozgur` | M | — | Open |
| [#142](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/142) | test: test report rows for UC-04 (except CSV) | `afeyza` | M | — | Open |
| [#143](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/143) | docs: TASK_MATRIX.md for PA3 | `baseru` | S | This PR | This PR |
| [#144](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/144) | review: traceability of UC-01, UC-03, UC-04 across design, code and tests | `baseru` | L | — | Blocked: #135/#140/#141/#142 |
| [#145](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/145) | review: design pattern comments in the new code | `afeyza` | S | [#153](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/153) | PR open |

## Test-report row ownership

| Issue | Recorder | Rows / scope | Dependency and independence rule |
|---|---|---|---|
| [#139](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/139) | `elifnazozgur` | Workbook template, how-to-fill/numbering guidance, one row per unit-test class | Establish TestReport.xlsx columns and row contract before contributors fill it. |
| [#140](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/140) | `baseru` | UC-01 AT-01/03/04/09 and related filtering/retry/breaker tests; UC-04 CSV AT-13/19 and CsvExporterTest | Requires #139 plus #84/#85 merged. Record tests of teammates’ implementation, not one's own code. |
| [#141](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/141) | `elifnazozgur` | UC-03/UC-03.1 and UC-05 report rows | Follow the workbook contract and the issue's independence constraints. |
| [#142](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/142) | `afeyza` | UC-04 rows except CSV | CSV rows stay with #140; do not duplicate another recorder's entries. |
| [#144](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/144) | `baseru` | SRS ID → SDD section/figure → class/UC comment → AT/test class → report row | Wait for #135 and the three row contributions #140/#141/#142. Fix small gaps; separately track large ones. |

The reporting tasks do not transfer ownership of the implementations. A recorded Fail/Blocked result remains a finding; it must not be presented as Pass. The workbook numbering scheme and submission-tag choice remain team decisions documented in #139/#144.

## Related final-delivery work

These final-project items support PA3 evidence or later closure. They are listed for traceability and are **excluded** from the PA3-scope load totals below, avoiding double-counting.

| Issue | Work | Responsible | Size | Delivery PR(s) | Status |
|---|---|---|---|---|---|
| [#91](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/91) | test: AT-01, AT-03, AT-04 (UC-01) | `afeyza` | M | [#151](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/151) | PR open |
| [#92](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/92) | test: AT-08, AT-10, AT-11 (UC-03, availability) | `afeyza` | M | [#150](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/150) | PR open |
| [#93](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/93) | test: AT-07, AT-09 (failure detection, circuit breaker) | `elifnazozgur` | M | — | Open |
| [#94](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/94) | test: AT-12, AT-13, AT-14, AT-19 (experiment and CSV) | `baseru` | M | [#125](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/125) | Merged |
| [#95](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/95) | test: AT-06 (exit code), AT-20, AT-22 | `afeyza` | M | [#152](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/152) | PR open |
| [#96](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/96) | test: AT-18, AT-21 (extensibility, security inspection) | `baseru` | S | [#127](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/127) | Evidence merged; AT-21 protection blocked |
| [#97](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/97) | experiments: run the full campaign and commit the CSVs | `baseru` | M | [#128](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/128) | PR open |
| [#98](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/98) | docs: update Architecture and Pattern Mapping to the full system | `elifnazozgur` | M | — | Open |
| [#99](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/99) | docs: final README | `baseru` | S | [#146](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/146) | PR open |
| [#100](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/100) | experiments: charts and findings against the hypotheses | `baseru` | M | [#129](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/129) | PR open |
| [#101](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/101) | test: acceptance campaign and go / no-go | `afeyza` | M | — | Open |
| [#102](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/102) | docs: final report | `elifnazozgur` | L | — | Open |
| [#103](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/103) | presentation and demo | `afeyza` | M | — | Open |
| [#104](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/104) | release v1.0.0 and project closure | `elifnazozgur` | S | — | Open |

## Load per member

The counted scope is 19 implementation issues (#72–#90) plus 16 PA3 issues (#130–#145): **35 work items**. Sizes use S=1, M=2, L=3. The table reflects current assignments rather than claiming equal totals. Historical PA2 work and the related final-delivery table above are excluded.

| Member | Code items | PA3 items | Total items | Size points | Counted issues |
|---|---:|---:|---:|---:|---|
| `afeyza` | 6 | 5 | 11 | 21 | #76, #77, #79, #80, #81, #83, #131, #132, #137, #142, #145 |
| `elifnazozgur` | 7 | 5 | 12 | 26 | #73, #74, #84, #85, #87, #88, #89, #133, #135, #136, #139, #141 |
| `baseru` | 6 | 6 | 12 | 25 | #72, #75, #78, #82, #86, #90, #130, #134, #138, #140, #143, #144 |
| **Total** | **19** | **16** | **35** | **72** | |

## Dependency and merge notes

The runtime prerequisites #118–#124, CI checks #116 and own-work parents #125–#127 have merged. The remaining own-work stack is #128 → #129 → #146 → #147 → this PR. Parents must merge first and child bases should then be retargeted to main; teammate approval is still required.

#138 cannot assemble a complete SDD until #130–#137 are delivered; #130 was explicitly resumed by the user on 19 November and is delivered in ready-for-review PR #149 after this PR. #134 has section PR #147; #131 and #132 now have section PRs #155 and #154. Four section contributions remain missing: #133/#135/#136/#137. #140 cannot invent the missing #139 workbook/template. #144 waits for the pattern section and report rows. No incomplete deliverable or missing teammate contract is replaced with a placeholder implementation.

Repository protection is an external outstanding AT-21 item in #96: main was reported unprotected, and the rulesets API indicated a private-repository plan restriction. This matrix records the limitation; it does not claim protection was enabled or change repository visibility.

Issue #99 was narrowed to the README/final statuses; PA3 matrix work is tracked here in #143. Refresh the snapshot after merges and at presentation/closure rather than labelling open work merged in advance.

