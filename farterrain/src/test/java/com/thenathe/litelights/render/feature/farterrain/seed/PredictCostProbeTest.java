package com.thenathe.litelights.render.feature.farterrain.seed;

import com.sun.management.ThreadMXBean;
import com.thenathe.litelights.render.feature.farterrain.land.TileKey;
import com.thenathe.litelights.render.feature.farterrain.land.TilePool;
import com.thenathe.litelights.render.feature.farterrain.land.TileVoxels;
import com.thenathe.litelights.render.feature.farterrain.seed.TerrainSamplerTest.TableIds;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Where predicting a tile spends its time, by level and kind of land, when asked for
 * ({@code -Plitelights.farterrain.probe=true}): processor time and garbage on one thread, and the
 * share of each part of the work from Java's own sampling profiler.
 */
class PredictCostProbeTest {
    static final int MIN_Y = -64;
    static final int HEIGHT = 384;
    static final long[] SEEDS = {20270101L, 1L, 424242L};
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final Method GIVE_BACK = giveBackMethod();

    @BeforeEach
    void onlyWhenAsked() {
        Assumptions.assumeTrue(Boolean.getBoolean("litelights.farterrain.probe"));
    }

    /** Kinds of land to measure on: open, steep, deep under water, and full of caves and overhangs. */
    static Map<String, ResourceKey<Biome>> kindsOfLand() {
        Map<String, ResourceKey<Biome>> kinds = new LinkedHashMap<>();
        kinds.put("plains", Biomes.PLAINS);
        kinds.put("mountains", Biomes.JAGGED_PEAKS);
        kinds.put("ocean", Biomes.DEEP_OCEAN);
        kinds.put("caves", Biomes.DRIPSTONE_CAVES);
        return kinds;
    }

    static PredictionInputs inputs(long seed) {
        PredictionInputs inputs = VanillaGenerationData.get().inputsFor("minecraft:overworld", seed).orElseThrow();
        VanillaGenerationData.readyBlocks();
        return inputs;
    }

    static long tileAt(int[] at, int level, int beside) {
        return TileKey.of(level, Math.floorDiv(at[0], TileKey.span(level)) + beside, Math.floorDiv(at[1], TileKey.span(level)));
    }

    /** Hands a tile's memory back as the workers do, so the garbage read is the prediction's own. */
    static void giveBack(TileVoxels tile) {
        try {
            GIVE_BACK.invoke(null, tile);
        } catch (ReflectiveOperationException unexpected) {
            throw new AssertionError(unexpected);
        }
    }

    private static Method giveBackMethod() {
        try {
            Method method = TilePool.class.getDeclaredMethod("giveBack", TileVoxels.class);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException unexpected) {
            throw new AssertionError(unexpected);
        }
    }

    static void give(TileVoxels[] tiles) {
        for (TileVoxels tile : tiles) {
            giveBack(tile);
        }
    }

    @Test
    void whereTheTimeGoes() throws IOException {
        int levels = TileKey.MAX_LEVEL + 2;
        double[][] millis = new double[levels][4];
        double[][] kilobytes = new double[levels][4];
        TreeMap<Integer, Map<String, Integer>> parts = new TreeMap<>();
        for (long seed : SEEDS) {
            PredictionInputs inputs = inputs(seed);
            TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, new TableIds(), new Canopies(seed));
            List<int[]> places = new ArrayList<>();
            for (ResourceKey<Biome> biome : kindsOfLand().values()) {
                places.add(HiddenWorkTest.findBiome(inputs, biome));
            }
            for (int round = 0; round < 3; round++) {
                for (int level = 0; level < levels; level++) {
                    for (int[] at : places) {
                        predict(sampler, at, level, round);
                    }
                }
            }
            for (int level = 0; level < levels; level++) {
                Path file = Files.createTempFile("predict", ".jfr");
                try (Recording recording = new Recording()) {
                    recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
                    recording.setDestination(file);
                    recording.start();
                    for (int place = 0; place < places.size(); place++) {
                        long cpu = THREADS.getCurrentThreadCpuTime();
                        long bytes = THREADS.getCurrentThreadAllocatedBytes();
                        int tiles = 6;
                        for (int i = 0; i < tiles; i++) {
                            predict(sampler, places.get(place), level, i - 3);
                        }
                        millis[level][place] += (THREADS.getCurrentThreadCpuTime() - cpu) / 1.0e6 / tiles / SEEDS.length;
                        kilobytes[level][place] += (THREADS.getCurrentThreadAllocatedBytes() - bytes) / 1024.0 / tiles / SEEDS.length;
                    }
                    recording.stop();
                }
                countParts(file, parts.computeIfAbsent(level, unused -> new TreeMap<>()));
                Files.delete(file);
            }
        }
        System.out.println("level  " + kindsOfLand().keySet() + " ms a tile, then KB a tile");
        for (int level = 0; level < levels; level++) {
            System.out.println(String.format(Locale.ROOT, "%-5s %7.1f %7.1f %7.1f %7.1f   %7.0f %7.0f %7.0f %7.0f", name(level),
                millis[level][0], millis[level][1], millis[level][2], millis[level][3],
                kilobytes[level][0], kilobytes[level][1], kilobytes[level][2], kilobytes[level][3]));
        }
        parts.forEach((level, counts) -> {
            int all = counts.values().stream().mapToInt(Integer::intValue).sum();
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "%-5s %5d samples:", name(level), all));
            counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                .forEach(part -> line.append(String.format(Locale.ROOT, "  %s %.1f%%", part.getKey(), 100.0 * part.getValue() / all)));
            System.out.println(line);
        });
    }

    /** The methods one level's time is in ({@code -Plitelights.farterrain.probeLevel}, 3 by default), by the innermost frame and by the innermost of this package's. */
    @Test
    void hottestMethods() throws IOException {
        int level = Integer.getInteger("litelights.farterrain.probeLevel", 3);
        PredictionInputs inputs = inputs(SEEDS[0]);
        TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, new TableIds(), new Canopies(SEEDS[0]));
        int[] at = HiddenWorkTest.findBiome(inputs, Biomes.PLAINS);
        for (int i = 0; i < 60; i++) {
            predict(sampler, at, level, i % 6);
        }
        Path file = Files.createTempFile("predict", ".jfr");
        try (Recording recording = new Recording()) {
            recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(2));
            recording.setDestination(file);
            recording.start();
            for (int i = 0; i < 80; i++) {
                predict(sampler, at, level, i % 6);
            }
            recording.stop();
        }
        Map<String, Integer> inner = new TreeMap<>();
        Map<String, Integer> ours = new TreeMap<>();
        int all = 0;
        for (RecordedEvent event : RecordingFile.readAllEvents(file)) {
            if (!event.getEventType().getName().equals("jdk.ExecutionSample") || event.getStackTrace() == null) {
                continue;
            }
            List<RecordedFrame> frames = event.getStackTrace().getFrames();
            if (frames.stream().noneMatch(frame -> frame.getMethod().getType().getName().endsWith("TerrainSampler"))) {
                continue;
            }
            all++;
            inner.merge(nameOf(frames.getFirst()), 1, Integer::sum);
            frames.stream().filter(frame -> frame.getMethod().getType().getName().contains("litelights")).findFirst()
                .ifPresent(frame -> ours.merge(nameOf(frame) + ":" + frame.getLineNumber(), 1, Integer::sum));
        }
        Files.delete(file);
        int total = all;
        for (Map<String, Integer> counts : List.of(inner, ours)) {
            StringBuilder text = new StringBuilder("L" + level + ":");
            counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(28)
                .forEach(part -> text.append(String.format(Locale.ROOT, "%n   %5.1f%% %s", 100.0 * part.getValue() / total, part.getKey())));
            System.out.println(text);
        }
    }

    /**
     * How far the router's own estimate of the ground is from the land drawn at the coarse levels:
     * per voxel column, in blocks, the highest of its corners (raised by
     * {@code -Plitelights.farterrain.probeRaise}) against the top the tile has there.
     */
    @Test
    void estimateAgainstLand() {
        for (long seed : SEEDS) {
            PredictionInputs inputs = inputs(seed);
            TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, new TableIds(), new Canopies(seed));
            int raise = Integer.getInteger("litelights.farterrain.probeRaise", 0);
            int sea = inputs.settings().seaLevel();
            var estimate = inputs.randomState().samplersWithContext(SamplerContext.EMPTY_UNCACHED)
                .get(inputs.settings().noiseRouter().chunkSurfaceLevel());
            for (Map.Entry<String, ResourceKey<Biome>> kind : kindsOfLand().entrySet()) {
                int[] at = HiddenWorkTest.findBiome(inputs, kind.getValue());
                for (int level = 3; level <= TileKey.MAX_LEVEL; level++) {
                    List<Integer> land = new ArrayList<>();
                    int otherCell = 0;
                    int otherKind = 0;
                    int all = 0;
                    long signed = 0;
                    for (int beside = -3; beside < 3; beside++) {
                        giveBack(sampler.sample(tileAt(at, level, beside)));
                        TerrainColumns columns = sampler.columns();
                        int[] guess = new int[columns.size * columns.size];
                        for (int i = 0; i < guess.length; i++) {
                            int blockX = columns.originX + i % columns.size * columns.step;
                            int blockZ = columns.originZ + i / columns.size * columns.step;
                            guess[i] = raise + (int) Math.floor(estimate.sampleValue(blockX, 0, blockZ));
                        }
                        for (int vz = 0; vz + 1 < columns.size; vz++) {
                            for (int vx = 0; vx + 1 < columns.size; vx++) {
                                int top = Integer.MIN_VALUE;
                                int guessed = Integer.MIN_VALUE;
                                for (int corner = 0; corner < 4; corner++) {
                                    int index = vx + (corner & 1) + (vz + (corner >> 1)) * columns.size;
                                    top = Math.max(top, MIN_Y + columns.tops[index] + 1);
                                    guessed = Math.max(guessed, guess[index]);
                                }
                                all++;
                                boolean water = top <= sea;
                                if (water != guessed <= sea) {
                                    otherKind++;
                                }
                                int seen = Math.max(guessed, sea);
                                if (Math.floorDiv(seen - 1 - MIN_Y, 1 << level) != Math.floorDiv(top - 1 - MIN_Y, 1 << level)) {
                                    otherCell++;
                                }
                                if (!water || guessed > sea) {
                                    land.add(Math.abs(seen - top));
                                    signed += seen - top;
                                }
                            }
                        }
                    }
                    land.sort(null);
                    int count = Math.max(1, land.size());
                    System.out.println(String.format(Locale.ROOT, "seed %d %-10s L%d: land %.0f%%, off by mean %.1f (signed %.1f) median %d p90 %d p99 %d blocks; other cell %.1f%%, land for sea or sea for land %.1f%%",
                        seed, kind.getKey(), level, 100.0 * land.size() / all, land.stream().mapToInt(i -> i).average().orElse(0), (double) signed / count,
                        land.isEmpty() ? 0 : land.get(count / 2), land.isEmpty() ? 0 : land.get(count * 9 / 10), land.isEmpty() ? 0 : land.get(count * 99 / 100),
                        100.0 * otherCell / all, 100.0 * otherKind / all));
                }
            }
        }
    }

    /**
     * The same tiles with aquifers made as the game makes them and moved ones, in turn: processor ms
     * and garbage a tile, by level or at the one asked for ({@code -Plitelights.farterrain.probeLevel}).
     */
    @Test
    void plainAgainstMovedAquifers() {
        int rounds = 4;
        int tiles = 4;
        int lowest = Integer.getInteger("litelights.farterrain.probeLevel", 0);
        int highest = Integer.getInteger("litelights.farterrain.probeLevel", TileKey.MAX_LEVEL);
        double[][] millis = new double[TileKey.MAX_LEVEL + 1][2];
        double[][] kilobytes = new double[TileKey.MAX_LEVEL + 1][2];
        for (long seed : SEEDS) {
            PredictionInputs inputs = inputs(seed);
            TerrainSampler[] ways = new TerrainSampler[2];
            for (int way = 0; way < 2; way++) {
                ways[way] = new TerrainSampler(inputs, MIN_Y, HEIGHT, new TableIds(), new Canopies(seed));
                ways[way].columns().plainAquifers = way == 0;
            }
            for (ResourceKey<Biome> biome : kindsOfLand().values()) {
                int[] at = HiddenWorkTest.findBiome(inputs, biome);
                for (int level = lowest; level <= highest; level++) {
                    for (int round = -2; round < rounds; round++) {
                        for (int turn = 0; turn < 2; turn++) {
                            int way = (round + 2 + turn) % 2;
                            long cpu = THREADS.getCurrentThreadCpuTime();
                            long bytes = THREADS.getCurrentThreadAllocatedBytes();
                            for (int i = 0; i < tiles; i++) {
                                predict(ways[way], at, level, i);
                            }
                            if (round >= 0) {
                                double made = tiles * rounds * SEEDS.length * kindsOfLand().size();
                                millis[level][way] += (THREADS.getCurrentThreadCpuTime() - cpu) / 1.0e6 / made;
                                kilobytes[level][way] += (THREADS.getCurrentThreadAllocatedBytes() - bytes) / 1024.0 / made;
                            }
                        }
                    }
                }
            }
        }
        for (int level = lowest; level <= highest; level++) {
            System.out.println(String.format(Locale.ROOT, "L%d %6.1f -> %6.1f ms %6.0f -> %6.0f KB a tile", level,
                millis[level][0], millis[level][1], kilobytes[level][0], kilobytes[level][1]));
        }
    }

    private static String nameOf(RecordedFrame frame) {
        String type = frame.getMethod().getType().getName();
        return type.substring(type.lastIndexOf('.') + 1) + "." + frame.getMethod().getName();
    }

    private static String name(int level) {
        return level > TileKey.MAX_LEVEL ? "1+0s" : "L" + level;
    }

    static void predict(TerrainSampler sampler, int[] at, int level, int beside) {
        if (level > TileKey.MAX_LEVEL) {
            give(sampler.sampleWithChildren(tileAt(at, 1, beside)));
        } else {
            giveBack(sampler.sample(tileAt(at, level, beside)));
        }
    }

    private static void countParts(Path file, Map<String, Integer> counts) throws IOException {
        for (RecordedEvent event : RecordingFile.readAllEvents(file)) {
            if (!event.getEventType().getName().equals("jdk.ExecutionSample") || event.getStackTrace() == null) {
                continue;
            }
            String part = partOf(event.getStackTrace().getFrames());
            if (part != null) {
                counts.merge(part, 1, Integer::sum);
            }
        }
    }

    /** The part of the work a stack is in, null for another thread's. */
    private static String partOf(List<RecordedFrame> frames) {
        String density = null;
        boolean ours = false;
        String part = null;
        for (RecordedFrame frame : frames) {
            String type = frame.getMethod().getType().getName();
            String method = frame.getMethod().getName();
            if (density == null && (type.contains(".synth.") || type.contains(".densityfunction."))) {
                density = "density";
            }
            if (type.endsWith("TerrainSampler")) {
                ours = true;
            }
            if (part != null) {
                continue;
            }
            if (type.contains("Aquifer")) {
                part = "aquifer";
            } else if (type.contains(".material.") || type.endsWith("MaterialContexts")) {
                part = "rules";
            } else if (type.endsWith(".Climate") || type.contains(".Climate$") || type.contains("BiomeSource") || type.contains("BiomeManager")) {
                part = "biomes";
            } else if (type.endsWith("TerrainColumns")) {
                part = switch (method) {
                    case "estimateBand" -> "estimate";
                    case "sampleWindow" -> "ground";
                    case "searchColumns" -> density != null ? "estimate" : "columns";
                    case "sampleVolume" -> density != null ? "ground" : "columns";
                    case "findReach", "findReachedBlocks", "findReachedVoxels", "markSeenRows" -> "reach";
                    default -> method.startsWith("lambda") ? null : "columns." + method;
                };
            } else if (type.endsWith("NoiseChunk")) {
                part = density != null ? "ground" : "columns";
            } else if (type.endsWith("Canopies")) {
                part = "trees";
            } else if (type.endsWith("TerrainSampler")) {
                part = "finish";
            }
        }
        if (!ours) {
            return null;
        }
        return part == null ? "other" : density != null && !part.equals("ground") && !part.equals("estimate") ? part + "(density)" : part;
    }
}
