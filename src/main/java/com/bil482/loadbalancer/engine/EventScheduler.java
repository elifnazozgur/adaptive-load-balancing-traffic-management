package com.bil482.loadbalancer.engine;

import com.bil482.loadbalancer.core.SimulationScheduler;
import java.util.Comparator;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Single-threaded discrete-event scheduler (SRS CO-4 and PF-6, SAO Figure 8.2).
 * Events run in (simulation time, insertion sequence) order, so simultaneous
 * events are deterministic and callbacks may schedule further events.
 * Implements the scheduling port without exposing its queue to domain components.
 */
public final class EventScheduler implements SimulationScheduler {
    private final SimulationClock clock;
    private final PriorityQueue<ScheduledEvent> events = new PriorityQueue<>(
            Comparator.comparingDouble(ScheduledEvent::time)
                    .thenComparingLong(ScheduledEvent::sequence));
    private long nextSequence;
    private boolean running;

    public EventScheduler(SimulationClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Schedules an action at a finite time no earlier than {@link #now()}.
     * Actions at the same instant run in the order in which they were scheduled.
     */
    @Override
    public void schedule(double time, Runnable action) {
        validateTime(time);
        Objects.requireNonNull(action, "action");
        long sequence = nextSequence;
        nextSequence = Math.incrementExact(nextSequence);
        events.add(new ScheduledEvent(time == 0.0 ? 0.0 : time, sequence, action));
    }

    /** Schedules an action after a finite, nonnegative delay in simulation seconds. */
    public void scheduleAfter(double delay, Runnable action) {
        if (!Double.isFinite(delay) || delay < 0.0) {
            throw new IllegalArgumentException("delay must be finite and >= 0, was " + delay);
        }
        double time = now() + delay;
        if (!Double.isFinite(time)) {
            throw new IllegalArgumentException("current time plus delay must remain finite");
        }
        schedule(time, action);
    }

    /**
     * Executes all queued actions at or before the inclusive horizon, then advances
     * the clock to that horizon, retaining events beyond it.
     *
     * <p>If an action throws, its exception propagates and the clock remains at that
     * action's time. Other queued actions remain available for a later call.
     * Calling this method recursively from an action is not permitted.</p>
     */
    public void runUntil(double endTime) {
        if (running) {
            throw new IllegalStateException("runUntil cannot be called while the scheduler is running");
        }
        validateTime(endTime);
        running = true;
        try {
            while (!events.isEmpty() && events.peek().time() <= endTime) {
                ScheduledEvent event = events.remove();
                clock.advanceTo(event.time());
                event.action().run();
            }
            clock.advanceTo(endTime);
        } finally {
            running = false;
        }
    }

    /** Returns the current simulation time in seconds. */
    @Override
    public double now() {
        return clock.now();
    }

    private void validateTime(double time) {
        if (!Double.isFinite(time) || time < now()) {
            throw new IllegalArgumentException("time must be finite and >= " + now() + ", was " + time);
        }
    }

    private record ScheduledEvent(double time, long sequence, Runnable action) {
    }
}
