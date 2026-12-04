---
title: "Adaptive Load Balancing and Fault-Tolerant Traffic Management System"
subtitle: "Final Report — BIL482/582 Design Patterns"
author: "Alime Feyza Şahin, Elif Naz Özgür, Umut Başer"
date: "December 2026"
---

# 1. Summary

**Research question.** How do different load-balancing strategies and architectural patterns affect latency, throughput, scalability and fault tolerance under varying workloads? (Project Definition §2.)

**What we built.** A Java 17 discrete-event simulator of one load balancer in front of a cluster of simulated backend servers. Five interchangeable strategies (Round Robin, Weighted Round Robin, Least Connections, Random, Adaptive), two failure detectors (polling and heartbeat), a per-server circuit breaker, retries and slow-start recovery are each implemented as an explicit design pattern: Strategy, Factory Method, Observer, State, Proxy and Command.

**How we measured.** A committed campaign of 650 runs: five workload scenarios × five strategies × two monitors × five seeds (42–46), plus a monitoring-interval sweep and a circuit-breaker/retry grid. The campaign replays byte-identically.

**Answer in short.**

- There is no single best strategy. With equal servers Round Robin is enough, but Random has a 2.4× longer P95 tail. With unequal capacities Round Robin's P95 rises to 2.3 s (Random 2.5 s) while Weighted Round Robin stays at 28 ms. With a slow server and variable request cost, the load-aware strategies (Least Connections and Adaptive) have about half the P95 of the static ones.
- Fault tolerance held: with a backend crash, every strategy kept 100 % availability. Failure detection took 275 ms on average with polling and 1.27 s with heartbeat at the default 0.5 s interval. With retry switched off, the circuit breaker cut final failures from 22.4 to 5.0 per run.
- No mechanism can create missing capacity: in the burst scenario every strategy lost about 26 % of requests.
- The patterns cost little at run time. The slowest strategy decision takes 0.65 µs with 50 backends, and a one-million-request run takes about 1.1 s. A new strategy touches two production files.

# 2. System

## 2.1 Architecture

The simulator has 12 packages without dependency cycles. A run is driven by an event scheduler that orders events by (time, sequence). Every random choice uses a seeded stream, so the same seed gives the same CSV on any machine and locale (AT-13, AT-19).

| Component | Role | Main patterns |
|---|---|---|
| C1 Experiment control (`experiment`, `cli`) | Builds scenarios, runs seeds, writes CSV, CLI options | Command (client) |
| C2 Traffic management (`balancer`) | `LoadBalancer` routes each request, retries on another backend | Proxy (reverse proxy) |
| C3 Strategies (`balancer.strategy`) | Five algorithms behind `LoadBalancingStrategy`; `StrategyType` creates them | Strategy, Factory Method |
| C4 Health monitoring (`health`) | Polling and heartbeat monitors publish health events on the `EventBus` | Observer |
| C5 Fault tolerance (`fault`) | `CircuitBreakerProxy` per backend; server states and slow start | Proxy (protection), State |
| C6 Backend model (`server`, `engine`) | Simulated servers with capacity, queue limit and fault injection | Command (receiver) |
| C7 Metrics (`metrics`) | Latency percentiles, throughput, availability, fairness, detection and recovery | Observer (listener) |

Table 2.1 — Components and the patterns they use (Architecture Overview v1.2, SDD §5–§8).

## 2.2 How a request is handled

1. The workload generator creates a Poisson arrival with a scenario-specific cost.
2. `LoadBalancer` asks the active strategy to choose among the candidates. A candidate is a backend that is not DOWN, whose circuit admits traffic, and that passes its slow-start admission draw.
3. The request goes through the backend's `CircuitBreakerProxy`. The backend serves it in cost ÷ capacity seconds or rejects it when its queue (100 requests) is full.
4. A failed attempt is retried on a different backend, up to three attempts with a 2 s timeout each.
5. The outcome is published as a `RequestCompletedEvent`. The metrics collector and the Adaptive strategy listen to it.

## 2.3 Fault-tolerance mechanisms

- **Health states (State).** HEALTHY, DEGRADED, DOWN and RECOVERING. A recovering server receives a linearly rising share of traffic (0.1 + 0.09 k per probe), so it is not flooded when it returns.
- **Circuit breaker (State + Proxy).** After 5 consecutive failures the circuit opens. After 2 s it lets one trial request through; success closes it, failure opens it for another 2 s. Timeouts are neutral.
- **Detection (Observer).** Polling probes every interval; heartbeat declares a backend DOWN after 3 missed intervals. The monitor starts at a seeded random phase so detection is not artificially aligned with the failure.
- **Fault injection (Command).** Fail, recover and degrade commands are scheduled on the simulation timeline, which keeps scenarios reproducible and testable.

# 3. Method

## 3.1 Scenarios

All scenarios use three backends. Capacity is in requests per second.

| Scenario | Backends | Load | Event | Prior hypothesis (SRS §5.5.2) |
|---|---|---|---|---|
| EQUAL | 3 × 100 | 240 req/s (ρ = 0.8), cost 1 | none | Strategies differ little; RR is enough |
| HETEROGENEOUS | 200 / 100 / 50, weights 4 / 2 / 1 | 280 req/s (ρ = 0.8), cost 1 | none | RR overloads S3; WRR and Adaptive best |
| HOT_SPOT | 3 × 100 | 160 req/s; cost 1 (p = 0.9) or 4 (p = 0.1) | S2 slowed ×1.67 from t = 0 | LC and Adaptive beat static strategies |
| SERVER_FAILURE | 3 × 100 | 180 req/s for 100 s | S2 crashes at 30 s, restarts at 60 s | Availability ≥ 99 % |
| BURST | 3 × 100 | 150 req/s; 900 req/s for 40 ≤ t < 50 s | none | Rejections rise in the burst for every strategy |

Table 3.1 — Workload scenarios.

## 3.2 Campaign

| Group | Configurations | Runs |
|---|---|---:|
| Base | 5 scenarios × 5 strategies × 2 monitors × 5 seeds | 250 |
| Monitoring sweep | SERVER_FAILURE × intervals 0.25 / 0.5 / 1 / 2 s × 5 strategies × 2 monitors × 5 seeds | 200 |
| Breaker / retry grid | SERVER_FAILURE and BURST × breaker on/off × retry on/off × 5 strategies × 5 seeds | 200 |

Table 3.2 — The 650-run campaign (`results/campaign/`).

EQUAL, HETEROGENEOUS and HOT_SPOT run 100 000 requests per run. SERVER_FAILURE and BURST accept arrivals for 100 simulated seconds and then drain. Base and sweep runs enable breaker and retry. `results/campaign/manifest.json` records the source commit, JAR hash, JVM and the SHA-256 of every CSV; a full replay produced all 17 CSV files byte-identically.

## 3.3 How to read the numbers

Values are means over five seeds; error bars in the figures are sample standard deviations. Five seeds is a small descriptive sample, so we report observed differences and do not claim statistical significance. Latency percentiles include only successful requests, so latency must always be read together with availability. Section 4 uses the POLLING runs; the figures show both monitors.

# 4. Results by Scenario

## 4.1 Overview

| Scenario | Best P95 (ms) | Worst P95 (ms) | Availability | Hypothesis |
|---|---|---|---|---|
| EQUAL | RR / WRR 30.6 | Random 74.3 | 100 % for all | Partly contradicted |
| HETEROGENEOUS | WRR 28.4 | Random 2 472.9 (RR 2 291.6) | 100 % for all | Supported for P95 |
| HOT_SPOT | LC 78.6 | Random 208.0 | 100 % for all | Supported |
| SERVER_FAILURE | about 53–55 (four strategies) | Random 102.6 | 100 % for all | Target met |
| BURST | about 1 009.5 for all | — | 74.31–74.32 % | Consistent at run level |

Table 4.1 — Summary of the base campaign (POLLING, five seeds).

## 4.2 EQUAL

Round Robin has a mean latency of 15.5 ms and a P95 of 30.6 ms. Random's mean is 1.91× and its P95 2.43× Round Robin's (29.6 ms and 74.3 ms). All strategies reach 100 % availability. Round Robin is therefore sufficient, but the hypothesis that strategies "differ little" does not hold for Random: random choice creates short-term imbalance even between identical servers.

![EQUAL scenario: P95/P99 latency, availability, fairness and backend shares](../../results/charts/EQUAL.png)

## 4.3 HETEROGENEOUS

Round Robin and Random send about a third of the requests to S3, which has only a seventh of the total capacity. S3's queue fills, and requests waiting there reach the 2 s attempt timeout and are retried on another backend. Availability therefore stays at 100 %, but P95 rises to 2 291.6 ms for Round Robin and 2 472.9 ms for Random (P99 about 3 s). Round Robin's capacity-normalized fairness is 0.733. Weighted Round Robin matches the weights exactly (fairness 1.000) and has the lowest P95 (28.4 ms). Adaptive (33.7 ms) and Least Connections (36.0 ms) follow. Least Connections has a lower mean than Adaptive (13.7 ms against 17.1 ms), so which is "best" depends on the metric. When capacities are known in advance, static weights are the best choice; the load-aware strategies come close without that knowledge.

![HETEROGENEOUS scenario](../../results/charts/HETEROGENEOUS.png)

## 4.4 HOT_SPOT

S2 is slowed by a factor of 1.67, and one request in ten is four times as expensive. P95 latency is 78.6 ms for Least Connections and 82.9 ms for Adaptive, against 139.4 ms (WRR), 168.3 ms (RR) and 208.0 ms (Random). P99 shows the same order (117.6 and 123.5 ms against 215.6–326.6 ms). Strategies that observe the current load react to the slow server; static strategies cannot.

![HOT_SPOT scenario](../../results/charts/HOT_SPOT.png)

## 4.5 SERVER_FAILURE

All 50 base runs report 100 % availability: retries hide the failed attempts until the monitor marks S2 DOWN, and the breaker stops traffic to it earlier. P95 is about 53–55 ms for four strategies and 102.6 ms for Random. Section 5 gives the detection, breaker and recovery measurements.

![SERVER_FAILURE scenario](../../results/charts/SERVER_FAILURE.png)

## 4.6 BURST

During the 10-second burst the offered load (900 req/s) is three times the total capacity (300 req/s). Every strategy rejects about 5 797 requests per run (availability 74.31–74.32 %), and successful P95 is about 1 009.5 ms because accepted requests wait in full queues. The strategies do not differ, which matches the hypothesis. The CSV files are aggregated per run, so the time course of rejections and recovery after the burst cannot be shown from this data (see §9).

![BURST scenario](../../results/charts/BURST.png)

# 5. Fault Tolerance

## 5.1 Detection time and monitoring cost

| Interval (s) | 0.25 | 0.5 (default) | 1 | 2 |
|---|---:|---:|---:|---:|
| Polling, mean detection (ms) | 137 | 275 | 549 | 1 098 |
| Heartbeat, mean detection (ms) | 637 | 1 275 | 2 549 | 5 098 |

Table 5.1 — Mean detection time by monitoring interval (SERVER_FAILURE sweep).

Detection grows linearly with the interval, and longer intervals send fewer monitoring messages. Polling detects a crash about one second earlier at the default interval because heartbeat waits for three missed beats (timeout = 3 × interval). At the default settings the maximum detection time was 443 ms for polling and 1 443 ms for heartbeat, inside the 0.7 s and 1.5 s bounds of AT-07.

![Detection time and monitoring message rate by interval](../../results/charts/monitoring-sweep.png)

## 5.2 Circuit breaker and retry

| SERVER_FAILURE | Breaker off | Breaker on |
|---|---:|---:|
| Retry off — final failures per run | 22.4 | 5.0 |
| Retry on — final failures per run | 0 | 0 |

Table 5.2 — Mean final failures per run (grid, POLLING, averaged over strategies and seeds).

Without retry, the breaker reduces final failures by 78 %: after five consecutive failures it stops sending requests to S2 before the monitor declares it DOWN. With retry, every failed attempt is repeated on another backend, so no request fails in the end, with or without the breaker. In BURST, the policies change nothing measurable (availability stays near 74.32 %): retries and breakers cannot add capacity.

![Breaker and retry grid](../../results/charts/breaker-retry-grid.png)

## 5.3 Recovery

After S2 restarts at 60 s, slow start raises its traffic share linearly. Mean recovery time in the default runs was 10 274.6 ms and the maximum 10 442.9 ms, inside the 10.5 s bound of AT-10. All seven health transitions of SRS Figure 5.2 were observed and no others.

# 6. Performance and Scalability

| Strategy | `select()` with 50 backends (ns/op) | 1 000 000 requests (s) |
|---|---:|---:|
| Round Robin | 3.1 | 1.036 |
| Weighted Round Robin | 653.5 | 1.149 |
| Least Connections | 48.0 | 1.082 |
| Random | 4.9 | 1.089 |
| Adaptive | 444.8 | 1.053 |

Table 6.1 — JMH decision cost and full-run wall time (SDD §12, `docs/evidence/90-performance.md`).

Both requirements are met by a wide margin: the slowest decision is 0.65 µs against a 1 µs target (NFR-P2), and a one-million-request run takes at most 1.15 s against 60 s (NFR-P1). The machine was a shared cloud server, not a dedicated reference machine. Weighted Round Robin and Adaptive cost more per decision because they examine every candidate; this cost is still negligible compared with the simulated service times (milliseconds).

# 7. Assessment of the Design Patterns

| Pattern | Where | What it gave us | Evidence |
|---|---|---|---|
| Strategy | `LoadBalancingStrategy` and five implementations | Runtime switching with no lost requests; the same experiment runs every algorithm | AT-02, AT-05 |
| Factory Method | `StrategyType` | One place to create strategies; a new strategy touches 2 production files | AT-06, AT-18 |
| Observer | `EventBus`, health and request events | Monitors, metrics and the Adaptive strategy react to events without knowing each other | AT-07, AT-08 |
| State | `ServerState`, `CircuitState` | Each health and circuit state has its own small class; illegal transitions cannot occur | AT-09, AT-10 |
| Proxy | `LoadBalancer`, `CircuitBreakerProxy` | Clients never see a backend; protection is added without changing the backend | AT-01, AT-09 |
| Command | `FailServerCommand`, `RecoverServerCommand`, `DegradeServerCommand` | Fault scenarios are data on a timeline, so they are reproducible and testable | AT-10, AT-13 |

Table 7.1 — Patterns, their benefit and the acceptance tests that check them.

The patterns made the experiment possible rather than only tidier: because strategies, monitors and policies are separate objects behind interfaces, the campaign could vary each factor independently with the same code. The measured run-time cost is small (§6). The main cost is in design effort: more classes and indirection, and an event order that must be kept deterministic. The deterministic scheduler and synchronous event bus were the decisions that kept results reproducible.

# 8. Success Criteria and Objectives

| ID | Criterion | Target | Result |
|---|---|---|---|
| SC1 | Features F1–F7 accepted | 7 / 7 | 7 / 7 |
| SC2 | AT-01–AT-22 pass | 100 % | 21 / 22 Pass, AT-21 Partial |
| SC3 | Availability in SERVER_FAILURE | ≥ 99 % | 100 % for every strategy and monitor |
| SC4 | Same seed gives identical CSV | 100 % | 17 / 17 campaign CSV files identical on replay |
| SC5 | Line coverage | ≥ 70 % | 97.2 % line, 92.3 % branch |
| SC6 | Use cases fully traced | 4 / 4 | 4 / 4 (Pattern–Use Case Mapping v1.2) |

Table 8.1 — Project success criteria (Project Definition §8).

AT-21 is Partial because branch protection on a private repository needs GitHub Pro (or a public repository), and the repository is private on the free plan; GitHub's API answers "Upgrade to GitHub Pro or make this repository public to enable this feature" (`docs/evidence/96-security.json`); the review rule was kept by practice, and every merged pull request has a teammate's approval.

Objectives O1–O6 are met: five runtime-switchable strategies (O1); polling and heartbeat detection with event-based failover (O2); circuit breaker, retry and slow start (O3); a reproducible five-scenario experiment engine with CSV export (O4); six patterns traced to use cases, requirements and tests (O5); and a tested code base with CI on two operating systems and two JDKs, with every member's work visible in the Git history (O6).

# 9. Testing

The suite has 76 test classes and 561 tests, run by CI on Ubuntu and Windows with JDK 17 and 21. Acceptance tests AT-01–AT-22 follow Project Plan §11; their results are in `docs/evidence/101-acceptance-campaign.md` and the test report `docs/assignment-3/TestReport.xlsx`. The test report also lists every unit-test class with its CI result. A separate CI workflow ran the full campaign on Linux, Windows and macOS, and all 17 CSV files were byte-identical across the three systems (NFR-PO1, `docs/evidence/173-csv-parity.md`). By team rule, each acceptance row is recorded by a member who did not write the code under test.

# 10. Limitations and Future Work

- **Simulation, not a real network.** There are no sockets, TLS or real traffic traces. The architecture keeps a place for a real-network mode (Architecture Overview, change scenario CS-4).
- **Small sample.** Five seeds per configuration give descriptive results, not significance tests.
- **No time series.** CSV output is aggregated per run, so the course of a burst or a recovery over time cannot be plotted. A time-bucketed export is the most useful next step.
- **One balancer, three backends in the scenarios.** Multiple balancers, sticky sessions and autoscaling are out of scope.
- **Heartbeat sweep changes two parameters.** The heartbeat timeout is three times the interval, so the sweep varies both together.
- **Machine.** Performance figures come from a shared cloud server.

Future extensions named in the Project Definition are a request-filter chain and a scenario builder.

# 11. Team

| Member | Main role |
|---|---|
| Alime Feyza Şahin | Requirements and quality lead: project definition, architecture overview, acceptance tests; health monitoring and resilience components |
| Elif Naz Özgür | Project and architecture lead: project plan, pattern mapping, repository and CI; traffic management and experiment control |
| Umut Başer | Simulation and metrics lead: SRS and use cases, simulation engine, backend model, metrics, experiments and benchmarks |

Table 11.1 — Team roles (Project Definition §9).

Work was planned as GitHub issues split equally across the three members. Every change went through a pull request approved by another member. The issue and pull-request lists per member are in `docs/TASK_MATRIX.md` (PA2) and `docs/assignment-3/TASK_MATRIX.md` (PA3 and final).

# 12. References

[1] Gamma, E., Helm, R., Johnson, R., & Vlissides, J. (1994). *Design patterns: Elements of reusable object-oriented software*. Addison-Wesley.

[2] Nygard, M. T. (2018). *Release it! Design and deploy production-ready software* (2nd ed.). Pragmatic Bookshelf.

[3] Project documents in this repository: Project Definition and Project Plan (`docs/assignment-1/`), SRS, Software Architecture Overview v1.2, Pattern–Use Case Mapping v1.2, Software Design Document (`docs/assignment-3/`), campaign data and findings (`results/`).
