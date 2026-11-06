package com.bil482.loadbalancer.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class StrategyChangedEventTest {

    @Test
    void keepsItsFields() {
        StrategyChangedEvent event = new StrategyChangedEvent(30.0, "ROUND_ROBIN", "ADAPTIVE");

        assertEquals(30.0, event.time());
        assertEquals("ROUND_ROBIN", event.previousStrategy());
        assertEquals("ADAPTIVE", event.newStrategy());
    }

    @Test
    void allowsSameStrategyAgain() {
        // UC-02 alternative flow 3a: selecting the active strategy again is a valid switch.
        StrategyChangedEvent event = new StrategyChangedEvent(0.0, "RANDOM", "RANDOM");

        assertEquals(event.previousStrategy(), event.newStrategy());
    }

    @Test
    void rejectsNegativeTime() {
        assertThrows(IllegalArgumentException.class,
                () -> new StrategyChangedEvent(-1.0, "ROUND_ROBIN", "ADAPTIVE"));
    }

    @Test
    void rejectsTimeThatIsNotANumber() {
        assertThrows(IllegalArgumentException.class,
                () -> new StrategyChangedEvent(Double.NaN, "ROUND_ROBIN", "ADAPTIVE"));
    }

    @Test
    void rejectsNullNames() {
        assertThrows(NullPointerException.class,
                () -> new StrategyChangedEvent(1.0, null, "ADAPTIVE"));
        assertThrows(NullPointerException.class,
                () -> new StrategyChangedEvent(1.0, "ROUND_ROBIN", null));
    }
}
