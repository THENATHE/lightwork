package com.thenathe.lightwork.lighting.rt;

import com.thenathe.lightwork.api.FrameWork;
import com.thenathe.lightwork.engine.culling.LeafCulling;
import com.thenathe.lightwork.engine.culling.LeafMode;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The terrain that lights can reach, in one level. A section is meshed when the first light reaches it and again when its
 * blocks change, and dropped some time after the last light has gone. With {@link TracedSurfaces} the terrain around the
 * camera is there too, for global illumination, and so it is for rays to the sun.
 *
 * <p>Where rays to the sun go as far as shadows reach, most sections are only there to cast those shadows. They are far from the
 * camera and from every lamp, so they are meshed without what bounced light and reflections read of a section, and get it when the
 * camera comes close. They also have a scene to themselves, which only rays to the sun go through and which is built a few times
 * a second at most. The first scene, which has to follow every change at once, stays as small as it is without them: it only
 * stands in for the far one with what that hasn't been given yet.
 */
final class TracedTerrain implements AutoCloseable {
    /** In generated land 27 to 97 KB each were measured, so this is 30 to 100 MB. Lights that don't fit keep their shadow maps. */
    static final int MAX_SECTIONS = 1024;
    /** The same where there are no shadow maps to keep, so that lights that don't fit would have no shadows. */
    private static final int MAX_SECTIONS_WITHOUT_MAPS = 4096;

    /** Meshes the threads are given at once, so that new changes don't wait behind a long queue. */
    private static final int MAX_WAITING = 8 * SectionMesher.THREADS;
    /** What the graphics card builds structures from in one frame. Its work goes by triangles, and a section can have a few or thousands. */
    private static final int MAX_TRIANGLES_PER_FRAME = 24_000;
    /** With next to no triangles each still has its own structures. */
    private static final int MAX_BUILDS_PER_FRAME = 32;
    /**
     * The same for land that comes into reach while the player moves. It only has to be there before the camera is, and
     * all of it at once is a frame that takes longer than those around it, again and again on the way. With more missing it
     * is more ({@link #buildsPerFrame}).
     */
    static final int FEWEST_BUILDS_PER_FRAME = 4;
    private static final int TRIANGLES_PER_BUILD = 1_500;
    /** In how many turns what is missing should be there, as long as that takes more than the fewest builds. */
    private static final int TURNS = 16;
    /** Each one of those frames has the scene built again as well, so there is one without between two of them. */
    private static final int FRAMES_APART = 2;
    /** How many frames smaller structures may wait for a frame that builds the scene anyway. */
    private static final int COMPACTION_PATIENCE = 30;
    /** How much further, as a multiple of its margin, the sections around a light that moves are built. */
    private static final int LOOKAHEAD = 5;
    /** Each is close to twelve thousand lookups on the render thread. */
    private static final int MAX_LIGHT_READS_PER_FRAME = 3;
    private static final long KEEP_UNUSED = TimeUnit.SECONDS.toNanos(10);
    private static final long KEEP_SCRATCH = TimeUnit.SECONDS.toNanos(5);
    /** How often to look for sections that nothing needs any more. */
    private static final long CLEANUP_INTERVAL = TimeUnit.MILLISECONDS.toNanos(250);
    /** How long the scene of far land waits before it takes up what has changed. */
    private static final long FAR_SCENE_INTERVAL = TimeUnit.MILLISECONDS.toNanos(250);
    /**
     * How far around the camera sections are never left to the scene of far land, where rays to the sun go as far as shadows
     * reach. A shadow that is gone from there, of a block that was broken, would stay for a moment.
     */
    private static final int NEAR_RADIUS = 2;

    /** What meshes are made with. The models are replaced on resource reload, and the texture coordinates in a mesh with them. */
    private record MeshInputs(@Nullable ClientLevel level, Object blockModels, Object fluidModels, Object blockColors, boolean cutoutLeaves,
                              LeafMode leafMode) {
        static MeshInputs of(Minecraft client) {
            return new MeshInputs(client.level, client.getModelManager().getBlockStateModelSet(), client.getModelManager().getFluidStateModelSet(),
                    client.getBlockColors(), client.options.cutoutLeaves().get(), LeafCulling.mode());
        }
    }

    private static final class Entry {
        final long key;
        final BlockPos origin;
        /** Null without blocks, and before the first mesh. */
        AccelerationStructures.@Nullable Section section;
        /** Null as well if they are in {@link #section}. */
        AccelerationStructures.@Nullable Section plants;
        /** What reflections need of it, null without them. */
        DeviceMemory.@Nullable Buffer looks;
        DeviceMemory.@Nullable Buffer light;
        boolean isLightOld;
        /** Whether the structure shows this section, if maybe not its latest changes. */
        boolean isBuilt;
        boolean isDirty = true;
        boolean isWaiting;
        boolean isWanted;
        /** Whether bounced light and reflections can get to it: it is around the camera or within reach of a lamp. */
        boolean isNear;
        /** Whether its structures came with what those two read of a section, as far as there is any of that. */
        boolean hasSurfaceData;
        /** Whether the near scene was last built with the structures it has now, which then can't go without another build. */
        boolean isInScene;
        /** Whether the scene of far land was last built with the structures it has now. */
        boolean isInFarScene;
        long version;
        long lastWanted;
        long lastNear;
        /** What has changed since the last mesh was asked for, in blocks. */
        @Nullable BoundingBox changes;
        @Nullable BoundingBox meshedChanges;

        Entry(long key) {
            this.key = key;
            this.origin = SectionPos.of(key).origin();
        }

        boolean hasStructures() {
            return section != null || plants != null;
        }

        void releaseStructures() {
            isInScene = false;
            isInFarScene = false;
            if (section != null) {
                section.release();
            }
            if (plants != null) {
                plants.release();
            }
            releaseSurfaceData();
        }

        void releaseSurfaceData() {
            if (looks != null) {
                looks.release();
                looks = null;
            }
            if (light != null) {
                light.release();
                light = null;
            }
        }

        void release() {
            releaseStructures();
            section = null;
            plants = null;
            isBuilt = false;
            isDirty = true;
            hasSurfaceData = false;
        }
    }

    private static final class TracedLight {
        /** What has to be there. */
        final long[] sections;
        /** The same and, for a light that moves, what it can come to next. */
        final long[] wanted;
        final double x;
        final double y;
        final double z;
        boolean isReady;

        TracedLight(RaytracedLight light, int minSectionY, int maxSectionY) {
            x = light.x;
            y = light.y;
            z = light.z;
            sections = SectionSelection.reached(x, y, z, light.info.radius() + light.margin(), minSectionY, maxSectionY);
            wanted = light.margin() == 0.0F ? sections
                    : SectionSelection.reached(x, y, z, light.info.radius() + light.margin() * LOOKAHEAD, minSectionY, maxSectionY);
        }

        /** Whether the light has not come further than its sections allow for. */
        boolean isAround(RaytracedLight light) {
            return Math.max(Math.abs(light.x - x), Math.max(Math.abs(light.y - y), Math.abs(light.z - z))) <= light.margin();
        }
    }

    private final ClientLevel level;
    private final AccelerationStructures structures;
    private final @Nullable TracedSurfaces surfaces;
    /** Where what reflections need goes, null without them. */
    private final @Nullable DeviceMemory looksMemory;
    private final MeshInputs inputs;
    private final SectionMesher mesher;
    private final Long2ObjectOpenHashMap<Entry> entries = new Long2ObjectOpenHashMap<>();
    private final int minSectionY;
    private final int maxSectionY;
    private final SunSections sunSections;

    /** Also has the lights that didn't fit, so that their sections aren't worked out again every time. */
    private Map<RaytracedLight, TracedLight> tracedLights = new IdentityHashMap<>();
    private List<RaytracedLight> lights = List.of();
    private int chosen;
    private @Nullable SectionPos center;
    private boolean isSunlit;

    private int waiting;
    /** How many sections were in need of a mesh when that was last looked at, without those that were {@link #waiting}. */
    private int missing;
    private int framesSinceBuild;
    private int framesWithCompactionWaiting;
    /** The section the camera is in. */
    private @Nullable SectionPos viewer;
    /** Whether any section could need a mesh that nobody has asked for. Saves going through all of them in every frame. */
    private boolean mayNeedMeshes = true;
    private boolean mayNeedLight;
    private long lastCleanup;
    private long lastVersion;
    private boolean sceneChanged = true;
    private boolean farSceneChanged = true;
    /** Whether the scene of far land can't wait, as all of it is placed anew. */
    private boolean isFarSceneDue = true;
    private long lastFarBuild;
    private boolean hasSkipped;
    private int sectionLimit = MAX_SECTIONS;
    private long buildVersion;
    /** {@link #buildVersion} when everything the sun gets to was last found to be there, -1 when that has to be looked at again. */
    private long allInSunVersion = -1;
    private long now = System.nanoTime();
    private long lastBuild = now;
    private int sceneBuilds;
    private int farSceneBuilds;

    TracedTerrain(Minecraft client, ClientLevel level, AccelerationStructures structures, @Nullable TracedSurfaces surfaces,
            @Nullable DeviceMemory looksMemory) {
        this.level = level;
        this.structures = structures;
        this.surfaces = surfaces;
        this.looksMemory = looksMemory;
        inputs = MeshInputs.of(client);
        mesher = new SectionMesher(client, surfaces != null, looksMemory != null);
        minSectionY = level.getMinSectionY();
        maxSectionY = level.getMaxSectionY();
        sunSections = new SunSections(level);
    }

    /** Whether it belongs to another level, or to resources that have been replaced. */
    boolean isOutdated(Minecraft client) {
        return !inputs.equals(MeshInputs.of(client));
    }

    /** Changes whenever {@link #isBuilt} does. */
    long buildVersion() {
        return buildVersion;
    }

    int minSectionY() {
        return minSectionY;
    }

    int maxSectionY() {
        return maxSectionY;
    }

    /** The lights that get a place in the structure, nearest first. */
    List<RaytracedLight> chosenLights() {
        return lights.subList(0, chosen);
    }

    boolean isReady(RaytracedLight light) {
        TracedLight traced = tracedLights.get(light);
        return traced != null && traced.isReady;
    }

    /**
     * {@code nearest} is sorted by distance to {@code camera}. With {@code isSunlit} there are rays to the sun or moon from everywhere
     * around that, or from wherever the sun gets to within {@code sunReach} blocks if that isn't 0. Returns whether anything is
     * different from the last time.
     */
    boolean select(List<RaytracedLight> nearest, SectionPos camera, boolean isSunlit, int sunReach) {
        viewer = camera;
        SectionPos center = surfaces == null && looksMemory == null && !isSunlit ? null : camera;
        boolean isSunNew = sunSections.update(camera, isSunlit ? sunReach : 0);
        if (!isSunNew && Objects.equals(center, this.center) && isSunlit == this.isSunlit && areSameLights(nearest)) {
            return false;
        }

        Map<RaytracedLight, TracedLight> traced = new IdentityHashMap<>();
        List<long[]> reachedByLight = new ArrayList<>(nearest.size());
        for (RaytracedLight light : nearest) {
            TracedLight known = tracedLights.get(light);
            if (known == null || !known.isAround(light)) {
                known = new TracedLight(light, minSectionY, maxSectionY);
            }
            traced.put(light, known);
            reachedByLight.add(known.wanted);
        }

        long[] aroundCamera = center == null ? new long[0] : around(center, isSunlit, sunReach);
        long[] around = sunSections.isEmpty() ? aroundCamera : together(aroundCamera, sunSections.chosen());
        int limit = RayTracing.replacesMaps() ? MAX_SECTIONS_WITHOUT_MAPS : MAX_SECTIONS;
        SectionSelection.Selection selection = SectionSelection.choose(reachedByLight, limit, around);
        // null where that is all of them
        LongSet near = sunSections.isEmpty() ? null : nearSections(aroundCamera, reachedByLight.subList(0, selection.lights()));
        if (isSunNew) {
            allInSunVersion = -1;
        }
        this.center = center;
        this.isSunlit = isSunlit;
        sectionLimit = limit + around.length;
        tracedLights = traced;
        lights = nearest;
        chosen = selection.lights();

        for (LongIterator keys = selection.sections().iterator(); keys.hasNext(); ) {
            long key = keys.nextLong();
            if (!entries.containsKey(key)) {
                entries.put(key, new Entry(key));
            }
        }
        FrameWork.count(FrameWork.Kind.SCENE_SECTIONS_SEEN, entries.size());
        for (Entry entry : entries.values()) {
            boolean isWanted = selection.sections().contains(entry.key);
            boolean isNear = near == null || near.contains(entry.key);
            if (isWanted ? !entry.isWanted || entry.isNear != isNear : entry.isWanted && entry.isInFarScene) {
                changeScenes(entry);
            }
            // one that nothing asks about any more is in no ray's way, and leaves with the next build
            if (entry.isWanted != isWanted) {
                entry.isWanted = isWanted;
                mayNeedMeshes = true;
                entry.lastWanted = now;
            }
            if (entry.isNear && !isNear) {
                entry.lastNear = now;
            }
            if (entry.isNear != isNear) {
                entry.isNear = isNear;
                farSceneChanged = farSceneChanged || isWanted && entry.hasStructures();
            }
            if (isWanted && isNear && !entry.isWaiting && lacksSurfaceData(entry)) {
                entry.isDirty = true;
                mayNeedMeshes = true;
            }
        }
        return true;
    }

    private static long[] together(long[] first, long[] second) {
        LongOpenHashSet all = new LongOpenHashSet(first, 0, first.length, LongOpenHashSet.DEFAULT_LOAD_FACTOR);
        all.ensureCapacity(first.length + second.length);
        for (long section : second) {
            all.add(section);
        }
        return all.toLongArray();
    }

    /** The sections that bounced light and reflections can get to: those around the camera and those the chosen lamps reach. */
    private static LongSet nearSections(long[] aroundCamera, List<long[]> reachedByLight) {
        LongOpenHashSet near = new LongOpenHashSet(aroundCamera);
        for (long[] reached : reachedByLight) {
            for (long section : reached) {
                near.add(section);
            }
        }
        return near;
    }

    private boolean collectsSurfaceData() {
        return surfaces != null || looksMemory != null;
    }

    /** Whether a section has come near with structures that were made for casting shadows only. */
    private boolean lacksSurfaceData(Entry entry) {
        return collectsSurfaceData() && entry.isBuilt && entry.hasStructures() && !entry.hasSurfaceData;
    }

    /**
     * Has the scenes built again that a section with structures is in, or is to be in. The first is cheap to build, so it is
     * only the far one that is looked at closely.
     */
    private void changeScenes(Entry entry) {
        if (entry.hasStructures()) {
            sceneChanged = true;
            farSceneChanged = farSceneChanged || entry.isInFarScene || !entry.isNear;
        }
    }

    /** What global illumination, or the sun and reflections, need around the camera, whichever is more. */
    private long[] around(SectionPos center, boolean isSunlit, int sunReach) {
        int horizontal = surfaces == null ? 0 : TracedSurfaces.RADIUS + 1;
        int vertical = surfaces == null ? 0 : TracedSurfaces.RADIUS_Y + 1;
        if (isSunlit && sunReach == 0 || looksMemory != null) {
            horizontal = Math.max(horizontal, SunCoverage.RADIUS);
            vertical = Math.max(vertical, SunCoverage.RADIUS_Y);
        }
        if (isSunlit && sunReach > 0) {
            horizontal = Math.max(horizontal, NEAR_RADIUS);
            vertical = Math.max(vertical, NEAR_RADIUS);
        }
        return SectionSelection.around(center, horizontal, vertical, minSectionY, maxSectionY);
    }

    /** Which of them is nearer, which changes all the time on the way past them, only matters where not all have fit. */
    private boolean areSameLights(List<RaytracedLight> nearest) {
        if (nearest.size() != lights.size()) {
            return false;
        }
        boolean hasRoomForAll = chosen == lights.size();
        for (int i = 0; i < nearest.size(); i++) {
            RaytracedLight light = nearest.get(i);
            TracedLight traced = tracedLights.get(light);
            if (traced == null || !hasRoomForAll && light != lights.get(i) || !traced.isAround(light)) {
                return false;
            }
        }
        return true;
    }

    void blockChanged(BlockPos pos) {
        sunSections.blockChanged(pos);
        // a block's faces depend on its neighbours, so one at the edge changes the next section too
        for (int x = pos.getX() - 1 >> 4; x <= pos.getX() + 1 >> 4; x++) {
            for (int y = pos.getY() - 1 >> 4; y <= pos.getY() + 1 >> 4; y++) {
                for (int z = pos.getZ() - 1 >> 4; z <= pos.getZ() + 1 >> 4; z++) {
                    sectionChanged(x, y, z, pos);
                }
            }
        }
        LeafCulling.forEachFartherSection(level, pos, (x, y, z) -> sectionChanged(x, y, z, pos));
    }

    @SuppressWarnings("deprecation")
    private void sectionChanged(int x, int y, int z, BlockPos pos) {
        Entry entry = entries.get(SectionPos.asLong(x, y, z));
        if (entry == null) {
            return;
        }
        entry.isDirty = true;
        mayNeedMeshes = true;
        if (surfaces != null) {
            entry.changes = entry.changes == null ? new BoundingBox(pos) : entry.changes.encapsulate(pos);
        }
    }

    void chunkLoaded(int chunkX, int chunkZ) {
        sunSections.chunkLoaded(chunkX, chunkZ);
        // also for sections that were waiting for their neighbours
        mayNeedMeshes = true;
        allInSunVersion = -1;
        for (Entry entry : entries.values()) {
            if (Math.abs(SectionPos.x(entry.key) - chunkX) <= 1 && Math.abs(SectionPos.z(entry.key) - chunkZ) <= 1) {
                entry.isDirty = true;
            }
        }
    }

    void lightChanged(long section) {
        sunSections.lightChanged(SectionPos.x(section), SectionPos.z(section));
        Entry entry = looksMemory == null ? null : entries.get(section);
        if (entry != null && entry.light != null) {
            entry.isLightOld = true;
            mayNeedLight = true;
        }
    }

    /** Reads the light again where it changed, a few sections in each frame. */
    private void updateLight() {
        if (!mayNeedLight) {
            return;
        }
        int read = 0;
        for (Entry entry : entries.values()) {
            if (!entry.isLightOld || entry.light == null) {
                continue;
            }
            if (read++ == MAX_LIGHT_READS_PER_FRAME) {
                return;
            }
            entry.isLightOld = false;
            // The frame before can still be reading it, which shows it a byte of the new light early at worst.
            writeLight(entry.light, SectionLooks.readLight(level, entry.origin));
        }
        mayNeedLight = false;
    }

    private static void writeLight(DeviceMemory.Buffer target, byte[] light) {
        MemoryUtil.memByteBuffer(target.mapped, light.length).put(light);
    }

    /** Everything is placed relative to another point from now on. */
    void originChanged() {
        sceneChanged = true;
        farSceneChanged = true;
        isFarSceneDue = true;
    }

    /** Asks for the meshes that are missing. Returns whether {@link #record} has something to do or a light may have become ready. */
    boolean update() {
        now = System.nanoTime();
        framesSinceBuild++;
        framesWithCompactionWaiting = structures.hasCompactionWaiting() ? framesWithCompactionWaiting + 1 : 0;
        dropUnused();
        requestMeshes();
        updateLight();
        if (now - lastBuild > KEEP_SCRATCH) {
            structures.releaseScratch();
        }
        return hasSkipped || needsRecording();
    }

    boolean needsRecording() {
        return isSceneDue() || framesWithCompactionWaiting >= COMPACTION_PATIENCE;
    }

    /** Whether the near scene is built in this frame, for a reason that can't wait. */
    private boolean isSceneDue() {
        return sceneChanged || isFarSceneDue() || isBuildDue();
    }

    private boolean isFarSceneOld() {
        return farSceneChanged || structures.isFarSceneOutdated();
    }

    /** Whether the scene of far land is to be built in this frame. Until then it shows what it was last built from. */
    private boolean isFarSceneDue() {
        return isFarSceneOld() && (isFarSceneDue || now - lastFarBuild >= FAR_SCENE_INTERVAL);
    }

    private void dropUnused() {
        boolean isFull = entries.size() > sectionLimit;
        if (!isFull && now - lastCleanup < CLEANUP_INTERVAL) {
            return;
        }
        lastCleanup = now;
        entries.values().removeIf(entry -> {
            if (!level.getChunkSource().hasChunk(SectionPos.x(entry.key), SectionPos.z(entry.key))) {
                if (entry.isWanted) {
                    changeScenes(entry);
                }
                release(entry);
                return !entry.isWanted;
            }
            if (!entry.isWanted && (isFull || now - entry.lastWanted > KEEP_UNUSED)) {
                release(entry);
                return true;
            }
            if (!entry.isNear && entry.hasSurfaceData && now - entry.lastNear > KEEP_UNUSED) {
                dropSurfaceData(entry);
            }
            return false;
        });
    }

    /** For a section that has only cast shadows for a while: what bounced light and reflections read of it goes. */
    private void dropSurfaceData(Entry entry) {
        entry.hasSurfaceData = false;
        entry.releaseSurfaceData();
        if (surfaces != null) {
            surfaces.remove(entry.key);
        }
        // the scene has the addresses of what is gone
        sceneChanged = sceneChanged || entry.isInScene;
        buildVersion++;
    }

    private void release(Entry entry) {
        if (entry.isBuilt) {
            buildVersion++;
        }
        sceneChanged = sceneChanged || entry.isInScene;
        entry.release();
        mayNeedMeshes = true;
        if (surfaces != null) {
            surfaces.remove(entry.key);
        }
    }

    private void requestMeshes() {
        if (!mayNeedMeshes || waiting >= MAX_WAITING) {
            return;
        }
        FrameWork.count(FrameWork.Kind.SCENE_SECTIONS_SEEN, entries.size());
        List<Entry> due = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.isWanted && entry.isDirty && !entry.isWaiting && hasNeighbours(entry.key)) {
                due.add(entry);
            }
        }
        if (due.isEmpty()) {
            missing = 0;
            mayNeedMeshes = false;
            return;
        }

        // changes to what already casts shadows first, then the surroundings of the nearest light
        BlockPos center = this.center != null ? this.center.center() : lights.isEmpty() ? BlockPos.ZERO : lights.getFirst().pos;
        RenderRegionCache regions = new RenderRegionCache();
        due.removeIf(this::skipAir);
        missing = due.size();
        due.sort(Comparator.comparing((Entry entry) -> !isUrgent(entry)).thenComparingDouble(entry -> entry.origin.offset(8, 8, 8).distSqr(center)));
        int urgent = (int) due.stream().filter(this::isUrgent).count();
        // the blocks of up to 27 sections are copied for each
        int most = Math.min(Math.max(urgent, buildsPerFrame(missing + waiting)), MAX_WAITING - waiting);
        for (Entry entry : due.subList(0, Math.min(due.size(), most))) {
            entry.isDirty = false;
            entry.isWaiting = true;
            // never the same twice, as an entry can be dropped and come back while its mesh is being made
            entry.version = ++lastVersion;
            entry.meshedChanges = entry.changes;
            entry.changes = null;
            waiting++;
            FrameWork.count(FrameWork.Kind.MESHES_ASKED_FOR, 1);
            mesher.submit(entry.key, entry.version, regions.createRegion(level, entry.key), entry.isNear);
        }
    }

    /** Whether a section has to show its blocks at once: right around the camera, and where it shows some that have changed. */
    private boolean isUrgent(Entry entry) {
        return entry.isBuilt || viewer == null || Math.abs(SectionPos.x(entry.key) - viewer.x()) <= NEAR_RADIUS
                && Math.abs(SectionPos.y(entry.key) - viewer.y()) <= NEAR_RADIUS && Math.abs(SectionPos.z(entry.key) - viewer.z()) <= NEAR_RADIUS;
    }

    private boolean isUrgent(SectionMesher.Result result) {
        Entry entry = entries.get(result.section());
        return entry != null && isUrgent(entry);
    }

    /** How many sections go into the scene in one frame when none is urgent, with this many still to come. */
    static int buildsPerFrame(int missing) {
        return Math.clamp(missing / TURNS, FEWEST_BUILDS_PER_FRAME, MAX_BUILDS_PER_FRAME);
    }

    /** Whether finished meshes are taken in this frame. */
    private boolean isBuildDue() {
        return framesSinceBuild >= FRAMES_APART && mesher.hasFinished() || mesher.hasFinished(this::isUrgent);
    }

    /** A section without blocks needs no mesh. Returns whether that is the case. */
    private boolean skipAir(Entry entry) {
        LevelChunk chunk = level.getChunk(SectionPos.x(entry.key), SectionPos.z(entry.key));
        if (!chunk.getSection(chunk.getSectionIndexFromSectionY(SectionPos.y(entry.key))).hasOnlyAir()) {
            return false;
        }
        changeScenes(entry);
        if (surfaces != null) {
            surfaces.clear(entry.key, entry.changes);
        }
        entry.release();
        entry.isDirty = false;
        entry.isBuilt = true;
        buildVersion++;
        entry.changes = null;
        // a mesh of what was there before could still be on its way
        entry.version = ++lastVersion;
        hasSkipped = true;
        return true;
    }

    /** Meshing reads the blocks around a section too, and would take missing ones for air. */
    private boolean hasNeighbours(long key) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (!level.getChunkSource().hasChunk(SectionPos.x(key) + x, SectionPos.z(key) + z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Records the work of this frame. {@code origin} is what every position in the structure is relative to. */
    void record(VkCommandBuffer commands, BlockPos origin) {
        List<Entry> built = new ArrayList<>();
        List<SectionMesh> meshes = new ArrayList<>();
        for (SectionMesher.Result result : takeFinished()) {
            Entry entry = entries.get(result.section());
            waiting--;
            if (entry == null || entry.version != result.version()) {
                result.mesh().free();
                continue;
            }
            entry.isWaiting = false;
            entry.hasSurfaceData = result.hasSurfaceData();
            // it can have changed in the meantime, or have come near
            entry.isDirty = entry.isDirty || entry.isNear && !entry.hasSurfaceData && collectsSurfaceData();
            mayNeedMeshes = mayNeedMeshes || entry.isDirty;
            built.add(entry);
            meshes.add(result.mesh());
        }
        // Moving finished structures to where they take less room has the scene built again, so it goes along with what does anyway.
        sceneChanged = structures.compact(commands) || sceneChanged;
        if (!meshes.isEmpty()) {
            build(commands, built, meshes);
        }
        if (isFarSceneDue()) {
            structures.buildFarScene(commands, farPlacements(), origin);
            farSceneChanged = false;
            isFarSceneDue = false;
            lastFarBuild = now;
            farSceneBuilds++;
            // the first scene has stood in for what the far one has now
            sceneChanged = true;
        }
        if (sceneChanged) {
            structures.buildScene(commands, placements(), origin);
            sceneChanged = false;
            sceneBuilds++;
        }
    }

    private List<SectionMesher.Result> takeFinished() {
        List<SectionMesher.Result> taken = mesher.takeFinished(MAX_TRIANGLES_PER_FRAME / AccelerationStructures.TRIANGLES_PER_QUAD, MAX_BUILDS_PER_FRAME, this::isUrgent);
        int builds = buildsPerFrame(missing + waiting) - taken.size();
        if (framesSinceBuild >= FRAMES_APART && builds > 0) {
            int triangles = Math.min(builds * TRIANGLES_PER_BUILD, MAX_TRIANGLES_PER_FRAME);
            taken.addAll(mesher.takeFinished(triangles / AccelerationStructures.TRIANGLES_PER_QUAD, builds, result -> true));
        }
        if (!taken.isEmpty()) {
            framesSinceBuild = 0;
        }
        return taken;
    }

    /** Replaces the structures of {@code built} with ones made from the mesh at the same place in {@code meshes}. */
    private void build(VkCommandBuffer commands, List<Entry> built, List<SectionMesh> meshes) {
        // plants come after all the others
        List<SectionMesh> withPlants = new ArrayList<>(meshes);
        for (SectionMesh mesh : meshes) {
            withPlants.add(mesh.plants != null ? mesh.plants : SectionMesh.empty());
        }
        List<AccelerationStructures.@Nullable Section> sections = structures.build(commands, withPlants);
        for (int i = 0; i < built.size(); i++) {
            Entry entry = built.get(i);
            farSceneChanged = farSceneChanged || entry.isInFarScene || !entry.isNear;
            entry.releaseStructures();
            entry.section = sections.get(i);
            entry.plants = sections.get(meshes.size() + i);
            entry.isBuilt = true;
            if (looksMemory != null && entry.hasSurfaceData) {
                uploadLooks(entry, meshes.get(i));
            }
        }
        if (surfaces != null) {
            for (int i = 0; i < built.size(); i++) {
                Entry entry = built.get(i);
                if (!entry.hasSurfaceData) {
                    surfaces.remove(entry.key);
                    continue;
                }
                SectionSurfaces found = meshes.get(i).surfaces;
                surfaces.replace(commands, entry.key, found != null ? found : SectionSurfaces.EMPTY, entry.meshedChanges);
            }
        }
        sceneChanged = true;
        buildVersion++;
        lastBuild = now;
    }

    private void uploadLooks(Entry entry, SectionMesh mesh) {
        if (mesh.light == null) {
            return;
        }
        if (mesh.looks != null && mesh.sides != null && entry.section != null) {
            entry.looks = looksMemory.upload(mesh.looks.bytes(mesh.sides.length), DeviceMemory.STORAGE);
            mesh.looks.write(entry.looks.mapped, mesh.opaqueQuads, mesh.sides);
        }
        if (entry.hasStructures()) {
            entry.light = looksMemory.upload(SectionLooks.LIGHT_BYTES, DeviceMemory.STORAGE);
            writeLight(entry.light, mesh.light);
        }
    }

    /** What the scene of far land is built from: all that only casts shadows of the sun, which needs no more than its shape. */
    private List<AccelerationStructures.Placement> farPlacements() {
        List<AccelerationStructures.Placement> placements = new ArrayList<>();
        for (Entry entry : entries.values()) {
            entry.isInFarScene = entry.isWanted && !entry.isNear && entry.hasStructures();
            if (!entry.isInFarScene) {
                continue;
            }
            if (entry.section != null) {
                placements.add(new AccelerationStructures.Placement(entry.section, entry.origin, 0L, 0L, 0L, AccelerationStructures.MASK_TERRAIN));
            }
            if (entry.plants != null) {
                placements.add(new AccelerationStructures.Placement(entry.plants, entry.origin, 0L, 0L, 0L, AccelerationStructures.MASK_PLANTS));
            }
        }
        return placements;
    }

    /** Everything else, and what the scene of far land is to have but hasn't been built with yet. */
    private List<AccelerationStructures.Placement> placements() {
        List<AccelerationStructures.Placement> placements = new ArrayList<>();
        for (Entry entry : entries.values()) {
            entry.isInScene = entry.isWanted && entry.hasStructures() && (entry.isNear || !entry.isInFarScene);
            if (!entry.isInScene) {
                continue;
            }
            long light = entry.light == null ? 0L : entry.light.address;
            if (entry.section != null) {
                long lit = surfaces == null ? 0L : surfaces.address(entry.key);
                long looks = entry.looks == null ? 0L : entry.looks.address;
                placements.add(new AccelerationStructures.Placement(entry.section, entry.origin, lit, looks, light, AccelerationStructures.MASK_TERRAIN));
            }
            if (entry.plants != null) {
                placements.add(new AccelerationStructures.Placement(entry.plants, entry.origin, 0L, 0L, light, AccelerationStructures.MASK_PLANTS));
            }
        }
        return placements;
    }

    /** Call after {@link #record}, which can have added what a light was waiting for. */
    void updateReadiness() {
        hasSkipped = false;
        for (int i = 0; i < lights.size(); i++) {
            TracedLight traced = tracedLights.get(lights.get(i));
            traced.isReady = i < chosen && areBuilt(traced.sections);
        }
    }

    private boolean areBuilt(long[] sections) {
        for (long section : sections) {
            if (!isBuilt(section)) {
                return false;
            }
        }
        return true;
    }

    private boolean isBuilt(long section) {
        Entry entry = entries.get(section);
        return entry != null && entry.isBuilt;
    }

    /** Whether a section shows its blocks. True above and below the world, where there are none. */
    boolean isBuilt(int x, int y, int z) {
        return y < minSectionY || y > maxSectionY || isBuilt(SectionPos.asLong(x, y, z));
    }

    /** The same for reflections, which can only show a section that came with what it looks like. */
    boolean isBuiltWithLooks(int x, int y, int z) {
        if (y < minSectionY || y > maxSectionY) {
            return true;
        }
        Entry entry = entries.get(SectionPos.asLong(x, y, z));
        return entry != null && entry.isBuilt && (entry.hasSurfaceData || !entry.hasStructures());
    }

    /** Whether everything that the sun gets to is in the structure, as far as it can be: what is at the edge of the loaded world can't. */
    boolean hasAllInSun() {
        if (!sunSections.isSettled()) {
            return false;
        }
        // asked in every frame, and it only stops being so when a section goes, the sun gets to others or a chunk arrives
        if (allInSunVersion == buildVersion) {
            return true;
        }
        for (long section : sunSections.chosen()) {
            if (!isBuilt(section) && hasNeighbours(section)) {
                return false;
            }
        }
        allInSunVersion = buildVersion;
        return true;
    }

    /** See {@link RayTracing#missingAround}. */
    int missingAround(SectionPos middle, int radius) {
        int missing = 0;
        for (long section : SectionSelection.around(middle, radius, radius, minSectionY, maxSectionY)) {
            if (!isBuilt(section) && hasNeighbours(section)) {
                missing++;
            }
        }
        return missing;
    }

    /** Whether nothing is left to do until something changes. */
    boolean isSettled() {
        if (waiting != 0 || !sunSections.isSettled() || sceneChanged || isFarSceneOld() || structures.hasCompactionWaiting()) {
            return false;
        }
        for (Entry entry : entries.values()) {
            if (entry.isWanted && entry.isDirty && hasNeighbours(entry.key)
                    || entry.section != null && !entry.section.isFinalSize()
                    || entry.plants != null && !entry.plants.isFinalSize()) {
                return false;
            }
        }
        return true;
    }

    String describe() {
        int sections = 0;
        int empty = 0;
        int shadowsOnly = 0;
        int quads = 0;
        long structureBytes = 0;
        long builtBytes = 0;
        long shadingBytes = 0;
        long looksBytes = 0;
        for (Entry entry : entries.values()) {
            if (!entry.hasStructures()) {
                empty++;
            } else if (!entry.hasSurfaceData) {
                shadowsOnly++;
            }
            looksBytes += (entry.looks == null ? 0L : entry.looks.size) + (entry.light == null ? 0L : entry.light.size);
            for (AccelerationStructures.Section section : new AccelerationStructures.Section[] {entry.section, entry.plants}) {
                if (section != null) {
                    sections++;
                    quads += section.quads;
                    structureBytes += section.structureBytes();
                    builtBytes += section.builtSize;
                    shadingBytes += section.shadingBytes();
                }
            }
        }
        int ready = 0;
        for (RaytracedLight light : lights) {
            if (isReady(light)) {
                ready++;
            }
        }
        return "lights=" + ready + "/" + lights.size() + " sections=" + sections + " empty=" + empty
                + (collectsSurfaceData() ? " shadowsOnly=" + shadowsOnly : "") + " quads=" + quads
                + " structures=" + structureBytes / 1024 + " KB (before compaction " + builtBytes / 1024 + " KB) shading=" + shadingBytes / 1024
                + " KB" + (looksMemory == null ? "" : " looks=" + looksBytes / 1024 + " KB") + " meshed=" + mesher.meshed() + " averageMesh=" + "%.2f".formatted(mesher.averageMilliseconds()) + " ms sceneBuilds=" + sceneBuilds
                + (farSceneBuilds > 1 ? " farSceneBuilds=" + farSceneBuilds : "");
    }

    @Override
    public void close() {
        for (Entry entry : entries.values()) {
            entry.release();
        }
        entries.clear();
        mesher.close();
    }
}
