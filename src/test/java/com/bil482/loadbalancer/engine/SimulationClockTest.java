package com.bil482.loadbalancer.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SimulationClockTest {
    @Test
    void startsAtZeroAndAllowsEqualOrLaterFiniteTimes() {
        SimulationClock clock = new SimulationClock();

        assertEquals(0.0, clock.now());
        clock.advanceTo(Double.MIN_VALUE);
        assertEquals(Double.MIN_VALUE, clock.now());
        clock.advanceTo(Double.MIN_VALUE);
        clock.advanceTo(Double.MAX_VALUE);
        assertEquals(Double.MAX_VALUE, clock.now());
    }

    @Test
    void normalizesSignedZero() {
        SimulationClock clock = new SimulationClock();
        clock.advanceTo(-0.0);

        assertEquals(Double.doubleToRawLongBits(0.0), Double.doubleToRawLongBits(clock.now()));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, -Double.MIN_VALUE, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsInvalidAdvanceWithoutChangingTime(double invalidTime) {
        SimulationClock clock = new SimulationClock();

        assertThrows(IllegalArgumentException.class, () -> clock.advanceTo(invalidTime));
        assertEquals(0.0, clock.now());
    }

    @Test
    void cannotMoveBackwardsAfterAdvancing() {
        SimulationClock clock = new SimulationClock();
        clock.advanceTo(5.0);

        assertThrows(IllegalArgumentException.class, () -> clock.advanceTo(4.999));
        assertEquals(5.0, clock.now());
    }
}
