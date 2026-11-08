package com.bil482.loadbalancer.command;

/**
 * An operation on the running simulation, packaged as an object so it can be scheduled
 * for a simulation time, executed later and logged.
 *
 * <p><b>Design pattern: Command</b> (role: Command).
 * <ul>
 *   <li><b>Intent:</b> encapsulate a request as an object, so requests can be scheduled,
 *       queued and logged.</li>
 *   <li><b>Motivation:</b> UC-02 switches the strategy at a chosen simulation time t, and
 *       later use cases inject failures and recoveries the same way. The code that schedules
 *       an operation must not depend on what the operation does or on its receiver.</li>
 *   <li><b>Improvement:</b> {@link SimulationContext} (the Invoker) schedules, runs and logs
 *       every command in one place; a new operation is one new class and needs no change
 *       in the invoker.</li>
 *   <li><b>Metric:</b> every executed command produces exactly 1 CommandLog entry; every
 *       strategy switch produces 1 entry, and 100 % of requests after t use the new strategy
 *       (AT-05).</li>
 * </ul>
 */
public interface Command {

    /**
     * Applies the operation. Runs on the simulation thread at the scheduled time.
     *
     * @param context gives access to the receivers and the current simulation time
     * @throws IllegalArgumentException if the command's arguments are invalid, for example an
     *                                  unknown strategy name; the context then logs the command
     *                                  as rejected and the simulation continues (UC-02 2a)
     */
    void execute(SimulationContext context);

    /**
     * Readable text of the command for the CommandLog, for example
     * {@code "switch strategy ROUND_ROBIN -> ADAPTIVE"}. Called after {@link #execute}.
     *
     * @return a non-blank description
     */
    String description();
}
