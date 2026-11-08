package com.bil482.loadbalancer.balancer.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdaptiveStrategyTest {

    private static final Request REQUEST = new Request("r1", 0.0, 1, 1.0);

    private static RequestCompletedEvent done(String backend, double latency) {
        return new RequestCompletedEvent(1.0, backend, latency, Outcome.SUCCESS);
    }

    @Test
    void returnsEmptyForNoCandidates() {
        assertTrue(new AdaptiveStrategy().select(REQUEST, List.of()).isEmpty());
    }

    @Test
    void withoutSamplesUsesNominalServiceTime() {
        // nominal latency = 1 / capacity: s1 0.1, s2 0.05 -> the faster s2 wins.
        TestBackend s1 = new TestBackend("s1", 1, 10, 0);
        TestBackend s2 = new TestBackend("s2", 1, 20, 0);
        AdaptiveStrategy strategy = new AdaptiveStrategy();

        assertEquals(0.1, strategy.latencyEstimate(s1), 1e-12);
        assertSame(s2, strategy.select(REQUEST, List.of(s1, s2)).orElseThrow());
    }

    @Test
    void scoreUsesLatencyConnectionsAndWeight() {
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        strategy.onEvent(done("s1", 0.5));
        TestBackend s1 = new TestBackend("s1", 2, 10, 3);

        // 0.5 x (3 + 1) / 2 = 1.0
        assertEquals(1.0, strategy.score(s1), 1e-12);
    }

    @Test
    void movingAverageUsesAlphaPointTwo() {
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        TestBackend s1 = TestBackend.of("s1");
        strategy.onEvent(done("s1", 1.0));
        assertEquals(1.0, strategy.latencyEstimate(s1), 1e-12, "first sample is taken as it is");

        strategy.onEvent(done("s1", 2.0));
        assertEquals(0.2 * 2.0 + 0.8 * 1.0, strategy.latencyEstimate(s1), 1e-12);
    }

    @Test
    void ignoresRequestsThatWereNotServed() {
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        strategy.onEvent(new RequestCompletedEvent(1.0, "s1", 0.0, Outcome.REJECTED_QUEUE_FULL));
        strategy.onEvent(new RequestCompletedEvent(1.0, null, 0.0, Outcome.REJECTED_NO_BACKEND));

        assertEquals(1.0, strategy.latencyEstimate(TestBackend.of("s1")), 1e-12);
    }

    @Test
    void alwaysChoosesTheLowestScore() {
        // AT-02 (Adaptive): the backend with the lowest E8 score is chosen.
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        strategy.onEvent(done("slow", 0.9));
        strategy.onEvent(done("busy", 0.1));
        strategy.onEvent(done("ok", 0.2));
        List<Backend> candidates = List.of(
                new TestBackend("slow", 1, 10, 0),  // 0.9 x 1 / 1 = 0.9
                new TestBackend("busy", 1, 10, 9),  // 0.1 x 10 / 1 = 1.0
                new TestBackend("ok", 1, 10, 1));   // 0.2 x 2 / 1 = 0.4

        Backend chosen = strategy.select(REQUEST, candidates).orElseThrow();

        assertEquals("ok", chosen.id());
        for (Backend b : candidates) {
            assertTrue(strategy.score(chosen) <= strategy.score(b));
        }
    }

    @Test
    void tieGoesToTheFirstCandidate() {
        TestBackend a = TestBackend.of("a");
        TestBackend b = TestBackend.of("b");
        assertSame(a, new AdaptiveStrategy().select(REQUEST, List.of(a, b)).orElseThrow());
    }

    @Test
    void subscribedToReceivesCompletionsFromTheBus() {
        EventBus bus = new EventBus();
        AdaptiveStrategy strategy = AdaptiveStrategy.subscribedTo(bus);

        bus.publish(done("s1", 0.3));

        assertEquals(0.3, strategy.latencyEstimate(TestBackend.of("s1")), 1e-12);
    }

    @Test
    void stopsLearningAfterUnsubscribe() {
        // UC-02 step 3: a replaced strategy receives no more events.
        EventBus bus = new EventBus();
        AdaptiveStrategy strategy = AdaptiveStrategy.subscribedTo(bus);
        assertTrue(bus.unsubscribe(RequestCompletedEvent.class, strategy));

        bus.publish(done("s1", 0.3));

        assertEquals(1.0, strategy.latencyEstimate(TestBackend.of("s1")), 1e-12);
    }

    @Test
    void newInstanceStartsWithoutSamples() {
        // UC-02 3a: selecting ADAPTIVE again creates a fresh instance with an empty table.
        AdaptiveStrategy old = new AdaptiveStrategy();
        old.onEvent(done("s1", 5.0));
        assertEquals(1.0, new AdaptiveStrategy().latencyEstimate(TestBackend.of("s1")), 1e-12);
    }

    @Test
    void hasTheStrategyTypeName() {
        assertEquals("ADAPTIVE", new AdaptiveStrategy().name());
    }

    @Test
    void rejectsNullArguments() {
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        assertThrows(NullPointerException.class, () -> strategy.select(null, List.of()));
        assertThrows(NullPointerException.class, () -> strategy.select(REQUEST, null));
        assertThrows(NullPointerException.class, () -> AdaptiveStrategy.subscribedTo(null));
    }
}
