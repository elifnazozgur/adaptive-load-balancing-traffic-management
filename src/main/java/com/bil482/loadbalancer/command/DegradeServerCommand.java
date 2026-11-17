package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.OperatingCondition;
import java.util.Objects;

/**
 * Slows a backend server down by a factor at its scheduled time (SRS UC-05,
 * degrade-server); for example a factor of 1.67 in the HOT_SPOT scenario.
 *
 * <p><b>Design pattern: Command</b> (role: ConcreteCommand; the {@link BackendServer} is the
 * Receiver); see {@link Command} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> every degrade-server produces 1 CommandLog entry; adding this fault
 *       type needed 1 new class and 0 changes in the invoker.</li>
 * </ul>
 *
 * <p>Only the actual condition changes: the server serves at reduced effective capacity,
 * but it is observed as DEGRADED only after the monitor measures the slowdown (UC-05
 * step 5).
 *
 * <p>Design decisions:
 * <ul>
 *   <li>The factor must be greater than 1.0, because 1.0 is normal speed, which is what
 *       recover-server does. It is checked in {@link #execute}, not in the constructor, so an
 *       invalid factor is logged as rejected and the run continues, as with an unknown
 *       strategy name in {@link SwitchStrategyCommand}.</li>
 *   <li>A CRASHED server is rejected with a reason: the SRS does not define this case, and a
 *       restart resets the factor to 1.0, so the slowdown would be lost silently.</li>
 *   <li>UC-05 3a: a server already DEGRADED by the same factor is logged as applied with
 *       "no effect", as in {@link FailServerCommand}. A different factor is applied.</li>
 * </ul>
 */
public final class DegradeServerCommand implements Command {

    private final String serverId;
    private final double factor;
    private boolean noEffect;

    /**
     * @param serverId the identifier of the backend to slow down
     * @param factor   the slowdown multiplier; must be greater than 1.0 when the command runs
     * @throws NullPointerException if {@code serverId} is {@code null}
     */
    public DegradeServerCommand(String serverId, double factor) {
        this.serverId = Objects.requireNonNull(serverId, "serverId");
        this.factor = factor;
    }

    @Override
    public void execute(SimulationContext context) {
        // A command object can run more than once; a rejected run must not keep the
        // "no effect" text of an earlier run.
        noEffect = false;
        if (!Double.isFinite(factor) || factor <= 1.0) {
            throw new IllegalArgumentException(
                    "slowdown factor must be finite and greater than 1.0, was " + factor);
        }
        // UC-05 step 2: an unknown identifier throws before anything changes (1a).
        BackendServer server = context.server(serverId);
        if (server.condition() == OperatingCondition.CRASHED) {
            throw new IllegalArgumentException(serverId + " is crashed; recover it first");
        }
        noEffect = server.condition() == OperatingCondition.DEGRADED
                && server.slowdownFactor() == factor;
        // UC-05 step 3: the server serves subsequently admitted work more slowly.
        server.setSlowdownFactor(factor);
    }

    /**
     * @return {@code "degrade server ID x FACTOR"}, followed by
     *         {@code " (no effect: already DEGRADED)"} when the server was already slowed by
     *         the same factor
     */
    @Override
    public String description() {
        return "degrade server " + serverId + " x" + factor
                + (noEffect ? " (no effect: already DEGRADED)" : "");
    }
}