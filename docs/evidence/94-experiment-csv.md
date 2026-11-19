# Experiment and CSV acceptance evidence

Issue #94 covers SRS UC-04, §5.5.4, PF-5/PF-6, UI-3, NFR-R1 and NFR-PO1.

| Check | Executable evidence |
|---|---|
| AT-12 | `AT12ExperimentCsvTest`: all five scenarios × five strategies × both monitors; exactly one row per run, all 23 columns, outcome conservation, required precision and fixed-duration semantics. |
| AT-13 | `AT13ReproducibleCsvTest`: two fresh CLI invocations with seeds 42/43 produce identical bytes for every scenario. |
| AT-14 | `AT14SummaryStatisticsTest`: all summary metrics independently recomputed using Welford's algorithm across three seeds; mean and sample SD agree within 0.001. |
| AT-19 | `AT19CsvLocaleTest`: all scenario CSV bytes match under `en-US` and `tr-TR`; the process locale is restored after the check. |

Run `mvn clean verify`, or run only these checks with:

```sh
mvn -Dtest=AT12ExperimentCsvTest,AT13ReproducibleCsvTest,AT14SummaryStatisticsTest,AT19CsvLocaleTest test
```

Local validation: OpenJDK 17.0.21, Linux, 538 tests, zero failures/errors/skips.
These are acceptance-sized workloads, not the five-seed full campaign of #97.

The runner now uses at least the full 100-second horizon for SERVER_FAILURE/BURST
when computing throughput, preserving later completion time when work drains beyond
100 seconds. This includes the small metric correction deferred during review of
#120–#124; for BURST/Round Robin/Polling/seed 42 the corrected value is 167.88 req/s.
