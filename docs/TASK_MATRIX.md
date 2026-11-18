# Project Task Matrix

## Final-delivery snapshot

As of 18 November 2026 (Europe/Istanbul). GitHub issues remain open until delivery is merged.
PRs marked "In review" are ready for teammate review; this does not mean the issue is complete.
Issue #96 remains externally blocked on repository protection even though its evidence has a PR.

| Issue | Work | Responsible | PR(s) | Status |
|---|---|---|---|---|
| [#72](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/72) | server: actual operating condition (crash, restart, slowdown) | `baseru` | [#105](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/105) | Merged |
| [#73](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/73) | experiment: Scenario, ExperimentConfig and the five predefined scenarios | `elifnazozgur` | [#115](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/115) | Merged |
| [#74](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/74) | ci: coverage threshold and package-cycle check | `elifnazozgur` | [#116](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/116) | Changes requested |
| [#75](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/75) | server.state: observed health states (State pattern) | `baseru` | [#107](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/107) | Merged |
| [#76](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/76) | resilience: CircuitBreakerProxy and circuit states | `afeyza` | [#109](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/109) | Merged |
| [#77](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/77) | command: fail-server, recover-server and degrade-server commands | `afeyza` | [#110](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/110) | Merged |
| [#78](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/78) | metrics: MetricsCollector, LatencyRecorder, FairnessIndex, RunReport | `baseru` | [#106](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/106) | Merged |
| [#79](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/79) | metrics: CsvExporter | `afeyza` | [#111](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/111) | Merged |
| [#80](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/80) | health: HealthEvent and PollingHealthMonitor | `afeyza` | [#112](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/112) | Merged |
| [#81](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/81) | health: HeartbeatHealthMonitor | `afeyza` | [#117](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/117) | Merged |
| [#82](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/82) | server.state: slow start in RECOVERING (UC-03.1) | `baseru` | [#108](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/108) | Merged |
| [#83](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/83) | resilience: FaultToleranceManager | `afeyza` | [#114](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/114) | Merged |
| [#84](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/84) | balancer: candidate filtering by health, circuit and admission factor | `elifnazozgur` | [#118](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/118) | In review |
| [#85](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/85) | balancer: retry policy and request timeout | `elifnazozgur` | [#119](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/119) | In review |
| [#86](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/86) | metrics: detection, recovery and monitoring metrics | `baseru` | [#113](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/113) | Merged |
| [#87](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/87) | experiment: ScenarioRunner | `elifnazozgur` | [#120](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/120), [#123](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/123) | In review |
| [#88](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/88) | cli: command-line interface replaces the demo main | `elifnazozgur` | [#121](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/121) | In review |
| [#89](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/89) | experiment: monitoring interval sweep and breaker/retry grid | `elifnazozgur` | [#122](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/122), [#124](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/124) | In review |
| [#90](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/90) | perf: JMH dispatch benchmark and 1,000,000-request run time | `baseru` | [#126](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/126) | In review |
| [#91](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/91) | test: AT-01, AT-03, AT-04 (UC-01) | `afeyza` | — | Open |
| [#92](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/92) | test: AT-07, AT-08, AT-10 (UC-03) | `afeyza` | — | Open |
| [#93](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/93) | test: AT-09, AT-11 (circuit breaker, availability) | `elifnazozgur` | — | Open |
| [#94](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/94) | test: AT-12, AT-13, AT-14, AT-19 (experiment and CSV) | `baseru` | [#125](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/125) | In review |
| [#95](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/95) | test: AT-06 (exit code), AT-20, AT-22 | `afeyza` | — | Open |
| [#96](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/96) | test: AT-18, AT-21 (extensibility, security inspection) | `baseru` | [#127](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/127) | Evidence in review; AT-21 protection blocked |
| [#97](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/97) | experiments: run the full campaign and commit the CSVs | `baseru` | [#128](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/128) | In review |
| [#98](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/98) | docs: update SDD, Architecture and Pattern Mapping to the full system | `elifnazozgur` | — | Open |
| [#99](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/99) | docs: final README and TASK_MATRIX | `baseru` | This PR | This PR |
| [#100](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/100) | experiments: charts and findings against the hypotheses | `baseru` | [#129](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/pull/129) | In review |
| [#101](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/101) | test: acceptance campaign and test report | `afeyza` | — | Open |
| [#102](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/102) | docs: final report | `elifnazozgur` | — | Open |
| [#103](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/103) | presentation and demo | `afeyza` | — | Open |
| [#104](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/104) | release v1.0.0 and project closure | `elifnazozgur` | — | Open |

The current implementation stack is #118 → #119 → #120 → #121 → #122 → #123 → #124 → #125 → #126 → #127 → #128 → #129 → this PR. Merge parent PRs before their children and retarget after each parent merges. The #96 evidence PR can be reviewed without claiming its external protection blocker is resolved.

## PA3 section work

Newly assigned documentation work is tracked separately from the final-delivery snapshot.

| Issue | Section | Responsible | Status |
|---|---|---|---|
| [#130](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/issues/130) | SDD §1–4: full-system overview, context, features and assumptions | `baseru` | Open; assigned 18 November 2026 |

## PA2 historical delivery


Project Assignment 2 implements **UC-02 Switch Load-Balancing Strategy at Runtime**.
This table lists every PA2 work item, the member responsible for it and the pull request that delivered it.
It is built from the GitHub issues #8–#37 (label `pa2`) and the merged pull requests.

Team:

| Member | GitHub |
|---|---|
| Alime Feyza Şahin | `afeyza` |
| Elif Naz Özgür | `elifnazozgur` |
| Umut Başer | `baseru` |

Every pull request was reviewed and approved by another member before it was merged.

## Code and tests

| Issue | Work | Package | Responsible | Pull request | Status |
|---|---|---|---|---|---|
| #9 | Request, Response, Outcome, RequestHandler, ResponseCallback | `core` | Umut Başer | #48 | Merged |
| #10 | SimulationClock, EventScheduler, SimulationScheduler | `engine`, `core` | Umut Başer | #49 | Merged |
| #11 | EventBus, EventListener, SystemEvent, StrategyChangedEvent, RequestCompletedEvent | `health` | Alime Feyza Şahin | #40 | Merged |
| #12 | Backend, ServerConfig, BackendServer, ServerRegistry | `server` | Umut Başer | #50 | Merged |
| #13 | LoadBalancingStrategy, RoundRobinStrategy | `balancer.strategy` | Elif Naz Özgür | #53 | Merged |
| #14 | WeightedRoundRobinStrategy | `balancer.strategy` | Alime Feyza Şahin | #56 | Merged |
| #15 | LeastConnectionsStrategy, RandomStrategy | `balancer.strategy` | Alime Feyza Şahin | #57 | Merged |
| #16 | AdaptiveStrategy | `balancer.strategy` | Elif Naz Özgür | #55 | Merged |
| #17 | StrategyType (factory method), StrategyDependencies | `balancer.strategy` | Elif Naz Özgür | #59 | Merged |
| #18 | LoadBalancer.handle | `balancer` | Elif Naz Özgür | #54 | Merged |
| #19 | LoadBalancer.setStrategy (runtime switch) | `balancer` | Elif Naz Özgür | #54 | Merged |
| #20 | WorkloadGenerator, RateProfile | `engine` | Umut Başer | #64 | Merged |
| #21 | Command, ScheduledCommand, SimulationContext, CommandLog | `command` | Alime Feyza Şahin | #52 | Merged |
| #22 | SwitchStrategyCommand | `command` | Alime Feyza Şahin | #62 | Merged |
| #23 | UC-02 run wiring and demo main | `App`, `Uc02Demo` | Umut Başer | #67 | Merged |
| #24 | AT-05 runtime strategy switch acceptance test | tests | Alime Feyza Şahin | #70 | Merged |
| #25 | AT-02 strategy correctness and AT-06 invalid names | tests | Umut Başer | #66 | Merged |
| #35 | Check of the design pattern comments in the code | all | Elif Naz Özgür | #60 | Merged |

## Software Design Document (docs/sdd-sections/)

| Issue | SDD section | Responsible | Pull request | Status |
|---|---|---|---|---|
| #26 | §1–4 System Overview, System Context, Key Features, Assumptions and Dependencies | Umut Başer | #51 | Merged |
| #27 | §5 Architectural Design | Alime Feyza Şahin | #38 | Merged |
| #28 | §6 Component Design | Alime Feyza Şahin | #41, #46, #58 | Merged |
| #29 | §7 Data Design | Umut Başer | #65 | Merged |
| #30 | §8 Design Patterns, with class and sequence diagrams | Elif Naz Özgür | #43, #63 | Merged |
| #31 | §9–13 Implementation Notes, UI, External Interfaces, Performance, Error Handling and Logging | Elif Naz Özgür | #45, #63 | Merged |
| #32 | §14–17 Design for Testability, Deployment and Installation, Change Log, Future Work | Alime Feyza Şahin | #42 | Merged |
| #36 | Cover page, authorship, document task matrix, assembly, DOCX and PDF (`docs/SoftwareDesignDocument.*`) | Umut Başer | #69 | Merged |

## Repository and documents

| Issue | Work | Responsible | Pull request | Status |
|---|---|---|---|---|
| #8 | PA2 conventions, folder structure, branch protection | Elif Naz Özgür | #39 | Merged |
| — | SRS update: use case numbering (UC-05) and timeline | Umut Başer | #47 | Merged |
| #33 | README for PA2 | Umut Başer | #68 | Merged |
| #34 | This task matrix | Elif Naz Özgür | #61 | Merged |
| #37 | Final PA2 review: requirements and traceability | Alime Feyza Şahin | #71 | Merged |

## Load per member

Issues were split equally: 10 issues per member, with size points S = 1, M = 2, L = 3 (17 points each).

| Member | Issues |
|---|---|
| Alime Feyza Şahin | #11, #14, #15, #21, #22, #24, #27, #28, #32, #37 |
| Elif Naz Özgür | #8, #13, #16, #17, #18, #19, #30, #31, #34, #35 |
| Umut Başer | #9, #10, #12, #20, #23, #25, #26, #29, #33, #36 |
