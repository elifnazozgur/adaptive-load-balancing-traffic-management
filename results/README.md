# Full experiment campaign

Issue #97, UC-04 / AT-12, SRS §5.5.2–§5.5.4. The committed campaign has **650 runs**:

| Group | Configurations | Runs | CSV files |
|---|---|---:|---:|
| `campaign/base` | 5 scenarios × 5 strategies × 2 monitors × 5 seeds | 250 | 5 |
| `campaign/sweep` | SERVER_FAILURE × 4 intervals × 5 strategies × 2 monitors × 5 seeds | 200 | 4 |
| `campaign/grid` | SERVER_FAILURE/BURST × breaker on/off × retry on/off × 5 strategies × 5 seeds | 200 | 8 |

Seeds are 42–46. EQUAL, HETEROGENEOUS and HOT_SPOT use 100,000 requests per run.
SERVER_FAILURE and BURST accept arrivals over 100 simulated seconds and drain accepted
work; `--requests` is ignored for these two scenarios. Grid runs use POLLING. Base and
sweep runs enable breaker and retry. In the sweep, heartbeat timeouts are three times
the intervals (0.75/1.5/3/6 seconds), the explicit method introduced by #124.

The monitor starts at an independent seeded phase in `[0, interval)`. This is the
fourth split stream, after the existing arrival/cost/routing streams, preserving
their seeds. It prevents polling from always coinciding with the failure at t=30.
The same seed supplies a paired phase fraction across monitor types/intervals.

## Reproduce

Requires JDK 17+, Maven 3 and Python 3; the campaign tool uses only Python's standard
library. From the repository root:

```sh
mvn clean verify
python3 tools/run_campaign.py --out results/reproduced --verify-replay
```

The output directory must be new or empty. Existing results are never overwritten.
The tool runs these three commands, validates the complete matrix and CSV schema,
then optionally runs all three again and compares every CSV byte:

```sh
java -Xms128m -Xmx512m -Duser.timezone=Europe/Istanbul -jar target/adaptive-load-balancer.jar --scenario ALL --strategy ALL --monitor ALL --requests 100000 --seeds 5 --out results/reproduced/base
java -Xms128m -Xmx512m -Duser.timezone=Europe/Istanbul -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments sweep --seeds 5 --out results/reproduced/sweep
java -Xms128m -Xmx512m -Duser.timezone=Europe/Istanbul -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments grid --seeds 5 --out results/reproduced/grid
```

Use either the tool or the manual commands in a fresh directory. Manual commands do
not generate the manifest. New filenames contain the new start timestamp; compare
CSV contents by group and scenario/variant suffix, excluding the timestamp.

## Provenance and validation

`campaign/manifest.json` records the exact source commit and production-source tree,
JAR SHA-256, machine/JVM details, seeds, matrix counts and every CSV SHA-256.
`source_commit` identifies the simulator source revision used for the measurement;
the campaign data is committed after running it. The production-source tree hash
remains stable across later commits that change only data or documentation.
`console.txt` in each group retains progress, summaries and wall-clock timing; wall
time is absent from CSV data. Filenames use Europe/Istanbul time.

The committed campaign was fully replayed: **all 17 CSV contents are byte-identical**.
All 650 configurations completed; there were no `FAILED run` entries. Validation
rejects missing/duplicate configuration keys, unexpected scenarios/variants, incorrect
schema, wrong request totals, non-finite metrics and outcomes that do not sum to requests.
This includes #125's correction to the fixed-scenario throughput denominator.

The current dataset replaces the original phase-aligned campaign following review.
Validation confirmed all 650 offered request counts stayed unchanged; all fields
except monitoring-message counts in the 100 EQUAL/HETEROGENEOUS control runs were
byte-identical. `phase-validation.json` records this comparison. The original data
remains available in the PR's earlier commits, rather than being mixed into the new
campaign. The phased simulator passes 540 tests, including monitor-phase variation
and offered-workload independence checks.

The five hypotheses were stated in SRS §5.5.2 before running the campaign. Charts and
findings are delivered separately by #100; results contradicting a hypothesis remain
in this dataset. The data is deterministic simulation evidence, not real network or
production-system performance data.
