package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.command.CommandLog.Entry;
import com.bil482.loadbalancer.command.CommandLog.Result;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandLogTest {

    private final CommandLog log = new CommandLog();

    @Test
    void startsEmpty() {
        assertTrue(log.entries().isEmpty());
    }

    @Test
    void keepsEntriesInTheOrderTheCommandsRan() {
        log.applied(30.0, "switch strategy ROUND_ROBIN -> ADAPTIVE");
        log.rejected(45.0, "switch strategy to FASTEST", "unknown strategy 'FASTEST'");

        List<Entry> entries = log.entries();
        assertEquals(2, entries.size());

        assertEquals(30.0, entries.get(0).time());
        assertEquals("switch strategy ROUND_ROBIN -> ADAPTIVE", entries.get(0).description());
        assertEquals(Result.APPLIED, entries.get(0).result());
        assertNull(entries.get(0).reason());

        assertEquals(45.0, entries.get(1).time());
        assertEquals(Result.REJECTED, entries.get(1).result());
        assertEquals("unknown strategy 'FASTEST'", entries.get(1).reason());
    }

    @Test
    void entriesCannotBeModifiedFromOutside() {
        log.applied(1.0, "something");
        assertThrows(UnsupportedOperationException.class, () -> log.entries().clear());
    }

    @Test
    void rejectedEntryNeedsAReason() {
        assertThrows(IllegalArgumentException.class, () -> log.rejected(1.0, "something", null));
        assertThrows(IllegalArgumentException.class, () -> log.rejected(1.0, "something", " "));
    }

    @Test
    void appliedEntryHasNoReason() {
        assertThrows(IllegalArgumentException.class,
                () -> new Entry(1.0, "something", Result.APPLIED, "why"));
    }

    @Test
    void rejectsInvalidTimeAndDescription() {
        assertThrows(IllegalArgumentException.class, () -> log.applied(-1.0, "something"));
        assertThrows(IllegalArgumentException.class, () -> log.applied(Double.NaN, "something"));
        assertThrows(NullPointerException.class, () -> log.applied(1.0, null));
        assertThrows(IllegalArgumentException.class, () -> log.applied(1.0, " "));
    }
}
