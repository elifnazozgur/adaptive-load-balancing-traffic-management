package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.AdaptiveStrategy;
import com.bil482.loadbalancer.balancer.strategy.LeastConnectionsStrategy;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.command.CommandLog.Entry;
import com.bil482.loadbalancer.command.CommandLog.Result;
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
    void rejectsANullName() {
        assertThrows(NullPointerException.class, () -> new SwitchStrategyCommand(null));
    }
}
