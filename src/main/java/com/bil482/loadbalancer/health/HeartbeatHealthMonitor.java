package com.bil482.loadbalancer.health;

import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.state.HealthStatus;
import com.bil482.loadbalancer.server.state.ServerState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Receives a heartbeat from every running backend at a fixed interval and marks a backend
 * DOWN when no heartbeat has arrived within the heartbeat timeout; publishes a
 * {@link HealthEvent} when the observed health changes (SRS UC-03 steps 1–4, 2a–2c; UC-03.1
 * R1, R3a, R4; Architecture C4, ADR-06). The polling alternative is
 * {@link PollingHealthMonitor}.
 *
 * <p><b>Design pattern: Observer</b> (role: the publisher whose notifications the
 * {@link EventBus} Subject delivers to the Observers); see {@link PollingHealthMonitor} for
 * intent, motivation and improvement.
 * <ul>
 *   <li><b>Metric:</b> 1 event per transition, 0 events when nothing changes; replacing the
 *       polling monitor with this one changes 0 subscribers (ADR-06).</li>
 * </ul>
 *
 * <p><b>Design pattern: State</b> (role: the client that drives the transitions). The rules
 * are in the {@code ServerState} classes, as with the polling monitor.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>Sending is modelled by this monitor: {@code BackendServer} has no heartbeat sender,
 *       so in every round a running server counts as having sent its heartbeat and a
 *       crashed server sends nothing. The simulation has no network delay, so a heartbeat
 *       arrives at the time it is sent.</li>
 *   <li>A heartbeat carries the server's slowdown factor (decision on #81), and an arriving
 *       heartbeat reports success and then the slowdown, exactly like an answered probe of
 *       the polling monitor. Both monitors therefore produce the same transitions; they
 *       differ only in detection time and message count (SRS §5.5.3).</li>
 *   <li>Every heartbeat is 1 monitoring message; heartbeats have no reply, and a crashed
 *       server sends none ("heartbeats", SRS §5.5.4).</li>
 *   <li>The interval and the timeout are constructor parameters (defaults 0.5 s and 1.5 s,
 *       SRS §5.5.1). For the interval sweep of SRS §5.5.3 (#89) the timeout should scale
 *       with the interval, for example 3 × interval as in the defaults; with a fixed 1.5 s
 *       timeout every interval would detect a crash after about 1.5 s.</li>
 *   <li>The heartbeat time of every backend starts at {@link #start()}, so a backend that
 *       crashed before the monitor started is marked DOWN one timeout after the start.</li>
 *   <li>The transition and publishing code repeats the small apply method of
 *       {@link PollingHealthMonitor} instead of sharing it, so the merged polling monitor
 *       stays unchanged.</li>
 * </ul>
 */
public final class HeartbeatHealthMonitor implements HealthMonitor {

    /** Default heartbeat interval in simulation seconds (SRS §5.5.1). */
    public static final double HEARTBEAT_INTERVAL = 0.5;

    /** Default heartbeat timeout in simulation seconds (SRS §5.5.1). */
    public static final double HEARTBEAT_TIMEOUT = 1.5;

    private final List<BackendServer> servers;
    private final EventBus bus;
    private final SimulationScheduler scheduler;
    private final double interval;
    private final double timeout;
    private final Map<String, Double> lastHeartbeat = new HashMap<>();
    private boolean started;
    private boolean stopped;
    private long messages;

    /**
     * Creates a monitor with the default interval of 0.5 s and timeout of 1.5 s.
     *
     * @see #HeartbeatHealthMonitor(List, EventBus, SimulationScheduler, double, double)
     */
    public HeartbeatHealthMonitor(List<BackendServer> servers, EventBus bus, SimulationScheduler scheduler) {
        this(servers, bus, scheduler, HEARTBEAT_INTERVAL, HEARTBEAT_TIMEOUT);
    }

    /**
     * @param servers   the real backend servers, checked in this order in every round
     * @param bus       the bus the health events are published on
     * @param scheduler the scheduler of this run
     * @param interval  seconds between heartbeats
     * @param timeout   seconds without a heartbeat after which a backend is marked DOWN
     * @throws NullPointerException     if an argument or a server is {@code null}
     * @throws IllegalArgumentException if the interval or the timeout is not a positive
     *                                  finite number
     */
    public HeartbeatHealthMonitor(List<BackendServer> servers, EventBus bus, SimulationScheduler scheduler,
                                  double interval, double timeout) {
        this.servers = List.copyOf(Objects.requireNonNull(servers, "servers"));
        this.bus = Objects.requireNonNull(bus, "bus");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        if (!Double.isFinite(interval) || interval <= 0) {
            throw new IllegalArgumentException("interval must be finite and > 0, was " + interval);
        }
        if (!Double.isFinite(timeout) || timeout <= 0) {
            throw new IllegalArgumentException("timeout must be finite and > 0, was " + timeout);
        }
        this.interval = interval;
        this.timeout = timeout;
    }

    @Override
    public void start() {
        if (started) {
            throw new IllegalStateException("monitor already started");
        }
        started = true;
        for (BackendServer server : servers) {
            lastHeartbeat.put(server.id(), scheduler.now());
        }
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
        // UC-03 step 1: the timer triggers a heartbeat-timeout check of every backend. A
        // subscriber may stop the monitor during this round, so the flag is checked before
        // every backend and before the next round is scheduled.
        for (BackendServer server : servers) {
            if (stopped) {
                return;
            }
            check(server);
        }
        if (!stopped) {
            scheduleRound();
        }
    }

    private void check(BackendServer server) {
        double now = scheduler.now();
        ServerState start = server.state();
        List<ServerState> steps;
        if (server.probe()) {
            // A running server sends its heartbeat (see the class comment).
            messages++;
            lastHeartbeat.put(server.id(), now);
            ServerState afterSuccess = start.onProbeSuccess(now);                   // 2b, 2c, R1, R4
            steps = List.of(afterSuccess,
                    afterSuccess.onDegradationSignal(server.slowdownFactor(), now)); // 2a, 2c
        } else if (now >= lastHeartbeat.get(server.id()) + timeout) {
            // Compared as a deadline, not as an elapsed time: the subtraction of two rounded
            // round times can fall just below the timeout and delay detection by one round.
            steps = List.of(start.onProbeFailure(now)); // step 2: no heartbeat within the timeout
        } else {
            return; // still within the timeout
        }
        apply(server, start, steps, now);
    }

    /** Same rule as the polling monitor: one event per changed SRS Figure 5.2 step (AT-10). */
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