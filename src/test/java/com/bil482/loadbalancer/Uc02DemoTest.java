package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.command.CommandLog;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.health.StrategyChangedEvent;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class Uc02DemoTest {
    @Test
    void wiresTheSwitchThroughTheCommandTimelineAndDrainsEveryRequest() {
        Uc02Demo.Result run = Uc02Demo.run();

        assertEquals(Uc02Demo.TOTAL_REQUESTS, run.responses().size());
        assertEquals(Uc02Demo.TOTAL_REQUESTS, run.dispatches().size());
        assertEquals(Uc02Demo.TOTAL_REQUESTS,
                new HashSet<>(run.responses().stream().map(r -> r.request().id()).toList()).size());
        assertTrue(run.responses().stream().allMatch(r -> r.outcome() == Outcome.SUCCESS));
        assertEquals(List.of(new StrategyChangedEvent(30.0, "ROUND_ROBIN", "ADAPTIVE")), run.changes());
        assertEquals(List.of(new CommandLog.Entry(30.0, "switch strategy ROUND_ROBIN -> ADAPTIVE",
                CommandLog.Result.APPLIED, null)), run.commands());
        assertEquals("ADAPTIVE", run.finalStrategy());
        assertTrue(run.finishedAt() > Uc02Demo.SWITCH_TIME);

        List<Uc02Demo.Dispatch> before = run.dispatches().stream()
                .filter(d -> d.request().arrivalTime() < Uc02Demo.SWITCH_TIME).toList();
        List<Uc02Demo.Dispatch> after = run.dispatches().stream()
                .filter(d -> d.request().arrivalTime() > Uc02Demo.SWITCH_TIME).toList();
        assertFalse(before.isEmpty());
        assertFalse(after.isEmpty());
        assertTrue(before.stream().allMatch(d -> d.strategy().equals("ROUND_ROBIN")));
        assertTrue(after.stream().allMatch(d -> d.strategy().equals("ADAPTIVE")));
    }

    @Test
    void repeatedRunsHaveFreshComponentsAndReproduceAllObservations() {
        Uc02Demo.Result first = Uc02Demo.run();
        Uc02Demo.Result second = Uc02Demo.run();

        assertEquals(first, second, "random streams, strategies and command logs must reset per run");
        assertThrows(UnsupportedOperationException.class, () -> first.responses().clear());
        assertThrows(UnsupportedOperationException.class, () -> first.dispatches().clear());
        assertThrows(UnsupportedOperationException.class, () -> first.commands().clear());
        assertThrows(UnsupportedOperationException.class, () -> first.changes().clear());
    }
}
