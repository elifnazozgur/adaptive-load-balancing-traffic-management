package com.bil482.loadbalancer.balancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.resilience.CircuitBreakerConfig;
import com.bil482.loadbalancer.resilience.CircuitBreakerProxy;
import com.bil482.loadbalancer.resilience.CircuitStatus;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Issue #85: retry policy and request timeout (SRS UC-01 4a, 5a, 5b, 6a, 6b, §5.5.1). */
class RetryAndTimeoutTest {

    private EventScheduler scheduler;
    private EventBus bus;
    private final List<Response> responses = new ArrayList<>();
    private final List<RequestCompletedEvent> events = new ArrayList<>();

    @BeforeEach
    void setUp() {
        scheduler = new EventScheduler(new SimulationClock());
        bus = new EventBus();
        bus.subscribe(RequestCompletedEvent.class, events::add);
    }

    /** Answers at once with a fixed outcome and records which attempts it received. */
    private final class Fixed implements Backend {
        final String id;
        final Outcome outcome;
        final List<Request> received = new ArrayList<>();

        Fixed(String id, Outcome outcome) {
            this.id = id;
            this.outcome = outcome;
        }

        @Override
        public void handle(Request request, ResponseCallback callback) {
            received.add(request);
            callback.onComplete(new Response(request, outcome, id, scheduler.now()));
        }

        @Override public String id() { return id; }
        @Override public int weight() { return 1; }
        @Override public int capacity() { return 100; }
        @Override public int activeConnections() { return 0; }
        @Override public HealthStatus status() { return HealthStatus.HEALTHY; }
        @Override public boolean acceptsTraffic() { return true; }
        @Override public double admissionFactor() { return 1.0; }
    }

    private LoadBalancer balancer(List<? extends Backend> backends, RetryPolicy policy) {
        return new LoadBalancer(new ServerRegistry(backends), new RoundRobinStrategy(), bus, scheduler,
                new SplittableRandom(1), policy);
    }

    private static Request request() {
        return new Request("r1", 0.0, 1, 1.0);
    }

    @Test
    void failedFirstAttemptSucceedsOnADifferentBackend() {
        Fixed s1 = new Fixed("S1", Outcome.FAILED);
        Fixed s2 = new Fixed("S2", Outcome.SUCCESS);
        balancer(List.of(s1, s2), RetryPolicy.DEFAULT).handle(request(), responses::add);

        assertEquals(1, responses.size(), "callback exactly once");
        assertEquals(1, events.size(), "one completion event, for the final outcome");
        Response r = responses.get(0);
        assertEquals(Outcome.SUCCESS, r.outcome());
        assertEquals("S2", r.servedBy());
        assertEquals(2, r.request().attempt());
        assertEquals(1, s1.received.size());
    }

    @Test
    void atMostTwoRetriesEachOnAnUntriedBackend() {
        List<Fixed> all = List.of(new Fixed("S1", Outcome.FAILED), new Fixed("S2", Outcome.FAILED),
                new Fixed("S3", Outcome.FAILED), new Fixed("S4", Outcome.SUCCESS));
        balancer(all, RetryPolicy.DEFAULT).handle(request(), responses::add);

        Response r = responses.get(0);
        assertEquals(Outcome.FAILED, r.outcome(), "UC-01 6b: no retries left");
        assertEquals(3, r.request().attempt());
        assertEquals(List.of(1, 1, 1, 0), all.stream().map(b -> b.received.size()).toList());
    }

    @Test
    void noUntriedBackendLeftEndsWithTheLastFailure() {
        Fixed s1 = new Fixed("S1", Outcome.FAILED);
        Fixed s2 = new Fixed("S2", Outcome.REJECTED_QUEUE_FULL);
        balancer(List.of(s1, s2), RetryPolicy.DEFAULT).handle(request(), responses::add);

        assertEquals(1, responses.size());
        assertEquals(Outcome.REJECTED_QUEUE_FULL, responses.get(0).outcome());
        assertEquals(List.of(1, 1), List.of(s1.received.size(), s2.received.size()));
    }

    @Test
    void queueFullAndCircuitOpenAreRetried() {
        Fixed full = new Fixed("S1", Outcome.REJECTED_QUEUE_FULL);
        Fixed open = new Fixed("S2", Outcome.REJECTED_CIRCUIT_OPEN);
        Fixed ok = new Fixed("S3", Outcome.SUCCESS);
        balancer(List.of(full, open, ok), RetryPolicy.DEFAULT).handle(request(), responses::add);

        assertEquals(Outcome.SUCCESS, responses.get(0).outcome());
        assertEquals("S3", responses.get(0).servedBy());
    }

    @Test
    void retryOffEndsAfterTheFirstAttempt() {
        Fixed s1 = new Fixed("S1", Outcome.FAILED);
        Fixed s2 = new Fixed("S2", Outcome.SUCCESS);
        balancer(List.of(s1, s2), RetryPolicy.DEFAULT.withoutRetries()).handle(request(), responses::add);

        assertEquals(Outcome.FAILED, responses.get(0).outcome());
        assertEquals(0, s2.received.size());
    }

    @Test
    void noCandidateAtAllIsStillRejectedWithNoBackend() {
        balancer(List.of(), RetryPolicy.DEFAULT).handle(request(), responses::add);
        assertEquals(Outcome.REJECTED_NO_BACKEND, responses.get(0).outcome());
    }

    @Test
    void slowAttemptTimesOutAfterTwoSecondsAndIsRetriedElsewhere() {
        // S1 serves one request per second; cost 3 → 3 s of service, longer than the timeout.
        BackendServer slow = new BackendServer(new ServerConfig("S1", 1, 1), scheduler);
        BackendServer fast = new BackendServer(new ServerConfig("S2", 100, 1), scheduler);
        balancer(List.of(slow, fast), RetryPolicy.DEFAULT).handle(new Request("r1", 0.0, 1, 3.0), responses::add);

        scheduler.runUntil(1.9);
        assertEquals(0, responses.size());
        scheduler.runUntil(10.0);

        assertEquals(1, responses.size(), "the late response of S1 is ignored");
        assertEquals(1, events.size());
        Response r = responses.get(0);
        assertEquals(Outcome.SUCCESS, r.outcome());
        assertEquals("S2", r.servedBy());
        assertEquals(2, r.request().attempt());
        assertEquals(2.03, r.latency(), 1e-9, "latency counts from the original arrival");
        assertEquals(0, slow.activeConnections(), "no leaked connection after the late completion");
    }

    @Test
    void lastAttemptThatTimesOutEndsAsTimeout() {
        BackendServer s1 = new BackendServer(new ServerConfig("S1", 1, 1), scheduler);
        balancer(List.of(s1), RetryPolicy.DEFAULT).handle(new Request("r1", 0.0, 1, 5.0), responses::add);
        scheduler.runUntil(10.0);

        assertEquals(1, responses.size());
        assertEquals(Outcome.TIMEOUT, responses.get(0).outcome());
        assertEquals(2.0, responses.get(0).completionTime(), 1e-9);
        assertEquals("S1", responses.get(0).servedBy());
    }

    @Test
    void crashedBackendIsRetriedOnAHealthyOne() {
        BackendServer s1 = new BackendServer(new ServerConfig("S1", 100, 1), scheduler);
        BackendServer s2 = new BackendServer(new ServerConfig("S2", 100, 1), scheduler);
        s1.crash();
        balancer(List.of(s1, s2), RetryPolicy.DEFAULT).handle(request(), responses::add);
        scheduler.runUntil(1.0);

        assertEquals(Outcome.SUCCESS, responses.get(0).outcome());
        assertEquals("S2", responses.get(0).servedBy());
    }

    @Test
    void timeoutsDoNotCountForTheCircuitBreaker() {
        BackendServer slow = new BackendServer(new ServerConfig("S1", 1, 1), scheduler);
        CircuitBreakerProxy proxy = new CircuitBreakerProxy(slow, CircuitBreakerConfig.DEFAULT, scheduler);
        LoadBalancer lb = balancer(List.of(proxy), RetryPolicy.DEFAULT.withoutRetries());
        for (int i = 0; i < 6; i++) {
            lb.handle(new Request("r" + i, 0.0, 1, 3.0), responses::add);
        }
        scheduler.runUntil(2.0);
        assertEquals(6, responses.size());
        responses.forEach(r -> assertEquals(Outcome.TIMEOUT, r.outcome()));
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
    }

    @Test
    void policyValidation() {
        assertEquals(new RetryPolicy(2, 2.0), RetryPolicy.DEFAULT);
        assertEquals(3, RetryPolicy.DEFAULT.maxAttempts());
        assertEquals(new RetryPolicy(0, 2.0), RetryPolicy.DEFAULT.withoutRetries());
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(-1, 2.0));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(0, Double.NaN));
        assertThrows(NullPointerException.class, () -> new LoadBalancer(new ServerRegistry(List.of()),
                new RoundRobinStrategy(), bus, scheduler, new SplittableRandom(1), null));
    }
}
