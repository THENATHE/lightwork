package com.thenathe.lightwork.engine.terrain;

import com.thenathe.lightwork.engine.core.Switch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;

/**
 * How far the render distance goes. The world in the same game follows it up to {@value #MOST} chunks. That is thousands of
 * chunks, kept by the game and once more by its server, so it takes more memory than the game is given by default.
 */
public final class LongDistance {
    /** The game's own largest, for a game with 1 GB or more. */
    public static final int USUAL = 32;
    private static final int FAR = 48;
    /** Also what the levels of the server's tickets are made for. */
    public static final int MOST = 64;
    /** Of the 4 GB and 6 GB that a player would set, Java itself keeps a little. */
    private static final long BYTES_FOR_FAR = 3_500_000_000L;
    private static final long BYTES_FOR_MOST = 5_500_000_000L;

    private LongDistance() {
    }

    /** What the slider goes to with this much memory for the game, if that is more than the game says. */
    static int largest(int usual, long memory) {
        return Math.max(usual, memory >= BYTES_FOR_MOST ? MOST : memory >= BYTES_FOR_FAR ? FAR : usual);
    }

    public static int largest(int usual) {
        return largest(usual, Runtime.getRuntime().maxMemory());
    }

    /** Says in the settings what the memory is too small for. */
    public static void explain() {
        int largest = largest(USUAL);
        if (largest == USUAL) {
            TerrainRows.LONG_DISTANCE.setUnavailable("needs 4 GB of memory for the game");
        } else if (largest < MOST) {
            TerrainRows.LONG_DISTANCE.setLimitation("up to " + largest + ", and 64 with 6 GB of memory for the game");
        }
    }

    /** The game doesn't read a distance that is above its slider's end and would start with its default the next time. */
    public static void beforeStop(Minecraft client) {
        OptionInstance<Integer> distance = client.options.renderDistance();
        if (TerrainRows.LONG_DISTANCE.isActive() && TerrainRows.LONG_DISTANCE.setting().get() == Switch.OFF && distance.get() > USUAL) {
            distance.set(USUAL);
            client.options.save();
        }
    }
}
