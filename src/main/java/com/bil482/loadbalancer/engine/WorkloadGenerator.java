package com.bil482.loadbalancer.engine;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import java.util.Objects;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/**
 * Seeded Poisson workload submitted through the shared request boundary
 * (SDD §6.2 C6, SRS PF-6, SAO Appendix A).
 *
 * <p>Each run owns a fresh generator and independent seeded streams for arrivals,
 * request costs and routing. Only the first two are used here; changing the cost
 * model cannot consume arrival or routing random numbers. One future arrival is
 * queued at a time, rather than storing the whole workload.</p>
 */
public final class WorkloadGenerator {
    private final SimulationScheduler scheduler;
    private final RequestHandler handler;
    private final RateProfile profile;
    private final RandomGenerator arrivalStream;
    private final RandomGenerator costStream;
    private final ToDoubleFunction<RandomGenerator> costModel;
    private final ResponseCallback callback;
    private boolean started;

    /**
     * @param scheduler virtual-time scheduling port for this run
     * @param handler request entry point, normally the load balancer
     * @param profile positive arrival rates on the absolute simulation timeline
     * @param arrivalStream independent seeded stream used only for inter-arrival samples
     * @param costStream independent seeded stream passed only to the cost model
     * @param costModel produces a finite positive request cost, for example {@code rng -> 1.0}
     * @param callback receives each final response, including rejection outcomes
     */
    public WorkloadGenerator(SimulationScheduler scheduler, RequestHandler handler, RateProfile profile,
                             RandomGenerator arrivalStream, RandomGenerator costStream,
                             ToDoubleFunction<RandomGenerator> costModel, ResponseCallback callback) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.handler = Objects.requireNonNull(handler, "handler");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.arrivalStream = Objects.requireNonNull(arrivalStream, "arrivalStream");
        this.costStream = Objects.requireNonNull(costStream, "costStream");
        this.costModel = Objects.requireNonNull(costModel, "costModel");
        this.callback = Objects.requireNonNull(callback, "callback");
        if (arrivalStream == costStream) {
            throw new IllegalArgumentException("arrival and cost streams must be separate instances");
        }
    }

    /**
     * Starts once, scheduling arrivals from the current simulation time. Running
     * the scheduler dispatches exactly this many requests; this method does not run it.
     * Requests have run-local ids {@code request-1}, {@code request-2}, ... and attempt 1.
     *
     * @param totalRequests between zero and 1,000,000 (SRS §5.5.1)
     * @throws IllegalStateException if this generator has already been started
     * @throws IllegalArgumentException if the count is out of range or arrival time overflows
     */
    public void start(long totalRequests) {
        if (totalRequests < 0 || totalRequests > 1_000_000) {
            throw new IllegalArgumentException("totalRequests must be between 0 and 1000000, was "
                    + totalRequests);
        }
        if (started) {
            throw new IllegalStateException("a workload generator can only be started once per run");
        }
        if (totalRequests > 0) {
            scheduleNext(1, totalRequests);
        }
        started = true;
    }

    private void scheduleNext(long sequence, long totalRequests) {
        double sample = -StrictMath.log1p(-arrivalStream.nextDouble());
        double time = profile.nextArrival(scheduler.now(), sample);
        scheduler.schedule(time, () -> dispatch(sequence, totalRequests));
    }

    private void dispatch(long sequence, long totalRequests) {
        Request request = new Request("request-" + sequence, scheduler.now(), 1,
                costModel.applyAsDouble(costStream));
        // Queue the next arrival before calling client code, so a throwing handler
        // or completion callback does not discard the rest of the arrival stream.
        if (sequence < totalRequests) {
            scheduleNext(sequence + 1, totalRequests);
        }
        handler.handle(request, callback);
    }
}
