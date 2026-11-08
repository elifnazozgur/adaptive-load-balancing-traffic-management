package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ScheduledCommandTest {

    private static final Command NOTHING = new Command() {
        @Override
        public void execute(SimulationContext context) {
        }

        @Override
        public String description() {
            return "nothing";
        }
    };

    @Test
    void keepsTimeAndCommand() {
        ScheduledCommand scheduled = new ScheduledCommand(30.0, NOTHING);

        assertEquals(30.0, scheduled.time());
        assertSame(NOTHING, scheduled.command());
    }

    @Test
    void acceptsTimeZero() {
        assertEquals(0.0, new ScheduledCommand(0.0, NOTHING).time());
    }

    @Test
    void rejectsInvalidTime() {
        assertThrows(IllegalArgumentException.class, () -> new ScheduledCommand(-1.0, NOTHING));
        assertThrows(IllegalArgumentException.class, () -> new ScheduledCommand(Double.NaN, NOTHING));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduledCommand(Double.POSITIVE_INFINITY, NOTHING));
    }

    @Test
    void rejectsNullCommand() {
        assertThrows(NullPointerException.class, () -> new ScheduledCommand(1.0, null));
    }
}
