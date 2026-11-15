package com.bil482.loadbalancer.server.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import org.junit.jupiter.api.Test;

class RecoveringStateTest {
    @Test
    void admissionRisesLinearlyFromTenPercentAndClampsAtOne() {
        RecoveringState recovering = new RecoveringState(25);
        assertEquals(0.1, recovering.admissionFactor(25));
        assertEquals(0.325, recovering.admissionFactor(27.5), 1e-12);
        assertEquals(0.55, recovering.admissionFactor(30), 1e-12);
        assertEquals(0.775, recovering.admissionFactor(32.5), 1e-12);
        assertTrue(recovering.admissionFactor(Math.nextDown(35)) < 1);
        assertEquals(1, recovering.admissionFactor(35));
        assertEquals(1, recovering.admissionFactor(1000));
        assertEquals(1, recovering.admissionFactor(Double.MAX_VALUE));
        assertEquals(HealthStatus.RECOVERING, recovering.status());
    }

    @Test
    void repeatedProbesPreserveStartAndOnlySuccessfulConfirmationEndsRecovery() {
        ServerState recovering = new DownState().onProbeSuccess(2);
        for (double time : new double[]{2, 2.5, 5, 10, Math.nextDown(12)}) {
            assertSame(recovering, recovering.onProbeSuccess(time));
        }
        assertEquals(0.82, recovering.admissionFactor(10), 1e-12);
        assertEquals(HealthStatus.HEALTHY, recovering.onProbeSuccess(12).status());
        assertEquals(HealthStatus.HEALTHY, recovering.onProbeSuccess(12.5).status());
        // A refused confirmation still returns DOWN even after full admission was reached.
        assertEquals(HealthStatus.DOWN, recovering.onProbeFailure(12.5).status());
    }

    @Test
    void refusalDuringRecoveryStartsANewWindowOnTheNextSuccess() {
        ServerState recovering = new DownState().onProbeSuccess(1);
        ServerState down = recovering.onProbeFailure(6);
        assertFalse(down.acceptsTraffic(6));
        assertEquals(0, down.admissionFactor(6));
        ServerState retry = down.onProbeSuccess(8);
        assertEquals(new RecoveringState(8), retry);
        assertEquals(0.1, retry.admissionFactor(8));
        assertEquals(0.37, retry.admissionFactor(11), 1e-12);
        assertSame(retry, retry.onProbeSuccess(11));
        assertEquals(HealthStatus.HEALTHY, retry.onProbeSuccess(18).status());
    }

    @Test
    void backendUsesVirtualTimeAndWaitsForTheFirstSuccessfulProbeAfterTheWindow() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer backend = new BackendServer(new ServerConfig("S1", 1, 1), scheduler);
        scheduler.runUntil(1);
        backend.crash();
        scheduler.runUntil(1.5);
        backend.changeState(backend.state().onProbeFailure(scheduler.now()));
        scheduler.runUntil(3);
        backend.restart();
        assertEquals(HealthStatus.DOWN, backend.status());
        assertEquals(0, backend.admissionFactor());
        scheduler.runUntil(3.5);
        backend.changeState(backend.state().onProbeSuccess(scheduler.now()));
        assertEquals(0.1, backend.admissionFactor());
        assertTrue(backend.acceptsTraffic());
        scheduler.runUntil(8.5);
        assertEquals(0.55, backend.admissionFactor(), 1e-12);
        backend.changeState(backend.state().onProbeSuccess(scheduler.now()));
        scheduler.runUntil(13.5);
        assertEquals(1, backend.admissionFactor());
        assertEquals(HealthStatus.RECOVERING, backend.status());
        scheduler.runUntil(13.75);
        assertEquals(HealthStatus.RECOVERING,
                backend.changeState(backend.state().onProbeSuccess(scheduler.now())));
        assertEquals(HealthStatus.HEALTHY, backend.status());
        assertEquals(1, backend.admissionFactor());
    }

    @Test
    void independentBackendsKeepIndependentRecoveryWindows() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer first = new BackendServer(new ServerConfig("S1", 1, 1), scheduler);
        BackendServer second = new BackendServer(new ServerConfig("S2", 1, 1), scheduler);
        first.changeState(new DownState());
        second.changeState(new DownState());
        first.changeState(first.state().onProbeSuccess(0));
        scheduler.runUntil(5);
        second.changeState(second.state().onProbeSuccess(5));
        assertEquals(0.55, first.admissionFactor(), 1e-12);
        assertEquals(0.1, second.admissionFactor());
        scheduler.runUntil(10);
        assertEquals(1, first.admissionFactor());
        assertEquals(0.55, second.admissionFactor(), 1e-12);
    }
}
