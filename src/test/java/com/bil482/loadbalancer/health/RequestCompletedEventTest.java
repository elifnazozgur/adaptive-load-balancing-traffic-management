package com.bil482.loadbalancer.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.core.Outcome;
import org.junit.jupiter.api.Test;

class RequestCompletedEventTest {

    @Test
    void keepsItsFields() {
        RequestCompletedEvent event = new RequestCompletedEvent(12.5, "S2", 0.75, Outcome.SUCCESS);

        assertEquals(12.5, event.time());
        assertEquals("S2", event.backendId());
        assertEquals(0.75, event.latency());
        assertEquals(Outcome.SUCCESS, event.outcome());
    }

    @Test
    void allowsNoBackendWhenTheRequestWasNotServed() {
        RequestCompletedEvent event = new RequestCompletedEvent(3.0, null, 0.0, Outcome.REJECTED_NO_BACKEND);

        assertNull(event.backendId());
    }

    @Test
    void requiresABackendForASuccessfulRequest() {
        assertThrows(NullPointerException.class,
                () -> new RequestCompletedEvent(3.0, null, 0.5, Outcome.SUCCESS));
    }

    @Test
    void rejectsABlankBackendId() {
        assertThrows(IllegalArgumentException.class,
                () -> new RequestCompletedEvent(3.0, " ", 0.5, Outcome.FAILED));
    }

    @Test
    void rejectsInvalidTimeAndLatency() {
        assertThrows(IllegalArgumentException.class,
                () -> new RequestCompletedEvent(-1.0, "S1", 0.5, Outcome.SUCCESS));
        assertThrows(IllegalArgumentException.class,
                () -> new RequestCompletedEvent(Double.NaN, "S1", 0.5, Outcome.SUCCESS));
        assertThrows(IllegalArgumentException.class,
                () -> new RequestCompletedEvent(1.0, "S1", -0.5, Outcome.SUCCESS));
    }

    @Test
    void rejectsNullOutcome() {
        assertThrows(NullPointerException.class,
                () -> new RequestCompletedEvent(1.0, "S1", 0.5, null));
    }
}
