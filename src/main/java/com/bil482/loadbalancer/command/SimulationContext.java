package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.server.BackendServer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a running command can use: the current simulation time, the receivers it acts on,
 * and the CommandLog. One context belongs to one simulation run.
 *
 * <p><b>Design pattern: Command</b> (role: Invoker); see {@link Command} for the pattern
 * description. The receivers are added as the use cases need them; UC-02 needs the load
 * balancer and the collaborators that new strategies are created with, UC-05 needs the
 * backend servers.
 *
 * <p>Design decision: the servers are given separately from the load balancer's registry.
 * The registry will hold circuit-breaker proxies (#76), but a fault command changes the
 * actual condition of the real server, which the proxy must not expose (UC-05 step 3).
 */

public final class SimulationContext {

    private final SimulationScheduler scheduler;
    private final CommandLog commandLog;
    private final LoadBalancer loadBalancer;
    private final StrategyDependencies strategyDependencies;
    private final Map<String, BackendServer> servers;

    /**
     * Context without servers, for runs that need no fault commands (UC-02). Design
     * decision: existing callers stay unchanged; every server lookup is then rejected.
     *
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
                this(scheduler, commandLog, loadBalancer, strategyDependencies, List.of());
    }


    /**
     * Context for runs with fault-injection commands (UC-05).
     *
     * @param scheduler            the scheduler of this run; gives the current time and runs
     *                             commands
     * @param commandLog           the log that records every executed command
     * @param loadBalancer         the load balancer of this run, the receiver of strategy
     *                             switches
     * @param strategyDependencies the collaborators new strategies are created with
     * @param servers              the real backend servers, the receivers of fault commands
     * @throws NullPointerException     if an argument or a server is {@code null}
     * @throws IllegalArgumentException if two servers have the same identifier
     */
    public SimulationContext(SimulationScheduler scheduler, CommandLog commandLog,
                             LoadBalancer loadBalancer, StrategyDependencies strategyDependencies,
                             List<BackendServer> servers) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.commandLog = Objects.requireNonNull(commandLog, "commandLog");
        this.loadBalancer = Objects.requireNonNull(loadBalancer, "loadBalancer");
        this.strategyDependencies = Objects.requireNonNull(strategyDependencies, "strategyDependencies");
        Map<String, BackendServer> indexed = new LinkedHashMap<>();
        for (BackendServer server : Objects.requireNonNull(servers, "servers")) {
            Objects.requireNonNull(server, "server");
            if (indexed.putIfAbsent(server.id(), server) != null) {
                throw new IllegalArgumentException("duplicate backend id: " + server.id());
            }
        }
        this.servers = indexed;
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
     * Resolves a backend server for a fault command (UC-05 step 2).
     *
     * @param id the backend identifier
     * @return the real server with that identifier
     * @throws IllegalArgumentException if no server has that identifier; the message lists
     *                                  the valid identifiers (UC-05 1a)
     */
    public BackendServer server(String id) {
        Objects.requireNonNull(id, "id");
        BackendServer server = servers.get(id);
        if (server == null) {
            throw new IllegalArgumentException("Unknown backend '" + id + "'. Valid identifiers: "
                    + List.copyOf(servers.keySet()));
        }
        return server;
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
        // UC-05 step 4: record the simulation time and command target.
        commandLog.applied(now(), command.description());
    }

    private static String reasonOf(IllegalArgumentException invalid) {
        String message = invalid.getMessage();
        return message == null || message.isBlank() ? invalid.getClass().getSimpleName() : message;
    }
}
