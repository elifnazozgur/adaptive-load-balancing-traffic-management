package com.bil482.loadbalancer.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RateProfileTest {
    @Test
    void constantRateAppliesForTheWholeTimeline() {
        RateProfile profile = RateProfile.constant(240.0);

        assertEquals(240.0, profile.rateAt(0.0));
        assertEquals(240.0, profile.rateAt(Double.MAX_VALUE));
        assertEquals(2.5, profile.nextArrival(2.0, 120.0));
    }

    @Test
    void burstIncludesItsStartAndExcludesItsEnd() {
        RateProfile profile = burst();

        assertEquals(150.0, profile.rateAt(Math.nextDown(40.0)));
        assertEquals(900.0, profile.rateAt(40.0));
        assertEquals(900.0, profile.rateAt(Math.nextDown(50.0)));
        assertEquals(150.0, profile.rateAt(50.0));
        assertEquals(150.0, profile.rateAt(100.0));
    }

    @Test
    void arrivalUsesIntegratedRateAcrossOneOrSeveralChanges() {
        RateProfile profile = burst();

        // From t=39, 150 units reach t=40; another 450 take half a burst second.
        assertEquals(40.5, profile.nextArrival(39.0, 600.0));
        assertEquals(40.0, profile.nextArrival(39.0, 150.0));
        // Cross the whole burst, then consume 300 units at the final rate.
        assertEquals(52.0, profile.nextArrival(39.0, 150.0 + 9000.0 + 300.0));
        assertEquals(51.0, profile.nextArrival(49.5, 450.0 + 150.0));
    }

    @Test
    void zeroSampleCanScheduleAtTheCurrentInstantIncludingABoundary() {
        assertEquals(0.0, burst().nextArrival(0.0, 0.0));
        assertEquals(40.0, burst().nextArrival(40.0, 0.0));
        assertEquals(50.0, burst().nextArrival(50.0, 0.0));
        RateProfile tiny = new RateProfile(List.of(new RateProfile.Segment(0.0, Double.MIN_VALUE),
                new RateProfile.Segment(0.25, 1.0)));
        assertEquals(0.0, tiny.nextArrival(0.0, 0.0), "underflow must not advance a zero sample");
    }

    @Test
    void takesASnapshotInsteadOfFollowingChangesToTheInputList() {
        List<RateProfile.Segment> input = new ArrayList<>(List.of(
                new RateProfile.Segment(0.0, 2.0), new RateProfile.Segment(5.0, 4.0)));
        RateProfile profile = new RateProfile(input);
        input.clear();

        assertEquals(2.0, profile.rateAt(0.0));
        assertEquals(4.0, profile.rateAt(5.0));
    }

    @Test
    void requiresNonemptySegmentsStartingAtZeroInStrictOrder() {
        assertThrows(NullPointerException.class, () -> new RateProfile(null));
        assertThrows(NullPointerException.class, () -> new RateProfile(Arrays.asList(
                new RateProfile.Segment(0.0, 1.0), null)));
        assertThrows(IllegalArgumentException.class, () -> new RateProfile(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new RateProfile(List.of(
                new RateProfile.Segment(1.0, 1.0))));
        assertThrows(IllegalArgumentException.class, () -> new RateProfile(List.of(
                new RateProfile.Segment(0.0, 1.0), new RateProfile.Segment(0.0, 2.0))));
        assertThrows(IllegalArgumentException.class, () -> new RateProfile(List.of(
                new RateProfile.Segment(0.0, 1.0), new RateProfile.Segment(5.0, 2.0),
                new RateProfile.Segment(4.0, 3.0))));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -0.0, -1.0, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsNonpositiveOrNonfiniteRate(double invalid) {
        assertThrows(IllegalArgumentException.class, () -> RateProfile.constant(invalid));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, -Double.MIN_VALUE, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsInvalidTimesAndExponentialSamples(double invalid) {
        assertThrows(IllegalArgumentException.class, () -> new RateProfile.Segment(invalid, 1.0));
        assertThrows(IllegalArgumentException.class, () -> burst().rateAt(invalid));
        assertThrows(IllegalArgumentException.class, () -> burst().nextArrival(invalid, 1.0));
        assertThrows(IllegalArgumentException.class, () -> burst().nextArrival(0.0, invalid));
    }

    @Test
    void signedZeroIsTheSameProfileStart() {
        RateProfile profile = new RateProfile(List.of(new RateProfile.Segment(-0.0, 2.0)));

        assertEquals(2.0, profile.rateAt(-0.0));
        assertEquals(1.0, profile.nextArrival(-0.0, 2.0));
    }

    @Test
    void rejectsArrivalOverflowInsteadOfSchedulingInfinity() {
        assertThrows(IllegalArgumentException.class,
                () -> RateProfile.constant(1.0).nextArrival(Double.MAX_VALUE, Double.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> RateProfile.constant(Double.MIN_VALUE).nextArrival(0.0, 1.0));
    }

    private static RateProfile burst() {
        return new RateProfile(List.of(new RateProfile.Segment(0.0, 150.0),
                new RateProfile.Segment(40.0, 900.0), new RateProfile.Segment(50.0, 150.0)));
    }
}
