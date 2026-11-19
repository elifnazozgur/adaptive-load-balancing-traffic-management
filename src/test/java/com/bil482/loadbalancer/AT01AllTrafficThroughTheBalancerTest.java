package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.Scenario;
import com.bil482.loadbalancer.experiment.ScenarioType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * AT-01 (SRS PF-1, UC-01): every request gets exactly one response through the load
 * balancer, and every backend that serves a request was in the routing pool when the load
 * balancer dispatched it.
 *
 * <p>SERVER_FAILURE and BURST are the fixed-duration scenarios: one removes a backend from
 * the pool, the other fills queues, so both the pool and the rejection paths are covered.
 */
class AT01AllTrafficThroughTheBalancerTest {

    @Test
    void everyResponseComesThroughTheBalancerFromABackendInThePool() {
        for (Scenario scenario : List.of(ScenarioType.SERVER_FAILURE.scenario(), ScenarioType.BURST.scenario())) {
            Set<String> pool = new HashSet<>();
            scenario.backends().forEach(b -> pool.add(b.id()));
            for (StrategyType strategy : StrategyType.values()) {
                for (MonitorType monitor : MonitorType.values()) {
                    String run = scenario.name() + "/" + strategy + "/" + monitor;
                    AcceptanceHarness h = new AcceptanceHarness(scenario, strategy, monitor, 42).run();

                    // 100 % of requests are answered, each exactly once.
                    assertTrue(h.accepted() > 0, run);
                    assertEquals(h.accepted(), (long) h.responses.size(), run + ": every request gets one response");
                    Set<String> ids = new HashSet<>();
                    h.responses.forEach(r -> ids.add(r.request().id()));
                    assertEquals((long) h.responses.size(), (long) ids.size(), run + ": no request answered twice");

                    // The serving backend got the request from the load balancer while in the pool.
                    Map<String, Boolean> dispatched = new HashMap<>(); // "request|backend" -> in pool
                    h.dispatches.forEach(d -> dispatched.merge(d.request() + "|" + d.backend(), d.inPool(),
                            Boolean::logicalAnd));
                    for (Response r : h.responses) {
                        if (r.servedBy() == null) {
                            continue; // REJECTED_NO_BACKEND: no backend was chosen
                        }
                        assertTrue(pool.contains(r.servedBy()), run + ": unknown backend " + r.servedBy());
                        Boolean inPool = dispatched.get(r.request().id() + "|" + r.servedBy());
                        assertTrue(inPool != null, run + ": " + r + " did not come through the load balancer");
                        assertTrue(inPool, run + ": " + r + " was served by a backend outside the pool");
                    }
                }
            }
        }
    }
}