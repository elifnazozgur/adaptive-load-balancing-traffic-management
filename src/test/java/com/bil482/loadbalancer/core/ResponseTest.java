package com.bil482.loadbalancer.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ResponseTest {
    private static final Request REQUEST = new Request("r1", 2.5, 1, 1.0);

    @Test
    void requiresRequestAndOutcome() {
        assertAll(
                () -> assertThrows(NullPointerException.class,
                        () -> new Response(null, Outcome.SUCCESS, "backend-1", 3.0)),
                () -> assertThrows(NullPointerException.class,
                        () -> new Response(REQUEST, null, "backend-1", 3.0)));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, 0.0, 2.499, Double.NaN,
            Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY})
    void completionMustBeFiniteAndNotPrecedeOriginalArrival(double completionTime) {
        assertThrows(IllegalArgumentException.class,
                () -> new Response(REQUEST, Outcome.SUCCESS, "backend-1", completionTime));
    }

    @Test
    void acceptsCompletionAtArrivalWithZeroLatency() {
        Response response = new Response(REQUEST, Outcome.SUCCESS, "backend-1", REQUEST.arrivalTime());

        assertEquals(0.0, response.latency());
    }

    @Test
    void successfulResponseCannotOmitBackend() {
        assertThrows(NullPointerException.class,
                () -> new Response(REQUEST, Outcome.SUCCESS, null, 3.0));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void successfulResponseNeedsIdentifiedBackend(String servedBy) {
        assertThrows(IllegalArgumentException.class,
                () -> new Response(REQUEST, Outcome.SUCCESS, servedBy, 3.0));
    }

    @ParameterizedTest
    @EnumSource(value = Outcome.class, mode = EnumSource.Mode.EXCLUDE, names = "SUCCESS")
    void unsuccessfulOutcomeCanDescribeRejectionOrAnAttemptedBackend(Outcome outcome) {
        Response beforeRouting = new Response(REQUEST, outcome, null, 2.5);
        Response afterRouting = new Response(REQUEST, outcome, "backend-2", 3.75);

        assertAll(
                () -> assertNull(beforeRouting.servedBy()),
                () -> assertEquals(0.0, beforeRouting.latency()),
                () -> assertEquals("backend-2", afterRouting.servedBy()),
                () -> assertEquals(1.25, afterRouting.latency()));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void unsuccessfulResponseRejectsBlankSuppliedBackend(String servedBy) {
        assertThrows(IllegalArgumentException.class,
                () -> new Response(REQUEST, Outcome.REJECTED_NO_BACKEND, servedBy, 3.0));
    }

    @Test
    void retryLatencyIncludesTimeSinceOriginalArrivalInSeconds() {
        Request original = new Request("retry-request", 1.25, 1, 2.0);
        Request thirdAttempt = original.nextAttempt().nextAttempt();
        Response result = new Response(thirdAttempt, Outcome.SUCCESS, "backend-3", 8.75);

        assertAll(
                () -> assertSame(thirdAttempt, result.request()),
                () -> assertEquals(3, result.request().attempt()),
                () -> assertEquals(7.5, result.latency()),
                () -> assertEquals(1.25, result.request().arrivalTime()));
    }

    @Test
    void acceptsLargestFiniteCompletionWithoutIntroducingInfiniteLatency() {
        Request request = new Request("last-time", Double.MAX_VALUE, 1, 1.0);
        Response response = new Response(request, Outcome.SUCCESS, "backend-1", Double.MAX_VALUE);

        assertEquals(0.0, response.latency());
    }
}
