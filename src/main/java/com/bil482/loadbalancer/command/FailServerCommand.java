package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.OperatingCondition;
import java.util.Objects;

/**
 * Crashes a backend server at its scheduled time (SRS UC-05, fail-server).
 *
 * <p><b>Design pattern: Command</b> (role: ConcreteCommand; the {@link BackendServer} is the
 * Receiver); see {@link Command} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> every fail-server produces 1 CommandLog entry; adding this fault type
 *       needed 1 new class and 0 changes in the invoker.</li>
 * </ul>
 *
 * <p>Only the actual condition changes: the server refuses requests and probes at once,
 * but its observed health stays as it was until the monitor detects the crash (UC-05 step 5).
 *
 * <p>Design decision (UC-05 3a): if the server is already CRASHED, the command is logged as
 * applied and its description says it had no effect. 3a is not an error, so it is not
 * logged as rejected, and CommandLog needs no third result.
 */
public final class FailServerCommand implements Command {

    private final String serverId;
    private boolean noEffect;

    /**
     * @param serverId the identifier of the backend to crash
     * @throws NullPointerException if {@code serverId} is {@code null}
     */
    public FailServerCommand(String serverId) {
        this.serverId = Objects.requireNonNull(serverId, "serverId");
    }

    @Override
    public void execute(SimulationContext context) {
        // UC-05 step 2: an unknown identifier throws before anything changes (1a).
        BackendServer server = context.server(serverId);
        noEffect = server.condition() == OperatingCondition.CRASHED;
        // UC-05 step 3: the server refuses requests and probes immediately.
        server.crash();
    }

    /**
     * @return {@code "fail server ID"}, followed by {@code " (no effect: already CRASHED)"}
     *         when the server had already crashed
     */
    @Override
    public String description() {
        return "fail server " + serverId + (noEffect ? " (no effect: already CRASHED)" : "");
    }
}