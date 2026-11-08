package com.bil482.loadbalancer.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventSchedulerTest {
    @Test
    void needsAClock() {
        assertThrows(NullPointerException.class, () -> new EventScheduler(null));
    }

    @Test
    void ordersEventsByTimeThenInsertionAndUsesSharedClock() {
        SimulationClock clock = new SimulationClock();
        EventScheduler scheduler = new EventScheduler(clock);
        List<String> observed = new ArrayList<>();
        scheduler.schedule(3.0, () -> observed.add("third@" + clock.now()));
        scheduler.schedule(1.0, () -> observed.add("first@" + clock.now()));
        scheduler.schedule(2.0, () -> observed.add("second-a@" + clock.now()));
        scheduler.schedule(2.0, () -> observed.add("second-b@" + clock.now()));

        scheduler.runUntil(4.0);

        assertEquals(List.of("first@1.0", "second-a@2.0", "second-b@2.0", "third@3.0"), observed);
        assertEquals(4.0, scheduler.now());
        assertEquals(4.0, clock.now());
    }

    @Test
    void horizonIsInclusiveAndFutureEventsSurviveSubsequentRuns() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<Double> observed = new ArrayList<>();
        scheduler.schedule(2.0, () -> observed.add(scheduler.now()));
        scheduler.schedule(3.0, () -> observed.add(scheduler.now()));

        scheduler.runUntil(2.0);
        assertEquals(List.of(2.0), observed);
        assertEquals(2.0, scheduler.now());

        scheduler.runUntil(2.5);
        assertEquals(List.of(2.0), observed);
        assertEquals(2.5, scheduler.now());

        scheduler.runUntil(3.0);
        scheduler.runUntil(5.0);
        assertEquals(List.of(2.0, 3.0), observed);
        assertEquals(5.0, scheduler.now());
    }

    @Test
    void emptyQueueStillAdvancesAndAcceptsEventsAtCurrentTime() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<Double> observed = new ArrayList<>();
        scheduler.runUntil(7.0);
        assertEquals(7.0, scheduler.now());

        scheduler.schedule(7.0, () -> observed.add(scheduler.now()));
        scheduler.scheduleAfter(0.0, () -> observed.add(scheduler.now()));
        scheduler.runUntil(7.0);

        assertEquals(List.of(7.0, 7.0), observed);
        assertEquals(7.0, scheduler.now());
    }

    @Test
    void callbackCreatedEventsJoinQueueInFifoOrderAtSameInstant() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        scheduler.schedule(1.0, () -> {
            observed.add("first");
            scheduler.schedule(scheduler.now(), () -> {
                observed.add("nested");
                scheduler.scheduleAfter(0.0, () -> observed.add("nested-again"));
            });
            scheduler.scheduleAfter(0.5, () -> observed.add("later"));
        });
        scheduler.schedule(1.0, () -> observed.add("already-queued"));
        scheduler.schedule(2.0, () -> observed.add("last"));

        scheduler.runUntil(2.0);

        assertEquals(List.of("first", "already-queued", "nested", "nested-again", "later", "last"), observed);
    }

    @Test
    void signedZeroDoesNotOverrideInsertionOrderOrLeakIntoClock() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        scheduler.schedule(0.0, () -> {
            observed.add("positive");
            times.add(Double.doubleToRawLongBits(scheduler.now()));
        });
        scheduler.schedule(-0.0, () -> {
            observed.add("negative");
            times.add(Double.doubleToRawLongBits(scheduler.now()));
        });
        scheduler.scheduleAfter(-0.0, () -> observed.add("negative-delay"));

        scheduler.runUntil(-0.0);

        assertEquals(List.of("positive", "negative", "negative-delay"), observed);
        assertEquals(List.of(0L, 0L), times);
        assertEquals(0L, Double.doubleToRawLongBits(scheduler.now()));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, -Double.MIN_VALUE, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsInvalidAbsoluteTimeWithoutChangingQueueOrClock(double invalidTime) {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        scheduler.schedule(1.0, () -> observed.add("valid"));

        assertThrows(IllegalArgumentException.class,
                () -> scheduler.schedule(invalidTime, () -> observed.add("invalid")));
        assertEquals(0.0, scheduler.now());
        scheduler.runUntil(1.0);
        assertEquals(List.of("valid"), observed);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, -Double.MIN_VALUE, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsInvalidDelayWithoutEnqueueingAction(double invalidDelay) {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();

        assertThrows(IllegalArgumentException.class,
                () -> scheduler.scheduleAfter(invalidDelay, () -> observed.add("invalid")));
        scheduler.runUntil(1.0);
        assertEquals(List.of(), observed);
        assertEquals(1.0, scheduler.now());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, -Double.MIN_VALUE, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsInvalidHorizonWithoutConsumingQueuedEvent(double invalidHorizon) {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        scheduler.schedule(1.0, () -> observed.add("valid"));

        assertThrows(IllegalArgumentException.class, () -> scheduler.runUntil(invalidHorizon));
        assertEquals(0.0, scheduler.now());
        scheduler.runUntil(1.0);
        assertEquals(List.of("valid"), observed);
    }

    @Test
    void rejectsPastScheduleAndHorizonRelativeToAdvancedClock() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        scheduler.runUntil(5.0);

        assertThrows(IllegalArgumentException.class, () -> scheduler.schedule(4.0, () -> {}));
        assertThrows(IllegalArgumentException.class, () -> scheduler.runUntil(4.0));
        assertEquals(5.0, scheduler.now());
    }

    @Test
    void nullActionsAreRejectedBeforeTheyCanEnterQueue() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());

        assertThrows(NullPointerException.class, () -> scheduler.schedule(0.0, null));
        assertThrows(NullPointerException.class, () -> scheduler.scheduleAfter(0.0, null));
        scheduler.runUntil(1.0);
        assertEquals(1.0, scheduler.now());
    }

    @Test
    void delayIsRelativeToCurrentVirtualTimeIncludingInsideCallback() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<Double> observed = new ArrayList<>();
        scheduler.runUntil(5.0);
        scheduler.scheduleAfter(2.0, () -> {
            observed.add(scheduler.now());
            scheduler.scheduleAfter(0.25, () -> observed.add(scheduler.now()));
        });

        scheduler.runUntil(7.25);

        assertEquals(List.of(7.0, 7.25), observed);
    }

    @Test
    void finiteDelayCannotOverflowIntoInfiniteScheduledTime() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        scheduler.runUntil(Double.MAX_VALUE);

        assertThrows(IllegalArgumentException.class,
                () -> scheduler.scheduleAfter(Double.MAX_VALUE, () -> {}));
        assertEquals(Double.MAX_VALUE, scheduler.now());

        List<Double> observed = new ArrayList<>();
        scheduler.scheduleAfter(0.0, () -> observed.add(scheduler.now()));
        scheduler.runUntil(Double.MAX_VALUE);
        assertEquals(List.of(Double.MAX_VALUE), observed);
    }

    @Test
    void failedActionPropagatesAndLaterEventsRemainResumable() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        RuntimeException failure = new RuntimeException("event failed");
        scheduler.schedule(1.0, () -> {
            observed.add("failing");
            scheduler.scheduleAfter(0.0, () -> observed.add("created-before-failure"));
            throw failure;
        });
        scheduler.schedule(1.0, () -> observed.add("same-time-survivor"));
        scheduler.schedule(2.0, () -> observed.add("future-survivor"));

        assertSame(failure, assertThrows(RuntimeException.class, () -> scheduler.runUntil(3.0)));
        assertEquals(1.0, scheduler.now());
        assertEquals(List.of("failing"), observed);

        scheduler.runUntil(3.0);
        assertEquals(List.of("failing", "same-time-survivor", "created-before-failure", "future-survivor"), observed);
        assertEquals(3.0, scheduler.now());
    }

    @Test
    void recursiveRunIsRejectedAndSchedulerCanResumeAfterPropagation() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        scheduler.schedule(1.0, () -> scheduler.runUntil(2.0));
        scheduler.schedule(1.0, () -> observed.add("survived"));

        assertThrows(IllegalStateException.class, () -> scheduler.runUntil(3.0));
        assertEquals(1.0, scheduler.now());

        scheduler.runUntil(3.0);
        assertEquals(List.of("survived"), observed);
        assertEquals(3.0, scheduler.now());
    }

    @Test
    void catchingRecursiveRunErrorStillAllowsCurrentCallbackToSchedule() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        scheduler.schedule(1.0, () -> {
            assertThrows(IllegalStateException.class, () -> scheduler.runUntil(1.0));
            scheduler.scheduleAfter(0.0, () -> observed.add("scheduled-after-rejection"));
        });

        scheduler.runUntil(1.0);

        assertEquals(List.of("scheduled-after-rejection"), observed);
    }

    @Test
    void instancesHaveIndependentClocksAndQueues() {
        EventScheduler first = new EventScheduler(new SimulationClock());
        EventScheduler second = new EventScheduler(new SimulationClock());
        List<String> observed = new ArrayList<>();
        first.schedule(1.0, () -> observed.add("first"));
        second.schedule(2.0, () -> observed.add("second"));

        first.runUntil(5.0);
        assertEquals(List.of("first"), observed);
        assertEquals(0.0, second.now());

        second.runUntil(2.0);
        assertEquals(List.of("first", "second"), observed);
        assertEquals(5.0, first.now());
        assertEquals(2.0, second.now());
    }
}
