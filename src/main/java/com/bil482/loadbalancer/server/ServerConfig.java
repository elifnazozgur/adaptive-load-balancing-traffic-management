package com.bil482.loadbalancer.server;

import java.util.Objects;

/**
 * Immutable backend configuration (SDD §6.2 C3, SRS CO-5 and CO-7).
 *
 * @param id unique backend identifier
 * @param capacity nominal service rate in requests per second, not parallel worker count
 * @param weight positive routing weight
 */
public record ServerConfig(String id, int capacity, int weight) {

    public ServerConfig {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0, was " + capacity);
        }
        if (weight <= 0) {
            throw new IllegalArgumentException("weight must be > 0, was " + weight);
        }
    }
}
