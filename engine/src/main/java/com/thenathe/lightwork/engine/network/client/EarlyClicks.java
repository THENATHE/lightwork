package com.thenathe.lightwork.engine.network.client;

/**
 * Keeps clicks that are handled ahead of their tick from counting twice: what the tick would have done after the click
 * itself, such as going on with a block, is still done by the tick and only by it.
 */
public final class EarlyClicks {
    /** Ticks until a use repeats while the button is held, as the game sets them after a use. */
    public static final int DELAY_AFTER_USE = 4;

    private boolean isEarly;
    private boolean hasAttacked;

    public void start() {
        isEarly = true;
    }

    /** {@code delay} is what the clicks left of the delay between uses, after it was set to 0. Gives the one to go on with. */
    public int finish(int delayBefore, int delay) {
        isEarly = false;
        // the tick takes one off before it would have come to the click
        return delay == DELAY_AFTER_USE ? DELAY_AFTER_USE + 1 : delayBefore;
    }

    public boolean isEarly() {
        return isEarly;
    }

    /** An attack that is done at once, such as breaking a block in Creative, takes the place of going on in that tick. */
    public void noteAttack(boolean isDone) {
        hasAttacked |= isDone;
    }

    /** Asked once a tick: whether to go on with the block that is being broken. */
    public boolean goesOn(boolean isHeldDown) {
        boolean goesOn = isHeldDown && !hasAttacked;
        hasAttacked = false;
        return goesOn;
    }
}
