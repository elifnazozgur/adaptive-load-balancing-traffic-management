package com.bil482.loadbalancer.server;

/** Actual condition changed by fault injection, independently of observed health (SRS §5.6). */
public enum OperatingCondition {
    OPERATIONAL,
    CRASHED,
    DEGRADED
}
