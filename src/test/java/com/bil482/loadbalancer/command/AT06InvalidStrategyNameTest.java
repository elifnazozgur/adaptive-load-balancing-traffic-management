package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.LoadBalancingStrategy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.StrategyChangedEvent;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** AT-06: invalid names are rejected through the command boundary; PA2 has no CLI exit-code contract. */
class AT06InvalidStrategyNameTest {
    @ParameterizedTest
    @ValueSource(strings = {"FASTEST", "ROUNDROBIN", "round robin", "", "   "})
    void reportsAllFiveNamesAndKeepsTheActiveStrategyAndRequestsRunning(String invalidName) {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        EventBus bus = new EventBus();
        StrategyDependencies dependencies = new StrategyDependencies(new SplittableRandom(42), bus);
        LoadBalancingStrategy original = StrategyType.ADAPTIVE.create(dependencies);
        LoadBalancer balancer = new LoadBalancer(new ServerRegistry(List.of(
                new BackendServer(new ServerConfig("S1", 1, 1), scheduler))), original, bus, scheduler);
        CommandLog log = new CommandLog();
        SimulationContext context = new SimulationContext(scheduler, log, balancer, dependencies);
        List<StrategyChangedEvent> changes = new ArrayList<>();
        List<Response> responses = new ArrayList<>();
        bus.subscribe(StrategyChangedEvent.class, changes::add);
        balancer.handle(new Request("before", 0.0, 1, 1.0), responses::add);
        context.schedule(new ScheduledCommand(0.5, new SwitchStrategyCommand(invalidName)));
        scheduler.schedule(0.75, () -> balancer.handle(
                new Request("after", scheduler.now(), 1, 1.0), responses::add));

        scheduler.runUntil(3.0);

        assertSame(original, balancer.strategy(), "UC-02 2a must not replace the active strategy");
        assertTrue(changes.isEmpty());
        assertEquals(1, log.entries().size());
        CommandLog.Entry rejected = log.entries().get(0);
        assertEquals(0.5, rejected.time());
        assertEquals(CommandLog.Result.REJECTED, rejected.result());
        assertEquals("Unknown strategy '" + invalidName + "'. Valid values: "
                + "ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE", rejected.reason());
        assertEquals(List.of("before", "after"), responses.stream().map(r -> r.request().id()).toList());
        assertTrue(responses.stream().allMatch(r -> r.outcome() == Outcome.SUCCESS));
    }
}
