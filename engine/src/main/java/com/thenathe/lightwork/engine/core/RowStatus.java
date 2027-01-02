package com.thenathe.lightwork.engine.core;

import java.util.List;
import java.util.stream.Collectors;

/** What a row shows beside its switch. A settings screen makes the texts, {@link #describe} is for the log. */
public sealed interface RowStatus {
    String describe();

    /** What one row shows for several optimizations that go by its switch. The first is the row's own. */
    static RowStatus together(List<RowStatus> all) {
        RowStatus own = all.getFirst();
        if (all.size() == 1 || own instanceof Off || own instanceof AwaitingNumber || all.stream().distinct().count() == 1) {
            return own;
        }
        for (RowStatus status : all) {
            if (status instanceof WaitingForRestart) {
                return status;
            }
        }
        List<RowStatus> notRunning = all.stream().filter(status -> !(status instanceof On || status instanceof Partly)).distinct().toList();
        if (notRunning.isEmpty()) {
            return all.stream().filter(Partly.class::isInstance).findFirst().orElse(own);
        }
        if (all.stream().noneMatch(status -> status instanceof On || status instanceof Partly)) {
            return own;
        }
        return new Partly(notRunning.stream().map(status -> "some of it is " + status.describe()).collect(Collectors.joining("; ")));
    }

    record On() implements RowStatus {
        @Override
        public String describe() {
            return "on";
        }
    }

    /** On, but some of it is done the usual way. */
    record Partly(String reason) implements RowStatus {
        @Override
        public String describe() {
            return "on, " + reason;
        }
    }

    record Off() implements RowStatus {
        @Override
        public String describe() {
            return "off";
        }
    }

    /** Built and tested, but off until a measurement shows a gain. The player can still turn it on. */
    record AwaitingNumber() implements RowStatus {
        @Override
        public String describe() {
            return "off, as no gain has been measured";
        }
    }

    record HandledBy(String modName) implements RowStatus {
        @Override
        public String describe() {
            return "handled by " + modName;
        }
    }

    /** What the switch says now only counts from the next start. */
    record WaitingForRestart(boolean willBeOn) implements RowStatus {
        @Override
        public String describe() {
            return (willBeOn ? "on" : "off") + " after a restart";
        }
    }

    /** It can't run here, such as on a graphics card that lacks something. */
    record Unavailable(String reason) implements RowStatus {
        @Override
        public String describe() {
            return "unavailable, " + reason;
        }
    }

    /** It went wrong, and stays off until the game is started again. */
    record Failed(String reason) implements RowStatus {
        @Override
        public String describe() {
            return "failed, " + reason;
        }
    }
}
