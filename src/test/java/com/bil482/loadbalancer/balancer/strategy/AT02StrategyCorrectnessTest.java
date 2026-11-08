package com.bil482.loadbalancer.balancer.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/** AT-02: the five strategies satisfy their routing criteria through the public factory. */
class AT02StrategyCorrectnessTest {
    private static final int REQUESTS = 10_000;
    private static final Request REQUEST = new Request("acceptance", 0.0, 1, 1.0);

    @Test
    void roundRobinCountsDifferByAtMostOne() {
        List<Backend> backends = List.of(TestBackend.of("S1"), TestBackend.of("S2"), TestBackend.of("S3"));
        int[] counts = selections(StrategyType.ROUND_ROBIN, backends);

        assertEquals(REQUESTS, Arrays.stream(counts).sum());
        assertTrue(Arrays.stream(counts).max().orElseThrow()
                - Arrays.stream(counts).min().orElseThrow() <= 1, Arrays.toString(counts));
    }

    @Test
    void weightedRoundRobinSharesAreWithinOnePercentagePointOfTheirWeights() {
        List<Backend> backends = List.of(new TestBackend("S1", 4, 200, 0),
                new TestBackend("S2", 2, 100, 0), new TestBackend("S3", 1, 50, 0));
        int[] counts = selections(StrategyType.WEIGHTED_ROUND_ROBIN, backends);
        double[] expectedShares = {4.0 / 7.0, 2.0 / 7.0, 1.0 / 7.0};

        assertEquals(REQUESTS, Arrays.stream(counts).sum());
        for (int i = 0; i < counts.length; i++) {
            assertEquals(expectedShares[i], counts[i] / (double) REQUESTS, 0.01,
                    "weighted share of " + backends.get(i).id());
        }
    }

    @Test
    void leastConnectionsAlwaysChoosesTheCurrentMinimumRegardlessOfCapacityOrWeight() {
        LoadBalancingStrategy strategy = create(StrategyType.LEAST_CONNECTIONS, new EventBus());
        int[][] connections = {{8, 2, 5}, {0, 2, 1}, {9, 4, 1}, {3, 3, 7}};
        int[] expected = {1, 0, 2, 0};
        for (int i = 0; i < connections.length; i++) {
            List<Backend> backends = List.of(new TestBackend("S1", 1, 50, connections[i][0]),
                    new TestBackend("S2", 4, 200, connections[i][1]),
                    new TestBackend("S3", 2, 100, connections[i][2]));

            assertSame(backends.get(expected[i]), strategy.select(REQUEST, backends).orElseThrow());
        }
    }

    @Test
    void randomSharesPassTheUniformChiSquaredCriterion() {
        List<Backend> backends = List.of(TestBackend.of("S1"), TestBackend.of("S2"), TestBackend.of("S3"));
        int[] counts = selections(StrategyType.RANDOM, backends);
        double expected = REQUESTS / 3.0;
        double chiSquared = 0.0;
        for (int count : counts) {
            double difference = count - expected;
            chiSquared += difference * difference / expected;
        }
        // Three categories give two degrees of freedom: the upper-tail p-value is exp(-x/2).
        double pValue = StrictMath.exp(-chiSquared / 2.0);

        assertEquals(REQUESTS, Arrays.stream(counts).sum());
        assertTrue(pValue > 0.01, "counts=" + Arrays.toString(counts) + ", p=" + pValue);
    }

    @Test
    void adaptiveUsesColdCapacityThenSuccessfulLatencyFeedbackAndCurrentLoad() {
        EventBus bus = new EventBus();
        LoadBalancingStrategy strategy = create(StrategyType.ADAPTIVE, bus);
        List<Backend> cold = List.of(new TestBackend("S1", 1, 100, 0),
                new TestBackend("S2", 2, 100, 0), new TestBackend("S3", 1, 400, 0));
        // Cold scores: 0.01, 0.005, 0.0025 seconds.
        assertSame(cold.get(2), strategy.select(REQUEST, cold).orElseThrow());

        bus.publish(new RequestCompletedEvent(1.0, "S1", 0.1, Outcome.SUCCESS));
        bus.publish(new RequestCompletedEvent(1.0, "S2", 0.3, Outcome.SUCCESS));
        bus.publish(new RequestCompletedEvent(1.0, "S3", 0.2, Outcome.SUCCESS));
        // Learned scores: 0.1, 0.15, 0.2 seconds.
        assertSame(cold.get(0), strategy.select(REQUEST, cold).orElseThrow());

        List<Backend> busy = List.of(new TestBackend("S1", 1, 100, 8),
                new TestBackend("S2", 2, 100, 1), new TestBackend("S3", 1, 400, 2));
        // Same estimates, new connection counts: 0.9, 0.3, 0.6 seconds.
        assertSame(busy.get(1), strategy.select(REQUEST, busy).orElseThrow());

        // Failed requests must not teach the strategy that a backend became faster.
        bus.publish(new RequestCompletedEvent(2.0, "S3", 0.0, Outcome.FAILED));
        assertSame(busy.get(1), strategy.select(REQUEST, busy).orElseThrow());
    }

    private static int[] selections(StrategyType type, List<Backend> backends) {
        LoadBalancingStrategy strategy = create(type, new EventBus());
        int[] counts = new int[backends.size()];
        for (int i = 0; i < REQUESTS; i++) {
            Backend selected = strategy.select(REQUEST, backends).orElseThrow();
            int index = backends.indexOf(selected);
            assertTrue(index >= 0, "selection must belong to the supplied candidates");
            counts[index]++;
        }
        return counts;
    }

    private static LoadBalancingStrategy create(StrategyType type, EventBus bus) {
        return type.create(new StrategyDependencies(new SplittableRandom(42), bus));
    }
}
