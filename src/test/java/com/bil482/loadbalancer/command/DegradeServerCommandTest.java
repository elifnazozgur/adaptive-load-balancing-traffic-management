package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

class DegradeServerCommandTest {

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
    void slowsTheServerDownAndLogsIt() {
        Entry entry = runAt(0.0, new DegradeServerCommand("S2", 1.67));

        assertEquals(OperatingCondition.DEGRADED, s2.condition());
        assertEquals(1.67, s2.slowdownFactor());
        assertEquals(OperatingCondition.OPERATIONAL, s1.condition());
        assertEquals("degrade server S2 x1.67", entry.description());
        assertEquals(Result.APPLIED, entry.result());
    }

    @Test
    void observedHealthIsNotChangedByTheCommand() {
        // UC-05 step 5: only the monitor marks the server DEGRADED.
        runAt(0.0, new DegradeServerCommand("S2", 1.67));

        assertEquals(HealthStatus.HEALTHY, s2.status());
    }

    @Test
    void sameFactorAgainIsLoggedWithNoEffect() {
        // UC-05 3a
        runAt(0.0, new DegradeServerCommand("S2", 1.67));
        Entry again = runAt(10.0, new DegradeServerCommand("S2", 1.67));

        assertEquals("degrade server S2 x1.67 (no effect: already DEGRADED)", again.description());
        assertEquals(Result.APPLIED, again.result());
        assertEquals(1.67, s2.slowdownFactor());
    }

    @Test
    void differentFactorOnADegradedServerIsApplied() {
        runAt(0.0, new DegradeServerCommand("S2", 1.67));
        Entry again = runAt(10.0, new DegradeServerCommand("S2", 3.0));

        assertEquals("degrade server S2 x3.0", again.description());
        assertEquals(3.0, s2.slowdownFactor());
    }

    @Test
    void crashedServerIsRejectedAndStaysCrashed() {
        s2.crash();

        Entry entry = runAt(10.0, new DegradeServerCommand("S2", 1.67));

        assertEquals(Result.REJECTED, entry.result());
        assertEquals("S2 is crashed; recover it first", entry.reason());
        assertEquals(OperatingCondition.CRASHED, s2.condition());
        assertEquals(1.0, s2.slowdownFactor());
    }

    @Test
    void factorThatIsNotAboveOneIsRejectedAndNothingChanges() {
        for (double factor : new double[] {1.0, 0.5, Double.NaN, Double.POSITIVE_INFINITY}) {
            Entry entry = runAt(10.0, new DegradeServerCommand("S2", factor));

            assertEquals(Result.REJECTED, entry.result());
            assertEquals("slowdown factor must be finite and greater than 1.0, was " + factor,
                    entry.reason());
        }
        assertEquals(OperatingCondition.OPERATIONAL, s2.condition());
        assertEquals(1.0, s2.slowdownFactor());
    }

    @Test
    void rejectedRunDoesNotKeepTheNoEffectTextOfAnEarlierRun() {
        DegradeServerCommand degrade = new DegradeServerCommand("S2", 1.67);
        runAt(0.0, degrade);
        runAt(10.0, degrade); // no effect: already DEGRADED
        s2.crash();

        Entry entry = runAt(20.0, degrade);

        assertEquals(Result.REJECTED, entry.result());
        assertEquals("degrade server S2 x1.67", entry.description());
        assertEquals("S2 is crashed; recover it first", entry.reason());
    }

    @Test
    void unknownServerIsRejected() {
        // UC-05 1a
        Entry entry = runAt(10.0, new DegradeServerCommand("S9", 1.67));

        assertEquals(Result.REJECTED, entry.result());
        assertEquals("Unknown backend 'S9'. Valid identifiers: [S1, S2]", entry.reason());
    }

    @Test
    void serverIdentifierIsRequired() {
        assertThrows(NullPointerException.class, () -> new DegradeServerCommand(null, 2.0));
    }
}