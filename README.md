# Adaptive Load Balancing and Fault-Tolerant Traffic Management System

A Java simulation framework for studying how a load balancer behaves in front of a cluster of backend servers. Real network traffic is out of scope: the servers are simulated, so every run is repeatable. Every mechanism is built as an explicit design pattern, so that the role and the cost of each pattern can be measured.

Course project for **BIL 482/582 Design Patterns**, TOBB ETÜ, Fall 2026.

> **Status:** Assignment 1 (documentation) submitted. Assignment 2 is in progress: UC-02 Switch Load-Balancing Strategy at Runtime, with its patterns and the Software Design Document.

## Research question

How do different load-balancing strategies and architectural patterns affect latency, throughput, scalability and fault tolerance under varying workloads?

## Key features (planned)

- **Five load-balancing strategies:** Round Robin, Weighted Round Robin, Least Connections, Random, and Adaptive (EWMA latency × (active connections + 1) / weight). The active strategy can be switched at runtime.
- **Health monitoring:** polling and heartbeat detection with four health states (HEALTHY, DEGRADED, DOWN, RECOVERING).
- **Fault tolerance:** a circuit breaker per backend, retry on another backend, and slow-start recovery.
- **Fault injection:** fail, recover or slow down a server at a scheduled time.
- **Five workload scenarios:** EQUAL, HETEROGENEOUS, HOT_SPOT, SERVER_FAILURE and BURST.
- **Metrics:** latency percentiles (P50/P95/P99), throughput, availability, fairness, and detection and recovery times, exported to CSV.
- **Reproducible runs:** a deterministic discrete-event simulation with a virtual clock and seeded random streams.

## Design patterns

| Pattern | Where it is used | Primary in |
|---|---|---|
| Strategy | Interchangeable load-balancing algorithms | UC-01, UC-02 |
| Factory Method | Creating strategies by name | UC-02 |
| Command | Scripted operational actions (fail, recover, degrade, switch strategy) | UC-02, UC-04, UC-05 |
| Observer | Health and request events on an internal event bus | UC-03, UC-04 |
| State | Server health states and circuit-breaker states | UC-03 |
| Proxy | Load balancer as reverse proxy, circuit breaker as protection proxy | UC-01, UC-03 |

The circuit breaker (a resilience pattern, not GoF) is implemented with State and Proxy. Builder and Chain of Responsibility are future work and outside the delivery scope.

The four core use cases are:

- UC-01 Route Client Request
- UC-02 Switch Load-Balancing Strategy at Runtime
- UC-03 Detect Server Failure and Fail Over
- UC-04 Run Workload Experiment and Compare Strategies

UC-03.1 Recover Server with Slow Start and UC-05 Inject Server Fault are supporting use cases.

## Architecture

The system is a layered modular monolith with an internal publish/subscribe event bus. It has seven components in four layers:

| Layer | Components |
|---|---|
| Control | C1 Experiment Control (CLI, scenario runner, commands) |
| Traffic and resilience | C2 Traffic Management, C4 Health Monitoring, C5 Resilience |
| Domain | C3 Backend Cluster |
| Infrastructure | C6 Simulation Engine, C7 Metrics & Reporting |

See the Software Architecture Overview for details and the architecture decision records.

## Repository layout

```
docs/
├── SoftwareDesignDocument.docx   # PA2 Software Design Document (Word)
├── SoftwareDesignDocument.pdf    # PA2 Software Design Document (PDF)
├── TASK_MATRIX.md                # who did what in PA2
├── sdd-sections/                 # SDD sections before assembly
└── assignment-1/                 # the five Assignment 1 documents
src/                              # Maven layout (main and test)
results/                          # experiment output (CSV)
```

## Conventions (PA2)

**Branches, commits and pull requests**

- Branch: `<issue no>-<short-name>`, e.g. `12-wrr-strategy`.
- Commit message: `#12 Add WRR strategy`.
- PR description: `Closes #12`.
- `main` is protected: a pull request needs 1 approving review from a teammate before it is merged.

**Tests**

- Acceptance tests carry the AT ID in their name, e.g. `AT05RuntimeStrategySwitchTest`.
- Unit tests keep their normal name, e.g. `WeightedRoundRobinStrategyTest`.

**Traceability comments**

- Use `// UC-02 step 4` style comments only where that step happens in the code.

**Pattern comments**

Every class that plays a role in a design pattern has a comment with the pattern name, its intent, the motivation, how it improves the code, and a metric that can be counted in PA2:

| Pattern | Metric |
|---|---|
| Strategy | A new strategy changes at most 2 files (NFR-M1). |
| Factory Method | A new strategy is 1 enum constant, and 100 % of unknown names are rejected (AT-06). |
| Command | Every switch produces 1 log entry, and 100 % of requests after t use the new strategy (AT-05). |
| Observer | A new listener subscribes with 0 changes to the publisher, and events reach listeners synchronously in subscription order (SRS PF-6, `EventBusTest`). |

Example:

```java
/**
 * Pattern: Strategy (ConcreteStrategy)
 * Intent: ...
 * Motivation: ...
 * Improvement: ...
 * Metric: ...
 */
```

## Technology

Java 17+, Maven, JUnit 5, JaCoCo, JMH, and GitHub Actions.

## Documents (Assignment 1)

| Document | File |
|---|---|
| Project Definition Document | [01-Project-Definition-Document.docx](docs/assignment-1/01-Project-Definition-Document.docx) |
| Project Plan Document | [02-Project-Plan-Document.docx](docs/assignment-1/02-Project-Plan-Document.docx) |
| Software Requirements Specification | [03-Software-Requirements-Specification.docx](docs/assignment-1/03-Software-Requirements-Specification.docx) |
| Software Architecture Overview | [04-Software-Architecture-Overview.docx](docs/assignment-1/04-Software-Architecture-Overview.docx) |
| Pattern–Use Case Mapping | [05-Pattern-Use-Case-Mapping.docx](docs/assignment-1/05-Pattern-Use-Case-Mapping.docx) |

## Timeline

The project follows the 12-week course calendar. Exact submission dates follow the instructor's announcements; the detailed phase plan and Gantt chart are in the Project Plan, §5.

| Week | Deliverable |
|---|---|
| 4 | Assignment 1: project documents |
| 5–6 | Assignment 2: selected use case and pattern application, workshop presentation |
| 8 | Assignment 3: final design and technologies, sprint review |
| 12 | Final presentation and demo (tag `v1.0.0`) |

## Team

| Member | Role |
|---|---|
| Alime Feyza Şahin | Requirements and quality lead |
| Elif Naz Özgür | Project and architecture lead |
| Umut Başer | Simulation and metrics lead |
