package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bil482.loadbalancer.engine.RateProfile;
import com.bil482.loadbalancer.server.ServerConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class ScenarioTest {

    private static final List<ServerConfig> BACKENDS = List.of(new ServerConfig("A", 10, 1),
            new ServerConfig("B", 10, 1));

    private static Scenario scenario(List<ServerConfig> backends, List<TimelineEvent> timeline,
                                     OptionalDouble duration) {
        return new Scenario("X", backends, RateProfile.constant(1.0), CostModel.constant(1.0), timeline, duration);
    }

    @Test
    void listsAreCopied() {
        List<ServerConfig> backends = new ArrayList<>(BACKENDS);
        Scenario s = scenario(backends, List.of(), OptionalDouble.empty());
        backends.clear();
        assertEquals(BACKENDS, s.backends());
        assertThrows(UnsupportedOperationException.class, () -> s.backends().clear());
    }

    @Test
    void rejectsInvalidDefinitions() {
        assertThrows(IllegalArgumentException.class, () -> scenario(List.of(), List.of(), OptionalDouble.empty()));
        assertThrows(IllegalArgumentException.class, () -> scenario(
                List.of(new ServerConfig("A", 10, 1), new ServerConfig("A", 20, 1)), List.of(), OptionalDouble.empty()));
        assertThrows(IllegalArgumentException.class, () -> scenario(BACKENDS,
                List.of(TimelineEvent.fail(1.0, "C")), OptionalDouble.empty()));
        assertThrows(IllegalArgumentException.class, () -> scenario(BACKENDS,
                List.of(TimelineEvent.fail(5.0, "A"), TimelineEvent.recover(1.0, "A")), OptionalDouble.empty()));
        assertThrows(IllegalArgumentException.class, () -> scenario(BACKENDS, List.of(), OptionalDouble.of(0.0)));
        assertThrows(IllegalArgumentException.class, () -> new Scenario(" ", BACKENDS, RateProfile.constant(1.0),
                CostModel.constant(1.0), List.of(), OptionalDouble.empty()));
    }

    @Test
    void timelineEventValidatesTheFactorForTheAction() {
        assertThrows(IllegalArgumentException.class, () -> TimelineEvent.degrade(0.0, "A", 1.0));
        assertThrows(IllegalArgumentException.class, () -> new TimelineEvent(0.0, TimelineEvent.Action.FAIL, "A", 2.0));
        assertThrows(IllegalArgumentException.class, () -> TimelineEvent.fail(-1.0, "A"));
        assertThrows(IllegalArgumentException.class, () -> TimelineEvent.fail(0.0, ""));
    }
}
