package com.thenathe.litelights.render.feature.clouds;

import com.thenathe.layeredclouds.CloudCover;
import com.thenathe.litelights.render.feature.climate.LocalClimate;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/**
 * How cloudy each stretch of land is for its climate: fewer of the Layered clouds over land where rain never falls, more over
 * jungles and swamps, everything else as it was.
 *
 * <p>The land is read in squares of {@link #SQUARE} blocks from the chunks that are loaded, one square a tick, and remembered
 * after they unload. Clouds reach much further than chunks do, so a square never seen takes after the nearest ones that were,
 * less and less with the distance: a desert's open sky goes on a while past the last loaded chunk and closes slowly. Squares
 * are averaged with their neighbours, so a border between two climates is a change over several hundred blocks.
 *
 * <p>The idea, clouds by the climate below them, is from SuperFancyClouds: Refabricated by Rivmun (CREDITS.md).
 */
final class ClimateCover {
    static final int SQUARE = 256;
    /** Points read along each side of a square. */
    private static final int POINTS = 4;
    /** Squares from the middle of a map to its edge. */
    private static final int MAP_REACH = 24;
    static final int ACROSS = 2 * MAP_REACH + 1;
    /** The clouds' drift over the land counts in steps of this many blocks, so most builds find the map where it was. */
    private static final double DRIFT_STEP = 64.0;
    /** How many squares past the last one seen the sky takes to be ordinary again. */
    private static final double UNSEEN_EASE = 6.0;
    private static final int MOST_KEPT = 4_096;
    /** At the full setting: the share of their clouds dry land loses and wet land gains. */
    static final float DRY_LOSES = 0.8f;
    static final float WET_GAINS = 0.4f;

    /** A square's climate, −1 dry to 1 wet, and how many of its points that was read from. */
    private record Seen(int x, int z, float climate, int points) {
    }

    private final Long2ObjectOpenHashMap<Seen> seen = new Long2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private @Nullable ClientLevel level;
    private int climateChanges;
    private int turn;
    private @Nullable Land land;

    /**
     * Another level is other land: what was read of the last one goes, as does the level itself. Before a tick of the new one
     * and before a build for it, as either can come first.
     */
    void follow(@Nullable ClientLevel now) {
        if (now != level || climateChanges != LocalClimate.changes()) {
            level = now;
            climateChanges = LocalClimate.changes();
            forget();
        }
    }

    /** Reads one square near the camera. Client thread, once a tick. */
    void tick(ClientLevel now, double cameraX, double cameraZ, int chunksLoaded) {
        follow(now);
        int reach = chunksLoaded * 16 / SQUARE + 1;
        int side = 2 * reach + 1;
        turn = (turn + 1) % (side * side);
        read(now, squareOf(cameraX) + turn % side - reach, squareOf(cameraZ) + turn / side - reach);
    }

    private void forget() {
        seen.clear();
        land = null;
    }

    private void read(ClientLevel now, int squareX, int squareZ) {
        float sum = 0.0f;
        int points = 0;
        int apart = SQUARE / POINTS;
        for (int point = 0; point < POINTS * POINTS; point++) {
            int x = squareX * SQUARE + point % POINTS * apart + apart / 2;
            int z = squareZ * SQUARE + point / POINTS * apart + apart / 2;
            // Not the level's own hasChunk: on the client that is true everywhere, and land that isn't loaded is plains.
            if (now.getChunkSource().hasChunk(x >> 4, z >> 4)) {
                cursor.set(x, now.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                sum += climateOf(now, now.getBiome(cursor));
                points++;
            }
        }
        long key = ChunkPos.pack(squareX, squareZ);
        Seen before = seen.get(key);
        // A square half out of the loaded chunks says less than one already read whole.
        if (points == 0 || before != null && before.points > points) {
            return;
        }
        float climate = sum / points;
        if (before == null || before.climate != climate) {
            if (seen.size() >= MOST_KEPT) {
                forget();
            }
            land = null;
        }
        seen.put(key, new Seen(squareX, squareZ, climate, points));
    }

    private float climateOf(ClientLevel now, Holder<Biome> biome) {
        if (LocalClimate.fallAt(now, biome, cursor) == Biome.Precipitation.NONE) {
            return -1.0f;
        }
        boolean wet = biome.is(BiomeTags.IS_JUNGLE) || biome.is(ConventionalBiomeTags.IS_JUNGLE) || biome.is(ConventionalBiomeTags.IS_SWAMP);
        return wet ? 1.0f : 0.0f;
    }

    /** What is known of the land round the camera, for a build on another thread. */
    Land around(double cameraX, double cameraZ) {
        int middleX = squareOf(cameraX);
        int middleZ = squareOf(cameraZ);
        if (land == null || land.middleX != middleX || land.middleZ != middleZ) {
            land = new Land(middleX, middleZ, seen);
        }
        return land;
    }

    private static int squareOf(double block) {
        return Math.floorDiv((int) Math.floor(block), SQUARE);
    }

    /** The climate of the squares round one of them, as they were known at one moment. */
    static final class Land {
        private final int middleX;
        private final int middleZ;
        private final Seen[] near;
        private float @Nullable [] climates;

        private Land(int middleX, int middleZ, Long2ObjectMap<Seen> seen) {
            this.middleX = middleX;
            this.middleZ = middleZ;
            near = seen.values().stream()
                .filter(square -> Math.abs(square.x - middleX) <= MAP_REACH && Math.abs(square.z - middleZ) <= MAP_REACH)
                .toArray(Seen[]::new);
        }

        /**
         * The share of its clouds each place keeps.
         *
         * @param sky      the whole sky's share, on top of the climate's
         * @param strength how much the climate counts, 0 to 1
         * @param driftX   how far the clouds have drifted over the land, in blocks
         */
        CloudCover cover(float sky, float strength, double driftX, double driftZ) {
            if (strength <= 0.0f || near.length == 0) {
                return CloudCover.everywhere(sky);
            }
            float[] amounts = climates().clone();
            for (int index = 0; index < amounts.length; index++) {
                amounts[index] = share(amounts[index], strength);
            }
            return CloudCover.of(sky, corner(middleX, driftX), corner(middleZ, driftZ), SQUARE, ACROSS, amounts);
        }

        private static double corner(int middle, double drift) {
            return (middle - MAP_REACH + 0.5) * SQUARE - Math.floor(drift / DRIFT_STEP) * DRIFT_STEP;
        }

        /** Worked out once for each {@code Land}: the builds that ask for it run one after another. */
        private synchronized float[] climates() {
            if (climates == null) {
                climates = blend(near, middleX - MAP_REACH, middleZ - MAP_REACH);
            }
            return climates;
        }
    }

    /** The share of its clouds a climate keeps. */
    static float share(float climate, float strength) {
        return 1.0f + climate * strength * (climate < 0.0f ? DRY_LOSES : WET_GAINS);
    }

    /** Every square of a map as an average of the ones seen, the near ones counting by far the most. */
    private static float[] blend(Seen[] near, int firstX, int firstZ) {
        float[] climates = new float[ACROSS * ACROSS];
        if (Arrays.stream(near).allMatch(square -> square.climate == 0.0f)) {
            return climates;
        }
        for (int index = 0; index < climates.length; index++) {
            int x = firstX + index % ACROSS;
            int z = firstZ + index / ACROSS;
            double sum = 0.0;
            double weights = 0.0;
            double nearest = Double.MAX_VALUE;
            for (Seen square : near) {
                double away = (double) (square.x - x) * (square.x - x) + (double) (square.z - z) * (square.z - z);
                double weight = 1.0 / ((away + 0.35) * (away + 0.35));
                sum += square.climate * weight;
                weights += weight;
                nearest = Math.min(nearest, away);
            }
            double unseen = Math.clamp((Math.sqrt(nearest) - 1.0) / UNSEEN_EASE, 0.0, 1.0);
            climates[index] = (float) (sum / weights * (1.0 - unseen * unseen * (3.0 - 2.0 * unseen)));
        }
        return climates;
    }

    /** As if a square had been read, for tests. */
    void see(int squareX, int squareZ, float climate) {
        seen.put(ChunkPos.pack(squareX, squareZ), new Seen(squareX, squareZ, climate, POINTS * POINTS));
        land = null;
    }
}
