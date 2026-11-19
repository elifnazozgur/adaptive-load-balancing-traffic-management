package com.bil482.loadbalancer;

import static com.bil482.loadbalancer.server.state.HealthStatus.DEGRADED;
import static com.bil482.loadbalancer.server.state.HealthStatus.DOWN;
import static com.bil482.loadbalancer.server.state.HealthStatus.HEALTHY;
import static com.bil482.loadbalancer.server.state.HealthStatus.RECOVERING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.engine.RateProfile;
import com.bil482.loadbalancer.experiment.CostModel;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.RunSpec;
import com.bil482.loadbalancer.experiment.Scenario;
import com.bil482.loadbalancer.experiment.ScenarioRunner;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.experiment.SimulationParameters;
import com.bil482.loadbalancer.experiment.TimelineEvent;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.metrics.RunReport;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * AT-10 (SRS UC-03.1, Fig. 5.2): only the transitions of Fig. 5.2 occur; admission rises
 * linearly from 0.1 to 1.0 over the 10 s slow-start window; recovery takes at most 10.5 s.
 */
class AT10HealthTransitionsTest {

    /** SRS Fig. 5.2; RECOVERING -> DEGRADED is deliberately absent. */
    private static final Set<List<HealthStatus>> FIG_5_2 = Set.of(
            List.of(HEALTHY, DEGRADED), List.of(DEGRADED, HEALTHY),
            List.of(HEALTHY, DOWN), List.of(DEGRADED, DOWN),
            List.of(DOWN, RECOVERING), List.of(RECOVERING, DOWN), List.of(RECOVERING, HEALTHY));

    /**
     * Timeline that reaches every transition of Fig. 5.2 at least once, including the two
     * edge cases: a crash while RECOVERING (S3 at 28 s) and a slowdown that is still present
     * when recovery ends (S1 at 55 s), which must give R -> H then H -> Dg, not R -> Dg.
     */
    static final Scenario ALL_TRANSITIONS = new Scenario("AT10_ALL_TRANSITIONS",
            ScenarioType.SERVER_FAILURE.scenario().backends(), RateProfile.constant(180.0),
            CostModel.constant(1.0), List.of(
                    TimelineEvent.degrade(10.0, "S1", 2.0),  // H -> Dg
                    TimelineEvent.recover(20.0, "S1"),       // Dg -> H
                    TimelineEvent.fail(20.0, "S3"),          // H -> Dn
                    TimelineEvent.recover(25.0, "S3"),       // Dn -> R
                    TimelineEvent.fail(28.0, "S3"),          // R -> Dn
                    TimelineEvent.degrade(30.0, "S1", 2.0),  // H -> Dg
                    TimelineEvent.recover(35.0, "S3"),       // Dn -> R, then R -> H
                    TimelineEvent.fail(40.0, "S1"),          // Dg -> Dn
                    TimelineEvent.recover(50.0, "S1"),       // Dn -> R
                    TimelineEvent.degrade(55.0, "S1", 2.0)), // at the end: R -> H, H -> Dg
            OptionalDouble.of(80.0));

    @Test
    void onlyTheTransitionsOfFigure52Occur() {
        for (Scenario scenario : List.of(ScenarioType.SERVER_FAILURE.scenario(), ALL_TRANSITIONS)) {
            for (StrategyType strategy : StrategyType.values()) {
                for (MonitorType monitor : MonitorType.values()) {
                    for (long seed = 42; seed <= 46; seed++) {
                        String run = scenario.name() + "/" + strategy + "/" + monitor + "/seed " + seed;
                        AcceptanceHarness h = new AcceptanceHarness(scenario, strategy, monitor, seed).run();
                        Set<List<HealthStatus>> seen = new HashSet<>();
                        for (HealthEvent e : h.healthEvents) {
                            List<HealthStatus> transition = List.of(e.from(), e.to());
                            assertTrue(FIG_5_2.contains(transition), run + ": not in Fig. 5.2: " + e);
                            seen.add(transition);
                        }
                        if (scenario == ALL_TRANSITIONS) {
                            assertEquals(FIG_5_2, seen, run + ": every transition must be exercised");
                        }
                    }
                }
            }
        }
    }

    @Test
    void admissionRisesLinearlyFromOneTenthToFullOverTenSeconds() {
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                String run = strategy + "/" + monitor;
                AcceptanceHarness h = new AcceptanceHarness(ScenarioType.SERVER_FAILURE.scenario(),
                        strategy, monitor, 42);
                BackendServer s2 = h.server("S2");
                List<double[]> samples = new ArrayList<>(); // {seconds since R, admission factor}
                h.bus.subscribe(HealthEvent.class, e -> {
                    if (e.backend().equals("S2") && e.to() == RECOVERING) {
                        // Scheduled after the event, so each sample sees the state at t0 + k.
                        for (int k = 0; k <= 10; k++) {
                            double at = e.time() + k;
                            h.scheduler.schedule(at, () -> samples.add(
                                    new double[]{at - e.time(), s2.admissionFactor()}));
                        }
                    }
                });
                h.run();

                assertEquals(11, samples.size(), run + ": S2 must recover exactly once");
                for (double[] sample : samples) {
                    // f(k) = 0.1 + 0.9 * k / 10; at k = 10 the backend is full, RECOVERING or HEALTHY.
                    double expected = 0.1 + 0.09 * sample[0];
                    assertEquals(expected, sample[1], 1e-9);
                }
            }
        }
    }

    @Test
    void recoveryCompletesWithinTenAndAHalfSeconds() {
        ScenarioRunner runner = new ScenarioRunner(line -> { });
        for (StrategyType strategy : StrategyType.values()) {
            for (MonitorType monitor : MonitorType.values()) {
                for (long seed = 42; seed <= 46; seed++) {
                    String run = strategy + "/" + monitor + "/seed " + seed;
                    RunReport report = runner.runOne(RunSpec.of(ScenarioType.SERVER_FAILURE, strategy,
                            monitor, seed, 1, SimulationParameters.DEFAULTS)).report().orElseThrow();
                    double recoveryMs = report.recoveryMs().orElseThrow();
                    // 10 s slow-start window plus at most one monitoring interval (0.5 s).
                    assertTrue(recoveryMs >= 10_000 && recoveryMs <= 10_500, run + ": recovery ms " + recoveryMs);
                }
            }
        }
    }
}