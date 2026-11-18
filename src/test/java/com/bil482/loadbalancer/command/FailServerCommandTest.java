package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.command.CommandLog.Entry;
import com.bil482.loadbalancer.command.CommandLog.Result;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.OperatingCondition;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class FailServerCommandTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final EventBus bus = new EventBus();
    private final CommandLog log = new CommandLog();
    private final BackendServer s1 = new BackendServer(new ServerConfig("S1", 10, 1), scheduler);
    private final BackendServer s2 = new BackendServer(new ServerConfig("S2", 10, 1), scheduler);
    private final SimulationContext context = new SimulationContext(scheduler, log,
            new LoadBalancer(new ServerRegistry(List.of(s1, s2)), new RoundRobinStrategy(), bus, scheduler),
            new StrategyDependencies(new SplittableRandom(1), bus), List.of(s1, s2));

    private Entry runAt(double time, Command command) {
        context.schedule(new ScheduledCommand(time, command));
        scheduler.runUntil(time);
        return log.entries().get(log.entries().size() - 1);
    }

    @Test
    void crashesTheServerAtItsTimeAndLogsIt() {
        Entry entry = runAt(30.0, new FailServerCommand("S2"));

        assertEquals(OperatingCondition.CRASHED, s2.condition());
        assertFalse(s2.probe());
        assertEquals(OperatingCondition.OPERATIONAL, s1.condition());
        assertEquals(30.0, entry.time());
        assertEquals("fail server S2", entry.description());
        assertEquals(Result.APPLIED, entry.result());
        assertNull(entry.reason());
    }

    @Test
    void observedHealthIsNotChangedByTheCommand() {
        // UC-05 step 5: only the monitor changes observed health.
        runAt(30.0, new FailServerCommand("S2"));

        assertEquals(HealthStatus.HEALTHY, s2.status());
        assertTrue(s2.acceptsTraffic());
    }

    @Test
    void failingACrashedServerIsLoggedWithNoEffect() {
        // UC-05 3a
        runAt(30.0, new FailServerCommand("S2"));
        Entry again = runAt(40.0, new FailServerCommand("S2"));

        assertEquals(OperatingCondition.CRASHED, s2.condition());
        assertEquals("fail server S2 (no effect: already CRASHED)", again.description());
        assertEquals(Result.APPLIED, again.result());
        assertEquals(2, log.entries().size());
    }

    @Test
    void unknownServerIsRejectedAndNothingChanges() {
        // UC-05 1a
        Entry entry = runAt(30.0, new FailServerCommand("S9"));

        assertEquals(Result.REJECTED, entry.result());
        assertEquals("fail server S9", entry.description());
        assertEquals("Unknown backend 'S9'. Valid identifiers: [S1, S2]", entry.reason());
        assertEquals(OperatingCondition.OPERATIONAL, s1.condition());
        assertEquals(OperatingCondition.OPERATIONAL, s2.condition());
    }

    @Test
    void serverIdentifierIsRequired() {
        assertThrows(NullPointerException.class, () -> new FailServerCommand(null));
    }
}