package com.bil482.loadbalancer.resilience;

import com.bil482.loadbalancer.health.EventListener;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reacts to health changes of the backends: logs every failover (SRS UC-03 step 6) and
 * resets a backend's circuit breaker when it starts recovering (UC-03.1 R2)
 * (Architecture C5).
 *
 * <p><b>Design pattern: Observer</b> (role: ConcreteObserver of {@link HealthEvent});
 * see {@code EventBus} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> 1 failover entry per transition to DOWN; the monitors needed 0
 *       changes to add this subscriber.</li>
 * </ul>
 *
 * <p>Design decisions:
 * <ul>
 *   <li>A failover is every transition to DOWN, from any state, including a crash during
 *       slow start (UC-03.1 R3a). The entry is the {@link HealthEvent} itself, kept in
 *       memory like the command log; printing it is the composition root's job (#88).</li>
 *   <li>The manager does not subscribe itself; the composition root calls
 *       {@code bus.subscribe(HealthEvent.class, manager)}, so the constructor has no side
 *       effects.</li>
 *   <li>The breaker is reset on DOWN → RECOVERING, so the slow-start traffic is not
 *       rejected by a circuit that opened while the backend was failing. A backend
 *       without a proxy (breaker off) has nothing to reset; this is not an error.</li>
 * </ul>
 */
public final class FaultToleranceManager implements EventListener<HealthEvent> {

    private final Map<String, CircuitBreakerProxy> breakers = new HashMap<>();
    private final List<HealthEvent> failovers = new ArrayList<>();

    /**
     * @param breakers the circuit-breaker proxies of the backends; empty when the run has
     *                 no circuit breaker (SRS §5.5.3, breaker off)
     * @throws NullPointerException     if the list or a proxy is {@code null}
     * @throws IllegalArgumentException if two proxies have the same backend identifier
     */
    public FaultToleranceManager(List<CircuitBreakerProxy> breakers) {
        for (CircuitBreakerProxy breaker : Objects.requireNonNull(breakers, "breakers")) {
            Objects.requireNonNull(breaker, "breaker");
            if (this.breakers.putIfAbsent(breaker.id(), breaker) != null) {
                throw new IllegalArgumentException("duplicate backend id: " + breaker.id());
            }
        }
    }

    @Override
    public void onEvent(HealthEvent event) {
        Objects.requireNonNull(event, "event");
        if (event.to() == HealthStatus.DOWN) {
            failovers.add(event); // UC-03 step 6
        }
        if (event.from() == HealthStatus.DOWN && event.to() == HealthStatus.RECOVERING) {
            CircuitBreakerProxy breaker = breakers.get(event.backend());
            if (breaker != null) {
                breaker.reset(); // UC-03.1 R2
            }
        }
    }

    /**
     * Returns the logged failovers in the order they happened.
     *
     * @return an unmodifiable view of the failover events
     */
    public List<HealthEvent> failovers() {
        return Collections.unmodifiableList(failovers);
    }
}