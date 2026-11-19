package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AT-22 (SRS NFR-R3, UC-04 4a), runner part: a run that throws is reported as failed and
 * the remaining runs still execute with real simulations.
 *
 * <p>The test seam of ScenarioRunner throws for one chosen run and delegates every other
 * run to a real ScenarioRunner, so the runs before and after the failure are not stubs.
 */
class AT22FailingRunIsolationTest {

    @Test
    void aFailingRunDoesNotStopTheOthers() {
        ScenarioRunner real = new ScenarioRunner(line -> { });
        List<RunSpec> specs = new ArrayList<>();
        for (StrategyType strategy : StrategyType.values()) {
            specs.add(RunSpec.of(ScenarioType.EQUAL, strategy, MonitorType.POLLING, 42, 500,
                    SimulationParameters.DEFAULTS));
        }
        RunSpec broken = specs.get(1);
        List<RunSpec> executed = new ArrayList<>();
        ScenarioRunner runner = new ScenarioRunner(line -> { }, spec -> {
            executed.add(spec);
            if (spec == broken) {
                throw new IllegalStateException("injected failure");
            }
            return real.runOne(spec).report().orElseThrow();
        });

        List<RunResult> results = runner.run(specs, false);

        assertEquals(specs, executed, "every run is attempted, in order");
        assertEquals(specs.size(), results.size());
        for (int i = 0; i < results.size(); i++) {
            RunResult result = results.get(i);
            if (i == 1) {
                assertFalse(result.succeeded());
                assertTrue(result.error().orElseThrow().contains("injected failure"), result.toString());
            } else {
                assertTrue(result.succeeded(), result.toString());
                assertEquals(500, result.report().orElseThrow().requests());
            }
        }
    }
}