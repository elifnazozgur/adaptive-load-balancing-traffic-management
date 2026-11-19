package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.ScenarioType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * AT-03 (SRS UC-01 4a/6a, PF-4): a request whose first attempt fails is retried on a
 * different backend and succeeds there; no request uses more than 3 attempts.
 *
 * <p>The failure is injected by the SERVER_FAILURE crash of S2 at t = 30 s: the requests S2
 * is serving fail at once, and with heartbeat monitoring S2 keeps receiving requests until
 * it is detected. RetryAndTimeoutTest covers the same rules with stub backends;
 * this test checks them in the full system.
 */
class AT03RetryOnADifferentBackendTest {

    @Test
    void failedFirstAttemptSucceedsOnADifferentBackendWithinThreeAttempts() {
        int retriedInAllRuns = 0;
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                for (long seed = 42; seed <= 46; seed++) {
                    String run = strategy + "/" + monitor + "/seed " + seed;
                    AcceptanceHarness h = new AcceptanceHarness(ScenarioType.SERVER_FAILURE.scenario(),
                            strategy, monitor, seed).run();

                    Map<String, List<String>> attempts = new LinkedHashMap<>(); // request -> backends
                    h.dispatches.forEach(d -> attempts.computeIfAbsent(d.request(), k -> new ArrayList<>())
                            .add(d.backend()));
                    Map<String, Response> finals = new LinkedHashMap<>();
                    h.responses.forEach(r -> finals.put(r.request().id(), r));

                    int retried = 0;
                    for (Map.Entry<String, List<String>> entry : attempts.entrySet()) {
                        List<String> backends = entry.getValue();
                        assertTrue(backends.size() <= 3, run + ": " + entry);
                        assertEquals(backends.size(), new HashSet<>(backends).size(),
                                run + ": a retry went to a backend already tried: " + entry);
                        if (backends.size() > 1) {
                            retried++;
                            Response last = finals.get(entry.getKey());
                            assertEquals(Outcome.SUCCESS, last.outcome(), run + ": " + entry);
                            assertNotEquals(backends.get(0), last.servedBy(), run + ": " + entry);
                        }
                    }
                    // Heartbeat detects the crash after about 1 s, so S2 keeps failing first
                    // attempts in every heartbeat run. With polling at phase 0 the crash is
                    // detected at once, and S2 may happen to be idle at t = 30 s.
                    if (monitor == MonitorType.HEARTBEAT) {
                        assertTrue(retried > 0, run + ": no request was retried");
                    }
                    retriedInAllRuns += retried;
                }
            }
        }
        assertTrue(retriedInAllRuns > 0, "the injected failure never caused a retry");
    }
}