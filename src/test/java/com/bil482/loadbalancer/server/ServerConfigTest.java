package com.bil482.loadbalancer.server;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ServerConfigTest {
    @Test
    void retainsIdentityCapacityAndRoutingWeight() {
        ServerConfig config = new ServerConfig("S3", 200, 4);

        assertAll(
                () -> assertEquals("S3", config.id()),
                () -> assertEquals(200, config.capacity()),
                () -> assertEquals(4, config.weight()));
    }

    @Test
    void rejectsNullIdentity() {
        assertThrows(NullPointerException.class, () -> new ServerConfig(null, 100, 1));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void rejectsBlankIdentity(String id) {
        assertThrows(IllegalArgumentException.class, () -> new ServerConfig(id, 100, 1));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void rejectsNonpositiveCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig("S1", capacity, 1));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void rejectsNonpositiveWeight(int weight) {
        assertThrows(IllegalArgumentException.class,
                () -> new ServerConfig("S1", 100, weight));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, Integer.MAX_VALUE})
    void acceptsPositiveCapacityAndWeightBoundaries(int value) {
        ServerConfig config = new ServerConfig("S1", value, value);

        assertAll(
                () -> assertEquals(value, config.capacity()),
                () -> assertEquals(value, config.weight()));
    }
}
