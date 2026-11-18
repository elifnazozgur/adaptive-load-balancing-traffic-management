# Campaign findings against the stated hypotheses

Issue #100; SRS §5.5.2–§5.5.3 and Plan §5 P5. The source is the full,
replayed 650-run campaign described in [README.md](README.md). No runs were excluded.
Each base comparison uses five seeds (42–46) **per monitor**. The table below uses
POLLING; the scenario figures show both detectors. Raw values and sample SD are in
[charts/summary.json](charts/summary.json).

## How to read the figures

RR = Round Robin, WRR = Weighted Round Robin, LC = Least Connections, RND = Random,
ADP = Adaptive. Bars show the mean across seeds; error bars are **sample standard
deviations**, not confidence intervals or significance tests. Count axes clip lower
SD whiskers at zero; numeric SD values are retained in the JSON. Successful-request
P95 latency uses a logarithmic axis so small and large latency values remain visible.
Availability/fairness axes start at zero. Backend shares count all final outcomes
attributed to each backend, divided by all outcomes; intermediate retry attempts are
excluded, and unrouted rejections can make the stack total less than 100%.
Failed requests do not contribute to latency percentiles, so always read latency
alongside availability. CSV availability and rates have two decimals; small differences
can be hidden by that required rounding.

The hypotheses below were stated in SRS §5.5.2 before the experiment. "Supported"
means a descriptive match in these runs, not a universal claim or a statistical test.

## Hypothesis checks

| Scenario | Prior hypothesis | Observation across five seeds | Assessment |
|---|---|---|---|
| EQUAL | Strategies differ little; Round Robin is sufficient. | RR mean latency 15.530 ms, P95 30.601 ms; Random 29.621 ms / 74.323 ms. Every strategy has 100% availability. | **Partly contradicted.** RR is sufficient here, but Random's mean is 1.91× and P95 is 2.43× RR's, so "differ little" does not hold for all five algorithms. |
| HETEROGENEOUS | RR overloads S3; WRR and Adaptive are best. | RR P95 2291.586 ms versus WRR 28.410, Adaptive 33.745 and LC 35.990 ms. Capacity-normalized fairness: RR 0.7331, WRR 1.0000. | **Supported for P95 latency.** WRR is best; Adaptive is second. LC has a lower mean latency than Adaptive (13.681 versus 17.128 ms), so "best" depends on the metric. The shares/fairness are consistent with RR overloading the slow backend; no queue time series is exported. |
| HOT_SPOT | LC and Adaptive beat static strategies. | P95: LC 78.600, Adaptive 82.863, WRR 139.441, RR 168.323 and Random 207.977 ms. | **Supported for latency in these runs.** LC and Adaptive lead for both mean and P95 latency; all five have 100% availability. |
| SERVER_FAILURE | Detection, breaker and retry keep availability at or above 99%. | All 50 base runs have 100% reported availability. Mean detection: polling 274.624 ms, default heartbeat 1274.624 ms. | **Target met.** With retry off, the grid averages 5 final failures with the breaker versus 22.4 without it; retry on gives zero final failures with either breaker setting. |
| BURST | Rejections rise during the burst regardless of strategy; differences may appear in recovery. | Every strategy rejects requests; mean rejected counts are 5796.4–5798.4, availability 74.310–74.318%, P95 about 1009.5 ms. | **Consistent at run level; temporal claim not established.** Aggregate CSVs have no time buckets, so they cannot identify when rejections rise or compare recovery trajectories. This is a finding/measurement limit, not evidence that the temporal hypothesis is false. |

## Figures by scenario

Each figure contains latency, availability, fairness and backend shares. Vector SVG
versions are beside the PNGs for export and editing.

![EQUAL](charts/EQUAL.png)
![HETEROGENEOUS](charts/HETEROGENEOUS.png)
![HOT_SPOT](charts/HOT_SPOT.png)
![SERVER_FAILURE](charts/SERVER_FAILURE.png)
![BURST](charts/BURST.png)

## Monitoring interval sweep

![Detection and monitoring message rate](charts/monitoring-sweep.png)

Mean detection times across seeds for intervals 0.25/0.5/1/2 seconds are
137.312/274.624/549.248/1098.496 ms for polling and
637.312/1274.624/2549.248/5098.496 ms for heartbeat. Longer intervals reduce message
rates. Heartbeat timeouts scale as 3× interval, as documented in #124, so this sweep
changes both interval and timeout, not interval alone.

The original dataset was phase-aligned: monitors started at t=0 and the failure at
t=30 coincided with every polling interval. Following review, the campaign was
regenerated with monitor start uniform in [0, interval), using a fourth independent
split stream after arrivals/cost/routing. The same seed supplies a paired phase
fraction across monitors/intervals. Five distinct phases now avoid the artificial
zero-latency result. All 650 offered request counts were preserved, and the 100
fault-free EQUAL/HETEROGENEOUS controls kept identical non-monitoring fields.
The earlier dataset remains in PR history; these figures use only the revised data.
Five seeds remain a small descriptive sample, not a general latency distribution.

The figure averages the five strategies within each seed, then reports mean/sample
SD across the five seeds. Message rates are approximate: run duration is inferred
from succeeded/throughput, whose CSV value is rounded, with a minimum of 100 seconds.
The runner advances in one-second batches and may count monitor activity during the
final batch after the last response; this is another small rate-estimation limit.

## Breaker/retry grid

![Breaker and retry grid](charts/breaker-retry-grid.png)

For SERVER_FAILURE, retry-on configurations have zero final unsuccessful requests.
With retry off, enabling the breaker limits the mean to 5 final failures per run,
versus 22.4 without it (averaged across strategies/seeds); these failures occur before
detection. This is a meaningful breaker effect in this controlled configuration,
which was hidden in the earlier phase-aligned dataset. Retry masks failed attempts
from the final logical-outcome counters, so zero final failures does not mean no
backend attempt failed. The comparison does not establish production-system effects
or statistical significance beyond the observed five-seed simulation.

For BURST, policy variants all remain near 74.316% availability and about 5797
unsuccessful requests per run; retry changes the aggregate mean by less than one
request. A burst offers 900 req/s against 300 req/s nominal capacity, so retries and
breakers cannot create the missing capacity. Failed-before-detection is zero because
this scenario has no injected backend failure.

## Reproduce charts

Use Python 3.12 in a virtual environment; the plotting stack is pinned separately
from the dependency-free Java simulator:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r tools/requirements-charts.txt
.venv/bin/python tools/plot_campaign.py --out results/reproduced-charts
```

On Windows, use `.venv\Scripts\python` instead. The script verifies the manifest hashes
and complete matrix before drawing. It emits seven PNG/SVG pairs and `summary.json`.
Fonts/rendering can vary across platforms; numeric summaries and CSV inputs are the
reproducibility boundary. Rendering was checked with the pinned packages and DejaVu Sans.
