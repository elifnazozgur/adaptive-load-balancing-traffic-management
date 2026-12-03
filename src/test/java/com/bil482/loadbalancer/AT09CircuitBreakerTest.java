package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.RetryPolicy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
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
import org.junit.jupiter.api.Test;

/**
 * AT-09 (SRS PF-4, UC-01 4a, Figure 5.3; Plan §11): 5 consecutive failures open the circuit;
 * 0 requests are forwarded to the backend while it is OPEN; one trial request passes after
 * the 2 s cool-down; a successful trial closes the circuit.
 *
 * <p>The backends are real {@link BackendServer}s with the SRS §5.5.1 breaker settings. A
 * counting layer sits between each proxy and its server, so it sees only the requests the
 * circuit actually forwards. No health monitor runs, so the breaker is the only protection.
 */
class AT09CircuitBreakerTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final List<Response> responses = new ArrayList<>();
    private int sent;

    /** Records the simulation time of each request that reaches the server. */
    private final class Forwarded implements Backend {
        final BackendServer server;
        final List<Double> times = new ArrayList<>();

        Forwarded(String id) {
            server = new BackendServer(new ServerConfig(id, 100, 1), scheduler);
        }

        @Override
        public void handle(Request request, ResponseCallback callback) {
            times.add(scheduler.now());
            server.handle(request, callback);
        }

        @Override
        public String id() {
            return server.id();
        }

        @Override
        public int weight() {
            return server.weight();
        }

        @Override
        public int capacity() {
            return server.capacity();
        }

        @Override
        public int activeConnections() {
            return server.activeConnections();
        }

        @Override
        public HealthStatus status() {
            return server.status();
        }

        @Override
        public boolean acceptsTraffic() {
            return server.acceptsTraffic();
        }

        @Override
        public double admissionFactor() {
            return server.admissionFactor();
        }
    }

    private Request next() {
        return new Request("r" + ++sent, scheduler.now(), 1, 1.0);
    }

    /** Schedules one request to the proxy at {@code time}. */
    private void sendAt(double time, CircuitBreakerProxy proxy) {
        scheduler.schedule(time, () -> proxy.handle(next(), responses::add));
    }

    private Outcome outcomeOfRequestSentAt(double time) {
        return responses.stream().filter(r -> r.request().arrivalTime() == time)
                .findFirst().orElseThrow().outcome();
    }

    @Test
    void fiveConsecutiveFailuresOpenTheCircuitAndATrialAfterTwoSecondsClosesIt() {
        Forwarded s1 = new Forwarded("S1");
        CircuitBreakerProxy proxy = new CircuitBreakerProxy(s1, CircuitBreakerConfig.DEFAULT, scheduler);
        List<CircuitStatus> statusAfter = new ArrayList<>();
        s1.server.crash();

        // Failures 1-4 at 0.1-0.4 s leave the circuit CLOSED; failure 5 at 0.5 s opens it.
        for (int i = 1; i <= 5; i++) {
            double t = i / 10.0;
            sendAt(t, proxy);
            scheduler.schedule(t, () -> statusAfter.add(proxy.circuitStatus()));
        }
        // While OPEN (0.5 s <= t < 2.5 s): 20 requests, none forwarded.
        for (int i = 6; i <= 24; i++) {
            sendAt(i / 10.0, proxy);
        }
        sendAt(2.49, proxy);
        scheduler.schedule(2.45, s1.server::restart);
        scheduler.runUntil(2.495);

        assertEquals(List.of(CircuitStatus.CLOSED, CircuitStatus.CLOSED, CircuitStatus.CLOSED,
                CircuitStatus.CLOSED, CircuitStatus.OPEN), statusAfter, "status after each failure");
        assertEquals(5, s1.times.size(), "only the 5 failing requests reach S1: " + s1.times);
        assertEquals(20, responses.stream().filter(r -> r.outcome() == Outcome.REJECTED_CIRCUIT_OPEN).count(),
                "every request while OPEN is rejected without reaching S1");
        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());

        // At 0.5 s + 2 s the circuit lets exactly one trial through; a second request
        // sent while the trial is in flight is rejected.
        scheduler.runUntil(2.5);
        assertEquals(CircuitStatus.HALF_OPEN, proxy.circuitStatus(), "trial allowed after the 2 s cool-down");
        sendAt(2.5, proxy);
        sendAt(2.5, proxy);
        scheduler.runUntil(2.505);
        assertEquals(6, s1.times.size(), "exactly one trial request is forwarded");
        assertEquals(2.5, s1.times.get(5), 1e-9);

        // The trial succeeds after 1 / 100 s of service and closes the circuit.
        scheduler.runUntil(3.0);
        assertEquals(Outcome.SUCCESS, responses.get(responses.size() - 1).outcome());
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus(), "a successful trial closes the circuit");
        sendAt(3.0, proxy);
        scheduler.runUntil(3.1);
        assertEquals(7, s1.times.size(), "requests are forwarded again once CLOSED");
    }

    @Test
    void failuresMustBeConsecutive() {
        Forwarded s1 = new Forwarded("S1");
        CircuitBreakerProxy proxy = new CircuitBreakerProxy(s1, CircuitBreakerConfig.DEFAULT, scheduler);
        s1.server.crash();
        for (int i = 1; i <= 4; i++) {
            sendAt(i / 10.0, proxy);
        }
        scheduler.schedule(0.45, s1.server::restart);
        sendAt(0.5, proxy);                        // success resets the count
        scheduler.schedule(0.6, s1.server::crash);
        for (int i = 7; i <= 10; i++) {
            sendAt(i / 10.0, proxy);               // 4 more failures
        }
        scheduler.runUntil(1.05);

        assertEquals(Outcome.SUCCESS, outcomeOfRequestSentAt(0.5));
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus(), "4 + 1 success + 4 is not 5 in a row");
        assertEquals(9, s1.times.size());
    }

    @Test
    void aFailedTrialOpensTheCircuitForAnotherTwoSeconds() {
        Forwarded s1 = new Forwarded("S1");
        CircuitBreakerProxy proxy = new CircuitBreakerProxy(s1, CircuitBreakerConfig.DEFAULT, scheduler);
        s1.server.crash();
        for (int i = 1; i <= 5; i++) {
            sendAt(i / 10.0, proxy);              // OPEN at 0.5 s
        }
        sendAt(2.5, proxy);                        // trial fails: OPEN again from 2.5 s
        sendAt(3.0, proxy);
        sendAt(4.4, proxy);                        // still OPEN: rejected
        scheduler.schedule(4.45, s1.server::restart);
        sendAt(4.5, proxy);                        // second trial succeeds
        scheduler.runUntil(5.0);

        assertEquals(Outcome.FAILED, outcomeOfRequestSentAt(2.5));
        assertEquals(Outcome.REJECTED_CIRCUIT_OPEN, outcomeOfRequestSentAt(3.0));
        assertEquals(Outcome.REJECTED_CIRCUIT_OPEN, outcomeOfRequestSentAt(4.4));
        assertEquals(Outcome.SUCCESS, outcomeOfRequestSentAt(4.5));
        assertEquals(7, s1.times.size(), "5 failures and 2 trials reach S1: " + s1.times);
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
    }

    /**
     * End to end through the load balancer: S1 crashes at 1 s and restarts at 6 s, with no
     * health monitor. S1 receives its 5 failing requests, then nothing while OPEN, then one
     * trial per cool-down; every client request still succeeds through retry on S2.
     */
    @Test
    void throughTheLoadBalancerTheOpenCircuitSendsNothingToTheFailedBackend() {
        EventBus bus = new EventBus();
        Forwarded s1 = new Forwarded("S1");
        Forwarded s2 = new Forwarded("S2");
        CircuitBreakerProxy p1 = new CircuitBreakerProxy(s1, CircuitBreakerConfig.DEFAULT, scheduler);
        CircuitBreakerProxy p2 = new CircuitBreakerProxy(s2, CircuitBreakerConfig.DEFAULT, scheduler);
        SplittableRandom routing = new SplittableRandom(42);
        LoadBalancer balancer = new LoadBalancer(new ServerRegistry(List.of(p1, p2)),
                StrategyType.ROUND_ROBIN.create(new StrategyDependencies(routing, bus)), bus, scheduler,
                routing, RetryPolicy.DEFAULT);

        for (int i = 1; i <= 200; i++) {                // 20 req/s for 10 s
            double t = i / 20.0;
            scheduler.schedule(t, () -> balancer.handle(next(), responses::add));
        }
        scheduler.schedule(1.0, s1.server::crash);
        scheduler.schedule(6.0, s1.server::restart);
        scheduler.runUntil(12.0);

        List<Double> whileCrashed = s1.times.stream().filter(t -> t >= 1.0 && t < 6.0).toList();
        assertTrue(whileCrashed.size() >= 5, "S1 must see the 5 failures that open it: " + whileCrashed);
        double openedAt = whileCrashed.get(4);
        // After the circuit opens, S1 receives only trial requests, each at least 2 s after
        // the previous forward (cool-down), and never two in a row without that gap.
        List<Double> afterOpen = s1.times.stream().filter(t -> t > openedAt).toList();
        double previous = openedAt;
        for (double t : afterOpen) {
            if (t >= 6.0 && previous >= 6.0) {
                break; // circuit closed again after a successful trial
            }
            assertTrue(t - previous >= 2.0 - 1e-9, "forwarded during OPEN at " + t + " (previous " + previous + ")");
            previous = t;
        }
        assertTrue(afterOpen.stream().anyMatch(t -> t >= 6.0), "a trial after the restart must reach S1");
        assertEquals(CircuitStatus.CLOSED, p1.circuitStatus(), "the successful trial closed the circuit");
        assertEquals(200, responses.size());
        assertTrue(responses.stream().allMatch(r -> r.outcome() == Outcome.SUCCESS),
                "every client request succeeds through retry on S2");
    }
}
