package com.thenathe.headroom.core;

/** What a row shows beside its switch. A settings screen makes the texts, {@link #describe} is for the log. */
public sealed interface RowStatus {
    String describe();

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
