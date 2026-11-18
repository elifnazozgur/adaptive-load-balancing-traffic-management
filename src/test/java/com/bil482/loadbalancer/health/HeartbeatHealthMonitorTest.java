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
}