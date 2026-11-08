package com.bil482.loadbalancer.engine;

/**
 * Monotonic virtual time in simulation seconds (SRS CO-4, SAO Figure 8.2).
 * The scheduler advances this clock; elapsed wall-clock time has no effect on it.
 */
public final class SimulationClock {
    private double time;

    /** Creates a clock at simulation time zero. */
    public SimulationClock() {
        time = 0.0;
    }

    /** Returns the current simulation time in seconds. */
    public double now() {
        return time;
    }

    void advanceTo(double newTime) {
        if (!Double.isFinite(newTime) || newTime < time) {
            throw new IllegalArgumentException("time must be finite and >= " + time + ", was " + newTime);
        }
        // Treat -0.0 and +0.0 as the same instant, including in queue comparisons.
        time = newTime == 0.0 ? 0.0 : newTime;
    }
}
