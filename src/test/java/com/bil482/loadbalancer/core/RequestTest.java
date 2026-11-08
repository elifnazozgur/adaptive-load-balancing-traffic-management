package com.bil482.loadbalancer.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RequestTest {
    @Test
    void rejectsNullIdentity() {
        assertThrows(NullPointerException.class, () -> new Request(null, 0.0, 1, 1.0));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void rejectsBlankIdentity(String id) {
        assertThrows(IllegalArgumentException.class, () -> new Request(id, 0.0, 1, 1.0));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, -Double.MIN_VALUE, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsNegativeOrNonfiniteArrival(double arrivalTime) {
        assertThrows(IllegalArgumentException.class,
                () -> new Request("r1", arrivalTime, 1, 1.0));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -0.0, -Double.MIN_VALUE, -1.0, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void rejectsNonpositiveOrNonfiniteCost(double cost) {
        assertThrows(IllegalArgumentException.class,
                () -> new Request("r1", 0.0, 1, cost));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void attemptsStartAtOne(int attempt) {
        assertThrows(IllegalArgumentException.class,
                () -> new Request("r1", 0.0, attempt, 1.0));
    }

    @Test
    void acceptsFiniteBoundaryValues() {
        // A zero arrival and a positive subnormal cost are valid inputs.
        Request earliest = new Request("r1", 0.0, 1, Double.MIN_VALUE);
        Request largest = new Request("r2", Double.MAX_VALUE, Integer.MAX_VALUE, Double.MAX_VALUE);

        assertAll(
                () -> assertEquals(0.0, earliest.arrivalTime()),
                () -> assertEquals(Double.MIN_VALUE, earliest.cost()),
                () -> assertEquals(Double.MAX_VALUE, largest.arrivalTime()),
                () -> assertEquals(Integer.MAX_VALUE, largest.attempt()),
                () -> assertEquals(Double.MAX_VALUE, largest.cost()));
    }

    @Test
    void retryPreservesOriginalIdentityArrivalAndCostWithoutMutatingEarlierAttempt() {
        Request original = new Request("client-42", 1.25, 1, 3.5);
        Request second = original.nextAttempt();
        Request third = second.nextAttempt();

        assertAll(
                () -> assertNotSame(original, second),
                () -> assertEquals(new Request("client-42", 1.25, 2, 3.5), second),
                () -> assertEquals(new Request("client-42", 1.25, 3, 3.5), third),
                () -> assertEquals(1, original.attempt()),
                () -> assertEquals(2, second.attempt()));
    }

    @Test
    void retryAtIntegerLimitFailsInsteadOfWrappingAttempt() {
        Request penultimate = new Request("r1", 0.0, Integer.MAX_VALUE - 1, 1.0);
        Request last = penultimate.nextAttempt();

        assertEquals(Integer.MAX_VALUE, last.attempt());
        assertThrows(ArithmeticException.class, last::nextAttempt);
        assertEquals(Integer.MAX_VALUE - 1, penultimate.attempt());
    }
}
