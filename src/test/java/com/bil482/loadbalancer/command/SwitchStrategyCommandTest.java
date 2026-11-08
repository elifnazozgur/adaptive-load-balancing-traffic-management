package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.AdaptiveStrategy;
import com.bil482.loadbalancer.balancer.strategy.LeastConnectionsStrategy;
import com.bil482.loadbalancer.balancer.strategy.LoadBalancingStrategy;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.command.CommandLog.Entry;
import com.bil482.loadbalancer.command.CommandLog.Result;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.health.StrategyChangedEvent;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class SwitchStrategyCommandTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final EventBus bus = new EventBus();
    private final CommandLog log = new CommandLog();
    private final LoadBalancer loadBalancer = new LoadBalancer(
            new ServerRegistry(List.of(
                    new BackendServer(new ServerConfig("s1", 10, 1), scheduler),
                    new BackendServer(new ServerConfig("s2", 10, 1), scheduler))),
            new RoundRobinStrategy(), bus, scheduler);
    private final SimulationContext context = new SimulationContext(
            scheduler, log, loadBalancer, new StrategyDependencies(new SplittableRandom(1), bus));
    private final List<StrategyChangedEvent> changes = new ArrayList<>();

    SwitchStrategyCommandTest() {
        bus.subscribe(StrategyChangedEvent.class, changes::add);
    }

    @Test
    void switchesTheStrategyAtItsTime() {
        context.schedule(new ScheduledCommand(30.0, new SwitchStrategyCommand("LEAST_CONNECTIONS")));

        scheduler.runUntil(29.0);
        assertInstanceOf(RoundRobinStrategy.class, loadBalancer.strategy());

        scheduler.runUntil(60.0);
        assertInstanceOf(LeastConnectionsStrategy.class, loadBalancer.strategy());
    }

    @Test
    void logsTheSwitchWithTimeAndBothNames() {
        // UC-02 step 6, AT-05: one log entry for the switch.
        context.schedule(new ScheduledCommand(30.0, new SwitchStrategyCommand("ADAPTIVE")));

        scheduler.runUntil(60.0);

        assertEquals(1, log.entries().size());
        Entry entry = log.entries().get(0);
        assertEquals(30.0, entry.time());
        assertEquals("switch strategy ROUND_ROBIN -> ADAPTIVE", entry.description());
        assertEquals(Result.APPLIED, entry.result());
    }

    @Test
    void publishesStrategyChangedEvent() {
        // UC-02 step 5
        context.schedule(new ScheduledCommand(30.0, new SwitchStrategyCommand("ADAPTIVE")));

        scheduler.runUntil(60.0);

        assertEquals(List.of(new StrategyChangedEvent(30.0, "ROUND_ROBIN", "ADAPTIVE")), changes);
        assertInstanceOf(AdaptiveStrategy.class, loadBalancer.strategy());
    }

    @Test
    void ignoresTheCaseOfTheName() {
        context.schedule(new ScheduledCommand(1.0, new SwitchStrategyCommand("least_connections")));

        scheduler.runUntil(2.0);

        assertInstanceOf(LeastConnectionsStrategy.class, loadBalancer.strategy());
        assertEquals("switch strategy ROUND_ROBIN -> LEAST_CONNECTIONS", log.entries().get(0).description());
    }

    @Test
    void unknownNameLeavesTheStrategyUnchangedAndIsLoggedAsRejected() {
        // UC-02 2a, AT-06: the message names the value and lists the valid names.
        LoadBalancingStrategy before = loadBalancer.strategy();
        context.schedule(new ScheduledCommand(10.0, new SwitchStrategyCommand("FASTEST")));
        context.schedule(new ScheduledCommand(20.0, new SwitchStrategyCommand("RANDOM")));

        scheduler.runUntil(30.0);

        Entry rejected = log.entries().get(0);
        assertEquals(10.0, rejected.time());
        assertEquals("switch strategy to 'FASTEST'", rejected.description());
        assertEquals(Result.REJECTED, rejected.result());
        assertEquals("Unknown strategy 'FASTEST'. Valid values: "
                + "ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE", rejected.reason());
        // Nothing changed at t = 10; the run went on and the next switch was applied at t = 20.
        assertEquals(List.of(new StrategyChangedEvent(20.0, "ROUND_ROBIN", "RANDOM")), changes);
        assertEquals(Result.APPLIED, log.entries().get(1).result());
        assertNotSame(before, loadBalancer.strategy());
    }

    @Test
    void unknownNameAloneChangesNothing() {
        LoadBalancingStrategy before = loadBalancer.strategy();
        context.schedule(new ScheduledCommand(10.0, new SwitchStrategyCommand("round robin")));

        scheduler.runUntil(30.0);

        assertSame(before, loadBalancer.strategy());
        assertTrue(changes.isEmpty());
        assertEquals(Result.REJECTED, log.entries().get(0).result());
    }

    @Test
    void sameStrategyAgainReplacesItWithAFreshInstance() {
        // UC-02 3a: selecting the active strategy again resets it and is logged.
        LoadBalancingStrategy before = loadBalancer.strategy();
        context.schedule(new ScheduledCommand(5.0, new SwitchStrategyCommand("ROUND_ROBIN")));

        scheduler.runUntil(10.0);

        assertInstanceOf(RoundRobinStrategy.class, loadBalancer.strategy());
        assertNotSame(before, loadBalancer.strategy());
        assertEquals("switch strategy ROUND_ROBIN -> ROUND_ROBIN", log.entries().get(0).description());
        assertEquals(List.of(new StrategyChangedEvent(5.0, "ROUND_ROBIN", "ROUND_ROBIN")), changes);
    }

    @Test
    void switchingAwayFromAdaptiveStopsItsLearning() {
        // UC-02 step 3: the replaced adaptive strategy is unsubscribed from completions.
        context.schedule(new ScheduledCommand(1.0, new SwitchStrategyCommand("ADAPTIVE")));
        scheduler.runUntil(1.0);
        AdaptiveStrategy adaptive = (AdaptiveStrategy) loadBalancer.strategy();
        context.schedule(new ScheduledCommand(2.0, new SwitchStrategyCommand("ROUND_ROBIN")));
        scheduler.runUntil(2.0);

        assertFalse(bus.unsubscribe(RequestCompletedEvent.class, adaptive),
                "the replaced adaptive strategy is no longer subscribed");
    }

    @Test
    void rejectsANullName() {
        assertThrows(NullPointerException.class, () -> new SwitchStrategyCommand(null));
    }
}
