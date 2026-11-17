package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class SimulationContextTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final CommandLog log = new CommandLog();
    private final EventBus bus = new EventBus();
    private final LoadBalancer loadBalancer = new LoadBalancer(
            new ServerRegistry(List.of(new BackendServer(new ServerConfig("s1", 10, 1), scheduler))),
            new RoundRobinStrategy(), bus, scheduler);
    private final StrategyDependencies dependencies = new StrategyDependencies(new SplittableRandom(1), bus);
    private final SimulationContext context = new SimulationContext(scheduler, log, loadBalancer, dependencies);

    @Test
    void givesTheCurrentSimulationTime() {
        assertEquals(0.0, context.now());
        scheduler.runUntil(12.5);
        assertEquals(12.5, context.now());
    }

    @Test
    void givesItsCommandLog() {
        assertSame(log, context.commandLog());
    }

    @Test
    void givesTheLoadBalancerAndTheStrategyDependencies() {
        assertSame(loadBalancer, context.loadBalancer());
        assertSame(dependencies, context.strategyDependencies());
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class,
                () -> new SimulationContext(null, log, loadBalancer, dependencies));
        assertThrows(NullPointerException.class,
                () -> new SimulationContext(scheduler, null, loadBalancer, dependencies));
        assertThrows(NullPointerException.class,
                () -> new SimulationContext(scheduler, log, null, dependencies));
        assertThrows(NullPointerException.class,
                () -> new SimulationContext(scheduler, log, loadBalancer, null));
    }

    @Test
    void resolvesARealServerByItsIdentifier() {
        BackendServer s1 = new BackendServer(new ServerConfig("S1", 10, 1), scheduler);
        BackendServer s2 = new BackendServer(new ServerConfig("S2", 10, 1), scheduler);
        SimulationContext withServers =
                new SimulationContext(scheduler, log, loadBalancer, dependencies, List.of(s1, s2));

        assertSame(s1, withServers.server("S1"));
        assertSame(s2, withServers.server("S2"));
    }

    @Test
    void unknownServerIdentifierListsTheValidOnes() {
        // UC-05 1a: the error names the valid identifiers.
        SimulationContext withServers = new SimulationContext(scheduler, log, loadBalancer, dependencies,
                List.of(new BackendServer(new ServerConfig("S1", 10, 1), scheduler),
                        new BackendServer(new ServerConfig("S2", 10, 1), scheduler)));

        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> withServers.server("S9"));

        assertEquals("Unknown backend 'S9'. Valid identifiers: [S1, S2]", error.getMessage());
        assertThrows(NullPointerException.class, () -> withServers.server(null));
    }

    @Test
    void contextWithoutServersRejectsEveryIdentifier() {
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> context.server("s1"));

        assertEquals("Unknown backend 's1'. Valid identifiers: []", error.getMessage());
    }

    @Test
    void rejectsMissingOrDuplicateServers() {
        BackendServer s1 = new BackendServer(new ServerConfig("S1", 10, 1), scheduler);
        BackendServer sameId = new BackendServer(new ServerConfig("S1", 20, 2), scheduler);

        assertThrows(NullPointerException.class,
                () -> new SimulationContext(scheduler, log, loadBalancer, dependencies, null));
        assertThrows(NullPointerException.class,
                () -> new SimulationContext(scheduler, log, loadBalancer, dependencies, Arrays.asList(s1, null)));
        assertThrows(IllegalArgumentException.class,
                () -> new SimulationContext(scheduler, log, loadBalancer, dependencies, List.of(s1, sameId)));
    }

    /** Test command that records when it ran and can fail on purpose. */
    private static final class Probe implements Command {
        private final String name;
        private final RuntimeException failure;
        private final List<String> trace;

        Probe(String name, List<String> trace) {
            this(name, null, trace);
        }

        Probe(String name, RuntimeException failure, List<String> trace) {
            this.name = name;
            this.failure = failure;
            this.trace = trace;
        }

        @Override
        public void execute(SimulationContext context) {
            trace.add(name + "@" + context.now());
            if (failure != null) {
                throw failure;
            }
        }

        @Override
        public String description() {
            return name;
        }
    }

    private final List<String> trace = new ArrayList<>();

    @Test
    void runsTheCommandAtItsTimeAndLogsItAsApplied() {
        context.schedule(new ScheduledCommand(30.0, new Probe("switch", trace)));

        scheduler.runUntil(29.9);
        assertTrue(trace.isEmpty());
        assertTrue(log.entries().isEmpty());

        scheduler.runUntil(60.0);
        assertEquals(List.of("switch@30.0"), trace);
        assertEquals(1, log.entries().size());
        Entry entry = log.entries().get(0);
        assertEquals(30.0, entry.time());
        assertEquals("switch", entry.description());
        assertEquals(Result.APPLIED, entry.result());
        assertNull(entry.reason());
    }

    @Test
    void runsCommandsInTimeOrderAndSameTimeInScheduleOrder() {
        context.schedule(new ScheduledCommand(20.0, new Probe("c", trace)));
        context.schedule(new ScheduledCommand(10.0, new Probe("a", trace)));
        context.schedule(new ScheduledCommand(10.0, new Probe("b", trace)));

        scheduler.runUntil(30.0);

        assertEquals(List.of("a@10.0", "b@10.0", "c@20.0"), trace);
        assertEquals(List.of("a", "b", "c"), log.entries().stream().map(Entry::description).toList());
    }

    @Test
    void invalidArgumentsAreLoggedAsRejectedAndTheRunContinues() {
        // UC-02 2a: an unknown strategy name leaves everything unchanged; the run goes on.
        context.schedule(new ScheduledCommand(10.0,
                new Probe("switch to FASTEST", new IllegalArgumentException("unknown strategy 'FASTEST'"), trace)));
        context.schedule(new ScheduledCommand(20.0, new Probe("later", trace)));

        scheduler.runUntil(30.0);

        assertEquals(List.of("switch to FASTEST@10.0", "later@20.0"), trace);
        assertEquals(2, log.entries().size());
        Entry rejected = log.entries().get(0);
        assertEquals(Result.REJECTED, rejected.result());
        assertEquals("unknown strategy 'FASTEST'", rejected.reason());
        assertEquals(Result.APPLIED, log.entries().get(1).result());
    }

    @Test
    void rejectionWithoutAMessageStillHasAReason() {
        context.schedule(new ScheduledCommand(1.0,
                new Probe("bad", new IllegalArgumentException(), trace)));

        scheduler.runUntil(2.0);

        assertEquals("IllegalArgumentException", log.entries().get(0).reason());
    }

    @Test
    void otherExceptionsAreProgrammingErrorsAndAreNotLogged() {
        IllegalStateException bug = new IllegalStateException("bug");
        context.schedule(new ScheduledCommand(1.0, new Probe("broken", bug, trace)));

        assertSame(bug, assertThrows(IllegalStateException.class, () -> scheduler.runUntil(2.0)));
        assertTrue(log.entries().isEmpty());
    }

    @Test
    void cannotScheduleACommandInThePast() {
        scheduler.runUntil(10.0);

        assertThrows(IllegalArgumentException.class,
                () -> context.schedule(new ScheduledCommand(5.0, new Probe("late", trace))));
        assertThrows(NullPointerException.class, () -> context.schedule(null));
    }
}
