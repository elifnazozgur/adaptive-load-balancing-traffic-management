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
P95 and P99 latency use logarithmic axes so small and large latency values remain visible.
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

Each figure contains P95/P99 latency, availability, fairness and backend shares. Vector SVG
versions are beside the PNGs for export and editing.

![EQUAL](charts/EQUAL.png)
![HETEROGENEOUS](charts/HETEROGENEOUS.png)
![HOT_SPOT](charts/HOT_SPOT.png)
![SERVER_FAILURE](charts/SERVER_FAILURE.png)
![BURST](charts/BURST.png)

## P99 tail-latency check

P99 is the nearest-rank 99th percentile of **successful requests within one run**.
The table reports mean ± sample SD of the five per-run P99 values in milliseconds;
it is not the P99 of requests pooled across seeds. In the revised base campaign,
both monitors have the same P99 means and SDs shown below. Other latency metrics
can still differ between monitors. Retry and breaker are enabled in these base runs.

| Scenario | RR | WRR | LC | Random | Adaptive |
|---|---:|---:|---:|---:|---:|
| EQUAL | 42.554 ± 2.239 | 42.554 ± 2.239 | 44.158 ± 2.580 | 108.917 ± 4.786 | 43.930 ± 2.491 |
| HETEROGENEOUS | 3007.557 ± 0.757 | 38.819 ± 1.749 | 57.437 ± 0.754 | 3006.041 ± 0.536 | 43.986 ± 2.133 |
| HOT_SPOT | 261.234 ± 12.918 | 215.599 ± 13.058 | 117.625 ± 4.625 | 326.627 ± 7.893 | 123.508 ± 4.127 |
| SERVER_FAILURE | 86.700 ± 23.954 | 85.634 ± 24.255 | 86.511 ± 24.020 | 184.155 ± 49.620 | 86.564 ± 23.972 |
| BURST | 1009.915 ± 0.013 | 1009.923 ± 0.009 | 1009.918 ± 0.009 | 1009.921 ± 0.009 | 1009.926 ± 0.009 |

The main strategy conclusions also hold for P99: WRR leads HETEROGENEOUS, LC and
Adaptive lead HOT_SPOT, and Random has a longer tail even in EQUAL. The small
SERVER_FAILURE differences among the four non-Random strategies are much smaller
than the between-seed SD; no significance test of their paired differences was performed.
BURST's nearly identical successful-request P99 must be read alongside its roughly
74.316% availability: unsuccessful requests are excluded from latency percentiles.

The independent-phase correction changes HOT_SPOT P99 as follows (the means apply
to both monitors):

| Strategy | Previous mean P99 (ms) | Revised mean P99 (ms) | Change |
|---|---:|---:|---:|
| RR | 258.775 | 261.234 | +0.95% |
| WRR | 207.830 | 215.599 | +3.74% |
| LC | 117.670 | 117.625 | −0.04% |
| Random | 306.727 | 326.627 | +6.49% |
| Adaptive | 124.612 | 123.508 | −0.89% |

EQUAL, HETEROGENEOUS and BURST P99 are unchanged. SERVER_FAILURE polling P99 changes
from 85.560 to 86.700 ms for RR, 85.377 to 85.634 ms for WRR, and 184.828 to
184.155 ms for Random; LC and Adaptive are unchanged. These are descriptive paired
comparisons over five seeds, not significance tests.

All 650 percentile triples satisfy `0 <= P50 <= P95 <= P99`. P99 mean and sample SD
were independently checked with Decimal arithmetic for all **130 five-seed groups**:
50 base, 40 sweep and 40 grid groups. P99 changes in 74 base, 107 sweep and 49 grid
runs relative to the original phase-aligned dataset. The full before/after base
comparison is in [charts/p99-validation.json](charts/p99-validation.json); sweep/grid
P99 summaries are retained in [charts/summary.json](charts/summary.json).
[P99 validation evidence](../docs/evidence/100-p99.md) records the checks and limits.

## Recovery deadline validation

After the independent-phase change exposed a rounded-time boundary in slow start,
the simulator was corrected to compare successful probes against the recovery deadline.
The complete 650-run campaign was regenerated and replayed. Only 80 `recovery_ms`
values changed; all other CSV fields, including P95/P99, detection, availability and
request outcomes, are identical to the preceding phased dataset. Among the 50 default
SERVER_FAILURE runs, mean recovery fell from 10474.624 to 10274.624 ms and maximum
recovery from 10832.306 to 10442.858 ms; all now meet the 10500 ms bound. The
independent P99 check still passes all 130 groups. See
[campaign/recovery-validation.json](campaign/recovery-validation.json) for the exact comparison.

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
.venv/bin/python tools/check_p99.py --charts results/reproduced-charts --baseline-commit e9029b63b0c25a5accbeba5787e340fa6116f32c
```

On Windows, use `.venv\Scripts\python` instead. The script verifies the manifest hashes
and complete matrix before drawing. It emits seven PNG/SVG pairs and `summary.json`.
The optional second command uses only the Python standard library and local Git
history to verify all P99 summaries and write `p99-validation.json`. Fetch the full
repository history if the baseline revision is absent from a shallow clone.
Fonts/rendering can vary across platforms; numeric summaries and CSV inputs are the
reproducibility boundary. Rendering was checked with the pinned packages and DejaVu Sans.
