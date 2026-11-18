package com.bil482.loadbalancer.balancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.LoadBalancingStrategy;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.server.state.HealthStatus;
import com.bil482.loadbalancer.server.state.HealthyState;
import com.bil482.loadbalancer.resilience.CircuitBreakerConfig;
import com.bil482.loadbalancer.resilience.CircuitBreakerProxy;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import com.bil482.loadbalancer.server.state.DegradedState;
import com.bil482.loadbalancer.server.state.DownState;
import com.bil482.loadbalancer.server.state.RecoveringState;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Issue #84: candidate filtering by health, circuit and admission factor (SRS UC-01 step 2, 2a). */
class CandidateFilteringTest {

    private EventScheduler scheduler;
    private EventBus bus;
    private BackendServer s1;
    private BackendServer s2;
    private BackendServer s3;
    private List<CircuitBreakerProxy> proxies;
    private ServerRegistry registry;
    private final List<Response> responses = new ArrayList<>();

    @BeforeEach
    void setUp() {
        scheduler = new EventScheduler(new SimulationClock());
        bus = new EventBus();
        s1 = new BackendServer(new ServerConfig("S1", 100, 1), scheduler);
        s2 = new BackendServer(new ServerConfig("S2", 100, 1), scheduler);
        s3 = new BackendServer(new ServerConfig("S3", 100, 1), scheduler);
        proxies = List.of(proxy(s1), proxy(s2), proxy(s3));
        registry = new ServerRegistry(proxies);
    }

    private CircuitBreakerProxy proxy(BackendServer server) {
        return new CircuitBreakerProxy(server, CircuitBreakerConfig.DEFAULT, scheduler);
    }

    private LoadBalancer balancer(LoadBalancingStrategy strategy, long seed) {
        return new LoadBalancer(registry, strategy, bus, scheduler, new SplittableRandom(seed));
    }

    private static List<String> ids(List<Backend> backends) {
        return backends.stream().map(Backend::id).toList();
    }

    @Test
    void allHealthyAndClosedReusesTheRegistryList() {
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        assertSame(registry.all(), lb.candidates());
    }

    @Test
    void downBackendIsNotACandidate() {
        s2.changeState(new DownState());
        assertEquals(List.of("S1", "S3"), ids(balancer(new RoundRobinStrategy(), 1).candidates()));
    }

    @Test
    void openCircuitIsNotACandidate() {
        s1.crash();
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        // Five refused requests to S1 open its circuit (UC-01 5b).
        for (int i = 0; i < 5; i++) {
            proxies.get(0).handle(new Request("f" + i, 0.0, 1, 1.0), responses::add);
        }
        assertEquals(List.of("S2", "S3"), ids(lb.candidates()));
    }

    @Test
    void degradedBackendIsAdmittedAboutHalfTheTime() {
        s2.changeState(new DegradedState());
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 42);
        int n = 20_000;
        int withS2 = 0;
        for (int i = 0; i < n; i++) {
            List<String> ids = ids(lb.candidates());
            assertTrue(ids.contains("S1") && ids.contains("S3"));
            if (ids.contains("S2")) {
                withS2++;
            }
        }
        assertEquals(0.5, withS2 / (double) n, 0.02);
    }

    @Test
    void recoveringBackendStartsAtOneInTen() {
        s3.changeState(new RecoveringState(0.0));
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 7);
        int n = 20_000;
        int withS3 = 0;
        for (int i = 0; i < n; i++) {
            if (ids(lb.candidates()).contains("S3")) {
                withS3++;
            }
        }
        assertEquals(RecoveringState.INITIAL_ADMISSION, withS3 / (double) n, 0.01);
    }

    @Test
    void admissionDrawsAreReproducibleForTheSameSeed() {
        s2.changeState(new DegradedState());
        LoadBalancer a = balancer(new RoundRobinStrategy(), 5);
        LoadBalancer b = balancer(new RoundRobinStrategy(), 5);
        for (int i = 0; i < 1000; i++) {
            assertEquals(ids(a.candidates()), ids(b.candidates()));
        }
    }

    @Test
    void fullAdmissionUsesNoRandomNumbers() {
        SplittableRandom stream = new SplittableRandom(9);
        LoadBalancer lb = new LoadBalancer(registry, new RoundRobinStrategy(), bus, scheduler, stream);
        for (int i = 0; i < 100; i++) {
            lb.candidates();
        }
        assertEquals(new SplittableRandom(9).nextLong(), stream.nextLong());
    }

    @Test
    void noCandidateIsRejectedWithNoBackend() {
        s1.changeState(new DownState());
        s2.changeState(new DownState());
        s3.changeState(new DownState());
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        lb.handle(new Request("r1", 0.0, 1, 1.0), responses::add);

        assertEquals(1, responses.size());
        assertEquals(Outcome.REJECTED_NO_BACKEND, responses.get(0).outcome());
        assertNull(responses.get(0).servedBy());
    }

    @Test
    void strategyOnlySeesCandidates() {
        s2.changeState(new DownState());
        List<List<String>> seen = new ArrayList<>();
        LoadBalancingStrategy spy = new LoadBalancingStrategy() {
            @Override
            public Optional<Backend> select(Request request, List<Backend> candidates) {
                seen.add(ids(candidates));
                return candidates.stream().findFirst();
            }

            @Override
            public String name() {
                return "SPY";
            }
        };
        balancer(spy, 1).handle(new Request("r1", 0.0, 1, 1.0), responses::add);
        assertEquals(List.of(List.of("S1", "S3")), seen);
    }

    @Test
    void routesNothingToADownBackend() {
        s2.changeState(new DownState());
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        for (int i = 0; i < 30; i++) {
            lb.handle(new Request("r" + i, 0.0, 1, 1.0), responses::add);
        }
        scheduler.runUntil(10.0);
        assertEquals(30, responses.size());
        assertTrue(responses.stream().noneMatch(r -> "S2".equals(r.servedBy())));
    }

    @Test
    void healthEventToDownRemovesTheBackendFromThePool() {
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        // The event alone removes it, even before the state object says DOWN (UC-03 step 5).
        bus.publish(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 1.0));
        assertEquals(List.of("S1", "S3"), ids(lb.candidates()));
    }

    @Test
    void leavingDownPutsTheBackendBackIntoThePool() {
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        bus.publish(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 1.0));
        bus.publish(new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 2.0));
        // S2's own state is still HEALTHY in this test, so it is back at full admission.
        s2.changeState(new HealthyState());
        assertSame(registry.all(), lb.candidates());
    }

    @Test
    void otherTransitionsAndUnknownBackendsDoNotChangeThePool() {
        LoadBalancer lb = balancer(new RoundRobinStrategy(), 1);
        bus.publish(new HealthEvent("S1", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 1.0));
        bus.publish(new HealthEvent("S1", HealthStatus.DEGRADED, HealthStatus.HEALTHY, 2.0));
        bus.publish(new HealthEvent("S9", HealthStatus.HEALTHY, HealthStatus.DOWN, 3.0));
        assertSame(registry.all(), lb.candidates());
    }

    @Test
    void admissionDrawWithoutARoutingStreamIsAnError() {
        s2.changeState(new DegradedState());
        LoadBalancer lb = new LoadBalancer(registry, new RoundRobinStrategy(), bus, scheduler);
        assertThrows(IllegalStateException.class, lb::candidates);
        assertThrows(NullPointerException.class,
                () -> new LoadBalancer(registry, new RoundRobinStrategy(), bus, scheduler, null));
    }
}
