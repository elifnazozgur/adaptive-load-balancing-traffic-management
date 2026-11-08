package com.bil482.loadbalancer.command;

import java.util.Objects;

/**
 * One entry of a command timeline: the command and the simulation time at which it runs.
 *
 * @param time    simulation time in seconds; finite and not negative
 * @param command the command to execute at {@code time}
 */
public record ScheduledCommand(double time, Command command) {

    /**
     * Validates the fields; invalid values are programming errors and fail fast.
     *
     * @throws IllegalArgumentException if {@code time} is negative, infinite or not a number
     * @throws NullPointerException     if {@code command} is {@code null}
     */
    public ScheduledCommand {
        if (!Double.isFinite(time) || time < 0) {
            throw new IllegalArgumentException("time must be finite and >= 0, was " + time);
        }
        Objects.requireNonNull(command, "command");
    }
}
