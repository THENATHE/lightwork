package com.thenathe.vibrancyvulkanized.rt;

import com.thenathe.headroom.culling.LeafCulling;
import com.thenathe.headroom.culling.LeafMode;
import com.thenathe.headroom.vulkan.DeviceMemory;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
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
import net.typho.vibrancy.storage.RaytracedLight;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * The terrain that lights can reach, in one level. A section is meshed when the first light reaches it and again when its
 * blocks change, and dropped some time after the last light has gone. With {@link TracedSurfaces} the terrain around the
 * camera is there too, for global illumination, and so it is for rays to the sun.
 */
final class TracedTerrain implements AutoCloseable {
    /** In generated land 27 to 97 KB each were measured, so this is 30 to 100 MB. Lights that don't fit keep their shadow maps. */
    static final int MAX_SECTIONS = 1024;

    /** Meshes the threads are given at once, so that new changes don't wait behind a long queue. */
    private static final int MAX_WAITING = 8 * SectionMesher.THREADS;
    /** What the graphics card builds structures from in one frame. Its work goes by triangles, and a section can have a few or thousands. */
    private static final int MAX_TRIANGLES_PER_FRAME = 24_000;
    /** With next to no triangles each still has its own structures. */
    private static final int MAX_BUILDS_PER_FRAME = 32;
    /** How much further, as a multiple of its margin, the sections around a light that moves are built. */
    private static final int LOOKAHEAD = 5;
    /** Each is close to twelve thousand lookups on the render thread. */
    private static final int MAX_LIGHT_READS_PER_FRAME = 3;
    private static final long KEEP_UNUSED = TimeUnit.SECONDS.toNanos(10);
    private static final long KEEP_SCRATCH = TimeUnit.SECONDS.toNanos(5);
    /** How often to look for sections that nothing needs any more. */
    private static final long CLEANUP_INTERVAL = TimeUnit.MILLISECONDS.toNanos(250);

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
        long version;
        long lastWanted;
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
            if (section != null) {
                section.release();
            }
            if (plants != null) {
                plants.release();
            }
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

    /** Also has the lights that didn't fit, so that their sections aren't worked out again every time. */
    private Map<RaytracedLight, TracedLight> tracedLights = new IdentityHashMap<>();
    private List<RaytracedLight> lights = List.of();
    private int chosen;
    private @Nullable SectionPos center;
    private boolean isSunlit;

    private int waiting;
    /** Whether any section could need a mesh that nobody has asked for. Saves going through all of them in every frame. */
    private boolean mayNeedMeshes = true;
    private boolean mayNeedLight;
    private long lastCleanup;
    private long lastVersion;
    private boolean sceneChanged = true;
    private boolean hasSkipped;
    private int sectionLimit = MAX_SECTIONS;
    private long buildVersion;
    private long now = System.nanoTime();
    private long lastBuild = now;
    private int sceneBuilds;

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
    }

    /** Whether it belongs to another level, or to resources that have been replaced. */
    boolean isOutdated(Minecraft client) {
        return !inputs.equals(MeshInputs.of(client));
    }

    /** Changes whenever {@link #isBuilt} does. */
    long buildVersion() {
        return buildVersion;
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
     * around that. Returns whether anything is different from the last time.
     */
    boolean select(List<RaytracedLight> nearest, SectionPos camera, boolean isSunlit) {
        SectionPos center = surfaces == null && looksMemory == null && !isSunlit ? null : camera;
        if (Objects.equals(center, this.center) && isSunlit == this.isSunlit && areSameLights(nearest)) {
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

        long[] around = center == null ? new long[0] : around(center, isSunlit);
        SectionSelection.Selection selection = SectionSelection.choose(reachedByLight, MAX_SECTIONS, around);
        this.center = center;
        this.isSunlit = isSunlit;
        sectionLimit = MAX_SECTIONS + around.length;
        tracedLights = traced;
        lights = nearest;
        chosen = selection.lights();

        for (LongIterator keys = selection.sections().iterator(); keys.hasNext(); ) {
            long key = keys.nextLong();
            if (!entries.containsKey(key)) {
                entries.put(key, new Entry(key));
            }
        }
        for (Entry entry : entries.values()) {
            boolean isWanted = selection.sections().contains(entry.key);
            if (entry.isWanted != isWanted) {
                entry.isWanted = isWanted;
                mayNeedMeshes = true;
                entry.lastWanted = now;
                sceneChanged = sceneChanged || entry.hasStructures();
            }
        }
        return true;
    }

    /** What global illumination, or the sun and reflections, need around the camera, whichever is more. */
    private long[] around(SectionPos center, boolean isSunlit) {
        int horizontal = surfaces == null ? 0 : TracedSurfaces.RADIUS + 1;
        int vertical = surfaces == null ? 0 : TracedSurfaces.RADIUS_Y + 1;
        if (isSunlit || looksMemory != null) {
            horizontal = Math.max(horizontal, SunCoverage.RADIUS);
            vertical = Math.max(vertical, SunCoverage.RADIUS_Y);
        }
        return SectionSelection.around(center, horizontal, vertical, minSectionY, maxSectionY);
    }

    private boolean areSameLights(List<RaytracedLight> nearest) {
        if (nearest.size() != lights.size()) {
            return false;
        }
        for (int i = 0; i < nearest.size(); i++) {
            if (nearest.get(i) != lights.get(i) || !tracedLights.get(lights.get(i)).isAround(lights.get(i))) {
                return false;
            }
        }
        return true;
    }

    void blockChanged(BlockPos pos) {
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
        // also for sections that were waiting for their neighbours
        mayNeedMeshes = true;
        for (Entry entry : entries.values()) {
            if (Math.abs(SectionPos.x(entry.key) - chunkX) <= 1 && Math.abs(SectionPos.z(entry.key) - chunkZ) <= 1) {
                entry.isDirty = true;
            }
        }
    }

    void lightChanged(long section) {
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
    }

    /** Asks for the meshes that are missing. Returns whether {@link #record} has something to do or a light may have become ready. */
    boolean update() {
        now = System.nanoTime();
        dropUnused();
        requestMeshes();
        updateLight();
        if (now - lastBuild > KEEP_SCRATCH) {
            structures.releaseScratch();
        }
        return hasSkipped || needsRecording();
    }

    boolean needsRecording() {
        return sceneChanged || mesher.hasFinished() || structures.hasCompactionWaiting();
    }

    private void dropUnused() {
        boolean isFull = entries.size() > sectionLimit;
        if (!isFull && now - lastCleanup < CLEANUP_INTERVAL) {
            return;
        }
        lastCleanup = now;
        entries.values().removeIf(entry -> {
            if (!level.getChunkSource().hasChunk(SectionPos.x(entry.key), SectionPos.z(entry.key))) {
                sceneChanged = sceneChanged || entry.isWanted && entry.hasStructures();
                release(entry);
                return !entry.isWanted;
            }
            if (!entry.isWanted && (isFull || now - entry.lastWanted > KEEP_UNUSED)) {
                release(entry);
                return true;
            }
            return false;
        });
    }

    private void release(Entry entry) {
        if (entry.isBuilt) {
            buildVersion++;
        }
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
        List<Entry> due = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.isWanted && entry.isDirty && !entry.isWaiting && hasNeighbours(entry.key)) {
                due.add(entry);
            }
        }
        if (due.isEmpty()) {
            mayNeedMeshes = false;
            return;
        }

        // changes to what already casts shadows first, then the surroundings of the nearest light
        BlockPos center = this.center != null ? this.center.center() : lights.isEmpty() ? BlockPos.ZERO : lights.getFirst().pos;
        RenderRegionCache regions = new RenderRegionCache();
        due.removeIf(this::skipAir);
        due.sort(Comparator.comparing((Entry entry) -> !entry.isBuilt).thenComparingDouble(entry -> entry.origin.offset(8, 8, 8).distSqr(center)));
        for (Entry entry : due.subList(0, Math.min(due.size(), MAX_WAITING - waiting))) {
            entry.isDirty = false;
            entry.isWaiting = true;
            // never the same twice, as an entry can be dropped and come back while its mesh is being made
            entry.version = ++lastVersion;
            entry.meshedChanges = entry.changes;
            entry.changes = null;
            waiting++;
            mesher.submit(entry.key, entry.version, regions.createRegion(level, entry.key));
        }
    }

    /** A section without blocks needs no mesh. Returns whether that is the case. */
    private boolean skipAir(Entry entry) {
        LevelChunk chunk = level.getChunk(SectionPos.x(entry.key), SectionPos.z(entry.key));
        if (!chunk.getSection(chunk.getSectionIndexFromSectionY(SectionPos.y(entry.key))).hasOnlyAir()) {
            return false;
        }
        sceneChanged = sceneChanged || entry.hasStructures();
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
        sceneChanged = structures.compact(commands) || sceneChanged;

        List<Entry> built = new ArrayList<>();
        List<SectionMesh> meshes = new ArrayList<>();
        for (SectionMesher.Result result : mesher.takeFinished(MAX_TRIANGLES_PER_FRAME / AccelerationStructures.TRIANGLES_PER_QUAD, MAX_BUILDS_PER_FRAME)) {
            Entry entry = entries.get(result.section());
            waiting--;
            if (entry == null || entry.version != result.version()) {
                result.mesh().free();
                continue;
            }
            entry.isWaiting = false;
            // it can have changed in the meantime
            mayNeedMeshes = mayNeedMeshes || entry.isDirty;
            built.add(entry);
            meshes.add(result.mesh());
        }
        if (!meshes.isEmpty()) {
            build(commands, built, meshes);
        }
        if (sceneChanged) {
            structures.buildScene(commands, placements(), origin);
            sceneChanged = false;
            sceneBuilds++;
        }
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
            entry.releaseStructures();
            entry.section = sections.get(i);
            entry.plants = sections.get(meshes.size() + i);
            entry.isBuilt = true;
            if (looksMemory != null) {
                uploadLooks(entry, meshes.get(i));
            }
        }
        if (surfaces != null) {
            for (int i = 0; i < built.size(); i++) {
                Entry entry = built.get(i);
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

    private List<AccelerationStructures.Placement> placements() {
        List<AccelerationStructures.Placement> placements = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (!entry.isWanted) {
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

    /** Whether nothing is left to do until something changes. */
    boolean isSettled() {
        if (waiting != 0 || sceneChanged || structures.hasCompactionWaiting()) {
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
        int quads = 0;
        long structureBytes = 0;
        long builtBytes = 0;
        long shadingBytes = 0;
        long looksBytes = 0;
        for (Entry entry : entries.values()) {
            if (!entry.hasStructures()) {
                empty++;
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
        return "lights=" + ready + "/" + lights.size() + " sections=" + sections + " empty=" + empty + " quads=" + quads
                + " structures=" + structureBytes / 1024 + " KB (before compaction " + builtBytes / 1024 + " KB) shading=" + shadingBytes / 1024
                + " KB" + (looksMemory == null ? "" : " looks=" + looksBytes / 1024 + " KB") + " meshed=" + mesher.meshed() + " averageMesh=" + "%.2f".formatted(mesher.averageMilliseconds()) + " ms sceneBuilds=" + sceneBuilds;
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
