package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.RunSpec;
import com.bil482.loadbalancer.experiment.ScenarioRunner;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.experiment.SimulationParameters;
import org.junit.jupiter.api.Test;

/**
 * AT-11 (Project Definition SC3, SRS PF-3): in SERVER_FAILURE the mean availability over
 * seeds 42-46 is at least 99.0 % for every strategy, with either monitor.
 *
 * <p>Runs through ScenarioRunner, the same path as the CLI, so breaker and retry are on as
 * in the delivered experiment.
 */
class AT11AvailabilityUnderServerFailureTest {

    @Test
    void meanAvailabilityIsAtLeast99PercentForEveryStrategy() {
        ScenarioRunner runner = new ScenarioRunner(line -> { });
        for (MonitorType monitor : MonitorType.values()) {
            for (StrategyType strategy : StrategyType.values()) {
                double sum = 0;
                for (long seed = 42; seed <= 46; seed++) {
                    sum += runner.runOne(RunSpec.of(ScenarioType.SERVER_FAILURE, strategy, monitor, seed, 1,
                            SimulationParameters.DEFAULTS)).report().orElseThrow().availabilityPct();
                }
                double mean = sum / 5;
                assertTrue(mean >= 99.0, strategy + "/" + monitor + ": mean availability " + mean + " %");
            }
        }
    }
}