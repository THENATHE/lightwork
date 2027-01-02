package com.thenathe.layeredclouds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;

/**
 * Builds the Layered clouds: chooses the chunks round the camera, samples the ones whose cloud
 * may have changed, meshes them and lays every face out in one list. Chunks are kept from build to
 * build, so in fair weather (where the clouds only drift) a build samples only the chunks that came
 * into reach. Storms creep all the time, but few chunks look any different for it from one build to the next: since
 * 1.11.0 each chunk near one is first asked whether its weather or its bodies could have changed it
 * ({@link LayeredField#changeSince}), and only then sampled again, or only darkened where nothing but the light can have
 * changed. The far ones are asked every {@link #FAR_EVERY} builds. The sky is the one that sampling all of them gives,
 * face for face (PartialBuildsTest). A chunk whose boxes changed is meshed as a change from the shown
 * build ({@link LayeredMesher}), and meshed again plainly in the build after.
 *
 * <p>Where the camera's moving changes a place from one box width to another (a chunk splitting
 * into four of narrower boxes, or four joining into one), the new chunks are meshed as appearing and
 * the ones they replace, kept for one more build, as going: the two cross-fade on complementary
 * dither pixels instead of switching. Chunks coming into or leaving the reach fade the same way.
 *
 * <p>One build at a time, run on a worker; its chunks are shared out over the given pool.
 *
 * <p>Since 1.10.0 a build leaves little for Java to clean up, as every clean-up stops the whole game for a moment: what
 * chunks are worked out in is used again, a build that changed nothing hands out the lists of the one before, and a caller
 * that is done with a build's faces can hand their list back ({@link #takeBack}).
 */
public final class LayeredBuilder {
    /** Far chunks (boxes four cells wide or more) under a storm are sampled again only every this many builds. */
    static final int FAR_EVERY = 4;
    /** The build's origin is a whole number of this many blocks: a multiple of every grid's widest box. */
    static final int ORIGIN_STEP = 768;
    private static final int LOW_CELL = LayeredLevels.grid(0).cell();
    /** A chunk with no cloud, to mesh a chunk's coming or going against. */
    private static final ChunkVoxels NOTHING = new ChunkVoxels();
    private static final boolean[] ALL_OPEN = {true, true, true, true};
    /**
     * How much light a block of cloud takes away on the way through, for the shadow map (1/e over
     * 8 blocks): even a one-step flat cloud casts a shadow you can see, a deck a deep one.
     */
    private static final double SHADOW_EXTINCTION = 0.12;
    /** What a column lets through, 0 to 255, by how many steps of cloud it holds. */
    private static final byte[] LIGHT_THROUGH = new byte[StepBits.STEPS + 1];

    static {
        for (int steps = 0; steps < LIGHT_THROUGH.length; steps++) {
            LIGHT_THROUGH[steps] = (byte) Math.round(Math.exp(-steps * LayeredLevels.STEP * SHADOW_EXTINCTION) * 255.0);
        }
    }

    /** At most this many chunks' boxes wait to be used again, 5 MB of them. */
    private static final int MOST_SPARE_VOXELS = 256;

    private final LayeredBodies bodies = new LayeredBodies();
    private final ForkJoinPool pool;
    private final boolean samplesAll;
    private final ThreadLocal<LayeredMesher> meshers = ThreadLocal.withInitial(LayeredMesher::new);
    private final ThreadLocal<LayeredField.Scratch> scratches = ThreadLocal.withInitial(LayeredField.Scratch::new);
    /** Boxes no chunk and no build has any more. */
    private final ArrayBlockingQueue<ChunkVoxels> spareVoxels = new ArrayBlockingQueue<>(MOST_SPARE_VOXELS);
    private final AtomicReference<int @Nullable []> spareFaces = new AtomicReference<>();
    private volatile boolean takesBack;
    private Map<ChunkKey, Kept> kept = new HashMap<>();
    private @Nullable LayeredBuild last;
    private long lastSeed;
    private volatile Work lastWork = new Work(0, 0, 0, 0);

    /** A chunk as the last build left it. */
    private record Kept(ChunkVoxels voxels, int[] faces, boolean change, boolean[] openSides, Weathered weathered, FairClouds fair,
                        int levels, long sampledIn, HorizonThinning thinning, CloudCover cover) {
    }

    /** The weather a chunk's boxes are right for, and the bodies that stand in it then (none but on the low grid). */
    private record Weathered(LayeredWeather weather, List<LayeredBodies.Look> bodies) {
    }

    private record Done(LayeredChunks.Chosen chosen, Kept kept, boolean changed, boolean sampled) {
    }

    /**
     * What a build did, for QA.
     *
     * @param chunks  how many chunks it holds
     * @param sampled how many of them had their boxes worked out
     * @param changed how many of those came out otherwise than before, the new ones included
     * @param meshed  how many had their faces made
     * @since 1.11.0
     */
    public record Work(int chunks, int sampled, int changed, int meshed) {
    }

    public LayeredBuilder(ForkJoinPool pool) {
        this(pool, false);
    }

    /** @param samplesAll work out every chunk near a storm again, whether its weather changed or not, for tests to compare with */
    LayeredBuilder(ForkJoinPool pool, boolean samplesAll) {
        this.pool = pool;
        this.samplesAll = samplesAll;
    }

    /**
     * What a build needs.
     *
     * @param seed    the sky's seed
     * @param levels  how many levels are shown
     * @param cameraX the camera in cloud space
     * @param reach   how far the clouds reach, in blocks
     * @param number  counts builds
     * @param afresh  forget every kept chunk first (a new world, a jump), so nothing is drawn as a change
     * @param shadows whether to make the shadow map
     * @param fair    the fair-weather clouds' settings (since 1.1.0). A change to them doesn't start afresh: the chunks are
     *                sampled again and what changed fades, as a change of weather does. Since 1.3.0 neither does a change
     *                of {@code levels}: a level no longer shown fades out and a new one fades in
     * @param detail  how far the full-size boxes reach before they widen with the distance, as a percentage of what earlier
     *                versions drew ({@link LayeredChunks#DEFAULT_DETAIL}; since 1.4.0). A change fades like a move of the
     *                camera: the chunks of the new widths fade in over the old
     * @param cameraHeight the camera's height over the clouds' floor in blocks, negative below it (since 1.5.0). With it,
     *                the rounded sky's fair-weather clouds thin toward the horizon as seen from below
     *                ({@link HorizonThinning}); NaN, as the earlier constructors give, for none
     * @param cover   how much of its fair-weather cloud each place keeps (since 1.8.0), {@link CloudCover#ALL} for all of
     *                it. The chunks where it changed are sampled again and what changed fades
     */
    public record Request(long seed, int levels, LayeredWeather weather, double cameraX, double cameraZ, double reach, long number,
                          boolean afresh, boolean shadows, FairClouds fair, int detail, double cameraHeight, CloudCover cover) {
        /** A request made the 1.0.0 way: the sky exactly as 1.0.0 drew it. */
        public Request(long seed, int levels, LayeredWeather weather, double cameraX, double cameraZ, double reach, long number,
                       boolean afresh, boolean shadows) {
            this(seed, levels, weather, cameraX, cameraZ, reach, number, afresh, shadows, FairClouds.AS_ONE_ZERO);
        }

        /** A request made before 1.4.0: the detail every earlier version drew. */
        public Request(long seed, int levels, LayeredWeather weather, double cameraX, double cameraZ, double reach, long number,
                       boolean afresh, boolean shadows, FairClouds fair) {
            this(seed, levels, weather, cameraX, cameraZ, reach, number, afresh, shadows, fair, LayeredChunks.DEFAULT_DETAIL);
        }

        /** A request made before 1.5.0: no camera height, so nothing thins toward the horizon. */
        public Request(long seed, int levels, LayeredWeather weather, double cameraX, double cameraZ, double reach, long number,
                       boolean afresh, boolean shadows, FairClouds fair, int detail) {
            this(seed, levels, weather, cameraX, cameraZ, reach, number, afresh, shadows, fair, detail, Double.NaN);
        }

        /** A request made before 1.8.0: every place keeps all of its cloud. */
        public Request(long seed, int levels, LayeredWeather weather, double cameraX, double cameraZ, double reach, long number,
                       boolean afresh, boolean shadows, FairClouds fair, int detail, double cameraHeight) {
            this(seed, levels, weather, cameraX, cameraZ, reach, number, afresh, shadows, fair, detail, cameraHeight, CloudCover.ALL);
        }
    }

    /** Makes a build; call from one thread at a time. */
    public LayeredBuild build(Request request) {
        if (request.afresh() || request.seed() != lastSeed) {
            kept = new HashMap<>();
            last = null;
            lastSeed = request.seed();
        }
        int[] spare = spareFaces.getAndSet(null);
        if (last != null && last.faces() == spare) {
            last = null;
        }
        boolean showChange = !kept.isEmpty();
        HorizonThinning thinning = HorizonThinning.from(request.cameraX(), request.cameraZ(), request.cameraHeight());
        LayeredField field = new LayeredField(request.seed(), request.levels(), request.weather(), bodies, request.number(), request.fair(),
            thinning, request.cover());
        List<LayeredChunks.Chosen> chosen = new ArrayList<>();
        for (LayeredLevels.Grid grid : LayeredLevels.GRIDS) {
            if (LayeredLevels.shown(grid.index(), request.levels())) {
                chosen.addAll(LayeredChunks.select(grid.index(), request.cameraX(), request.cameraZ(), request.reach(), request.detail()));
            }
        }
        Map<ChunkKey, Kept> before = kept;
        // Old boxes are written over while chunks are built, so after a build that failed half way there is nothing to go on from.
        kept = new HashMap<>();
        Map<ChunkKey, Done> done = new ConcurrentHashMap<>();
        pool.submit(() -> chosen.parallelStream().forEach(choice -> {
            Done result = buildChunk(choice, before.get(choice.key()), field, request, showChange);
            done.put(choice.key(), result);
        })).join();

        int originX = Math.floorDiv((int) Math.floor(request.cameraX()), ORIGIN_STEP) * ORIGIN_STEP;
        int originZ = Math.floorDiv((int) Math.floor(request.cameraZ()), ORIGIN_STEP) * ORIGIN_STEP;
        int total = 0;
        boolean changed = before.size() != chosen.size();
        boolean sameFaces = !changed;
        int sampled = 0;
        int differing = 0;
        int meshed = 0;
        for (LayeredChunks.Chosen choice : chosen) {
            Done result = done.get(choice.key());
            Kept earlier = before.get(choice.key());
            total += result.kept.faces.length / LayeredFaces.WORDS;
            changed |= result.changed || earlier == null;
            boolean keptFaces = earlier != null && earlier.faces == result.kept.faces;
            sameFaces &= keptFaces;
            sampled += result.sampled ? 1 : 0;
            differing += earlier == null || earlier.voxels != result.kept.voxels ? 1 : 0;
            meshed += keptFaces ? 0 : 1;
        }
        lastWork = new Work(chosen.size(), sampled, differing, meshed);
        // Chunks no longer chosen go over this build's change, then are gone.
        Map<ChunkKey, int[]> going = new HashMap<>();
        if (showChange) {
            for (Map.Entry<ChunkKey, Kept> entry : before.entrySet()) {
                if (!done.containsKey(entry.getKey())) {
                    int[] chunkFaces = meshers.get().mesh(entry.getKey(), NOTHING, entry.getValue().voxels, ALL_OPEN);
                    going.put(entry.getKey(), chunkFaces);
                    total += chunkFaces.length / LayeredFaces.WORDS;
                    changed = true;
                }
            }
        }
        if (!changed && sameFaces && isStillAll(last, chosen.size(), originX, originZ, request)) {
            keep(chosen, done);
            bodies.forgetUnused(request.number());
            LayeredBuild same = new LayeredBuild(originX, originZ, last.faces(), total, last.chunks(), last.nearLow(), false, request.levels(),
                request.cameraX(), request.cameraZ(), last.shadow(), last.nearUpper());
            last = same;
            return same;
        }
        int[] faces = roomFor(total * LayeredFaces.WORDS, spare);
        List<LayeredBuild.Chunk> runs = new ArrayList<>(chosen.size());
        Map<ChunkKey, ChunkVoxels> nearLow = new HashMap<>();
        Map<ChunkKey, ChunkVoxels> nearUpper = new HashMap<>();
        int at = 0;
        for (LayeredChunks.Chosen choice : chosen) {
            ChunkKey key = choice.key();
            Kept chunk = done.get(key).kept;
            LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
            LayeredMesher.place(key, chunk.faces, originX / grid.cell(), originZ / grid.cell(), faces, at);
            int count = chunk.faces.length / LayeredFaces.WORDS;
            runs.add(new LayeredBuild.Chunk(key, at / LayeredFaces.WORDS, count));
            at += chunk.faces.length;
            if (key.shift() == 0) {
                (key.grid() == 0 ? nearLow : nearUpper).put(key, chunk.voxels);
            }
        }
        for (Map.Entry<ChunkKey, int[]> entry : going.entrySet()) {
            ChunkKey key = entry.getKey();
            LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
            LayeredMesher.place(key, entry.getValue(), originX / grid.cell(), originZ / grid.cell(), faces, at);
            runs.add(new LayeredBuild.Chunk(key, at / LayeredFaces.WORDS, entry.getValue().length / LayeredFaces.WORDS));
            at += entry.getValue().length;
            spareAway(key, before.get(key).voxels);
        }
        keep(chosen, done);
        bodies.forgetUnused(request.number());
        LayeredBuild.ShadowMap shadow = request.shadows() ? shadowMap(originX, originZ, kept) : null;
        last = new LayeredBuild(originX, originZ, faces, total, List.copyOf(runs), Map.copyOf(nearLow), changed, request.levels(),
            request.cameraX(), request.cameraZ(), shadow, Map.copyOf(nearUpper));
        return last;
    }

    /**
     * Hands back the list of a build's faces, for a later build to be written into: from now on nobody may read them, nor
     * those of a build since then that changed nothing, which shares them. Everything else in the build stays as it is.
     * Lists are then made with room to spare, so {@link LayeredBuild#faces} can be longer than its faces. From any thread.
     *
     * @since 1.10.0
     */
    public void takeBack(LayeredBuild build) {
        takesBack = true;
        spareFaces.set(build.faces());
    }

    private int[] roomFor(int words, int @Nullable [] spare) {
        if (spare != null && spare.length >= words) {
            return spare;
        }
        return new int[takesBack ? words + words / 4 : words];
    }

    /** Whether the build before holds the very faces this one would, given that no chunk's have changed. */
    private static boolean isStillAll(@Nullable LayeredBuild last, int chunks, int originX, int originZ, Request request) {
        // Chunks on their way out are in a build's list as well, and gone from the next.
        return last != null && last.chunks().size() == chunks && last.originX() == originX && last.originZ() == originZ
            && (last.shadow() != null) == request.shadows();
    }

    private void keep(List<LayeredChunks.Chosen> chosen, Map<ChunkKey, Done> done) {
        Map<ChunkKey, Kept> next = new HashMap<>();
        for (LayeredChunks.Chosen choice : chosen) {
            next.put(choice.key(), done.get(choice.key()).kept);
        }
        kept = next;
    }

    /** Lets a chunk's old boxes be used again, unless a build may still hold them. Builds only hold those drawn at full size. */
    private void spareAway(ChunkKey key, ChunkVoxels voxels) {
        if (key.shift() > 0) {
            spareVoxels.offer(voxels);
        }
    }

    private Done buildChunk(LayeredChunks.Chosen choice, @Nullable Kept before, LayeredField field, Request request, boolean showChange) {
        ChunkKey key = choice.key();
        // The thinning's camera moved on a step: the chunks it reaches, before or now, are sampled again.
        HorizonThinning thinning = field.thinning();
        boolean thinned = before != null && !before.thinning.equals(thinning)
            && (reachedBy(before.thinning, key, field) || reachedBy(thinning, key, field));
        double coverMargin = coverMargin(key, field);
        boolean covered = before != null && !before.cover.sameOver(request.cover(), key.minX() - coverMargin, key.minZ() - coverMargin,
            key.minX() + key.widthBlocks() + coverMargin, key.minZ() + key.widthBlocks() + coverMargin);
        boolean due = before == null
            || thinned
            || covered
            || before.levels != request.levels()
            || !before.fair.sameSky(request.fair(), request.levels());
        LayeredField.Scratch scratch = scratches.get();
        Weathered weathered = before != null ? before.weathered : null;
        List<LayeredBodies.Standing> bodies = null;
        boolean onlyDarker = false;
        long sampledIn = before != null ? before.sampledIn : request.number();
        if (!due && !field.sameStormlessWeather(key, weathered.weather)) {
            boolean waits = key.shift() >= 2 && request.number() - sampledIn < FAR_EVERY && field.weather().sameOvercast(weathered.weather);
            if (!waits) {
                // There is a storm about, and storms are always on the move: see whether that came to anything here.
                bodies = field.bodiesIn(key, scratch);
                LayeredField.Change change = samplesAll ? LayeredField.Change.ANY : field.changeSince(key, weathered.weather, bodies, weathered.bodies);
                due = change != LayeredField.Change.NONE;
                onlyDarker = change == LayeredField.Change.DARKNESS;
                sampledIn = request.number();
                weathered = new Weathered(field.weather(), weathered.bodies);
            }
        }
        ChunkVoxels previous = before != null ? before.voxels : null;
        ChunkVoxels voxels = previous;
        boolean changed = false;
        if (due) {
            ChunkVoxels sampled = spareVoxels.poll();
            if (sampled == null) {
                sampled = new ChunkVoxels();
            }
            if (bodies == null) {
                bodies = field.bodiesIn(key, scratch);
            }
            if (onlyDarker) {
                field.darken(key, previous, sampled, scratch, bodies);
            } else {
                field.sample(key, sampled, scratch, bodies);
            }
            sampledIn = request.number();
            weathered = new Weathered(field.weather(), bodies.stream().map(LayeredBodies.Standing::look).toList());
            if (previous == null || !previous.sameAs(sampled)) {
                changed = previous != null;
                voxels = sampled;
            } else {
                // Two kinds of cloud in the same boxes: how stormy they get is told from the kind there is now.
                System.arraycopy(sampled.weathered, 0, previous.weathered, 0, previous.weathered.length);
                spareVoxels.offer(sampled);
            }
        }
        boolean sidesSame = before != null && Arrays.equals(before.openSides, choice.openSides());
        int[] faces;
        boolean change = false;
        if (changed && showChange && !voxels.onlyDarkerThan(previous)) {
            faces = meshers.get().mesh(key, voxels, previous, choice.openSides());
            change = true;
        } else if (before == null && showChange) {
            // New to the build (a change of box width here, or come into reach): it fades in.
            faces = meshers.get().mesh(key, voxels, NOTHING, choice.openSides());
            change = true;
        } else if (before == null || before.change || changed || !sidesSame) {
            faces = meshers.get().mesh(key, voxels, null, choice.openSides());
        } else {
            faces = before.faces;
        }
        if (changed) {
            spareAway(key, previous);
        }
        Kept result = new Kept(voxels, faces, change, choice.openSides().clone(), weathered, request.fair(), request.levels(), sampledIn,
            thinning, sampled(due, before, request));
        return new Done(choice, result, changed || before == null || before.change, due);
    }

    /** The cover a chunk's boxes were sampled with. */
    private static CloudCover sampled(boolean due, @Nullable Kept before, Request request) {
        return due || before == null ? request.cover() : before.cover;
    }

    /** How far round itself a chunk's clouds read the cover: a body at its own middle, a flat cloud a few boxes or a puff out. */
    private static double coverMargin(ChunkKey key, LayeredField field) {
        double flat = flatMargin(key, field);
        return key.grid() == 0 ? flat + field.fairFarthest() + LayeredBodies.FAIR_SPACING : flat;
    }

    private static double flatMargin(ChunkKey key, LayeredField field) {
        double boxes = (double) LayeredLevels.grid(key.grid()).cell() * key.scale() * LayeredField.FLAT_READS_AROUND;
        return Math.max(boxes, field.flatReadsAround(key));
    }

    private static boolean reachedBy(HorizonThinning thinning, ChunkKey key, LayeredField field) {
        double bodyReach = key.grid() == 0 ? field.fairFarthest() + LayeredBodies.FAIR_SPACING : 0.0;
        double around = flatMargin(key, field);
        return thinning.reaches(key.grid(), key.minX() - around, key.minZ() - around, key.minX() + key.widthBlocks() + around,
            key.minZ() + key.widthBlocks() + around, bodyReach);
    }

    /**
     * How much sunlight gets through the clouds over each column, from the low grid's chunks (the
     * levels above are too thin to cast much): thicker cloud lets less through.
     */
    private static LayeredBuild.ShadowMap shadowMap(int originX, int originZ, Map<ChunkKey, Kept> chunks) {
        int size = LayeredBuild.ShadowMap.SIZE;
        int texel = LayeredBuild.ShadowMap.TEXEL;
        int cornerX = originX - size * texel / 2;
        int cornerZ = originZ - size * texel / 2;
        byte[] light = new byte[size * size];
        Arrays.fill(light, LIGHT_THROUGH[0]);
        for (Map.Entry<ChunkKey, Kept> chunk : chunks.entrySet()) {
            if (chunk.getKey().grid() == 0) {
                shade(chunk.getKey(), chunk.getValue().voxels, cornerX, cornerZ, light);
            }
        }
        return new LayeredBuild.ShadowMap(light, cornerX, cornerZ);
    }

    /** Writes the part of the shadow map that lies under a chunk of the low grid. No two of them lie over the same place. */
    private static void shade(ChunkKey key, ChunkVoxels voxels, int cornerX, int cornerZ, byte[] light) {
        int size = LayeredBuild.ShadowMap.SIZE;
        int texel = LayeredBuild.ShadowMap.TEXEL;
        // A texel has what the column at its middle has.
        long firstX = cornerX + texel / 2L;
        long firstZ = cornerZ + texel / 2L;
        long box = (long) LOW_CELL << key.shift();
        long minX = key.x() * ChunkKey.CELLS * box;
        long minZ = key.z() * ChunkKey.CELLS * box;
        long width = ChunkKey.CELLS * box;
        int fromX = (int) Math.clamp(Math.ceilDiv(minX - firstX, texel), 0L, size);
        int toX = (int) Math.clamp(Math.ceilDiv(minX + width - firstX, texel), 0L, size);
        int fromZ = (int) Math.clamp(Math.ceilDiv(minZ - firstZ, texel), 0L, size);
        int toZ = (int) Math.clamp(Math.ceilDiv(minZ + width - firstZ, texel), 0L, size);
        for (int z = fromZ; z < toZ; z++) {
            int row = (int) ((firstZ + (long) z * texel - minZ) / box);
            for (int x = fromX; x < toX; x++) {
                int column = (int) ((firstX + (long) x * texel - minX) / box);
                int index = ChunkVoxels.index(column, row);
                light[x + z * size] = LIGHT_THROUGH[Long.bitCount(voxels.low[index]) + Long.bitCount(voxels.high[index])];
            }
        }
    }

    /**
     * What the last build did, for QA.
     *
     * @since 1.11.0
     */
    public Work lastWork() {
        return lastWork;
    }

    /** How many bodies are kept, for QA. */
    public int bodiesKept() {
        return bodies.kept();
    }

    /** The memory the kept bodies' columns take, in bytes, for the cost probe. */
    long bodyBytes() {
        return bodies.keptColumns() * Long.BYTES * 2;
    }
}
