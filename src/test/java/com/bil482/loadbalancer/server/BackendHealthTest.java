package com.bil482.loadbalancer.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.server.state.DegradedState;
import com.bil482.loadbalancer.server.state.DownState;
import com.bil482.loadbalancer.server.state.HealthStatus;
import com.bil482.loadbalancer.server.state.HealthyState;
import com.bil482.loadbalancer.server.state.RecoveringState;
import org.junit.jupiter.api.Test;

class BackendHealthTest {
    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final BackendServer server = new BackendServer(new ServerConfig("S1", 1, 1), scheduler);

    @Test
    void backendDelegatesAdmissionAndReturnsPreviousObservedStatus() {
        Backend backend = server;
        assertEquals(HealthStatus.HEALTHY, backend.status());
        assertTrue(backend.acceptsTraffic());
        assertEquals(1, backend.admissionFactor());
        assertEquals(HealthStatus.HEALTHY, server.changeState(new DegradedState()));
        assertEquals(0.5, backend.admissionFactor());
        assertTrue(backend.acceptsTraffic());
        assertEquals(HealthStatus.DEGRADED, server.changeState(new DownState()));
        assertFalse(backend.acceptsTraffic());
        assertEquals(0, backend.admissionFactor());
        assertEquals(HealthStatus.DOWN, server.changeState(server.state().onProbeSuccess(0)));
        assertEquals(0.1, backend.admissionFactor());
        assertEquals(HealthStatus.RECOVERING, server.changeState(new HealthyState()));
    }

    @Test
    void faultInjectionNeverChangesObservedHealth() {
        server.setSlowdownFactor(2);
        assertEquals(HealthStatus.HEALTHY, server.status());
        server.changeState(server.state().onDegradationSignal(server.slowdownFactor(), scheduler.now()));
        assertEquals(HealthStatus.DEGRADED, server.status());
        server.crash();
        assertEquals(HealthStatus.DEGRADED, server.status());
        assertFalse(server.probe());
        server.changeState(server.state().onProbeFailure(scheduler.now()));
        assertEquals(HealthStatus.DOWN, server.status());
        server.restart();
        assertTrue(server.probe());
        assertEquals(HealthStatus.DOWN, server.status());
        assertFalse(server.acceptsTraffic());
    }

    @Test
    void invalidStateReplacementLeavesPreviousStateUntouched() {
        var before = server.state();
        assertThrows(NullPointerException.class, () -> server.changeState(null));
        assertThrows(IllegalArgumentException.class, () -> server.changeState(new RecoveringState(1)));
        assertSame(before, server.state());
    }
}
