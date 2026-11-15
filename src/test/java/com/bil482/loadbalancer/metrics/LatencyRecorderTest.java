package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LatencyRecorderTest {
    @Test
    void usesNearestRankAndGrowsPastInitialBuffer() {
        LatencyRecorder recorder = new LatencyRecorder();
        for (int value = 1000; value > 0; value--) {
            recorder.record(value / 1000.0);
        }
        assertEquals(1000, recorder.count());
        assertEquals(0.5005, recorder.mean(), 1e-12);
        assertEquals(0.5, recorder.percentile(0.5));
        assertEquals(0.95, recorder.percentile(0.95));
        assertEquals(0.99, recorder.percentile(0.99));
        assertEquals(1, recorder.percentile(1));
    }

    @Test
    void emptySingletonDuplicatesAndNewSamplesHaveDefinedResults() {
        LatencyRecorder recorder = new LatencyRecorder();
        assertEquals(0, recorder.mean());
        assertEquals(0, recorder.percentile(0.95));
        recorder.record(2);
        assertEquals(2, recorder.percentile(0.5));
        recorder.record(0);
        recorder.record(2);
        assertEquals(2, recorder.percentile(0.5));
        assertEquals(4.0 / 3, recorder.mean(), 1e-12);
        assertEquals(0, recorder.percentile(0.01));
    }

    @Test
    void rejectsInvalidSamplesAndQuantilesWithoutChangingSamples() {
        LatencyRecorder recorder = new LatencyRecorder();
        for (double invalid : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> recorder.record(invalid));
        }
        for (double invalid : new double[]{0, -1, 1.1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> recorder.percentile(invalid));
        }
        assertEquals(0, recorder.count());
        recorder.record(Double.MAX_VALUE);
        recorder.record(Double.MAX_VALUE);
        assertEquals(Double.MAX_VALUE, recorder.mean());
    }
}
