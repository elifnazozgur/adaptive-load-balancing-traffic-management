package com.bil482.loadbalancer.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HealthEventTest {

    @Test
    void keepsItsFields() {
        HealthEvent event = new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 30.5);

        assertEquals("S2", event.backend());
        assertEquals(HealthStatus.HEALTHY, event.from());
        assertEquals(HealthStatus.DOWN, event.to());
        assertEquals(30.5, event.time());
    }

    @Test
    void isDeliveredToItsSubscribersThroughTheBus() {
        EventBus bus = new EventBus();
        List<HealthEvent> received = new ArrayList<>();
        bus.subscribe(HealthEvent.class, received::add);
        HealthEvent event = new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 60.0);

        bus.publish(event);

        assertEquals(1, received.size());
        assertSame(event, received.get(0));
    }

    @Test
    void rejectsAnEventWithoutAChange() {
        assertThrows(IllegalArgumentException.class,
                () -> new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.DOWN, 1.0));
    }

    @Test
    void rejectsInvalidTime() {
        assertThrows(IllegalArgumentException.class,
                () -> new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, -1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, Double.NaN));
    }

    @Test
    void rejectsMissingOrBlankFields() {
        assertThrows(NullPointerException.class,
                () -> new HealthEvent(null, HealthStatus.HEALTHY, HealthStatus.DOWN, 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new HealthEvent(" ", HealthStatus.HEALTHY, HealthStatus.DOWN, 1.0));
        assertThrows(NullPointerException.class,
                () -> new HealthEvent("S2", null, HealthStatus.DOWN, 1.0));
        assertThrows(NullPointerException.class,
                () -> new HealthEvent("S2", HealthStatus.HEALTHY, null, 1.0));
    }
}