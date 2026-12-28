package com.thenathe.vibrancyvulkanized.ambient;

/**
 * How much of its bounced and smooth light a section shows after it got any for the first time. It starts and ends slowly, as
 * sections come one after the other and each one that was there at once would be seen as a cube of 16 blocks.
 */
public final class SectionFade {
    static final float SECONDS = 2.0F;

    /** Of the time, from 0 to 1. */
    private float progress;

    public void restart() {
        progress = 0.0F;
    }

    /** Returns whether {@link #strength} is another one now. */
    public boolean advance(float seconds) {
        if (isDone()) {
            return false;
        }

        progress = Math.min(progress + seconds / SECONDS, 1.0F);
        return true;
    }

    public boolean isDone() {
        return progress >= 1.0F;
    }

    public float strength() {
        return progress * progress * (3.0F - 2.0F * progress);
    }
}
