package com.thenathe.litelights.render.hdr;

/**
 * How bright things are on an HDR screen, in nits (cd/m²), and the signal that says so: the
 * arithmetic of {@code post/hdr_encode.fsh}, kept here so it can be tested. Change both together.
 *
 * @param paperWhite how bright the picture's white is: menus, the HUD and everything HDR leaves alone
 * @param peak       the brightest highlight, never under {@code paperWhite}
 */
public record HdrLevels(float paperWhite, float peak) {
    /** Where HDR10's signal has a desktop's white, so a compositor shows white at its own SDR brightness. */
    public static final float REFERENCE_WHITE = 203.0f;
    /** The peak where neither the player nor the screen says one. */
    static final float USUAL_PEAK = 1000.0f;
    /** What the curve calls 1. */
    static final float PQ_LIMIT = 10_000.0f;
    /** Highlights keep their brightness over this much of the way from white to the peak, then level off. */
    static final float KNEE = 0.25f;
    /** Past this a glowing block no longer reads as a block's colour, however bright the screen is. */
    private static final float MOST_GLOW = 8.0f;

    private static final double PQ_M1 = 2610.0 / 16384.0;
    private static final double PQ_M2 = 2523.0 / 4096.0 * 128.0;
    private static final double PQ_C1 = 3424.0 / 4096.0;
    private static final double PQ_C2 = 2413.0 / 4096.0 * 32.0;
    private static final double PQ_C3 = 2392.0 / 4096.0 * 32.0;

    public HdrLevels {
        peak = Math.min(Math.max(peak, paperWhite), PQ_LIMIT);
    }

    /**
     * The levels in use. {@code chosenWhite} and {@code chosenPeak} are the settings' nits, 0 for Automatic, which
     * follows the screen.
     */
    static HdrLevels of(int chosenWhite, int chosenPeak, DisplayLight display) {
        float white = chosenWhite > 0 ? chosenWhite : display.whiteNits();
        if (chosenPeak > 0) {
            return new HdrLevels(white, chosenPeak);
        }
        // The headroom is measured from the screen's own white, so a brighter white setting doesn't raise the peak.
        return new HdrLevels(white, display.headroom() > 1.0f ? display.whiteNits() * display.headroom() : USUAL_PEAK);
    }

    /** How many times brighter than white the brightest highlight is. */
    public float headroom() {
        return peak / paperWhite;
    }

    /**
     * What a glowing texel's encoded colour is multiplied by: {@code strength} 0 leaves it as it is, 1 takes white
     * up to the peak.
     */
    public float glowScale(float strength) {
        return (float) Math.pow(Math.min(headroom(), MOST_GLOW), strength / 2.2);
    }

    /** The brightness shown for a pixel whose brightest channel is this many nits. */
    float rollOff(float nits) {
        float knee = paperWhite + (peak - paperWhite) * KNEE;
        if (nits <= knee) {
            return nits;
        }
        float room = Math.max(peak - knee, 1.0e-3f);
        float over = (nits - knee) / room;
        return knee + room * over / (1.0f + over);
    }

    /** The ST 2084 (PQ) signal, 0 to 1, for a brightness. */
    static double pq(double nits) {
        double part = Math.pow(Math.max(nits, 0.0) / PQ_LIMIT, PQ_M1);
        return Math.pow((PQ_C1 + PQ_C2 * part) / (1.0 + PQ_C3 * part), PQ_M2);
    }

    /** The brightness of a signal: what a screen does with {@link #pq}. */
    public static double nitsOf(double signal) {
        double part = Math.pow(Math.max(signal, 0.0), 1.0 / PQ_M2);
        return PQ_LIMIT * Math.pow(Math.max(part - PQ_C1, 0.0) / (PQ_C2 - PQ_C3 * part), 1.0 / PQ_M1);
    }
}
