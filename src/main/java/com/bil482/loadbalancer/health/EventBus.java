package com.bil482.loadbalancer.health;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Synchronous, ordered publish/subscribe bus for {@link SystemEvent}s (ADR-05).
 *
 * <p><b>Design pattern: Observer</b> (role: Subject).
 * <ul>
 *   <li><b>Intent:</b> when something happens in one component, every interested
 *       component is notified automatically, without the publisher knowing who they are.</li>
 *   <li><b>Motivation:</b> the load balancer publishes StrategyChangedEvent and
 *       RequestCompletedEvent (SRS UC-02 steps 3 and 5); the adaptive strategy needs the
 *       completions, and later the metrics collector and UC-03 components need them too.
 *       Calling each of them directly would couple the load balancer to all of them.</li>
 *   <li><b>Improvement:</b> publishers and subscribers depend only on this bus and on the
 *       event types. Subscribers can be added or removed at runtime, as UC-02 step 3
 *       requires when a strategy is replaced.</li>
 *   <li><b>Metric:</b> adding a new subscriber changes 0 files on the publishing side.</li>
 * </ul>
 *
 * <p><b>Delivery rules.</b> {@link #publish} calls every subscriber of the event's exact
 * type once, in subscription order, on the caller's thread, before it returns. This keeps
 * runs deterministic (SRS PF-6). An exception thrown by a subscriber is not caught: it
 * reaches the publisher.
 */
public final class EventBus {

    private final Map<Class<? extends SystemEvent>, List<EventListener<?>>> subscribers =
            new HashMap<>();

    /**
     * Registers {@code listener} for every later event of {@code type}.
     * Subscribing the same listener to the same type again has no effect, so each
     * subscriber is called once per event.
     *
     * @param type     the concrete event type, for example {@code StrategyChangedEvent.class}
     * @param listener the listener to call
     * @param <E>      the event type
     * @throws IllegalArgumentException if {@code type} is an interface such as
     *                                  {@code SystemEvent}: events are delivered by their
     *                                  exact type, so such a subscription would never fire
     */
    public <E extends SystemEvent> void subscribe(Class<E> type, EventListener<? super E> listener) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(listener, "listener");
        if (type.isInterface()) {
            throw new IllegalArgumentException(
                    "subscribe to a concrete event type, not " + type.getSimpleName());
        }
        List<EventListener<?>> listeners =
                subscribers.computeIfAbsent(type, t -> new CopyOnWriteArrayList<>());
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /**
     * Delivers {@code event} to every subscriber of its type, in subscription order,
     * before returning. Publishing an event that nobody subscribed to does nothing.
     *
     * @param event the event to deliver
     */
    public void publish(SystemEvent event) {
        Objects.requireNonNull(event, "event");
        List<EventListener<?>> listeners = subscribers.get(event.getClass());
        if (listeners == null) {
            return;
        }
        for (EventListener<?> listener : listeners) {
            deliver(listener, event);
        }
    }

    // Safe: subscribe() only stores a listener under a type it accepts, and publish()
    // looks the listeners up by the event's exact class.
    @SuppressWarnings("unchecked")
    private static void deliver(EventListener<?> listener, SystemEvent event) {
        ((EventListener<SystemEvent>) listener).onEvent(event);
    }
}
