package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class CostModelTest {

    @Test
    void constantCostAlwaysReturnsTheCostAndDrawsOneNumber() {
        SplittableRandom used = new SplittableRandom(7);
        SplittableRandom reference = new SplittableRandom(7);
        for (int i = 0; i < 100; i++) {
            assertEquals(1.0, CostModel.constant(1.0).applyAsDouble(used));
            reference.nextDouble();
        }
        assertEquals(reference.nextLong(), used.nextLong());
    }

    @Test
    void hotSpotCostIsHeavyAboutOneInTen() {
        CostModel model = new CostModel(1.0, 4.0, 0.1);
        SplittableRandom rng = new SplittableRandom(42);
        int heavy = 0;
        int n = 100_000;
        for (int i = 0; i < n; i++) {
            double cost = model.applyAsDouble(rng);
            if (cost == 4.0) {
                heavy++;
            } else {
                assertEquals(1.0, cost);
            }
        }
        assertEquals(0.1, heavy / (double) n, 0.005);
    }

    @Test
    void sameSeedGivesTheSameCosts() {
        CostModel model = new CostModel(1.0, 4.0, 0.1);
        SplittableRandom a = new SplittableRandom(3);
        SplittableRandom b = new SplittableRandom(3);
        for (int i = 0; i < 1000; i++) {
            assertEquals(model.applyAsDouble(a), model.applyAsDouble(b));
        }
    }

    @Test
    void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new CostModel(0.0, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new CostModel(1.0, Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new CostModel(1.0, 4.0, 1.5));
        assertThrows(IllegalArgumentException.class, () -> new CostModel(1.0, 4.0, Double.NaN));
    }
}
