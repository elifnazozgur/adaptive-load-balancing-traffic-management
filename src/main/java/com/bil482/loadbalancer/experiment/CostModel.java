package com.bil482.loadbalancer.experiment;

import java.util.random.RandomGenerator;
import java.util.function.ToDoubleFunction;

/**
 * Request-cost model of a scenario (SRS §5.5.2, CO-7): every request costs {@code base},
 * except that with probability {@code heavyProbability} it costs {@code heavy}.
 *
 * <p>Design decision: exactly one number is drawn from the cost stream per request, also
 * for constant costs, so that the cost stream is consumed the same way in every scenario.
 *
 * @param base             cost of a normal request
 * @param heavy            cost of a heavy request
 * @param heavyProbability probability of a heavy request, in [0, 1]
 */
public record CostModel(double base, double heavy, double heavyProbability)
        implements ToDoubleFunction<RandomGenerator> {

    /**
     * @throws IllegalArgumentException if a cost is not positive and finite or the
     *                                  probability is outside [0, 1]
     */
    public CostModel {
        if (!Double.isFinite(base) || base <= 0) {
            throw new IllegalArgumentException("base must be finite and > 0, was " + base);
        }
        if (!Double.isFinite(heavy) || heavy <= 0) {
            throw new IllegalArgumentException("heavy must be finite and > 0, was " + heavy);
        }
        if (!(heavyProbability >= 0 && heavyProbability <= 1)) {
            throw new IllegalArgumentException("heavyProbability must be in [0, 1], was " + heavyProbability);
        }
    }

    /** Every request costs {@code cost}. */
    public static CostModel constant(double cost) {
        return new CostModel(cost, cost, 0.0);
    }

    /** Draws the cost of one request from the run's cost stream. */
    @Override
    public double applyAsDouble(RandomGenerator costStream) {
        return costStream.nextDouble() < heavyProbability ? heavy : base;
    }
}
