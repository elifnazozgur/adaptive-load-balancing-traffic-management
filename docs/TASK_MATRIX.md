# PA2 Task Matrix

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
| #17 | StrategyType (factory method), StrategyDependencies | `balancer.strategy` | Elif Naz Özgür | #59 | In review |
| #18 | LoadBalancer.handle | `balancer` | Elif Naz Özgür | #54 | Merged |
| #19 | LoadBalancer.setStrategy (runtime switch) | `balancer` | Elif Naz Özgür | #54 | Merged |
| #20 | WorkloadGenerator, RateProfile | `engine` | Umut Başer | | Open |
| #21 | Command, ScheduledCommand, SimulationContext, CommandLog | `command` | Alime Feyza Şahin | #52 | Merged |
| #22 | SwitchStrategyCommand | `command` | Alime Feyza Şahin | | Open |
| #23 | UC-02 run wiring and demo main | `App` | Umut Başer | | Open |
| #24 | AT-05 runtime strategy switch acceptance test | tests | Alime Feyza Şahin | | Open |
| #25 | AT-02 strategy correctness and AT-06 invalid names | tests | Umut Başer | | Open |
| #35 | Check of the design pattern comments in the code | all | Elif Naz Özgür | | Open |

## Software Design Document (docs/sdd-sections/)

| Issue | SDD section | Responsible | Pull request | Status |
|---|---|---|---|---|
| #26 | §1–4 System Overview, System Context, Key Features, Assumptions and Dependencies | Umut Başer | #51 | Merged |
| #27 | §5 Architectural Design | Alime Feyza Şahin | #38 | Merged |
| #28 | §6 Component Design | Alime Feyza Şahin | #41, #46, #58 | Merged |
| #29 | §7 Data Design | Umut Başer | | Open |
| #30 | §8 Design Patterns, with class and sequence diagrams | Elif Naz Özgür | #43 | Merged |
| #31 | §9–13 Implementation Notes, UI, External Interfaces, Performance, Error Handling and Logging | Elif Naz Özgür | #45 | Merged |
| #32 | §14–17 Design for Testability, Deployment and Installation, Change Log, Future Work | Alime Feyza Şahin | #42 | Merged |
| #36 | Cover page, authorship, document task matrix, assembly, DOCX and PDF | Umut Başer | | Open |

## Repository and documents

| Issue | Work | Responsible | Pull request | Status |
|---|---|---|---|---|
| #8 | PA2 conventions, folder structure, branch protection | Elif Naz Özgür | #39 | Merged |
| — | SRS update: use case numbering (UC-05) and timeline | Umut Başer | #47 | Merged |
| #33 | README for PA2 | Umut Başer | | Open |
| #34 | This task matrix | Elif Naz Özgür | | Open |
| #37 | Final PA2 review: requirements and traceability | Alime Feyza Şahin | | Open |

## Load per member

Issues were split equally: 10 issues per member, with size points S = 1, M = 2, L = 3 (17 points each).

| Member | Issues |
|---|---|
| Alime Feyza Şahin | #11, #14, #15, #21, #22, #24, #27, #28, #32, #37 |
| Elif Naz Özgür | #8, #13, #16, #17, #18, #19, #30, #31, #34, #35 |
| Umut Başer | #9, #10, #12, #20, #23, #25, #26, #29, #33, #36 |
