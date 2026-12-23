package com.thenathe.almanac.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.level.Level;

/** The two events that Lightwork listens to. */
public final class AlmanacEvents {
    public static final Event<SeasonChanged> SEASON_CHANGED = EventFactory.createArrayBacked(SeasonChanged.class,
            listeners -> (level, change) -> {
                for (SeasonChanged listener : listeners) {
                    listener.onSeasonChanged(level, change);
                }
            });
    public static final Event<FarClimateChanged> FAR_CLIMATE_CHANGED = EventFactory.createArrayBacked(FarClimateChanged.class,
            listeners -> (level, change) -> {
                for (FarClimateChanged listener : listeners) {
                    listener.onFarClimateChanged(level, change);
                }
            });

    private AlmanacEvents() {
    }

    @FunctionalInterface
    public interface SeasonChanged {
        void onSeasonChanged(Level level, Change change);
    }

    public record Change(boolean subSeason, boolean rainReach, boolean snowDepth) {
    }

    @FunctionalInterface
    public interface FarClimateChanged {
        void onFarClimateChanged(Level level, FarChange change);
    }

    /** The area is in blocks, both ends included. */
    public record FarChange(int minX, int minZ, int maxX, int maxZ, boolean snowLines, boolean colours, boolean climate) {
        public boolean isEverywhere() {
            return minX == Integer.MIN_VALUE && minZ == Integer.MIN_VALUE && maxX == Integer.MAX_VALUE && maxZ == Integer.MAX_VALUE;
        }
    }
}
