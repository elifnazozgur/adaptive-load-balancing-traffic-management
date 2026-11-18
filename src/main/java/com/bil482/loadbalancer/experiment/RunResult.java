package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.metrics.RunReport;
import java.util.Objects;
import java.util.Optional;

/**
 * Outcome of one run: its report, or the message of the exception that stopped it
 * (SRS UC-04 4a, NFR-R3).
 *
 * @param spec   the run
 * @param report the metrics of a completed run; empty if the run failed
 * @param error  the failure message of a failed run; empty if the run completed
 */
public record RunResult(RunSpec spec, Optional<RunReport> report, Optional<String> error) {

    /**
     * @throws NullPointerException     if an argument is {@code null}
     * @throws IllegalArgumentException unless exactly one of report and error is present
     */
    public RunResult {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(error, "error");
        if (report.isPresent() == error.isPresent()) {
            throw new IllegalArgumentException("exactly one of report and error must be present");
        }
    }

    static RunResult completed(RunSpec spec, RunReport report) {
        return new RunResult(spec, Optional.of(report), Optional.empty());
    }

    static RunResult failed(RunSpec spec, String error) {
        return new RunResult(spec, Optional.empty(), Optional.of(error));
    }

    /** Whether the run completed and has a report. */
    public boolean succeeded() {
        return report.isPresent();
    }
}
