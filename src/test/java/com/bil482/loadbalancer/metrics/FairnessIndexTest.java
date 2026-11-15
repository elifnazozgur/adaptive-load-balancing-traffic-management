package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class FairnessIndexTest {
    @Test
    void measuresEqualConcentratedAndUnequalLoad() {
        assertEquals(1, FairnessIndex.jain(2, 2, 2));
        assertEquals(1.0 / 3, FairnessIndex.jain(5, 0, 0), 1e-12);
        assertEquals(0.9, FairnessIndex.jain(1, 2), 1e-12);
        assertEquals(1, FairnessIndex.jain(Double.MAX_VALUE, Double.MAX_VALUE));
        assertEquals(1, FairnessIndex.jain(Double.MIN_VALUE, Double.MIN_VALUE));
    }

    @Test
    void handlesNoLoadAndRejectsInvalidLoad() {
        assertEquals(0, FairnessIndex.jain());
        assertEquals(0, FairnessIndex.jain(0, 0));
        assertThrows(NullPointerException.class, () -> FairnessIndex.jain((double[]) null));
        for (double invalid : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> FairnessIndex.jain(1, invalid));
        }
    }
}
