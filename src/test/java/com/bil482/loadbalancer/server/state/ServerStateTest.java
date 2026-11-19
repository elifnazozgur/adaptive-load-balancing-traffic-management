package com.bil482.loadbalancer.server.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ServerStateTest {
    private final List<ServerState> states = List.of(
            new HealthyState(), new DegradedState(), new DownState(), new RecoveringState(0));

    @Test
    void healthyNormalAndSlowProbesFollowFigure52() {
        ServerState healthy = new HealthyState();
        assertSame(healthy, healthy.onProbeSuccess(1));
        assertSame(healthy, healthy.onDegradationSignal(1, 1));
        ServerState degraded = healthy.onDegradationSignal(2, 1);
        assertEquals(HealthStatus.DEGRADED, degraded.status());
        assertSame(degraded, degraded.onDegradationSignal(3, 2));
        assertEquals(HealthStatus.HEALTHY, degraded.onDegradationSignal(1, 3).status());
        assertEquals(HealthStatus.HEALTHY, degraded.onProbeSuccess(3).status());
    }

    @Test
    void refusedProbeMakesEveryStateDownAndRepeatedFailureIsStable() {
        for (ServerState state : states) {
            ServerState down = state.onProbeFailure(1);
            assertEquals(HealthStatus.DOWN, down.status());
            assertFalse(down.acceptsTraffic(1));
            assertEquals(0, down.admissionFactor(1));
            assertSame(down, down.onProbeFailure(2));
            assertSame(down, down.onDegradationSignal(2, 2));
        }
    }

    @Test
    void downRequiresSuccessfulProbeThenConfirmationAfterWindow() {
        ServerState recovering = new DownState().onProbeSuccess(5);
        assertEquals(new RecoveringState(5), recovering);
        assertEquals(HealthStatus.RECOVERING, recovering.status());
        assertTrue(recovering.acceptsTraffic(5));
        assertEquals(0.1, recovering.admissionFactor(5));
        assertSame(recovering, recovering.onProbeSuccess(14.999));
        assertSame(recovering, recovering.onDegradationSignal(2, 6));
        assertEquals(HealthStatus.HEALTHY, recovering.onProbeSuccess(15).status());
        assertEquals(HealthStatus.DOWN, recovering.onProbeFailure(6).status());
    }

    @Test
    void fractionalRecoveryStartConfirmsAtTheDeadlineButNeverBeforeIt() {
        ServerState recovering = new RecoveringState(60.1);
        double deadline = 60.1 + RecoveringState.WINDOW_SECONDS;
        assertSame(recovering, recovering.onProbeSuccess(Math.nextDown(deadline)));
        assertEquals(HealthStatus.HEALTHY, recovering.onProbeSuccess(deadline).status());
    }

    @Test
    void normalAndDegradedAdmissionAreIndependentOfProbeTiming() {
        assertEquals(1, new HealthyState().admissionFactor(100));
        assertEquals(0.5, new DegradedState().admissionFactor(100));
        assertTrue(new HealthyState().acceptsTraffic(0));
        assertTrue(new DegradedState().acceptsTraffic(0));
    }

    @Test
    void invalidProbeInputsAreRejectedByEveryState() {
        for (ServerState state : states) {
            for (double invalid : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
                assertThrows(IllegalArgumentException.class, () -> state.onProbeSuccess(invalid));
                assertThrows(IllegalArgumentException.class, () -> state.onProbeFailure(invalid));
                assertThrows(IllegalArgumentException.class, () -> state.onDegradationSignal(2, invalid));
                assertThrows(IllegalArgumentException.class, () -> state.admissionFactor(invalid));
            }
            for (double invalid : new double[]{0, 0.5, Double.NaN, Double.POSITIVE_INFINITY}) {
                assertThrows(IllegalArgumentException.class, () -> state.onDegradationSignal(invalid, 0));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new RecoveringState(-1));
        ServerState recovering = new RecoveringState(5);
        assertThrows(IllegalArgumentException.class, () -> recovering.admissionFactor(4));
        assertThrows(IllegalArgumentException.class, () -> recovering.onProbeSuccess(4));
        assertThrows(IllegalArgumentException.class, () -> recovering.onProbeFailure(4));
        assertThrows(IllegalArgumentException.class, () -> recovering.onDegradationSignal(2, 4));
    }
}
