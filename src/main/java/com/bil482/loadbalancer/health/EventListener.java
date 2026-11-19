package com.bil482.loadbalancer.health;

/**
 * Receives events of one type from the {@link EventBus} (SRS UC-02, UC-03, UC-04).
 *
 * <p>Design pattern: Observer (role: Observer). Components that react to events
 * implement this interface and register with the bus; see {@link EventBus} for the
 * full pattern description.
 *
 * @param <E> the event type this listener handles
 */
@FunctionalInterface
public interface EventListener<E extends SystemEvent> {

    /**
     * Called by the bus once for every published event of the subscribed type.
     * Runs on the publisher's thread, before {@code publish} returns.
     *
     * @param event the published event, never {@code null}
     */
    void onEvent(E event);
}
