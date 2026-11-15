package com.bil482.loadbalancer.metrics;

import java.util.Objects;

/** Jain's index over nonnegative, capacity-normalized loads (SRS §5.5.4). */
public final class FairnessIndex {
    private FairnessIndex() {
    }

    /** Returns zero for no load; scales by the maximum to avoid squaring overflow. */
    public static double jain(double... loads) {
        Objects.requireNonNull(loads, "loads");
        double max = 0;
        for (double load : loads) {
            if (!Double.isFinite(load) || load < 0) {
                throw new IllegalArgumentException("loads must be finite and >= 0");
            }
            max = Math.max(max, load);
        }
        if (max == 0) {
            return 0;
        }
        double sum = 0;
        double squares = 0;
        for (double load : loads) {
            double scaled = load / max;
            sum += scaled;
            squares += scaled * scaled;
        }
        return Math.min(1, (sum / loads.length) * (sum / squares));
    }
}
