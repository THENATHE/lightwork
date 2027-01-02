package com.thenathe.panelwork.theme;

/** The two helpers every derived colour comes from. Colours are 0xAARRGGBB. */
public final class Colours {
    private Colours() {
    }

    /** Moves each channel a fraction of the way toward white (positive) or black (negative), keeping alpha. */
    public static int shade(int argb, float amount) {
        int target = amount > 0 ? 255 : 0;
        float k = Math.abs(amount);
        int red = Math.round(channel(argb, 16) + (target - channel(argb, 16)) * k);
        int green = Math.round(channel(argb, 8) + (target - channel(argb, 8)) * k);
        int blue = Math.round(channel(argb, 0) + (target - channel(argb, 0)) * k);
        return argb & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    public static int withAlpha(int argb, int alpha) {
        return alpha << 24 | argb & 0xFFFFFF;
    }

    /** Whether text on this colour should be dark: its perceived brightness is above the middle. */
    public static boolean isLight(int argb) {
        return 299 * channel(argb, 16) + 587 * channel(argb, 8) + 114 * channel(argb, 0) > 150_000;
    }

    private static int channel(int argb, int shift) {
        return argb >> shift & 0xFF;
    }
}
