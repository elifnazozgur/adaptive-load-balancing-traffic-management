package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.bil482.loadbalancer.server.state.DownState;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class RecoverServerCommandTest {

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
    void recoversACrashedServerAndLogsIt() {
        s2.crash();

        Entry entry = runAt(60.0, new RecoverServerCommand("S2"));

        assertEquals(OperatingCondition.OPERATIONAL, s2.condition());
        assertTrue(s2.probe());
        assertEquals(60.0, entry.time());
        assertEquals("recover server S2", entry.description());
        assertEquals(Result.APPLIED, entry.result());
    }

    @Test
    void recoversADegradedServerToNormalSpeed() {
        s2.setSlowdownFactor(1.67);

        Entry entry = runAt(60.0, new RecoverServerCommand("S2"));

        assertEquals(OperatingCondition.OPERATIONAL, s2.condition());
        assertEquals(1.0, s2.slowdownFactor());
        assertEquals("recover server S2", entry.description());
    }

    @Test
    void observedHealthIsNotChangedByTheCommand() {
        // UC-05 step 5: a recovered server stays DOWN until the monitor's probe succeeds.
        s2.crash();
        s2.changeState(new DownState());

        runAt(60.0, new RecoverServerCommand("S2"));

        assertEquals(HealthStatus.DOWN, s2.status());
    }

    @Test
    void recoveringAnOperationalServerIsLoggedWithNoEffect() {
        // UC-05 3a
        Entry entry = runAt(60.0, new RecoverServerCommand("S1"));

        assertEquals(OperatingCondition.OPERATIONAL, s1.condition());
        assertEquals("recover server S1 (no effect: already OPERATIONAL)", entry.description());
        assertEquals(Result.APPLIED, entry.result());
    }

    @Test
    void unknownServerIsRejectedAndNothingChanges() {
        // UC-05 1a
        s2.crash();

        Entry entry = runAt(60.0, new RecoverServerCommand("S9"));

        assertEquals(Result.REJECTED, entry.result());
        assertEquals("Unknown backend 'S9'. Valid identifiers: [S1, S2]", entry.reason());
        assertEquals(OperatingCondition.CRASHED, s2.condition());
    }

    @Test
    void serverIdentifierIsRequired() {
        assertThrows(NullPointerException.class, () -> new RecoverServerCommand(null));
    }
}