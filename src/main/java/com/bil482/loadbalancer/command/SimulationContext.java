package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.core.SimulationScheduler;
import java.util.Objects;

/**
 * What a running command can use: the current simulation time, the receivers it acts on,
 * and the CommandLog. One context belongs to one simulation run.
 *
 * <p><b>Design pattern: Command</b> (role: Invoker); see {@link Command} for the pattern
 * description. The receivers are added as the use cases need them; UC-02 adds the load
 * balancer (#22).
 */
public final class SimulationContext {

    private final SimulationScheduler scheduler;
    private final CommandLog commandLog;

    /**
     * @param scheduler  the scheduler of this run; gives the current time and runs commands
     * @param commandLog the log that records every executed command
     * @throws NullPointerException if an argument is {@code null}
     */
    public SimulationContext(SimulationScheduler scheduler, CommandLog commandLog) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.commandLog = Objects.requireNonNull(commandLog, "commandLog");
    }

    /**
     * @return the current simulation time in seconds
     */
    public double now() {
        return scheduler.now();
    }

    /**
     * @return the CommandLog of this run
     */
    public CommandLog commandLog() {
        return commandLog;
    }
}
