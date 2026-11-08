package com.bil482.loadbalancer.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Ordered record of every command executed in a run, with its simulation time and result
 * (SRS UC-02 step 6). Tests and the demo read it to check what happened and when.
 *
 * <p><b>Design pattern: Command</b> (supporting class); see {@link Command} for the
 * pattern description. Because every operation is a command object, one log covers all
 * of them; this is where the Command metric (1 entry per executed command) is counted.
 */
public final class CommandLog {

    /** Result of an executed command. */
    public enum Result {
        /** The command was applied. */
        APPLIED,
        /** The command's arguments were invalid; nothing was changed (UC-02 2a). */
        REJECTED
    }

    /**
     * One log entry.
     *
     * @param time        simulation time at which the command ran
     * @param description readable text of the command
     * @param result      whether the command was applied or rejected
     * @param reason      why the command was rejected; {@code null} when it was applied
     */
    public record Entry(double time, String description, Result result, String reason) {

        /**
         * @throws IllegalArgumentException if {@code time} is negative or not finite,
         *                                  {@code description} is blank, or the reason does
         *                                  not match the result
         * @throws NullPointerException     if {@code description} or {@code result} is null
         */
        public Entry {
            if (!Double.isFinite(time) || time < 0) {
                throw new IllegalArgumentException("time must be finite and >= 0, was " + time);
            }
            Objects.requireNonNull(description, "description");
            if (description.isBlank()) {
                throw new IllegalArgumentException("description must not be blank");
            }
            Objects.requireNonNull(result, "result");
            if (result == Result.APPLIED && reason != null) {
                throw new IllegalArgumentException("an applied command has no reason");
            }
            if (result == Result.REJECTED && (reason == null || reason.isBlank())) {
                throw new IllegalArgumentException("a rejected command needs a reason");
            }
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    /**
     * Records a command that was applied.
     *
     * @param time        simulation time of the command
     * @param description readable text of the command
     */
    public void applied(double time, String description) {
        entries.add(new Entry(time, description, Result.APPLIED, null));
    }

    /**
     * Records a command that was rejected because its arguments were invalid.
     *
     * @param time        simulation time of the command
     * @param description readable text of the command
     * @param reason      why it was rejected, for example the list of valid strategy names
     */
    public void rejected(double time, String description, String reason) {
        entries.add(new Entry(time, description, Result.REJECTED, reason));
    }

    /**
     * @return all entries in the order the commands ran; the list cannot be modified
     */
    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }
}
