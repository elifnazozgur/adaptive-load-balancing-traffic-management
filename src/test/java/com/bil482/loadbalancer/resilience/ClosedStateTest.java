package com.bil482.loadbalancer.resilience;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ClosedStateTest {
    private final ClosedState closed = new ClosedState(CircuitBreakerConfig.DEFAULT);

    @Test
    void allowsEveryRequestAndReportsClosed() {
        assertEquals(CircuitStatus.CLOSED, closed.status());
        assertTrue(closed.allowsRequest(0.0));
        assertTrue(closed.allowsRequest(100.0));
    }

    @Test
    void fourConsecutiveFailuresKeepTheCircuitClosed() {
        for (int i = 0; i < 4; i++) {
            assertSame(closed, closed.onFailure(i));
        }
        assertEquals(4, closed.consecutiveFailures());
    }

    @Test
    void fifthConsecutiveFailureOpensTheCircuitAtThatTime() {
        CircuitState next = closed;
        for (int i = 1; i <= 5; i++) {
            next = next.onFailure(i);
        }

        OpenState open = assertInstanceOf(OpenState.class, next);
        assertEquals(CircuitStatus.OPEN, open.status());
        assertEquals(5.0, open.openedAt());
    }

    @Test
    void successResetsTheConsecutiveFailureCount() {
        for (int i = 0; i < 4; i++) {
            closed.onFailure(i);
        }

        assertSame(closed, closed.onSuccess(4.0));
        assertEquals(0, closed.consecutiveFailures());
        for (int i = 0; i < 4; i++) {
            assertSame(closed, closed.onFailure(5.0 + i));
        }
    }

    @Test
    void neutralOutcomeChangesNothing() {
        closed.onFailure(0.0);

        assertSame(closed, closed.onNeutral(1.0));
        assertEquals(1, closed.consecutiveFailures());
    }

    @Test
    void configRejectsInvalidValues() {
        assertThrows(NullPointerException.class, () -> new ClosedState(null));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreakerConfig(0, 2.0));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreakerConfig(5, -1.0));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreakerConfig(5, Double.NaN));
    }
}
