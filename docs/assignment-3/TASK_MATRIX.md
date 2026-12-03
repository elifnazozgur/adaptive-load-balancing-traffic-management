# PA3 Task Matrix

## Team

| Member | GitHub |
|---|---|
| Alime Feyza Şahin | `afeyza` |
| Elif Naz Özgür | `elifnazozgur` |
| Umut Başer | `baseru` |

## Remaining-use-case implementation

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

| Issue | Work | Responsible | Size | Delivery PR(s) | Status |
|---|---|---|---|---|---|
| [#130](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/130) | sdd: §1–4 System Overview, Context, Key Features, Assumptions for the full system | `baseru` | S | [#149](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/149) | Merged |
| [#131](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/131) | sdd: §5 Architectural Design for the full system | `afeyza` | M | [#155](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/155) | Merged |
| [#132](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/132) | sdd: §6 Component Design: server.state, resilience, health | `afeyza` | M | [#154](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/154) | Merged |
| [#133](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/133) | sdd: §6 Component Design: balancer, metrics, experiment, CLI | `elifnazozgur` | M | [#160](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/160) | Merged |
| [#134](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/134) | sdd: §7 Data Design for the full system | `baseru` | M | [#147](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/147) | Merged |
| [#135](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/135) | sdd: §8 Design Patterns for UC-01, UC-03 and UC-04 | `elifnazozgur` | L | [#161](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/161) | Merged |
| [#136](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/136) | sdd: §9–13 Implementation Notes, UI, External Interfaces, Performance, Error Handling | `elifnazozgur` | M | [#162](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/162) | Merged |
| [#137](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/137) | sdd: §14–17 Testability, Deployment, Change Log, Future Work | `afeyza` | M | [#156](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/156) | Merged |
| [#138](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/138) | sdd: assemble the PA3 Software Design Document (DOCX and PDF) | `baseru` | M | [#172](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/172) | Merged |
| [#139](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/139) | test: Excel test report template and unit-test summary | `elifnazozgur` | M | [#159](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/159) | Merged |
| [#140](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/140) | test: test report rows for UC-01 and the CSV rows of UC-04 | `baseru` | M | [#164](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/164) | Merged |
| [#141](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/141) | test: test report rows for UC-03 (and UC-03.1) and UC-05 | `elifnazozgur` | M | [#165](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/165) | Merged |
| [#142](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/142) | test: test report rows for UC-04 (except CSV) | `afeyza` | M | [#168](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/168) | Merged |
| [#143](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/143) | docs: TASK_MATRIX.md for PA3 | `baseru` | S | [#148](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/148) | Merged |
| [#144](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/144) | review: traceability of UC-01, UC-03, UC-04 across design, code and tests | `baseru` | L | [#174](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/174) | Merged |
| [#145](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/145) | review: design pattern comments in the new code | `afeyza` | S | [#153](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/153) | Merged |

## Test-report row ownership

The [test report](TestReport.xlsx) requires independent testing by a teammate.

| Issue | Recorder | Assigned rows or work |
|---|---|---|
| #139 | `elifnazozgur` | Workbook template and unit-test summary |
| #140 | `baseru` | AT-01, AT-02, AT-03, AT-04, AT-05, AT-09, AT-11, AT-12, AT-13, AT-19 and related unit tests |
| #141 | `elifnazozgur` | AT-07, AT-10, AT-15, AT-18, AT-21 and related unit tests |
| #142 | `afeyza` | AT-06, AT-08, AT-14, AT-16, AT-17, AT-20, AT-22 and related unit tests |

## Related final-delivery work

These items support PA3 and are excluded from the load totals.

| Issue | Work | Responsible | Size | Delivery PR(s) | Status |
|---|---|---|---|---|---|
| [#91](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/91) | test: AT-01, AT-03, AT-04 (UC-01) | `afeyza` | M | [#151](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/151) | Merged |
| [#92](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/92) | test: AT-08, AT-10, AT-11 (UC-03, availability) | `afeyza` | M | [#150](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/150) | Merged |
| [#93](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/93) | test: AT-07, AT-09 (failure detection, circuit breaker) | `elifnazozgur` | M | [#158](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/158) | Merged |
| [#94](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/94) | test: AT-12, AT-13, AT-14, AT-19 (experiment and CSV) | `baseru` | M | [#125](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/125) | Merged |
| [#95](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/95) | test: AT-06 (exit code), AT-20, AT-22 | `afeyza` | M | [#152](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/152) | Merged |
| [#96](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/96) | test: AT-18, AT-21 (extensibility, security inspection) | `baseru` | S | [#127](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/127), [#176](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/176) | Merged (AT-21 Partial due to the GitHub plan limitation) |
| [#97](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/97) | experiments: run the full campaign and commit the CSVs | `baseru` | M | [#128](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/128) | Merged |
| [#98](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/98) | docs: update Architecture and Pattern Mapping to the full system | `elifnazozgur` | M | [#163](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/163) | Merged |
| [#99](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/99) | docs: final README | `baseru` | S | [#146](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/146) | Merged |
| [#100](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/100) | experiments: charts and findings against the hypotheses | `baseru` | M | [#129](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/129) | Merged |
| [#101](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/101) | test: acceptance campaign and go / no-go | `afeyza` | M | [#157](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/157), [#169](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/169) | Merged |
| [#102](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/102) | docs: final report | `elifnazozgur` | L | [#166](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/166) | Merged |
| [#103](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/103) | presentation and demo | `afeyza` | M | — | Open |
| [#104](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/104) | release v1.0.0 and project closure | `elifnazozgur` | S | [#167](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/167), [#170](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/170) | Release PRs merged, closure open |

## Load per member

Totals cover implementation issues #72–#90 and PA3 issues #130–#145. Size points use S=1, M=2, L=3.

| Member | Code items | PA3 items | Total items | Size points | Counted issues |
|---|---:|---:|---:|---:|---|
| `afeyza` | 6 | 5 | 11 | 21 | #76, #77, #79, #80, #81, #83, #131, #132, #137, #142, #145 |
| `elifnazozgur` | 7 | 5 | 12 | 26 | #73, #74, #84, #85, #87, #88, #89, #133, #135, #136, #139, #141 |
| `baseru` | 6 | 6 | 12 | 25 | #72, #75, #78, #82, #86, #90, #130, #134, #138, #140, #143, #144 |
| **Total** | **19** | **16** | **35** | **72** | |
