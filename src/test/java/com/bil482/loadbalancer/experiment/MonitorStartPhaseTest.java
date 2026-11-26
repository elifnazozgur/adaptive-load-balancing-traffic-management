package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.metrics.RunReport;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Issue #97: remove polling/failure phase confounding while preserving PF-6 workloads. */
class MonitorStartPhaseTest {
    private final ScenarioRunner runner = new ScenarioRunner(line -> { });

    private RunReport run(long seed, MonitorType monitor, SimulationParameters parameters) {
        RunResult result = runner.runOne(RunSpec.of(ScenarioType.SERVER_FAILURE, StrategyType.ROUND_ROBIN,
                monitor, seed, 1, parameters));
        assertTrue(result.succeeded(), result.error().orElse(""));
        return result.report().orElseThrow();
    }

    @Test
    void seedChangesDetectionPhaseWithoutExceedingThePollingInterval() {
        Set<Double> detections = new HashSet<>();
        for (long seed = 42; seed <= 46; seed++) {
            double detection = run(seed, MonitorType.POLLING, SimulationParameters.DEFAULTS)
                    .detectionMs().orElseThrow();
            assertTrue(detection > 0 && detection <= 500, "detection ms: " + detection);
            detections.add(detection);
        }
        assertEquals(5, detections.size(), "the campaign must not repeat one phase for every seed");
    }

    @Test
    void offeredWorkloadDoesNotDependOnMonitorOrItsInterval() {
        long expected = run(42, MonitorType.POLLING, SimulationParameters.DEFAULTS).requests();
        assertEquals(18_098, expected, "the original seed-42 offered workload is preserved");
        assertEquals(expected, run(42, MonitorType.POLLING,
                SimulationParameters.DEFAULTS.withProbeInterval(0.25)).requests());
        assertEquals(expected, run(42, MonitorType.POLLING,
                SimulationParameters.DEFAULTS.withProbeInterval(2.0)).requests());
        assertEquals(expected, run(42, MonitorType.HEARTBEAT, SimulationParameters.DEFAULTS).requests());
    }
}
