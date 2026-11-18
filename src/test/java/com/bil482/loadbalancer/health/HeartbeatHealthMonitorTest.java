package com.bil482.loadbalancer.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeartbeatHealthMonitorTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final EventBus bus = new EventBus();
    private final BackendServer s1 = new BackendServer(new ServerConfig("S1", 10, 1), scheduler);
    private final BackendServer s2 = new BackendServer(new ServerConfig("S2", 10, 1), scheduler);
    private final HeartbeatHealthMonitor monitor =
            new HeartbeatHealthMonitor(List.of(s1, s2), bus, scheduler);
    private final List<HealthEvent> events = new ArrayList<>();

    HeartbeatHealthMonitorTest() {
        bus.subscribe(HealthEvent.class, events::add);
    }

    @Test
    void runningBackendsSendOneMessagePerHeartbeat() {
        monitor.start();

        scheduler.runUntil(2.0);

        assertTrue(events.isEmpty());
        assertEquals(4 * 2, monitor.messagesExchanged()); // 4 rounds, 2 backends, 1 message
    }

    @Test
    void crashIsDetectedWhenTheTimeoutHasPassedSinceTheLastHeartbeat() {
        // UC-03 step 2: last heartbeat at 30.0, crash at 30.1, timeout reached at 31.5.
        monitor.start();
        scheduler.schedule(30.1, s2::crash);

        scheduler.runUntil(31.4);
        assertEquals(HealthStatus.HEALTHY, s2.status());
        scheduler.runUntil(33.0);

        assertEquals(List.of(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 31.5)), events);
        assertEquals(HealthStatus.HEALTHY, s1.status());
    }

    @Test
    void timeoutIsNotDelayedByRoundingOfTheRoundTimes() {
        // Rounds at 0.6, 1.1, ...; last heartbeat at 2.6, crash at 2.61, deadline 4.1.
        scheduler.runUntil(0.1);
        monitor.start();
        scheduler.schedule(2.61, s2::crash);

        scheduler.runUntil(5.0);

        assertEquals(1, events.size());
        assertEquals(4.1, events.get(0).time(), 1e-9);
    }

    @Test
    void crashedBackendSendsNoHeartbeats() {
        s2.crash();
        monitor.start();

        scheduler.runUntil(2.0);

        assertEquals(4, monitor.messagesExchanged()); // only S1
    }

    @Test
    void backendCrashedBeforeStartIsDownOneTimeoutAfterStart() {
        scheduler.runUntil(10.0);
        s2.crash();
        monitor.start();

        scheduler.runUntil(13.0);

        assertEquals(List.of(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 11.5)), events);
    }

    @Test
    void customIntervalAndTimeoutAreUsed() {
        // 3 x interval, as suggested for the SRS 5.5.3 sweep.
        HeartbeatHealthMonitor fast = new HeartbeatHealthMonitor(List.of(s2), bus, scheduler, 0.25, 0.75);
        fast.start();
        scheduler.schedule(30.1, s2::crash);

        scheduler.runUntil(32.0);

        assertEquals(30.75, events.get(0).time());
    }

    @Test
    void stoppingFromASubscriberEndsTheCurrentRound() {
        HeartbeatHealthMonitor shortTimeout = new HeartbeatHealthMonitor(List.of(s1, s2), bus, scheduler, 0.5, 0.5);
        bus.subscribe(HealthEvent.class, event -> shortTimeout.stop());
        s1.crash();
        s2.crash();
        shortTimeout.start();

        scheduler.runUntil(5.0);

        assertEquals(1, events.size());
        assertEquals("S1", events.get(0).backend());
        assertEquals(HealthStatus.HEALTHY, s2.status());
    }

    @Test
    void stoppedMonitorChecksNothing() {
        monitor.start();
        scheduler.runUntil(1.0);
        long before = monitor.messagesExchanged();
        monitor.stop();
        s2.crash();

        scheduler.runUntil(5.0);

        assertTrue(events.isEmpty());
        assertEquals(before, monitor.messagesExchanged());
    }

    @Test
    void stopAfterTheFirstOfTwoStepsPublishesNoSecondEvent() {
        // A slow server at the end of slow start publishes RECOVERING -> HEALTHY first.
        bus.subscribe(HealthEvent.class, event -> {
            if (event.from() == HealthStatus.RECOVERING) {
                monitor.stop();
            }
        });
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);
        scheduler.schedule(60.2, () -> s2.setSlowdownFactor(2.0));

        scheduler.runUntil(75.0);

        assertEquals(new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5),
                events.get(events.size() - 1));
    }

    @Test
    void startingTwiceIsAnError() {
        monitor.start();

        assertThrows(IllegalStateException.class, monitor::start);
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(NullPointerException.class, () -> new HeartbeatHealthMonitor(null, bus, scheduler));
        assertThrows(NullPointerException.class, () -> new HeartbeatHealthMonitor(List.of(s1), null, scheduler));
        assertThrows(NullPointerException.class, () -> new HeartbeatHealthMonitor(List.of(s1), bus, null));
        for (double value : new double[] {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new HeartbeatHealthMonitor(List.of(s1), bus, scheduler, value, 1.5));
            assertThrows(IllegalArgumentException.class,
                    () -> new HeartbeatHealthMonitor(List.of(s1), bus, scheduler, 0.5, value));
        }
    }


    @Test
    void slowdownCarriedByTheHeartbeatMakesTheBackendDegraded() {
        // UC-03 2a, 2c
        monitor.start();
        scheduler.schedule(5.1, () -> s2.setSlowdownFactor(1.67));
        scheduler.schedule(10.1, s2::restart);

        scheduler.runUntil(12.0);

        assertEquals(List.of(
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 5.5),
                new HealthEvent("S2", HealthStatus.DEGRADED, HealthStatus.HEALTHY, 10.5)), events);
    }

    @Test
    void restartedBackendRecoversWithSlowStartAndThenBecomesHealthy() {
        // UC-03.1 R1, R3, R4
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);

        scheduler.runUntil(65.5);
        assertEquals(HealthStatus.RECOVERING, s2.status());
        assertEquals(0.55, s2.admissionFactor(), 1e-9);

        scheduler.runUntil(72.0);
        assertEquals(List.of(
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 31.5),
                new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 60.5),
                new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5)), events);
    }

    @Test
    void crashDuringRecoveryMakesTheBackendDownAgain() {
        // UC-03.1 R3a: last heartbeat at 62.0, timeout reached at 63.5.
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);
        scheduler.schedule(62.1, s2::crash);

        scheduler.runUntil(64.0);

        assertEquals(new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.DOWN, 63.5),
                events.get(events.size() - 1));
    }

    @Test
    void slowBackendAtTheEndOfSlowStartPublishesTwoFigureSteps() {
        // SRS Figure 5.2 has no RECOVERING -> DEGRADED (AT-10).
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);
        scheduler.schedule(60.2, () -> s2.setSlowdownFactor(2.0));

        scheduler.runUntil(71.0);

        assertEquals(List.of(
                new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5),
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 70.5)),
                events.subList(events.size() - 2, events.size()));
    }

    @Test
    void producesTheSameTransitionsAsThePollingMonitor() {
        // Decision on #81: the monitors differ only in detection time and message count.
        assertEquals(transitions(false), transitions(true));
    }

    /** Runs one backend through degrade, restart, crash and a slow restart; returns from->to. */
    private static List<String> transitions(boolean heartbeat) {
        EventScheduler own = new EventScheduler(new SimulationClock());
        EventBus ownBus = new EventBus();
        BackendServer server = new BackendServer(new ServerConfig("S2", 10, 1), own);
        List<String> seen = new ArrayList<>();
        ownBus.subscribe(HealthEvent.class, event -> seen.add(event.from() + "->" + event.to()));
        HealthMonitor monitor = heartbeat
                ? new HeartbeatHealthMonitor(List.of(server), ownBus, own)
                : new PollingHealthMonitor(List.of(server), ownBus, own);
        monitor.start();
        own.schedule(5.1, () -> server.setSlowdownFactor(1.67));
        own.schedule(10.1, server::restart);
        own.schedule(30.1, server::crash);
        own.schedule(60.1, server::restart);
        own.schedule(60.2, () -> server.setSlowdownFactor(2.0));

        own.runUntil(80.0);

        return seen;
    }
}