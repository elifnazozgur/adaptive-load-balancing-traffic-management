package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AT-08 (SRS UC-03 step 5, PF-3): after a backend's DOWN event the load balancer sends it no
 * request until the event that leaves DOWN, for every strategy, monitor and seed 42-46.
 */
class AT08NoTrafficToDownBackendTest {

    @Test
    void noRequestIsSentToADownBackend() {
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                for (long seed = 42; seed <= 46; seed++) {
                    String run = strategy + "/" + monitor + "/seed " + seed;
                    AcceptanceHarness h = new AcceptanceHarness(ScenarioType.SERVER_FAILURE.scenario(),
                            strategy, monitor, seed).run();

                    // The check is not vacuous: S2 is detected DOWN and gets traffic again later.
                    double down = h.healthEvents.stream()
                            .filter(e -> e.backend().equals("S2") && e.to() == HealthStatus.DOWN)
                            .mapToDouble(HealthEvent::time).findFirst().orElse(Double.NaN);
                    assertTrue(!Double.isNaN(down), run + ": S2 was never observed DOWN");
                    assertTrue(h.dispatches.stream().anyMatch(d -> d.backend().equals("S2") && d.time() > down),
                            run + ": S2 never returned to the pool");

                    List<AcceptanceHarness.Dispatch> violations = h.dispatches.stream()
                            .filter(d -> !d.inPool()).toList();
                    assertTrue(violations.isEmpty(), run + ": sent to a DOWN backend: "
                            + violations.stream().limit(5).toList());
                }
            }
        }
    }
}