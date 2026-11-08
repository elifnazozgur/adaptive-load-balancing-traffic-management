package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import org.junit.jupiter.api.Test;

class SimulationContextTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final CommandLog log = new CommandLog();
    private final SimulationContext context = new SimulationContext(scheduler, log);

    @Test
    void givesTheCurrentSimulationTime() {
        assertEquals(0.0, context.now());
        scheduler.runUntil(12.5);
        assertEquals(12.5, context.now());
    }

    @Test
    void givesItsCommandLog() {
        assertSame(log, context.commandLog());
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> new SimulationContext(null, log));
        assertThrows(NullPointerException.class, () -> new SimulationContext(scheduler, null));
    }
}
