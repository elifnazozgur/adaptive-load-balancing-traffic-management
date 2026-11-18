package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.OperatingCondition;
import java.util.Objects;

/**
 * Restores a crashed or degraded backend server to normal service at its scheduled time
 * (SRS UC-05, recover-server).
 *
 * <p><b>Design pattern: Command</b> (role: ConcreteCommand; the {@link BackendServer} is the
 * Receiver); see {@link Command} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> every recover-server produces 1 CommandLog entry; adding this fault
 *       type needed 1 new class and 0 changes in the invoker.</li>
 * </ul>
 *
 * <p>Only the actual condition changes: a recovered server is still observed as DOWN until
 * a probe succeeds and it ramps up through RECOVERING (UC-05 step 5, UC-03.1).
 *
 * <p>Design decision (UC-05 3a): if the server is already OPERATIONAL, the command is
 * logged as applied and its description says it had no effect, as in
 * {@link FailServerCommand}.
 */
public final class RecoverServerCommand implements Command {

    private final String serverId;
    private boolean noEffect;

    /**
     * @param serverId the identifier of the backend to recover
     * @throws NullPointerException if {@code serverId} is {@code null}
     */
    public RecoverServerCommand(String serverId) {
        this.serverId = Objects.requireNonNull(serverId, "serverId");
    }

    @Override
    public void execute(SimulationContext context) {
        // UC-05 step 2: an unknown identifier throws before anything changes (1a).
        BackendServer server = context.server(serverId);
        noEffect = server.condition() == OperatingCondition.OPERATIONAL;
        // UC-05 step 3: normal speed is restored and the server accepts work again.
        server.restart();
    }

    /**
     * @return {@code "recover server ID"}, followed by
     *         {@code " (no effect: already OPERATIONAL)"} when the server was already running
     *         normally
     */
    @Override
    public String description() {
        return "recover server " + serverId + (noEffect ? " (no effect: already OPERATIONAL)" : "");
    }
}