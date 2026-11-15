package com.bil482.loadbalancer.metrics;

import java.util.Arrays;

/** Successful latency samples in seconds; sorts one copy per changed sample set (SRS §5.5.4). */
public final class LatencyRecorder {
    private double[] samples = new double[128];
    private int size;
    private double mean;
    private double[] sorted;

    public void record(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0) {
            throw new IllegalArgumentException("latency must be finite and >= 0");
        }
        if (size == samples.length) {
            samples = Arrays.copyOf(samples, Math.multiplyExact(size, 2));
        }
        samples[size++] = seconds;
        mean += (seconds - mean) / size;
        sorted = null;
    }

    public int count() {
        return size;
    }

    /** Returns zero when no successful request was observed. */
    public double mean() {
        return mean;
    }

    /** Nearest-rank quantile in (0, 1], or zero for an empty sample set. */
    public double percentile(double quantile) {
        if (!Double.isFinite(quantile) || quantile <= 0 || quantile > 1) {
            throw new IllegalArgumentException("quantile must be in (0, 1]");
        }
        if (size == 0) {
            return 0;
        }
        if (sorted == null) {
            sorted = Arrays.copyOf(samples, size);
            Arrays.sort(sorted);
        }
        return sorted[(int) Math.ceil(quantile * size) - 1];
    }
}
