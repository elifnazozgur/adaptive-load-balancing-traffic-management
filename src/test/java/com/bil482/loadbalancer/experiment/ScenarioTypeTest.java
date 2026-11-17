package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.server.ServerConfig;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** SRS §5.5.2: the five predefined scenarios exactly as specified. */
class ScenarioTypeTest {

    private static final List<ServerConfig> EQUAL_BACKENDS = List.of(new ServerConfig("S1", 100, 1),
            new ServerConfig("S2", 100, 1), new ServerConfig("S3", 100, 1));

    @Test
    void equalHasThreeEqualBackendsAt240RequestsPerSecond() {
        Scenario s = ScenarioType.EQUAL.scenario();
        assertEquals("EQUAL", s.name());
        assertEquals(EQUAL_BACKENDS, s.backends());
        assertEquals(240.0, s.arrivals().rateAt(0.0));
        assertEquals(CostModel.constant(1.0), s.cost());
        assertTrue(s.timeline().isEmpty());
        assertFalse(s.hasFixedDuration());
    }

    @Test
    void heterogeneousHasWeightedCapacitiesAt280RequestsPerSecond() {
        Scenario s = ScenarioType.HETEROGENEOUS.scenario();
        assertEquals(List.of(new ServerConfig("S1", 200, 4), new ServerConfig("S2", 100, 2),
                new ServerConfig("S3", 50, 1)), s.backends());
        assertEquals(280.0, s.arrivals().rateAt(10.0));
        assertTrue(s.timeline().isEmpty());
        assertFalse(s.hasFixedDuration());
    }

    @Test
    void hotSpotDegradesS2AtStartWithMixedCosts() {
        Scenario s = ScenarioType.HOT_SPOT.scenario();
        assertEquals(EQUAL_BACKENDS, s.backends());
        assertEquals(160.0, s.arrivals().rateAt(0.0));
        assertEquals(new CostModel(1.0, 4.0, 0.1), s.cost());
        assertEquals(List.of(TimelineEvent.degrade(0.0, "S2", 1.67)), s.timeline());
        assertFalse(s.hasFixedDuration());
    }

    @Test
    void serverFailureCrashesS2At30AndRestartsAt60For100Seconds() {
        Scenario s = ScenarioType.SERVER_FAILURE.scenario();
        assertEquals(EQUAL_BACKENDS, s.backends());
        assertEquals(180.0, s.arrivals().rateAt(45.0));
        assertEquals(List.of(TimelineEvent.fail(30.0, "S2"), TimelineEvent.recover(60.0, "S2")), s.timeline());
        assertEquals(100.0, s.duration().getAsDouble());
    }

    @Test
    void burstRaisesTheRateTo900From40To50Seconds() {
        Scenario s = ScenarioType.BURST.scenario();
        assertEquals(EQUAL_BACKENDS, s.backends());
        assertEquals(150.0, s.arrivals().rateAt(39.999));
        assertEquals(900.0, s.arrivals().rateAt(40.0));
        assertEquals(900.0, s.arrivals().rateAt(49.999));
        assertEquals(150.0, s.arrivals().rateAt(50.0));
        assertTrue(s.timeline().isEmpty());
        assertEquals(100.0, s.duration().getAsDouble());
    }

    @Test
    void onlyServerFailureAndBurstHaveAFixedDuration() {
        for (ScenarioType type : ScenarioType.values()) {
            boolean fixed = type == ScenarioType.SERVER_FAILURE || type == ScenarioType.BURST;
            assertEquals(fixed, type.scenario().hasFixedDuration(), type.name());
            assertEquals(type.name(), type.scenario().name());
        }
    }

    @Test
    void fromNameIgnoresCaseAndSpacesUnderTurkishLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertSame(ScenarioType.HOT_SPOT, ScenarioType.fromName(" hot_spot "));
            assertSame(ScenarioType.SERVER_FAILURE, ScenarioType.fromName("server_failure"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void unknownNameListsTheValidValues() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ScenarioType.fromName("PEAK"));
        assertEquals("Unknown scenario 'PEAK'. Valid values: EQUAL, HETEROGENEOUS, HOT_SPOT, "
                + "SERVER_FAILURE, BURST", e.getMessage());
    }
}
