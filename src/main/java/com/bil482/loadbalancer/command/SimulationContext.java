package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.core.SimulationScheduler;
import java.util.Objects;

/**
 * What a running command can use: the current simulation time, the receivers it acts on,
 * and the CommandLog. One context belongs to one simulation run.
 *
 * <p><b>Design pattern: Command</b> (role: Invoker); see {@link Command} for the pattern
 * description. The receivers are added as the use cases need them; UC-02 needs the load
 * balancer and the collaborators that new strategies are created with.
 */
public final class SimulationContext {

    private final SimulationScheduler scheduler;
    private final CommandLog commandLog;
    private final LoadBalancer loadBalancer;
    private final StrategyDependencies strategyDependencies;

    /**
     * @param scheduler            the scheduler of this run; gives the current time and runs
     *                             commands
     * @param commandLog           the log that records every executed command
     * @param loadBalancer         the load balancer of this run, the receiver of strategy
     *                             switches
     * @param strategyDependencies the collaborators new strategies are created with
     * @throws NullPointerException if an argument is {@code null}
     */
    public SimulationContext(SimulationScheduler scheduler, CommandLog commandLog,
                             LoadBalancer loadBalancer, StrategyDependencies strategyDependencies) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.commandLog = Objects.requireNonNull(commandLog, "commandLog");
        this.loadBalancer = Objects.requireNonNull(loadBalancer, "loadBalancer");
        this.strategyDependencies = Objects.requireNonNull(strategyDependencies, "strategyDependencies");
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

    /**
     * @return the load balancer of this run
     */
    public LoadBalancer loadBalancer() {
        return loadBalancer;
    }

    /**
     * @return the collaborators that StrategyType uses to create a new strategy
     */
    public StrategyDependencies strategyDependencies() {
        return strategyDependencies;
    }

    /**
     * Schedules the command to run at its time on the simulation thread. When it runs:
     * <ul>
     *   <li>if {@code execute} returns normally, the command is logged as applied;</li>
     *   <li>if it throws {@link IllegalArgumentException} (invalid arguments, for example an
     *       unknown strategy name), nothing is changed, the command is logged as rejected
     *       with the exception message, and the simulation continues (UC-02 2a);</li>
     *   <li>any other exception is a programming error and reaches the caller of the
     *       scheduler.</li>
     * </ul>
     * In the first two cases the command produces exactly one log entry.
     *
     * @param scheduled the command and its time
     * @throws IllegalArgumentException if the time is earlier than the current time
     */
    public void schedule(ScheduledCommand scheduled) {
        Objects.requireNonNull(scheduled, "scheduled");
        scheduler.schedule(scheduled.time(), () -> run(scheduled.command()));
    }

    private void run(Command command) {
        // UC-02 step 6: every executed command is recorded with its simulation time.
        try {
            command.execute(this);
        } catch (IllegalArgumentException invalid) {
            commandLog.rejected(now(), command.description(), reasonOf(invalid));
            return;
        }
        commandLog.applied(now(), command.description());
    }

    private static String reasonOf(IllegalArgumentException invalid) {
        String message = invalid.getMessage();
        return message == null || message.isBlank() ? invalid.getClass().getSimpleName() : message;
    }
}
