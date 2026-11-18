package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.metrics.RunReport;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class SummaryTest {

    private static RunResult result(long seed, double avg, double availability) {
        RunSpec spec = RunSpec.of(ScenarioType.EQUAL, StrategyType.RANDOM, MonitorType.POLLING, seed, 10,
                SimulationParameters.DEFAULTS);
        long ok = Math.round(availability / 10);
        RunReport report = new RunReport("EQUAL", "RANDOM", "POLLING", seed, 10, avg, avg, avg * 2, avg * 3, 50.0,
                ok, 10 - ok, 0, 0, availability, 0.9, OptionalDouble.empty(), OptionalDouble.empty(), 0, 0,
                Map.of("S1", 100.0));
        return new RunResult(spec, Optional.of(report), Optional.empty());
    }

    @Test
    void meanAndSampleStandardDeviationOverSeeds() {
        List<Summary.Row> rows = Summary.rows(List.of(result(42, 10.0, 100.0), result(43, 20.0, 90.0),
                result(44, 30.0, 80.0)));
        assertEquals(1, rows.size());
        Summary.Row row = rows.get(0);
        assertEquals(3, row.runs());
        assertEquals(20.0, row.avgMs().mean(), 1e-9);
        assertEquals(10.0, row.avgMs().sd(), 1e-9); // sqrt(((-10)² + 0 + 10²) / 2)
        assertEquals(10.0, row.failedPct().mean(), 1e-9);
        assertEquals(0.0, row.fairness().sd(), 1e-12);
    }

    @Test
    void singleSeedHasZeroDeviationAndFailedRunsAreListed() {
        RunSpec spec = RunSpec.of(ScenarioType.EQUAL, StrategyType.RANDOM, MonitorType.HEARTBEAT, 7, 10,
                SimulationParameters.DEFAULTS);
        String text = Summary.format(List.of(result(42, 10.0, 100.0), RunResult.failed(spec, "boom")), false);
        assertTrue(text.contains("10.000 +/- 0.000"), text);
        assertTrue(text.contains("FAILED run: EQUAL RANDOM HEARTBEAT seed 7: boom"), text);
    }
}
