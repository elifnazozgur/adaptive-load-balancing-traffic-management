package com.bil482.loadbalancer.balancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.balancer.strategy.LoadBalancingStrategy;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoadBalancerTest {

    private EventScheduler scheduler;
    private EventBus bus;
    private ServerRegistry registry;
    private final List<Response> responses = new ArrayList<>();
    private final List<RequestCompletedEvent> events = new ArrayList<>();

    @BeforeEach
    void setUp() {
        scheduler = new EventScheduler(new SimulationClock());
        bus = new EventBus();
        bus.subscribe(RequestCompletedEvent.class, events::add);
        registry = new ServerRegistry(List.of(
                new BackendServer(new ServerConfig("s1", 10, 1), scheduler),
                new BackendServer(new ServerConfig("s2", 10, 1), scheduler),
                new BackendServer(new ServerConfig("s3", 10, 1), scheduler)));
    }

    private static Request request(int n) {
        return new Request("r" + n, 0.0, 1, 1.0);
    }

    @Test
    void routesThroughTheActiveStrategyInOrder() {
        LoadBalancer lb = new LoadBalancer(registry, new RoundRobinStrategy(), bus, scheduler);
        for (int i = 1; i <= 4; i++) {
            lb.handle(request(i), responses::add);
        }
        scheduler.runUntil(10.0);

        assertEquals(4, responses.size());
        // s1, s2 and s3 finish at 0.1 s; the second request on s1 waits and finishes at 0.2 s.
        assertEquals(List.of("s1", "s2", "s3", "s1"),
                responses.stream().map(Response::servedBy).toList());
        responses.forEach(r -> assertEquals(Outcome.SUCCESS, r.outcome()));
    }

    @Test
    void callsTheCallbackOnceAndPublishesOneCompletionEventPerRequest() {
        LoadBalancer lb = new LoadBalancer(registry, new RoundRobinStrategy(), bus, scheduler);
        lb.handle(request(1), responses::add);
        assertEquals(0, responses.size(), "the request completes later, at its service time");

        scheduler.runUntil(10.0);

        assertEquals(1, responses.size());
        assertEquals(1, events.size());
        RequestCompletedEvent event = events.get(0);
        assertEquals("s1", event.backendId());
        assertEquals(Outcome.SUCCESS, event.outcome());
        assertEquals(0.1, event.time(), 1e-9);
        assertEquals(responses.get(0).latency(), event.latency(), 1e-9);
    }

    @Test
    void rejectsWithAnOutcomeWhenTheStrategyFindsNoBackend() {
        LoadBalancingStrategy none = new LoadBalancingStrategy() {
            @Override
            public Optional<Backend> select(Request request, List<Backend> candidates) {
                return Optional.empty();
            }

            @Override
            public String name() {
                return "NONE";
            }
        };
        LoadBalancer lb = new LoadBalancer(registry, none, bus, scheduler);

        lb.handle(request(1), responses::add);

        assertEquals(1, responses.size());
        assertEquals(Outcome.REJECTED_NO_BACKEND, responses.get(0).outcome());
        assertNull(responses.get(0).servedBy());
        assertEquals(Outcome.REJECTED_NO_BACKEND, events.get(0).outcome());
    }

    @Test
    void returnsTheActiveStrategy() {
        RoundRobinStrategy rr = new RoundRobinStrategy();
        assertSame(rr, new LoadBalancer(registry, rr, bus, scheduler).strategy());
    }

    @Test
    void rejectsNullArguments() {
        RoundRobinStrategy rr = new RoundRobinStrategy();
        assertThrows(NullPointerException.class, () -> new LoadBalancer(null, rr, bus, scheduler));
        assertThrows(NullPointerException.class, () -> new LoadBalancer(registry, null, bus, scheduler));
        assertThrows(NullPointerException.class, () -> new LoadBalancer(registry, rr, null, scheduler));
        assertThrows(NullPointerException.class, () -> new LoadBalancer(registry, rr, bus, null));
        LoadBalancer lb = new LoadBalancer(registry, rr, bus, scheduler);
        assertThrows(NullPointerException.class, () -> lb.handle(null, responses::add));
        assertThrows(NullPointerException.class, () -> lb.handle(request(1), null));
    }
}
