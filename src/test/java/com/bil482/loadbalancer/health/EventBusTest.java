package com.bil482.loadbalancer.health;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EventBusTest {

    private static final StrategyChangedEvent SWITCH =
            new StrategyChangedEvent(30.0, "ROUND_ROBIN", "ADAPTIVE");

    private final EventBus bus = new EventBus();
    private final List<String> calls = new ArrayList<>();

    @Test
    void deliversToSubscribersInSubscriptionOrder() {
        bus.subscribe(StrategyChangedEvent.class, e -> calls.add("first"));
        bus.subscribe(StrategyChangedEvent.class, e -> calls.add("second"));
        bus.subscribe(StrategyChangedEvent.class, e -> calls.add("third"));

        bus.publish(SWITCH);

        // The list is complete right after publish returns, so delivery is synchronous.
        assertEquals(List.of("first", "second", "third"), calls);
    }

    @Test
    void deliversOnlyToSubscribersOfTheEventsType() {
        bus.subscribe(StrategyChangedEvent.class, e -> calls.add("switch"));
        bus.subscribe(RequestCompletedEvent.class, e -> calls.add("completed"));

        bus.publish(new RequestCompletedEvent(31.0, "S1", 0.5, Outcome.SUCCESS));
        assertEquals(List.of("completed"), calls);

        calls.clear();
        bus.publish(SWITCH);
        assertEquals(List.of("switch"), calls);
    }

    @Test
    void deliversThePublishedEvent() {
        List<StrategyChangedEvent> received = new ArrayList<>();
        bus.subscribe(StrategyChangedEvent.class, received::add);

        bus.publish(SWITCH);

        assertEquals(1, received.size());
        assertSame(SWITCH, received.get(0));
    }

    @Test
    void acceptsAListenerForASupertype() {
        List<SystemEvent> received = new ArrayList<>();
        EventListener<SystemEvent> anyEvent = received::add;
        bus.subscribe(StrategyChangedEvent.class, anyEvent);

        bus.publish(SWITCH);

        assertEquals(List.of(SWITCH), received);
    }

    @Test
    void callsAListenerOnceEvenIfSubscribedTwice() {
        EventListener<StrategyChangedEvent> listener = e -> calls.add("called");
        bus.subscribe(StrategyChangedEvent.class, listener);
        bus.subscribe(StrategyChangedEvent.class, listener);

        bus.publish(SWITCH);

        assertEquals(List.of("called"), calls);
    }

    @Test
    void publishingWithoutSubscribersDoesNothing() {
        assertDoesNotThrow(() -> bus.publish(SWITCH));
    }

    @Test
    void subscriberExceptionReachesThePublisher() {
        bus.subscribe(StrategyChangedEvent.class, e -> {
            throw new IllegalStateException("listener failed");
        });

        assertThrows(IllegalStateException.class, () -> bus.publish(SWITCH));
    }

    @Test
    void rejectsSubscriptionToTheSystemEventInterface() {
        assertThrows(IllegalArgumentException.class,
                () -> bus.subscribe(SystemEvent.class, e -> calls.add("never")));
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class,
                () -> bus.subscribe(null, e -> calls.add("never")));
        assertThrows(NullPointerException.class,
                () -> bus.subscribe(StrategyChangedEvent.class, null));
        assertThrows(NullPointerException.class, () -> bus.publish(null));
        assertThrows(NullPointerException.class,
                () -> bus.unsubscribe(null, e -> calls.add("never")));
        assertThrows(NullPointerException.class,
                () -> bus.unsubscribe(StrategyChangedEvent.class, null));
    }

    @Test
    void unsubscribedListenerReceivesNoLaterEvents() {
        // UC-02 step 3: the replaced strategy stops receiving events.
        EventListener<StrategyChangedEvent> oldStrategy = e -> calls.add("old");
        bus.subscribe(StrategyChangedEvent.class, oldStrategy);
        bus.subscribe(StrategyChangedEvent.class, e -> calls.add("other"));

        assertTrue(bus.unsubscribe(StrategyChangedEvent.class, oldStrategy));
        bus.publish(SWITCH);

        assertEquals(List.of("other"), calls);
    }

    @Test
    void unsubscribingAnUnknownListenerReturnsFalse() {
        assertFalse(bus.unsubscribe(StrategyChangedEvent.class, e -> calls.add("never")));
    }

    @Test
    void listenerCanSubscribeAgainAfterUnsubscribing() {
        EventListener<StrategyChangedEvent> listener = e -> calls.add("called");
        bus.subscribe(StrategyChangedEvent.class, listener);
        bus.unsubscribe(StrategyChangedEvent.class, listener);
        bus.subscribe(StrategyChangedEvent.class, listener);

        bus.publish(SWITCH);

        assertEquals(List.of("called"), calls);
    }

    @Test
    void unsubscribeDuringPublishTakesEffectOnTheNextPublish() {
        EventListener<StrategyChangedEvent> second = e -> calls.add("second");
        bus.subscribe(StrategyChangedEvent.class, e -> {
            calls.add("first");
            bus.unsubscribe(StrategyChangedEvent.class, second);
        });
        bus.subscribe(StrategyChangedEvent.class, second);

        bus.publish(SWITCH);
        assertEquals(List.of("first", "second"), calls);

        calls.clear();
        bus.publish(SWITCH);
        assertEquals(List.of("first"), calls);
    }

    @Test
    void subscribeDuringPublishTakesEffectOnTheNextPublish() {
        EventListener<StrategyChangedEvent> late = e -> calls.add("late");
        bus.subscribe(StrategyChangedEvent.class, e -> {
            calls.add("first");
            bus.subscribe(StrategyChangedEvent.class, late);
        });

        bus.publish(SWITCH);
        assertEquals(List.of("first"), calls);

        calls.clear();
        bus.publish(SWITCH);
        assertEquals(List.of("first", "late"), calls);
    }
}
