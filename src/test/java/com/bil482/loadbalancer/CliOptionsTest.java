package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.experiment.ExperimentConfig;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.ScenarioType;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class CliOptionsTest {

    @Test
    void defaults() {
        CliOptions o = CliOptions.parse(new String[0]);
        assertEquals(List.of(ScenarioType.EQUAL), o.scenarios());
        assertEquals(List.of(StrategyType.values()), o.strategies());
        assertEquals(List.of(MonitorType.POLLING), o.monitors());
        assertEquals(100_000, o.requests());
        assertEquals(5, o.seedCount());
        assertEquals(Path.of("results"), o.out());
        assertFalse(o.help());
        ExperimentConfig c = o.toConfig();
        assertEquals(List.of(42L, 43L, 44L, 45L, 46L), c.seeds());
        assertEquals(25, c.runCount());
    }

    @Test
    void allCaseInsensitiveAndEqualsForm() {
        CliOptions o = CliOptions.parse(new String[]{"--scenario=all", "--strategy", "adaptive",
                "--MONITOR", "All", "--seeds=1", "--requests", "10", "--out=x"});
        assertEquals(List.of(ScenarioType.values()), o.scenarios());
        assertEquals(List.of(StrategyType.ADAPTIVE), o.strategies());
        assertEquals(List.of(MonitorType.POLLING, MonitorType.HEARTBEAT), o.monitors());
        assertEquals(List.of(42L), o.toConfig().seeds());
        assertEquals(Path.of("x"), o.out());
    }

    @Test
    void helpIsRecognised() {
        assertTrue(CliOptions.parse(new String[]{"--help"}).help());
    }

    @Test
    void errorsNameTheInvalidValueAndTheValidOnes() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> CliOptions.parse(new String[]{"--monitor", "push"}));
        assertEquals("Unknown monitor 'push'. Valid values: POLLING, HEARTBEAT, ALL", e.getMessage());
        e = assertThrows(IllegalArgumentException.class, () -> CliOptions.parse(new String[]{"--requests", "0"}));
        assertEquals("Invalid value '0' for --requests. Valid values: whole numbers from 1 to 1000000",
                e.getMessage());
        e = assertThrows(IllegalArgumentException.class, () -> CliOptions.parse(new String[]{"--speed"}));
        assertTrue(e.getMessage().startsWith("Unknown option '--speed'. Valid options: --scenario"));
    }
}
