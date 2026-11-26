package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.RateProfile;
import com.bil482.loadbalancer.experiment.CostModel;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.Scenario;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.experiment.TimelineEvent;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/**
 * AT-04 (SRS UC-01 2a, PF-4): when every backend is DOWN, 100 % of new requests end as
 * REJECTED_NO_BACKEND and the run throws no exception.
 */
class AT04AllBackendsDownTest {

    /** All three backends crash at 10 s and stay down until the end of the 30 s window. */
    static final Scenario ALL_DOWN = new Scenario("AT04_ALL_DOWN",
            ScenarioType.SERVER_FAILURE.scenario().backends(), RateProfile.constant(180.0),
            CostModel.constant(1.0), List.of(
                    TimelineEvent.fail(10.0, "S1"),
                    TimelineEvent.fail(10.0, "S2"),
                    TimelineEvent.fail(10.0, "S3")),
            OptionalDouble.of(30.0));

    @Test
    void everyRequestIsRejectedWithNoBackendOnceAllBackendsAreDown() {
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                String run = strategy + "/" + monitor;
                AcceptanceHarness h = new AcceptanceHarness(ALL_DOWN, strategy, monitor, 42);
                assertDoesNotThrow(h::run);

                List<HealthEvent> down = h.healthEvents.stream().filter(e -> e.to() == HealthStatus.DOWN).toList();
                assertEquals(3, down.size(), run + ": all three backends must be detected DOWN");
                double allDown = down.get(2).time();

                List<Response> after = h.responses.stream()
                        .filter(r -> r.request().arrivalTime() > allDown).toList();
                assertTrue(after.size() > 1000, run + ": " + after.size() + " requests after " + allDown);
                assertTrue(after.stream().allMatch(r -> r.outcome() == Outcome.REJECTED_NO_BACKEND),
                        run + ": not rejected: " + after.stream()
                                .filter(r -> r.outcome() != Outcome.REJECTED_NO_BACKEND).limit(3).toList());
                assertTrue(h.dispatches.stream().noneMatch(d -> d.time() > allDown),
                        run + ": a request was dispatched while every backend was DOWN");
                assertEquals(h.accepted(), (long) h.responses.size(), run + ": every request gets one response");
            }
        }
    }
}