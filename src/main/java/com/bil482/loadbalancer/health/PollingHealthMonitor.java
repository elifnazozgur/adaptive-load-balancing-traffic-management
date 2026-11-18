package com.bil482.loadbalancer.health;

import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.state.HealthStatus;
import com.bil482.loadbalancer.server.state.ServerState;
import java.util.List;
import java.util.Objects;

/**
 * Probes every backend at a fixed interval and publishes a {@link HealthEvent} when its
 * observed health changes (SRS UC-03 steps 1–4, 2a–2c; UC-03.1 R1, R3a, R4; Architecture C4,
 * ADR-06).
 *
 * <p><b>Design pattern: Observer</b> (role: the publisher whose notifications the
 * {@link EventBus} Subject delivers to the Observers).
 * <ul>
 *   <li><b>Intent:</b> components that react to a failed or recovered backend are told
 *       about it without the monitor knowing who they are.</li>
 *   <li><b>Motivation:</b> the load balancer, the fault-tolerance manager and the metrics
 *       collector all react to the same transition (UC-03 steps 5–7).</li>
 *   <li><b>Improvement:</b> the monitor depends only on the bus; adding a subscriber
 *       changes nothing here.</li>
 *   <li><b>Metric:</b> 1 event per transition, 0 events when nothing changes.</li>
 * </ul>
 *
 * <p><b>Design pattern: State</b> (role: the client that drives the transitions). The
 * transition rules are in the {@link ServerState} classes; this monitor only reports the
 * probe result to the current state and stores the state it returns, with no condition on
 * the health status.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>The monitor probes the real {@link BackendServer}s, not the circuit-breaker
 *       proxies, because probing and changing observed health belong to the server.</li>
 *   <li>The probe timeout ({@link #PROBE_TIMEOUT}, SRS §5.5.1) is not simulated: in this
 *       model a backend answers at once or, when crashed, refuses at once (UC-03 step 2),
 *       so no probe ever waits for the timeout.</li>
 *   <li>Every probe counts as 2 monitoring messages: the probe and its reply or refusal
 *       ("probes and replies", SRS §5.5.4).</li>
 * </ul>
 */
public final class PollingHealthMonitor implements HealthMonitor {

    /** Default probe interval in simulation seconds (SRS §5.5.1). */
    public static final double PROBE_INTERVAL = 0.5;

    /** Probe timeout in simulation seconds (SRS §5.5.1); not simulated, see class comment. */
    public static final double PROBE_TIMEOUT = 0.2;

    private final List<BackendServer> servers;
    private final EventBus bus;
    private final SimulationScheduler scheduler;
    private final double interval;
    private boolean started;
    private boolean stopped;
    private long messages;

    /**
     * Creates a monitor with the default probe interval of 0.5 s.
     *
     * @see #PollingHealthMonitor(List, EventBus, SimulationScheduler, double)
     */
    public PollingHealthMonitor(List<BackendServer> servers, EventBus bus, SimulationScheduler scheduler) {
        this(servers, bus, scheduler, PROBE_INTERVAL);
    }

    /**
     * @param servers   the real backend servers, probed in this order in every round
     * @param bus       the bus the health events are published on
     * @param scheduler the scheduler of this run
     * @param interval  seconds between probe rounds; the monitoring-interval experiment
     *                  uses 0.25 to 2.0 s (SRS §5.5.3)
     * @throws NullPointerException     if an argument or a server is {@code null}
     * @throws IllegalArgumentException if the interval is not a positive finite number
     */
    public PollingHealthMonitor(List<BackendServer> servers, EventBus bus, SimulationScheduler scheduler,
                                double interval) {
        this.servers = List.copyOf(Objects.requireNonNull(servers, "servers"));
        this.bus = Objects.requireNonNull(bus, "bus");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        if (!Double.isFinite(interval) || interval <= 0) {
            throw new IllegalArgumentException("interval must be finite and > 0, was " + interval);
        }
        this.interval = interval;
    }

    @Override
    public void start() {
        if (started) {
            throw new IllegalStateException("monitor already started");
        }
        started = true;
        scheduleRound();
    }

    @Override
    public void stop() {
        stopped = true;
    }

    @Override
    public long messagesExchanged() {
        return messages;
    }

    private void scheduleRound() {
        scheduler.schedule(scheduler.now() + interval, this::round);
    }

    private void round() {
        // UC-03 step 1: the timer triggers a probe of every backend. A subscriber may stop
        // the monitor while an event of this round is delivered, so the flag is checked
        // before every probe and before the next round is scheduled.
        for (BackendServer server : servers) {
            if (stopped) {
                return;
            }
            probe(server);
        }
        if (!stopped) {
            scheduleRound();
        }
    }

    private void probe(BackendServer server) {
        double now = scheduler.now();
        boolean answered = server.probe();
        messages += 2;
        ServerState start = server.state();
        // Design decision: an answered probe reports success first and then the measured
        // slowdown, so every state gets both signals. Reporting only the slowdown of a slow
        // server would leave a DOWN or RECOVERING server in place forever, because those
        // states ignore the slowdown.
        List<ServerState> steps;
        if (answered) {
            ServerState afterSuccess = start.onProbeSuccess(now);                   // 2b, 2c, R1, R4
            steps = List.of(afterSuccess,
                    afterSuccess.onDegradationSignal(server.slowdownFactor(), now)); // 2a, 2c
        } else {
            steps = List.of(start.onProbeFailure(now));                            // steps 2-3, R3a
        }
        apply(server, start, steps, now);
    }

    /**
     * Applies the steps of one probe and publishes one event per changed step (step 4).
     *
     * <p>Design decision: every published event is one transition of SRS Figure 5.2
     * (AT-10). A slow server at the end of its slow-start window therefore publishes
     * RECOVERING → HEALTHY and then HEALTHY → DEGRADED at the same time, not a single
     * RECOVERING → DEGRADED, which the figure does not have. When the steps return to the
     * starting status, for example a DEGRADED server that is still slow, nothing changed
     * and no event is published.
     */
    private void apply(BackendServer server, ServerState start, List<ServerState> steps, double now) {
        ServerState last = steps.get(steps.size() - 1);
        if (last.status() == start.status()) {
            server.changeState(last);
            return;
        }
        for (ServerState step : steps) {
            if (stopped) {
                return; // a subscriber stopped the monitor after the previous step's event
            }
            HealthStatus previous = server.changeState(step);
            if (previous != step.status()) {
                bus.publish(new HealthEvent(server.id(), previous, step.status(), now)); // step 4
            }
        }
    }
}