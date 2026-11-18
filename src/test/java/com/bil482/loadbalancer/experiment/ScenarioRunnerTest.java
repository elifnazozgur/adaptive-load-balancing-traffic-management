package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.metrics.RunReport;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Issue #87: ScenarioRunner (SRS UC-04 steps 3–5, 4a, PF-5, PF-6, NFR-R1, NFR-R3, UI-5). */
class ScenarioRunnerTest {

    private final List<String> progress = new ArrayList<>();
    private final ScenarioRunner runner = new ScenarioRunner(progress::add);

    private RunReport report(ScenarioType scenario, StrategyType strategy, long requests) {
        RunResult result = runner.runOne(RunSpec.of(scenario, strategy, MonitorType.POLLING, 42, requests,
                SimulationParameters.DEFAULTS));
        assertTrue(result.succeeded(), () -> result.error().orElse(""));
        return result.report().orElseThrow();
    }

    @Test
    void equalRunServesEveryRequest() {
        RunReport r = report(ScenarioType.EQUAL, StrategyType.ROUND_ROBIN, 2_000);
        assertEquals("EQUAL", r.scenario());
        assertEquals("ROUND_ROBIN", r.strategy());
        assertEquals("POLLING", r.monitor());
        assertEquals(42, r.seed());
        assertEquals(2_000, r.requests());
        assertEquals(2_000, r.succeeded());
        assertEquals(100.0, r.availabilityPct());
        assertEquals(List.of("S1", "S2", "S3"), List.copyOf(r.backendShares().keySet()));
        assertTrue(r.monitoringMsgs() > 0);
    }

    @Test
    void sameSpecGivesTheSameReport() {
        // NFR-R1: same configuration and seed → identical results.
        for (StrategyType strategy : StrategyType.values()) {
            assertEquals(report(ScenarioType.HOT_SPOT, strategy, 3_000),
                    report(ScenarioType.HOT_SPOT, strategy, 3_000), strategy.name());
        }
    }

    @Test
    void anotherSeedGivesAnotherWorkload() {
        RunSpec a = RunSpec.of(ScenarioType.HOT_SPOT, StrategyType.RANDOM, MonitorType.POLLING, 1, 3_000,
                SimulationParameters.DEFAULTS);
        RunSpec b = RunSpec.of(ScenarioType.HOT_SPOT, StrategyType.RANDOM, MonitorType.POLLING, 2, 3_000,
                SimulationParameters.DEFAULTS);
        assertFalse(runner.runOne(a).report().orElseThrow().avgMs()
                == runner.runOne(b).report().orElseThrow().avgMs());
    }

    @Test
    void serverFailureIsDetectedAndRecoveredWithinOneHundredSeconds() {
        RunReport r = report(ScenarioType.SERVER_FAILURE, StrategyType.ROUND_ROBIN, 10);
        // --requests is ignored: about 180 req/s for 100 s.
        assertTrue(r.requests() > 17_000 && r.requests() < 19_000, "requests " + r.requests());
        assertTrue(r.detectionMs().isPresent());
        assertTrue(r.detectionMs().getAsDouble() <= 700, "AT-07 polling bound");
        assertTrue(r.recoveryMs().isPresent());
        assertTrue(r.availabilityPct() >= 99.0, "availability " + r.availabilityPct());
    }

    @Test
    void burstRejectsDuringTheBurstAndRunsForAFixedDuration() {
        RunReport r = report(ScenarioType.BURST, StrategyType.LEAST_CONNECTIONS, 10);
        // 150 req/s for 90 s plus 900 req/s for 10 s ≈ 22,500 arrivals.
        assertTrue(r.requests() > 21_500 && r.requests() < 23_500, "requests " + r.requests());
        assertTrue(r.rejected() > 0);
        assertTrue(r.detectionMs().isEmpty());
    }

    @Test
    void hotSpotDegradesS2FromTheStart() {
        RunReport r = report(ScenarioType.HOT_SPOT, StrategyType.ROUND_ROBIN, 5_000);
        assertTrue(r.backendShares().get("S2") < r.backendShares().get("S1"),
                "the DEGRADED backend is admitted half of the time");
    }

    @Test
    void breakerAndRetryCanBeSwitchedOff() {
        RunSpec off = new RunSpec(ScenarioType.SERVER_FAILURE, StrategyType.ROUND_ROBIN, MonitorType.POLLING, 42,
                10, SimulationParameters.DEFAULTS, false, false);
        RunResult result = runner.runOne(off);
        assertTrue(result.succeeded(), () -> result.error().orElse(""));
        assertTrue(result.report().orElseThrow().succeeded() > 0);
    }

    @Test
    void failedRunIsReportedAndTheOthersContinue() {
        // UC-04 4a: a run that throws is reported as failed and the next run still starts.
        ScenarioRunner real = new ScenarioRunner(progress::add);
        ScenarioRunner failingOnSeed42 = new ScenarioRunner(progress::add, spec -> {
            if (spec.seed() == 42) {
                throw new IllegalStateException("boom");
            }
            return real.runOne(spec).report().orElseThrow();
        });
        ExperimentConfig config = new ExperimentConfig(List.of(ScenarioType.EQUAL),
                List.of(StrategyType.ROUND_ROBIN), List.of(MonitorType.POLLING),
                List.of(42L, 43L), 500, SimulationParameters.DEFAULTS);
        List<RunResult> results = failingOnSeed42.run(config);

        assertEquals(2, results.size());
        assertFalse(results.get(0).succeeded());
        assertEquals("IllegalStateException: boom", results.get(0).error().orElseThrow());
        assertTrue(results.get(1).succeeded());
    }

    @Test
    void heartbeatRunDetectsTheFailureAndCountsHeartbeats() {
        // #81 wired in: the heartbeat monitor marks S1 DOWN within the 1.5 s timeout.
        RunResult result = runner.runOne(RunSpec.of(ScenarioType.SERVER_FAILURE, StrategyType.ROUND_ROBIN,
                MonitorType.HEARTBEAT, 42, 10, SimulationParameters.DEFAULTS));
        assertTrue(result.succeeded(), () -> result.error().orElse(""));
        RunReport r = result.report().orElseThrow();
        assertEquals("HEARTBEAT", r.monitor());
        assertTrue(r.detectionMs().isPresent());
        assertTrue(r.detectionMs().getAsDouble() > 0 && r.detectionMs().getAsDouble() <= 1500.0,
                () -> "detection " + r.detectionMs());
        assertTrue(r.recoveryMs().isPresent());
        assertTrue(r.monitoringMsgs() > 0);
    }

    @Test
    void heartbeatAndPollingSeeTheSameWorkload() {
        // PF-6: the monitor does not change the offered workload.
        RunReport polling = report(ScenarioType.EQUAL, StrategyType.ROUND_ROBIN, 1_000);
        RunReport heartbeat = runner.runOne(RunSpec.of(ScenarioType.EQUAL, StrategyType.ROUND_ROBIN,
                MonitorType.HEARTBEAT, 42, 1_000, SimulationParameters.DEFAULTS)).report().orElseThrow();
        assertEquals(polling.requests(), heartbeat.requests());
        assertEquals(polling.succeeded(), heartbeat.succeeded());
    }

    @Test
    void progressLineForEveryRunInOrder() {
        ExperimentConfig config = new ExperimentConfig(List.of(ScenarioType.EQUAL, ScenarioType.HETEROGENEOUS),
                List.of(StrategyType.ROUND_ROBIN, StrategyType.ADAPTIVE), List.of(MonitorType.POLLING),
                List.of(42L, 43L), 200, SimulationParameters.DEFAULTS);
        List<RunResult> results = runner.run(config);

        assertEquals(8, results.size());
        assertEquals(8, progress.size());
        assertEquals("run 1/8  EQUAL  ROUND_ROBIN  seed 42", progress.get(0));
        assertEquals("run 2/8  EQUAL  ROUND_ROBIN  seed 43", progress.get(1));
        assertEquals("run 8/8  HETEROGENEOUS  ADAPTIVE  seed 43", progress.get(7));
        assertEquals(43, results.get(7).spec().seed());
        results.forEach(r -> assertTrue(r.succeeded()));
    }
}
