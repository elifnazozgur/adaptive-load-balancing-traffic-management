package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.RunSpec;
import com.bil482.loadbalancer.experiment.ScenarioRunner;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.experiment.SimulationParameters;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.metrics.RunReport;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AT-07 (SRS UC-03, PF-3; Plan §11): in SERVER_FAILURE the failed backend is detected within
 * 0.7 s with the polling monitor and within 1.5 s with the heartbeat monitor, for every
 * strategy and seeds 42-46.
 *
 * <p>Two views are checked: the detection time the run reports (ScenarioRunner, with its
 * random monitor phase) and the DOWN event itself (AcceptanceHarness, monitor phase 0).
 */
class AT07FailureDetectionBoundTest {

    /** SERVER_FAILURE: S2 fails at 30 s and is recovered at 60 s (SRS §5.5.2). */
    private static final double FAIL_AT = 30.0;
    private static final double RECOVER_AT = 60.0;

    private static double boundSeconds(MonitorType monitor) {
        return switch (monitor) {
            case POLLING -> 0.7;
            case HEARTBEAT -> 1.5;
        };
    }

    @Test
    void reportedDetectionTimeIsWithinTheBound() {
        ScenarioRunner runner = new ScenarioRunner(line -> { });
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                for (long seed = 42; seed <= 46; seed++) {
                    String run = strategy + "/" + monitor + "/seed " + seed;
                    RunReport report = runner.runOne(RunSpec.of(ScenarioType.SERVER_FAILURE, strategy,
                            monitor, seed, 1, SimulationParameters.DEFAULTS)).report().orElseThrow();
                    assertTrue(report.detectionMs().isPresent(), run + ": no detection was reported");
                    double detectionMs = report.detectionMs().getAsDouble();
                    assertTrue(detectionMs > 0 && detectionMs <= boundSeconds(monitor) * 1000,
                            run + ": detection ms " + detectionMs);
                }
            }
        }
    }

    @Test
    void theFailedBackendIsObservedDownOnceAndWithinTheBound() {
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                for (long seed = 42; seed <= 46; seed++) {
                    String run = strategy + "/" + monitor + "/seed " + seed;
                    AcceptanceHarness h = new AcceptanceHarness(ScenarioType.SERVER_FAILURE.scenario(),
                            strategy, monitor, seed).run();

                    List<HealthEvent> downs = h.healthEvents.stream()
                            .filter(e -> e.to() == HealthStatus.DOWN).toList();
                    // Only S2 fails, so no other backend may be reported DOWN (no false alarm).
                    assertEquals(1, downs.size(), run + ": DOWN events " + downs);
                    HealthEvent down = downs.get(0);
                    assertEquals("S2", down.backend(), run);
                    double delay = down.time() - FAIL_AT;
                    assertTrue(delay >= 0 && delay <= boundSeconds(monitor),
                            run + ": detected " + delay + " s after the failure");
                    assertTrue(down.time() < RECOVER_AT, run);
                }
            }
        }
    }
}
