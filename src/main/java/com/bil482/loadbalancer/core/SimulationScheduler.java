package com.bil482.loadbalancer.core;

/**
 * Scheduling port used by domain components (SRS CO-4, SDD §6.3).
 *
 * <p>Ports and Adapters: callers depend on these virtual-time operations, while the
 * engine supplies the priority-queue adapter. This keeps domain code independent
 * of the concrete engine and allows another scheduler to be injected in tests.</p>
 */
public interface SimulationScheduler {

    /** Returns the current simulation time in seconds. */
    double now();

    /**
     * Schedules a non-null action at a finite time no earlier than {@link #now()}.
     * Equal-time actions execute in insertion order on the simulation thread.
     */
    void schedule(double time, Runnable action);
}
