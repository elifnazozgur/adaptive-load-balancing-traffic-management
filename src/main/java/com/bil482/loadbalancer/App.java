package com.bil482.loadbalancer;

import com.bil482.loadbalancer.core.Outcome;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * No-argument PA2 demonstration entry point (C1); see {@link Uc02Demo} for run wiring.
 */
public final class App {

    private App() { }

    public static void main(String[] args) {
        Uc02Demo.Result run = Uc02Demo.run();
        long succeeded = run.responses().stream().filter(r -> r.outcome() == Outcome.SUCCESS).count();
        long afterSwitch = run.dispatches().stream()
                .filter(d -> d.request().arrivalTime() > Uc02Demo.SWITCH_TIME).count();
        long newStrategy = run.dispatches().stream()
                .filter(d -> d.request().arrivalTime() > Uc02Demo.SWITCH_TIME && d.strategy().equals("ADAPTIVE"))
                .count();
        Map<String, Long> completions = new TreeMap<>();
        run.responses().stream().filter(r -> r.outcome() == Outcome.SUCCESS)
                .forEach(r -> completions.merge(r.servedBy(), 1L, Long::sum));

        System.out.println("UC-02 runtime strategy switch demo");
        System.out.printf(Locale.ROOT, "Seed: %d | requests: %d | switch: %.3f s%n",
                Uc02Demo.SEED, Uc02Demo.TOTAL_REQUESTS, Uc02Demo.SWITCH_TIME);
        run.commands().forEach(entry -> System.out.printf(Locale.ROOT, "%.3f s: %s [%s]%n",
                entry.time(), entry.description(), entry.result()));
        System.out.printf(Locale.ROOT, "Completed: %d | succeeded: %d | failed: %d%n",
                run.responses().size(), succeeded, run.responses().size() - succeeded);
        System.out.printf(Locale.ROOT, "After switch: %d requests, %d routed by ADAPTIVE%n", afterSwitch, newStrategy);
        System.out.println("Successful completions by backend: " + completions);
        System.out.printf(Locale.ROOT, "Last completion: %.3f s | final strategy: %s%n",
                run.finishedAt(), run.finalStrategy());
    }
}
