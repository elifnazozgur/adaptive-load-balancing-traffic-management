package com.bil482.loadbalancer.resilience;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OpenAndHalfOpenStateTest {
    private static final CircuitBreakerConfig CONFIG = CircuitBreakerConfig.DEFAULT;

    @Test
    void openRejectsAndIgnoresOutcomesDuringCoolDown() {
        OpenState open = new OpenState(CONFIG, 10.0);

        assertEquals(CircuitStatus.OPEN, open.status());
        assertFalse(open.allowsRequest(10.0));
        assertSame(open, open.onSuccess(10.5));
        assertSame(open, open.onFailure(10.5));
        assertSame(open, open.refresh(11.999));
    }

    @Test
    void openBecomesHalfOpenExactlyWhenTheCoolDownEnds() {
        OpenState open = new OpenState(CONFIG, 10.0);

        CircuitState next = open.refresh(12.0);

        assertInstanceOf(HalfOpenState.class, next);
        assertEquals(CircuitStatus.HALF_OPEN, next.status());
    }

    @Test
    void halfOpenAllowsOnlyOneTrialRequest() {
        HalfOpenState halfOpen = new HalfOpenState(CONFIG);

        assertTrue(halfOpen.allowsRequest(12.0));
        assertFalse(halfOpen.allowsRequest(12.1));
        assertFalse(halfOpen.allowsRequest(12.2));
    }

    @Test
    void trialSuccessClosesTheCircuitWithAFreshCount() {
        HalfOpenState halfOpen = new HalfOpenState(CONFIG);
        halfOpen.allowsRequest(12.0);

        ClosedState closed = assertInstanceOf(ClosedState.class, halfOpen.onSuccess(12.5));

        assertEquals(0, closed.consecutiveFailures());
    }

    @Test
    void trialFailureReopensTheCircuitWithANewCoolDown() {
        HalfOpenState halfOpen = new HalfOpenState(CONFIG);
        halfOpen.allowsRequest(12.0);

        OpenState open = assertInstanceOf(OpenState.class, halfOpen.onFailure(12.5));

        assertEquals(12.5, open.openedAt());
        assertSame(open, open.refresh(14.4));
        assertInstanceOf(HalfOpenState.class, open.refresh(14.5));
    }

    @Test
    void neutralTrialOutcomeIssuesANewTrialPermit() {
        HalfOpenState halfOpen = new HalfOpenState(CONFIG);
        halfOpen.allowsRequest(12.0);

        CircuitState next = halfOpen.onNeutral(12.0);

        assertNotSame(halfOpen, next);
        assertEquals(CircuitStatus.HALF_OPEN, next.status());
        assertTrue(next.allowsRequest(12.0));
    }
}
