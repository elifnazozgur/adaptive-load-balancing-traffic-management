package com.bil482.loadbalancer.balancer;

/**
 * Retry limit and per-attempt timeout of the load balancer (SRS UC-01 6a/6b, §5.5.1;
 * Architecture C2).
 *
 * <p>Design decisions (team decision, 17 Nov 2026):
 * <ul>
 *   <li>The timeout is measured for every attempt from the moment it is forwarded, so a
 *       timed-out attempt can still be retried (UC-01 6a). Latency is still measured from
 *       the original arrival time, so it includes every attempt.</li>
 *   <li>A retry is sent at once, with no back-off; §5.5.1 defines no delay.</li>
 * </ul>
 *
 * @param maxRetries     additional attempts after the first one; 0 switches retry off
 *                       (SRS §5.5.3 breaker and retry grid)
 * @param attemptTimeout simulation seconds an attempt may take; positive infinity means
 *                       no timeout
 */
public record RetryPolicy(int maxRetries, double attemptTimeout) {

    /** SRS §5.5.1: 2 additional attempts, 2 s request timeout. */
    public static final RetryPolicy DEFAULT = new RetryPolicy(2, 2.0);

    /** One attempt and no timeout: the PA2 behaviour, used by unit tests. */
    public static final RetryPolicy NONE = new RetryPolicy(0, Double.POSITIVE_INFINITY);

    /**
     * @throws IllegalArgumentException if {@code maxRetries} is negative or the timeout is
     *                                  not positive (NaN included)
     */
    public RetryPolicy {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must be >= 0, was " + maxRetries);
        }
        if (!(attemptTimeout > 0)) {
            throw new IllegalArgumentException("attemptTimeout must be > 0, was " + attemptTimeout);
        }
    }

    /** Returns the same timeout with retry switched off (SRS §5.5.3). */
    public RetryPolicy withoutRetries() {
        return new RetryPolicy(0, attemptTimeout);
    }

    /** Total attempts per request: the first one plus the retries. */
    public int maxAttempts() {
        return maxRetries + 1;
    }
}
