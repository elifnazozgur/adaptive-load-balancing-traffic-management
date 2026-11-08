package com.bil482.loadbalancer.engine;

import java.util.List;
import java.util.Objects;

/**
 * Immutable piecewise-constant arrival rates in requests per simulation second
 * (SDD §6.2 C6, SRS §5.5.2). Times are absolute: each segment includes its start
 * and ends at the next segment's start; the last rate continues indefinitely.
 */
public final class RateProfile {
    private final List<Segment> segments;

    /**
     * A positive rate beginning at a finite, nonnegative simulation time.
     *
     * @param startTime first instant at which this rate applies, in seconds
     * @param rate arrivals per second, finite and greater than zero
     */
    public record Segment(double startTime, double rate) {
        public Segment {
            validateTime(startTime);
            startTime = startTime == 0.0 ? 0.0 : startTime;
            if (!Double.isFinite(rate) || rate <= 0.0) {
                throw new IllegalArgumentException("rate must be finite and > 0, was " + rate);
            }
        }
    }

    /** Takes a snapshot of nonempty segments starting at zero in strictly increasing order. */
    public RateProfile(List<Segment> segments) {
        this.segments = List.copyOf(Objects.requireNonNull(segments, "segments"));
        if (this.segments.isEmpty() || this.segments.get(0).startTime() != 0.0) {
            throw new IllegalArgumentException("the first rate segment must start at zero");
        }
        for (int i = 1; i < this.segments.size(); i++) {
            if (this.segments.get(i).startTime() <= this.segments.get(i - 1).startTime()) {
                throw new IllegalArgumentException("rate segment start times must be strictly increasing");
            }
        }
    }

    /** Creates a profile with one rate for the whole run. */
    public static RateProfile constant(double rate) {
        return new RateProfile(List.of(new Segment(0.0, rate)));
    }

    /** Returns the rate at a finite, nonnegative absolute simulation time. */
    public double rateAt(double time) {
        validateTime(time);
        return segments.get(indexAt(time)).rate();
    }

    // Invert integrated intensity, carrying the remaining exponential sample across
    // rate boundaries. Using only rateAt(afterTime) would distort the BURST workload.
    double nextArrival(double afterTime, double unitExponential) {
        validateTime(afterTime);
        if (!Double.isFinite(unitExponential) || unitExponential < 0.0) {
            throw new IllegalArgumentException("exponential sample must be finite and >= 0");
        }
        if (unitExponential == 0.0) {
            return afterTime;
        }
        int index = indexAt(afterTime);
        double time = afterTime;
        double remaining = unitExponential;
        while (index + 1 < segments.size()) {
            double boundary = segments.get(index + 1).startTime();
            double intensity = (boundary - time) * segments.get(index).rate();
            if (remaining < intensity) {
                return checkedTime(time + remaining / segments.get(index).rate());
            }
            remaining -= intensity;
            time = boundary;
            index++;
        }
        return checkedTime(time + remaining / segments.get(index).rate());
    }

    private int indexAt(double time) {
        int low = 0;
        int high = segments.size() - 1;
        while (low < high) {
            int middle = low + (high - low + 1) / 2;
            if (segments.get(middle).startTime() <= time) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    private static double checkedTime(double time) {
        if (!Double.isFinite(time)) {
            throw new IllegalArgumentException("next arrival time must remain finite");
        }
        return time;
    }

    private static void validateTime(double time) {
        if (!Double.isFinite(time) || time < 0.0) {
            throw new IllegalArgumentException("time must be finite and >= 0, was " + time);
        }
    }
}
