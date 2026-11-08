package com.bil482.loadbalancer.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkloadGeneratorTest {
    private static final ToDoubleFunction<RandomGenerator> UNIT_COST = rng -> 1.0;
    private static final ToDoubleFunction<RandomGenerator> HOT_SPOT_COST = rng -> rng.nextDouble() < 0.9 ? 1.0 : 4.0;

    @Test
    void dispatchesExactlyTheRequestedCountAtVirtualArrivalTimeWithRunLocalIds() {
        EventScheduler scheduler = scheduler();
        List<Request> requests = new ArrayList<>();
        List<Response> responses = new ArrayList<>();
        RequestHandler handler = (request, callback) -> {
            assertEquals(scheduler.now(), request.arrivalTime());
            requests.add(request);
            callback.onComplete(new Response(request, Outcome.SUCCESS, "S1", scheduler.now()));
        };
        WorkloadGenerator generator = generator(scheduler, handler, UNIT_COST, responses::add);

        generator.start(20);
        assertTrue(requests.isEmpty(), "start must schedule, not dispatch synchronously");
        assertEquals(0.0, scheduler.now());
        scheduler.runUntil(100.0);

        assertEquals(20, requests.size());
        assertEquals(20, responses.size());
        for (int i = 0; i < requests.size(); i++) {
            Request request = requests.get(i);
            assertEquals("request-" + (i + 1), request.id());
            assertEquals(1, request.attempt());
            assertEquals(1.0, request.cost());
            assertSame(request, responses.get(i).request());
            assertTrue(request.arrivalTime() > 0.0);
            if (i > 0) {
                assertTrue(request.arrivalTime() >= requests.get(i - 1).arrivalTime());
            }
        }
    }

    @Test
    void sameConfigurationAndSeedsReproduceTheWholeWorkload() {
        assertEquals(workload(42, 99, HOT_SPOT_COST), workload(42, 99, HOT_SPOT_COST));
        assertNotEquals(workload(42, 99, HOT_SPOT_COST), workload(43, 99, HOT_SPOT_COST));
    }

    @Test
    void costDrawsDoNotChangeArrivalsAndArrivalDrawsDoNotChangeCosts() {
        ToDoubleFunction<RandomGenerator> manyCostDraws = rng -> {
            for (int i = 0; i < 20; i++) {
                rng.nextDouble();
            }
            return HOT_SPOT_COST.applyAsDouble(rng);
        };
        List<Request> baseline = workload(42, 99, HOT_SPOT_COST);

        assertEquals(baseline.stream().map(Request::arrivalTime).toList(),
                workload(42, 7, manyCostDraws).stream().map(Request::arrivalTime).toList());
        assertEquals(baseline.stream().map(Request::cost).toList(),
                workload(7, 99, HOT_SPOT_COST).stream().map(Request::cost).toList());
    }

    @Test
    void constantRateProducesExponentialIntervalsWithTheExpectedMeanAndVariance() {
        List<Request> requests = workload(42, 99, UNIT_COST);
        double previous = 0.0;
        double sum = 0.0;
        double sumSquares = 0.0;
        for (Request request : requests) {
            double interval = request.arrivalTime() - previous;
            previous = request.arrivalTime();
            sum += interval;
            sumSquares += interval * interval;
        }
        double mean = sum / requests.size();
        double variance = sumSquares / requests.size() - mean * mean;

        assertEquals(0.25, mean, 0.01, "rate 4 gives a mean inter-arrival time of 1/4 second");
        assertEquals(0.0625, variance, 0.006, "exponential variance is 1/rate²");
    }

    @Test
    void honorsRateChangesBeforeTheNextArrivalAndAnAlreadyAdvancedClock() {
        EventScheduler scheduler = scheduler();
        scheduler.runUntil(39.0);
        List<Request> requests = new ArrayList<>();
        RateProfile profile = new RateProfile(List.of(new RateProfile.Segment(0.0, 1.0),
                new RateProfile.Segment(40.0, 2.0)));
        // An exponential sample of 2 consumes one unit before t=40, then half a second.
        WorkloadGenerator generator = new WorkloadGenerator(scheduler, (r, cb) -> requests.add(r),
                profile, new FixedRandom(1.0 - Math.exp(-2.0)), new Random(99), UNIT_COST, r -> {});

        generator.start(1);
        scheduler.runUntil(40.49);
        assertTrue(requests.isEmpty());
        scheduler.runUntil(41.0);

        assertEquals(1, requests.size());
        assertEquals(40.5, requests.get(0).arrivalTime(), 1e-12);
    }

    @Test
    void queuesOnlyOneArrivalEvenForTheMaximumWorkload() {
        CountingScheduler scheduler = new CountingScheduler();
        WorkloadGenerator generator = generator(scheduler, (r, cb) -> {}, UNIT_COST, r -> {});

        generator.start(1_000_000);
        assertEquals(1, scheduler.pending);
        scheduler.delegate.runUntil(1.0);

        assertEquals(1, scheduler.pending);
        assertEquals(1, scheduler.maximumPending);
    }

    @Test
    void zeroRequestsDoesNotDrawRandomNumbersOrScheduleAnythingAndStillStartsOnce() {
        CountingScheduler scheduler = new CountingScheduler();
        WorkloadGenerator generator = new WorkloadGenerator(scheduler, (r, cb) -> {
            throw new AssertionError("empty workload must not dispatch");
        }, RateProfile.constant(1.0), new FixedRandom(Double.NaN), new Random(99),
                rng -> { throw new AssertionError("empty workload must not sample costs"); }, r -> {});

        generator.start(0);

        assertEquals(0, scheduler.pending);
        assertThrows(IllegalStateException.class, () -> generator.start(1));
    }

    @Test
    void rejectsASecondStartWithoutDuplicatingPendingArrivals() {
        CountingScheduler scheduler = new CountingScheduler();
        WorkloadGenerator generator = generator(scheduler, (r, cb) -> {}, UNIT_COST, r -> {});
        generator.start(3);

        assertThrows(IllegalStateException.class, () -> generator.start(3));
        assertEquals(1, scheduler.pending);
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 1_000_001, Long.MAX_VALUE})
    void rejectsInvalidCountBeforeStartingOrQueueingAnything(long count) {
        CountingScheduler scheduler = new CountingScheduler();
        WorkloadGenerator generator = generator(scheduler, (r, cb) -> {}, UNIT_COST, r -> {});

        assertThrows(IllegalArgumentException.class, () -> generator.start(count));
        assertEquals(0, scheduler.pending);
        generator.start(1);
        assertEquals(1, scheduler.pending);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void invalidCostFailsBeforeItCanReachTheHandler(double cost) {
        EventScheduler scheduler = scheduler();
        WorkloadGenerator generator = generator(scheduler, (r, cb) -> {
            throw new AssertionError("invalid request reached the handler");
        }, rng -> cost, r -> {});
        generator.start(1);

        assertThrows(IllegalArgumentException.class, () -> scheduler.runUntil(100.0));
    }

    @Test
    void rejectsAnUnrepresentableFirstArrivalWithoutQueueingOrStarting() {
        CountingScheduler scheduler = new CountingScheduler();
        WorkloadGenerator generator = new WorkloadGenerator(scheduler, (r, cb) -> {},
                RateProfile.constant(Double.MIN_VALUE), new FixedRandom(0.5), new Random(99),
                UNIT_COST, r -> {});

        assertThrows(IllegalArgumentException.class, () -> generator.start(1));
        assertEquals(0, scheduler.pending);
        generator.start(0);
    }

    @Test
    void supportsTheZeroUniformEndpointWithoutInfiniteRecursion() {
        EventScheduler scheduler = scheduler();
        List<Request> requests = new ArrayList<>();
        WorkloadGenerator generator = new WorkloadGenerator(scheduler, (r, cb) -> requests.add(r),
                RateProfile.constant(1.0), new FixedRandom(0.0), new Random(99), UNIT_COST, r -> {});
        generator.start(100);

        scheduler.runUntil(0.0);

        assertEquals(100, requests.size());
        assertTrue(requests.stream().allMatch(r -> r.arrivalTime() == 0.0));
    }

    @Test
    void throwingCompletionCallbackDoesNotDiscardTheRemainingArrivals() {
        EventScheduler scheduler = scheduler();
        List<Response> responses = new ArrayList<>();
        RuntimeException failure = new RuntimeException("client callback failed");
        WorkloadGenerator generator = generator(scheduler, (r, cb) ->
                cb.onComplete(new Response(r, Outcome.REJECTED_NO_BACKEND, null, scheduler.now())),
                UNIT_COST, response -> {
                    responses.add(response);
                    if (responses.size() == 1) {
                        throw failure;
                    }
                });
        generator.start(5);

        assertSame(failure, assertThrows(RuntimeException.class, () -> scheduler.runUntil(100.0)));
        scheduler.runUntil(100.0);

        assertEquals(5, responses.size());
        assertTrue(responses.stream().allMatch(r -> r.outcome() == Outcome.REJECTED_NO_BACKEND));
    }

    @Test
    void integratesWithTheLoadBalancerAndAsynchronousBackendCompletions() {
        EventScheduler scheduler = scheduler();
        BackendServer backend = new BackendServer(new ServerConfig("S1", 100, 1), scheduler);
        LoadBalancer balancer = new LoadBalancer(new ServerRegistry(List.of(backend)),
                new RoundRobinStrategy(), new EventBus(), scheduler);
        List<Response> responses = new ArrayList<>();
        generator(scheduler, balancer, HOT_SPOT_COST, responses::add).start(50);

        scheduler.runUntil(100.0);

        assertEquals(50, responses.size());
        assertTrue(responses.stream().allMatch(r -> r.outcome() == Outcome.SUCCESS));
        assertTrue(responses.stream().allMatch(r -> r.servedBy().equals("S1")));
        assertTrue(responses.stream().allMatch(r -> r.latency() >= r.request().cost() / 100.0 - 1e-12));
        assertEquals(0, backend.activeConnections());
    }

    @Test
    void requiresEveryCollaboratorAndSeparateRandomStreamInstances() {
        EventScheduler scheduler = scheduler();
        RequestHandler handler = (r, cb) -> {};
        RateProfile profile = RateProfile.constant(1.0);
        Random arrivals = new Random(42);
        Random costs = new Random(99);
        ResponseCallback callback = r -> {};

        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(null, handler, profile,
                arrivals, costs, UNIT_COST, callback));
        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(scheduler, null, profile,
                arrivals, costs, UNIT_COST, callback));
        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(scheduler, handler, null,
                arrivals, costs, UNIT_COST, callback));
        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(scheduler, handler, profile,
                null, costs, UNIT_COST, callback));
        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(scheduler, handler, profile,
                arrivals, null, UNIT_COST, callback));
        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(scheduler, handler, profile,
                arrivals, costs, null, callback));
        assertThrows(NullPointerException.class, () -> new WorkloadGenerator(scheduler, handler, profile,
                arrivals, costs, UNIT_COST, null));
        assertThrows(IllegalArgumentException.class, () -> new WorkloadGenerator(scheduler, handler, profile,
                arrivals, arrivals, UNIT_COST, callback));
    }

    private static EventScheduler scheduler() {
        return new EventScheduler(new SimulationClock());
    }

    private static WorkloadGenerator generator(SimulationScheduler scheduler, RequestHandler handler,
                                               ToDoubleFunction<RandomGenerator> costModel,
                                               ResponseCallback callback) {
        return new WorkloadGenerator(scheduler, handler, RateProfile.constant(4.0),
                new Random(42), new Random(99), costModel, callback);
    }

    private static List<Request> workload(long arrivalSeed, long costSeed,
                                          ToDoubleFunction<RandomGenerator> costModel) {
        EventScheduler scheduler = scheduler();
        List<Request> requests = new ArrayList<>();
        new WorkloadGenerator(scheduler, (r, cb) -> requests.add(r), RateProfile.constant(4.0),
                new Random(arrivalSeed), new Random(costSeed), costModel, r -> {}).start(10_000);
        scheduler.runUntil(10_000.0);
        assertEquals(10_000, requests.size());
        return requests;
    }

    private record FixedRandom(double sample) implements RandomGenerator {
        @Override
        public long nextLong() {
            throw new AssertionError("arrival sampling must use nextDouble");
        }

        @Override
        public double nextDouble() {
            return sample;
        }
    }

    private static final class CountingScheduler implements SimulationScheduler {
        private final EventScheduler delegate = scheduler();
        private int pending;
        private int maximumPending;

        @Override
        public double now() {
            return delegate.now();
        }

        @Override
        public void schedule(double time, Runnable action) {
            delegate.schedule(time, () -> {
                pending--;
                action.run();
            });
            pending++;
            maximumPending = Math.max(maximumPending, pending);
        }
    }
}
