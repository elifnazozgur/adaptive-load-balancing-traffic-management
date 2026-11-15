package com.bil482.loadbalancer.server.state;

/** Last observed health, independent of actual operating condition (SRS Figure 5.2). */
public enum HealthStatus {
    HEALTHY,
    DEGRADED,
    DOWN,
    RECOVERING
}
