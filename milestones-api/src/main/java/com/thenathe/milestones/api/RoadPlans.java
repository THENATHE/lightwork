package com.thenathe.milestones.api;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Milestones' own class of this name, as far as far terrain asks it (Milestones 0.4.2): what world generation has
 * planned, whether the land exists yet or not. The real class answers; this one only gives the compiler its shape.
 */
public final class RoadPlans {
    /** A planned road as it will be built: its middle line, a station about every block. */
    public record Line(String key, String from, String to, int width, int[] xs, int[] zs, int[] feet, byte[] kinds, String pavingAtStart, String pavingAtEnd) {
        public static final int UNITS = 8;
        public static final byte GROUND = 0;
        public static final byte BRIDGE = 1;
        public static final byte TUNNEL = 2;
    }

    /** The streets a village lays between its own buildings, as boxes over exactly their columns. */
    public record Streets(String structure, List<BoundingBox> columns, String paving) {
    }

    /** What is planned in an area. */
    public record Area(List<Line> roads, List<Streets> streets) {
    }

    private RoadPlans() {
    }

    /** Every planned road that comes into an area, and the streets of the villages in it. Never waits; any thread. */
    public static CompletableFuture<Area> within(ServerLevel level, BoundingBox area) {
        throw new UnsupportedOperationException("Milestones answers this");
    }
}
