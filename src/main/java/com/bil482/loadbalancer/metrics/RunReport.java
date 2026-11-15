package com.bil482.loadbalancer.metrics;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Immutable row of SRS §5.5.4; latency and fault timings are milliseconds, shares are percent.
 * Backend shares retain configuration order. Missing fault timings serialize as empty fields.
 */
public record RunReport(
        String scenario, String strategy, String monitor, long seed, long requests,
        double avgMs, double p50Ms, double p95Ms, double p99Ms, double throughputRps,
        long succeeded, long failed, long timedOut, long rejected,
        double availabilityPct, double fairness, OptionalDouble detectionMs, OptionalDouble recoveryMs,
        long failedBeforeDetection, long monitoringMsgs, Map<String, Double> backendShares) {

    public RunReport {
        requireText(scenario, "scenario");
        requireText(strategy, "strategy");
        requireText(monitor, "monitor");
        if (requests < 0 || succeeded < 0 || failed < 0 || timedOut < 0 || rejected < 0
                || failedBeforeDetection < 0 || monitoringMsgs < 0) {
            throw new IllegalArgumentException("counts must be >= 0");
        }
        long outcomes = Math.addExact(Math.addExact(succeeded, failed), Math.addExact(timedOut, rejected));
        if (outcomes != requests) {
            throw new IllegalArgumentException("outcome counts must sum to requests");
        }
        for (double value : new double[]{avgMs, p50Ms, p95Ms, p99Ms, throughputRps,
                availabilityPct, fairness}) {
            requireNonnegative(value);
        }
        if (availabilityPct > 100 || fairness > 1) {
            throw new IllegalArgumentException("availability must be <= 100 and fairness <= 1");
        }
        Objects.requireNonNull(detectionMs, "detectionMs").ifPresent(RunReport::requireNonnegative);
        Objects.requireNonNull(recoveryMs, "recoveryMs").ifPresent(RunReport::requireNonnegative);
        Map<String, Double> copy = new LinkedHashMap<>();
        Objects.requireNonNull(backendShares, "backendShares").forEach((id, share) -> {
            requireText(id, "backend id");
            requireNonnegative(Objects.requireNonNull(share, "share"));
            if (share > 100) {
                throw new IllegalArgumentException("backend share must be <= 100");
            }
            copy.put(id, share);
        });
        backendShares = Collections.unmodifiableMap(copy);
    }

    private static void requireText(String value, String name) {
        if (Objects.requireNonNull(value, name).isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private static void requireNonnegative(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("metrics must be finite and >= 0");
        }
    }
}
