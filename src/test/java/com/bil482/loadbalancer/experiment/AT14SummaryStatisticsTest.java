package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.*;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.metrics.RunReport;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

/** AT-14 / UI-3: independently recompute means and sample SD across seeds (±0.001). */
class AT14SummaryStatisticsTest {
    @Test
    void everySummaryMetricMatchesAnIndependentSeedCalculation() {
        List<RunResult> results = new ArrayList<>();
        ScenarioRunner runner = new ScenarioRunner(line -> { });
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                for (long seed : new long[]{42, 43, 44}) {
                    RunResult result = runner.runOne(RunSpec.of(ScenarioType.HOT_SPOT, strategy, monitor,
                            seed, 1000, SimulationParameters.DEFAULTS));
                    assertTrue(result.succeeded(), result.error().orElse(""));
                    results.add(result);
                }
            }
        }
        var rows = Summary.rows(results);
        assertEquals(10, rows.size());
        for (Summary.Row row : rows) {
            var reports = results.stream().flatMap(r -> r.report().stream()).filter(r ->
                    r.strategy().equals(row.strategy()) && r.monitor().equals(row.monitor())).toList();
            assertEquals(3, row.runs());
            check(row.avgMs(), reports, RunReport::avgMs);
            check(row.p95Ms(), reports, RunReport::p95Ms);
            check(row.throughputRps(), reports, RunReport::throughputRps);
            check(row.failedPct(), reports, r -> 100.0 * (r.failed() + r.timedOut() + r.rejected()) / r.requests());
            check(row.fairness(), reports, RunReport::fairness);
        }
    }

    private static void check(Summary.Stat actual, List<RunReport> reports, ToDoubleFunction<RunReport> metric) {
        // Welford's one-pass algorithm is independent of Summary's two-pass implementation.
        int n = 0;
        double mean = 0, m2 = 0;
        for (RunReport r : reports) {
            n++;
            double delta = metric.applyAsDouble(r) - mean;
            mean += delta / n;
            m2 += delta * (metric.applyAsDouble(r) - mean);
        }
        assertEquals(mean, actual.mean(), 0.001);
        assertEquals(Math.sqrt(m2 / (n - 1)), actual.sd(), 0.001);
    }
}
