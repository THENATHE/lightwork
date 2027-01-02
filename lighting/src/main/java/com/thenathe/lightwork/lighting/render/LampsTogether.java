package com.thenathe.lightwork.lighting.render;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.api.FrameWork;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.engine.vulkan.CoarseShading;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.dynamic.DynamicLight;
import com.thenathe.lightwork.lighting.rt.LampTable;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.rt.RayTracingSupport;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.storage.SharedShadows;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Function;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Lights terrain, water and entities with all lamps in one go. The shader looks up which lamps reach a place in a
 * {@link LampGrid}, so what is drawn comes once, however many lamps there are. Lamps that move are drawn in the same way
 * by {@link MovingLamps}.
 *
 * <p>It is also where the shadows of lamps take their part of the game's own light ({@code lamp_shade.glsl}). On terrain that is
 * the same draw. Mobs need one more, before any light, which blends in another way.
 *
 * <p>Whether a lamp is seen comes from {@link LampRays} for what is solid. Water and glass send rays of their own, and so does
 * everything where a lamp has hardware rays or while the pass for the others can't be drawn ({@link LampShadows}).
 */
final class LampsTogether {
    /** By their place, so that the order stays the same when a lamp comes or goes, as with every chunk that does. */
    private static final Comparator<RaytracedLight> BY_PLACE = Comparator.comparingLong(light -> light.pos.asLong());
    /**
     * Those that need a slot, then those that can do without, and at the end the lamps that share the slot of another. In
     * each of the three: lamps by their place, then what only casts shadows, the nearest first. Those add nothing, and the
     * slots may run out.
     */
    private static final Comparator<RaytracedLight> IN_ORDER = Comparator.comparing(BlockLightRenderer::sharesShadows)
            .thenComparing(light -> !needsSlot(light))
            .thenComparing(RaytracedLight::castsOnly)
            .thenComparingDouble(light -> light.castsOnly() ? light.distanceSquared : 0.0)
            .thenComparing(BY_PLACE);
    /** A lamp that is new within this many blocks of the camera shines in the same frame, see {@link #sorting}. */
    private static final double CLOSE = 24.0;
    /** See {@code lamp_grid.glsl}. */
    static final int LAMP_BYTES = 64;
    /** See {@code lamp_answers.glsl}. */
    static final int SLOT_IS_NEW = 256;
    /** Added to how often the lamps' pass was halved, for the shader: the pixels of a texel share one answer. */
    static final int TEXELS_SHARE = 4;
    /** Above that and what {@link MovingLamps} has there for mobs: how many pixels to each side a soft edge looks, 0 without soft edges. */
    private static final int SOFT_STEP_SHIFT = MovingLamps.HIDDEN_LAMPS_SHIFT + MovingLamps.HIDDEN_LAMPS;
    /** Above the slot and its mark: how far the nearest mob is from the lamp, in quarters of a block (lamp_grid.glsl). */
    static final int MOVERS_FROM_SHIFT = 9;
    static final int MOVERS_FROM_MOST = 127;
    /** Above that: how much of its shadows the lamp casts, in 255ths (lamp_grid.glsl). */
    static final int SHADOWS_SHIFT = 16;
    static final int SHADOWS_MOST = 255;
    /** Above that: which group of lamps it shares its rays with, 0 for none (lamp_answers.glsl). */
    static final int GROUP_SHIFT = 24;
    private static final int GROUPS_TOLD_APART = 255;
    /** What {@link #putLight} takes of all this: a lamp that shares its shadows has other things in the bits between. */
    static final int SLOT_AND_SHADOWS = 0xFF00FF;
    /** For a lamp that shares its block with others, which stand closer to it than anything else can. */
    private static final float CLOSER_SHADE = 0.6F;
    /** For a lamp that shares its shadows, where others have nothing (lamp_grid.glsl). */
    private static final int IS_SHARED = 1 << 31;
    private static final int CLOSED_SHIFT = 8;
    private static final int AXIS_SHIFT = 14;
    private static final int UPWARDS_SHIFT = 24;
    private static final int TRACED_LIGHT_SHIFT = 8;
    private static final Executor SORTER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Lightwork lighting lamp grid");
        thread.setDaemon(true);
        return thread;
    });
    static final GridRays.Movers NO_MOVERS = new GridRays.Movers(0L, 0.0F);
    /** How wide the place is, in blocks, that no mob may be in for a light to have shadows of mobs. */
    private static final double INSIDE = 0.1;
    private static final int SECTION_MASK_INTS = RenderRegion.REGION_SIZE / Integer.SIZE;

    private static final BindGroupLayout LISTS_LAYOUT = startLayout().build();
    private static final BindGroupLayout TRACED_LAYOUT = startLayout()
            .withUniform("u_TransmissionTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();
    private static final BindGroupLayout TRANSMISSION_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_TransmissionTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();
    private static final BindGroupLayout ANSWERS_LAYOUT = startLayout()
            .withUniform("u_LampAnswers", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    /** What the device can bind for one shader, unsigned. Set by hand only to try out the way without. */
    private static final Supplier<Integer> MOST_TEXTURES = Suppliers.memoize(() -> Integer.getInteger("lightwork.lighting.debug.maxTextures", RayTracingSupport.maxSamplersPerStage()));

    private final ShadowMapProvider shadowMaps;
    private LampGrid grid = new LampGrid();

    /** The lamps in the grid, by the number they have in there. All that have a map are, so that turning around doesn't change it. */
    private Map<RaytracedLight, Integer> numbers = new IdentityHashMap<>();
    /** What {@link #sorting} goes by, or the grid if nothing is being sorted. */
    private int gridVersion = -1;
    /**
     * The lamps sorted anew after some came or went, on a thread of its own: with hundreds of lamps that takes longer than
     * a frame has to spare, and in a flight past them it happens several times a second. Until it is done the lamps are
     * drawn by the grid before, without those that are new; that is a frame or two. A new one close to the camera is
     * waited for, as the player has just placed it.
     */
    private @Nullable CompletableFuture<Sorted> sorting;

    /** Those that are drawn in this frame. */
    private final List<RaytracedLight> drawn = new ArrayList<>();
    /** The sections they reach, a bit for each. */
    private final Map<RenderRegion, int[]> litSections = new IdentityHashMap<>();
    private boolean isActive;

    /** Those and the lights that only cast shadows. */
    private final List<RaytracedLight> shading = new ArrayList<>();
    /** Whether shadows are in the game's own light as well. */
    private boolean isShading;
    /** Where hardware rays find the lamps, null while none of them has those. */
    private @Nullable LampTable traced;

    /** Sends the shadow rays of all lamps for solid terrain, where it can. */
    private final LampRays rays = LampRays.ofLamps();
    /** Which part of what the rays find is each lamp's, by the number it has in the grid. See {@link LampSlots}. */
    private int[] slots = new int[0];
    /** Which group each lamp of the grid shares its rays with, by its number, and all groups with those that are alone. */
    private int[] groups = new int[0];
    private List<List<RaytracedLight>> grouped = List.of();
    private int groupedWithin = 1;
    private int gridBuilds;
    /** The lamps that the rays of the frame before were sent for. */
    private final Set<RaytracedLight> hadRays = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Whether solid terrain is lit once {@link #sendRays} has sent the rays for it. */
    private boolean waitsForRays;
    /** What the rays of this frame found, null where the lamps' shader sends its own. */
    private @Nullable GpuTextureView answers;
    /** How many times a pixel's place on screen is halved to find its answer ("Torch shadow resolution"). */
    private int answersHalvings;

    /** The driver doesn't take the shaders, not even without hardware rays, relief and shine. */
    private static boolean isBroken;

    private @Nullable GpuBuffer lamps;
    private @Nullable GpuBuffer cells;
    private @Nullable GpuBuffer lists;
    private ByteBuffer staging = MemoryUtil.memAlloc(1 << 14);

    LampsTogether(ShadowMapProvider shadowMaps) {
        this.shadowMaps = shadowMaps;
    }

    private static BindGroupLayout.Builder startLayout() {
        return BindGroupLayout.builder()
                .withUniform("u_Lamps", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
                .withUniform("u_LampCells", UniformType.TEXEL_BUFFER, GpuFormat.RG32_UINT)
                .withUniform("u_LampLists", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT);
    }

    /** For a shader that needs nothing but the lamps and which of them reach a place. */
    static BindGroupLayout getListsLayout() {
        return LISTS_LAYOUT;
    }

    /** For the shader that reads what {@link LampRays} found. */
    static BindGroupLayout getAnswersLayout() {
        return ANSWERS_LAYOUT;
    }

    /** For a shader that sends hardware rays to the lamps that have those. */
    static BindGroupLayout getTracedLayout() {
        return TRACED_LAYOUT;
    }

    /** Only what hardware rays look up about the blocks on their way, for a pass that has the lamps already. */
    static BindGroupLayout getTransmissionLayout() {
        return TRANSMISSION_LAYOUT;
    }

    static void bindTransmission(RenderPass pass) {
        pass.setUniform("u_TransmissionTex", Minecraft.getInstance().getTextureManager().getTexture(Lighting.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    /** Outside of render passes, once it is known which lamps have hardware rays in this frame. */
    void prepare(List<RaytracedLight> visible, LightFrame frame) {
        startFrame();

        if (isBroken || !isWithinLimits(LightPipelines.lampsTogether(null, false, false, wantsShade(), LampShadows.GRID_RAYS, false))) {
            return;
        }

        boolean isAnyTraced = false;

        for (RaytracedLight light : visible) {
            if (light instanceof DynamicLight || !shadowMaps.isReady(light)) {
                continue;
            }

            shading.add(light);
            isAnyTraced |= BlockLightRenderer.isTraced(light);

            if (!light.castsOnly()) {
                drawn.add(light);
            }
        }

        if (shading.isEmpty() || !updateGrid(frame.camera)) {
            return;
        }

        leaveOutUnsorted();
        traced = isAnyTraced ? RayTracing.lampTable() : null;
        isShading = wantsShade();
        writeLamps(frame);
        shading.forEach(this::addLitSections);
        isActive = true;
        waitsForRays = rays.canDraw(traced) && allHaveSlots()
                && isWithinLimits(LightPipelines.lampsTogether(null, false, false, isShading, LampShadows.SOFTENED_ANSWERS, false));
    }

    /** Whether the rays of every lamp that is drawn have a place in what {@link LampRays} finds. */
    private boolean allHaveSlots() {
        for (RaytracedLight light : shading) {
            // one that casts no shadow has no answer to read
            if (slots[numbers.get(light)] == LampSlots.NONE && light.getLimitFade() > 0.0F && needsSlot(light)) {
                return false;
            }
        }

        return true;
    }

    /** Glowstone and the like can do without their shadows, and a lamp that shares those has none to itself. */
    private static boolean needsSlot(RaytracedLight light) {
        return light.isForLamps() || !light.castsOnly() && !BlockLightRenderer.sharesShadows(light);
    }

    /**
     * Whether solid terrain is lit later in this frame than usual: once the solid world is drawn and {@link #sendRays}
     * has sent the lamps' rays from its depth.
     */
    boolean waitsForRays() {
        return waitsForRays;
    }

    /** Whether solid mobs are lit then too, as the rays are sent from what is seen of them as well ("Mobs share torch rays"). */
    boolean litMobsWait() {
        return waitsForRays && GridRays.torchShadows().mobsRead();
    }

    /** Outside of render passes, once the solid world is in {@code target}. */
    void sendRays(RenderTarget target, LightFrame frame) {
        if (!waitsForRays || lamps == null || cells == null || lists == null) {
            return;
        }

        answers = rays.draw(target, frame, lamps, cells, lists, grid.getShift(), 0, traced, SurfaceShading.variant(false).isEmpty());
        answersHalvings = answers == null ? 0 : GridRays.torchShadows().halvings();

        if (answers != null) {
            shading.stream().filter(light -> !hadRays.contains(light) && !BlockLightRenderer.sharesShadows(light)).forEach(light -> FrameWork.count(FrameWork.Kind.LAMPS_WITH_ALL_RAYS, 1));
            hadRays.clear();
            hadRays.addAll(shading);
        }
    }

    /** How many frames had the lamps' rays sent in a pass of their own, for tests. */
    int framesWithRays() {
        return rays.framesDrawn();
    }

    /** How often the lamps were sorted into their grid again, and in how many frames no ray's answer could be kept, for tests. */
    int[] rebuilds() {
        return new int[] {gridBuilds, rays.framesWithoutBefore()};
    }

    private void startFrame() {
        if (answers == null) {
            // a frame went by without them
            rays.forget();
            hadRays.clear();
        }

        answers = null;
        waitsForRays = false;
        drawn.clear();
        shading.clear();
        litSections.clear();
        isActive = false;
        isShading = false;
        traced = null;
    }

    /** Whether shadows of lamps are drawn in the game's own light. */
    static boolean wantsShade() {
        return LightingSettings.shadowDarkness > 0.0F;
    }

    /**
     * Vulkan only promises 16 textures in a shader. A driver doesn't have to refuse one with too many, so it can't be left to that.
     */
    static boolean isWithinLimits(RenderPipeline pipeline) {
        int textures = 0;

        for (BindGroupLayout layout : pipeline.getBindGroupLayouts()) {
            for (var uniform : layout.uniforms()) {
                // buffers that are read by texel count as well
                if (uniform.type() == UniformType.COMBINED_IMAGE_SAMPLER || uniform.type() == UniformType.TEXEL_BUFFER) {
                    textures++;
                }
            }
        }

        return Integer.compareUnsigned(textures, MOST_TEXTURES.get()) <= 0;
    }

    /** Returns false if the device can't have buffers that large. */
    private boolean updateGrid(CameraTransform camera) {
        takeSorted();

        if (sorting == null && (gridVersion != shadowMaps.getSolidChanges() || haveGroupsChanged(camera))) {
            List<RaytracedLight> ready = new ArrayList<>();
            shadowMaps.forEachReady(ready::add);
            gridVersion = shadowMaps.getSolidChanges();
            sort(ready);
        }

        return fits();
    }

    /** Lamps in a grid, with their numbers and slots there and the slots they had before. */
    private record Sorted(LampGrid grid, Map<RaytracedLight, Integer> numbers, int[] slots, int[] slotsBefore, int[] groups) {
    }

    /** The lamps in the groups that share their rays, without those that move. */
    private List<List<RaytracedLight>> group(List<RaytracedLight> still) {
        ClientLevel level = Minecraft.getInstance().level;

        if (level == null || groupedWithin <= 1) {
            return still.stream().map(List::of).toList();
        }

        List<LampGroups.Lamp> places = new ArrayList<>(still.size());

        for (RaytracedLight light : still) {
            places.add(new LampGroups.Lamp(placeOf(light), light.level(), sharingOf(light, level)));
        }

        List<List<Integer>> numbered = LampGroups.of(places, groupedWithin, (from, to) -> LampGroups.isClear(level, from, to));
        List<List<RaytracedLight>> groups = new ArrayList<>(numbered.size());

        for (List<Integer> group : numbered) {
            // most lamps stand alone
            groups.add(group.size() == 1 ? List.of(still.get(group.getFirst())) : group.stream().map(still::get).toList());
        }

        return groups;
    }

    private static Vec3 placeOf(RaytracedLight light) {
        return new Vec3(light.x, light.y, light.z);
    }

    private static LampGroups.Sharing sharingOf(RaytracedLight light, ClientLevel level) {
        BlockPos place = BlockPos.containing(light.x, light.y, light.z);

        // the point that a wall of lamps has its shadows from stands for all of them already, and keeps its place in the order
        if (light.isForLamps() || level.getBlockState(place).isCollisionShapeFullBlock(level, place)) {
            return LampGroups.Sharing.WITH_NONE;
        }

        return light.castsOnly() ? LampGroups.Sharing.WITH_SHADOWS_ONLY : LampGroups.Sharing.WITH_LAMPS;
    }

    /** Whether the player chose another size for them, or a block has changed that some lamps now see one another past, or no longer do. */
    private boolean haveGroupsChanged(CameraTransform camera) {
        int within = GridRays.torchShadows().sharedWithin();

        if (within != groupedWithin) {
            groupedWithin = within;
            return true;
        }

        GridRays.Refresh refresh = GridRays.refresh();

        if (within <= 1 || refresh.changedReach() < 0.0F) {
            return false;
        }

        Vec3 changed = new Vec3(camera.intX + refresh.changedX(), camera.intY + refresh.changedY(), camera.intZ + refresh.changedZ());
        List<List<RaytracedLight>> near = new ArrayList<>();
        List<RaytracedLight> lights = new ArrayList<>();

        // the cubes that groups are made in have nothing to do with each other, so only those near the change are made again
        for (List<RaytracedLight> group : grouped) {
            if (LampGroups.canChange(placeOf(group.getFirst()), within, changed, refresh.changedReach())) {
                near.add(group);
                lights.addAll(group);
            }
        }

        return !lights.isEmpty() && !group(lights).equals(near);
    }

    private void sort(List<RaytracedLight> lights) {
        List<int[]> cellsOfLamps = new ArrayList<>();
        Map<RaytracedLight, Integer> newNumbers = new IdentityHashMap<>();
        IntArrayList slotsBefore = new IntArrayList();
        IntArrayList newGroups = new IntArrayList();
        // without any there is nothing to draw by in the meantime
        boolean isUrgent = numbers.isEmpty();

        // those that need a slot before those that can do without, and at the end the lamps that share the slot of another
        List<RaytracedLight> inOrder = new ArrayList<>(lights);
        inOrder.removeIf(light -> light instanceof DynamicLight);
        inOrder.sort(IN_ORDER);
        int certain = (int) inOrder.stream().filter(LampsTogether::needsSlot).count();
        int withSlots = (int) inOrder.stream().filter(light -> !BlockLightRenderer.sharesShadows(light)).count();
        grouped = group(inOrder);

        // by their groups, so that those of one follow each other in every list
        for (int group = 0; group < grouped.size(); group++) {
            List<RaytracedLight> together = grouped.get(group);

            for (RaytracedLight light : together) {
                Integer number = numbers.get(light);
                newNumbers.put(light, newNumbers.size());
                newGroups.add(together.size() > 1 ? group % GROUPS_TOLD_APART + 1 : 0);
                slotsBefore.add(number == null ? LampSlots.NONE : slots[number]);
                cellsOfLamps.add(light.getLampCells());
                isUrgent |= number == null && light.distanceSquared <= CLOSE * CLOSE;
            }
        }

        sorting = CompletableFuture.supplyAsync(() -> {
            LampGrid sorted = new LampGrid();
            sorted.build(cellsOfLamps);
            int[] before = slotsBefore.toIntArray();
            int[] assigned = LampSlots.assign(cellsOfLamps.subList(0, withSlots), Arrays.copyOf(before, withSlots), certain);
            int[] slotsOfAll = Arrays.copyOf(assigned, before.length);
            Arrays.fill(slotsOfAll, withSlots, before.length, LampSlots.NONE);
            return new Sorted(sorted, newNumbers, slotsOfAll, before, newGroups.toIntArray());
        }, SORTER);

        if (isUrgent) {
            sorting.join();
            takeSorted();
        }
    }

    private void takeSorted() {
        if (sorting == null || !sorting.isDone()) {
            return;
        }

        Sorted sorted = sorting.join();
        sorting = null;
        grid = sorted.grid;
        numbers = sorted.numbers;
        slots = sorted.slots;
        groups = sorted.groups;
        // A lamp that comes or goes, as with every chunk that does, leaves the others their slots. What the rays found
        // stays true for those, and only a lamp with another slot than before has all of its rays sent again.
        hadRays.removeIf(light -> {
            Integer number = numbers.get(light);
            return number == null || slots[number] != sorted.slotsBefore[number];
        });
        gridBuilds++;
        FrameWork.count(FrameWork.Kind.LAMP_GRIDS_BUILT, 1);
        FrameWork.count(FrameWork.Kind.LAMP_GRID_ENTRIES, grid.getListsLength());

        if (fits()) {
            cells = write(cells, "Lamp cells", grid.getTable(), grid.getTable().length);
            lists = write(lists, "Lamp lists", grid.getLists(), grid.getListsLength());
        }
    }

    /** Lamps that came after the ones in the grid were sorted have no number yet. */
    private void leaveOutUnsorted() {
        drawn.removeIf(light -> !numbers.containsKey(light));
        shading.removeIf(light -> !numbers.containsKey(light));
    }

    private boolean fits() {
        int most = RenderSystem.getDevice().getDeviceInfo().limits().maxTexelBufferElements();
        return grid.getTable().length / 2 <= most && grid.getListsLength() <= most;
    }

    private void writeLamps(LightFrame frame) {
        int size = numbers.size() * LAMP_BYTES;
        ByteBuffer data = staging(size);
        MemoryUtil.memSet(data, 0);

        for (RaytracedLight light : shading) {
            Vector3f color = light.color(frame, 1.0F);
            boolean hasRays = traced != null && traced.numbers().containsKey(light) && BlockLightRenderer.isTraced(light);
            GridRays.Movers movers = moversAround(light);

            data.position(numbers.get(light) * LAMP_BYTES);
            data.putFloat((float) (light.x - frame.camera.intX)).putFloat((float) (light.y - frame.camera.intY)).putFloat((float) (light.z - frame.camera.intZ));
            data.putFloat(light.info.radius());
            // the room around the lamp that its shader sends no grid ray from, or the box of one that shares its block with others
            int clear = light.ownBox();

            if (clear == LampBox.WHOLE_BLOCK && GridRays.inUse()) {
                clear = GridRays.clearAround(Mth.floor(light.x), Mth.floor(light.y), Mth.floor(light.z));
            }

            // as lamp_answers.glsl reads it: the slot, counted from 1, and whether the frame before has nothing of the lamp
            // which ways from the lamp a mob is, and how far: a ray from elsewhere or from nearer looks at no mob's box
            int nearest = Math.clamp((int) (movers.nearest() * 4.0F), 0, MOVERS_FROM_MOST);
            // and how much of its shadows it casts: none past "Most torch shadows", or without a slot for its answers
            boolean hasAnswers = slots[numbers.get(light)] != LampSlots.NONE || !light.castsOnly();
            int shadows = hasAnswers ? Math.round(Math.clamp(light.getLimitFade(), 0.0F, 1.0F) * SHADOWS_MOST) : 0;
            int slot = slots[numbers.get(light)] + 1 | (hadRays.contains(light) ? 0 : SLOT_IS_NEW) | nearest << MOVERS_FROM_SHIFT | shadows << SHADOWS_SHIFT
                    | groups[numbers.get(light)] << GROUP_SHIFT;
            // the game's light takes the shadows of lamps from the lamps themselves
            float shade = light.isForLamps() ? 0.0F : light.getLimitFade();
            int read = BlockLightRenderer.sharesShadows(light) ? sharedSlots(light.getSharedShadows()) | shadows << SHADOWS_SHIFT : slot & SLOT_AND_SHADOWS;
            putLight(data, color, light.ownBox() == LampBox.WHOLE_BLOCK ? 0.0F : CLOSER_SHADE, light.level(), shade, read);
            boolean isInMob = light.castsOnly() && movers == NO_MOVERS;
            // all that hardware rays add for one that only casts are the mobs
            hasRays &= !isInMob || light.isForLamps();
            data.putInt(hasRays ? raysOf(light, traced, isInMob) : RayTracing.lampFlagsWithoutRays()).putInt(0).putInt(0).putInt(0);
            data.putInt(clear).putInt(slot);
            data.putInt((int) movers.directions()).putInt((int) (movers.directions() >>> 32));
        }

        lamps = write(lamps, "Lamps", data.rewind());
    }

    /** What {@code readLampRays} in lamp_grid.glsl has of a lamp with hardware rays. */
    static int raysOf(RaytracedLight light, LampTable table, boolean isInMob) {
        return BlockLightRenderer.rayFlagsOf(light, isInMob) | table.numbers().get(light) << TRACED_LIGHT_SHIFT;
    }

    /** Where the lamps' shader finds the shadows of a lamp that shares them, for {@code lampSlotOf} in lamp_grid.glsl. */
    private int sharedSlots(SharedShadows shared) {
        int slot = slotOf(shared.light());
        int upwards = slotOf(shared.upwards());
        int closed = shared.closedSides();

        // what isn't there is out of sight, and so is all that a lamp would light on that side
        if (shared.axis() < 0) {
            closed = slot == LampSlots.NONE ? LampPatches.ALL_SIDES : closed;
        } else {
            closed |= slot == LampSlots.NONE ? 1 << shared.axis() * 2 : 0;
            closed |= upwards == LampSlots.NONE ? 2 << shared.axis() * 2 : 0;
        }

        return IS_SHARED | slot + 1 | closed << CLOSED_SHIFT | shared.axis() + 1 << AXIS_SHIFT | upwards + 1 << UPWARDS_SHIFT;
    }

    private int slotOf(@Nullable RaytracedLight light) {
        Integer number = light != null && light.isVisibleIn(BlockLightRenderer.getFrame()) ? numbers.get(light) : null;
        return number == null ? LampSlots.NONE : slots[number];
    }

    /**
     * Which mobs can be in the way of a lamp. For the light of a block that is only a point in front of it here, a mob that
     * stands on the block is around that point, and would keep the light from everything. The block itself is wider than its feet.
     */
    private static GridRays.Movers moversAround(RaytracedLight light) {
        if (!GridRays.inUse()) {
            return NO_MOVERS;
        }

        GridRays.Movers movers = GridRays.moversSeenFrom(light.x, light.y, light.z, RayTracing.isActive());
        boolean isAnyClose = movers.directions() != 0L && movers.nearest() <= 0.0F;
        return light.castsOnly() && isAnyClose && isInMob(light) ? NO_MOVERS : movers;
    }

    private static boolean isInMob(RaytracedLight light) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && !level.getEntities((Entity) null, AABB.ofSize(new Vec3(light.x, light.y, light.z), INSIDE, INSIDE, INSIDE),
                entity -> GridRays.boxes(entity.getType())).isEmpty();
    }

    /**
     * The part of a lamp that every pixel within its reach needs, all in one read: that is why the numbers are halved, and
     * why {@code slot} is here as well as beside the ways to the mobs, where the lamps' rays read it.
     */
    static void putLight(ByteBuffer data, Vector3f color, float closerShade, float level, float fade, int slot) {
        for (float value : new float[] {color.x, color.y, color.z, closerShade, level, fade}) {
            data.putShort(Float.floatToFloat16(value));
        }

        data.putInt(slot);
    }

    private void addLitSections(RaytracedLight light) {
        light.getSections().forEach((region, sections) -> {
            int[] mask = litSections.computeIfAbsent(region, unknown -> new int[SECTION_MASK_INTS]);

            for (RenderSection section : sections) {
                mask[section.getSectionIndex() / Integer.SIZE] |= 1 << section.getSectionIndex() % Integer.SIZE;
            }
        });
    }

    private ByteBuffer staging(int size) {
        if (staging.capacity() < size) {
            MemoryUtil.memFree(staging);
            staging = MemoryUtil.memAlloc(size + size / 2);
        }

        return staging.clear().limit(size);
    }

    private GpuBuffer write(@Nullable GpuBuffer buffer, String name, int[] data, int length) {
        ByteBuffer bytes = staging(length * Integer.BYTES);
        bytes.asIntBuffer().put(data, 0, length);
        return write(buffer, name, bytes);
    }

    /** Returns {@code buffer} if it is large enough, or else a new one in its place. */
    static GpuBuffer write(@Nullable GpuBuffer buffer, String name, ByteBuffer data) {
        GpuBuffer target = buffer;

        if (target == null || target.size() < data.remaining()) {
            if (target != null) {
                target.close();
            }

            // whole texels, however large those are
            int size = (data.remaining() + data.remaining() / 2) / LAMP_BYTES * LAMP_BYTES + LAMP_BYTES;
            target = RenderSystem.getDevice().createBuffer(() -> name, GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, size);
        }

        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(target.slice(0, data.remaining()), data);
        return target;
    }

    /** The lamps drawn by {@link #renderTerrain} and {@link #renderEntities} in this frame, if those can. */
    List<RaytracedLight> getDrawn() {
        return drawn;
    }

    /** Returns false if nothing was drawn. */
    boolean renderTerrain(RenderPass pass, LightFrame frame, boolean translucent) {
        // on water and glass there is nothing of a light that only casts shadows
        if (!isActive || translucent && drawn.isEmpty()) {
            return false;
        }

        LampShadows shadows = shadowsOn(translucent, true);
        boolean isCoarse = shadows.areAnswers() && GridRays.torchShadows().coarseLight() && CoarseShading.isAvailable();
        RenderPipeline pipeline = LightPipelines.lampsTogether(null, translucent, isEightBits(pass), isShading && !translucent, shadows, isCoarse);

        if (!LightPipelines.use(pass, pipeline)) {
            fail(pipeline);
            return shadows == LampShadows.HARDWARE_RAYS && renderTerrain(pass, frame, translucent);
        }

        BlockLightRenderer.bindTerrainTextures(pass);
        bind(pass, shadows);

        VisibleTerrain.draw(pass, pipeline, frame.camera, translucent, sections -> litSections.containsKey(sections.getRegion()), region -> {
            int[] mask = litSections.get(region);
            PushConstants constants = startConstants(
                    region.getOriginX() - frame.camera.intX,
                    region.getOriginY() - frame.camera.intY,
                    region.getOriginZ() - frame.camera.intZ,
                    shadows.areAnswers() ? howToReadAnswers(answersHalvings) + (GridRays.torchShadows().sparesRays() ? TEXELS_SHARE : 0) : 0.0F,
                    frame.ageOf(region),
                    region.getId(),
                    frame)
                    .ints(mask[0], mask[1], mask[2], mask[3])
                    .ints(mask[4], mask[5], mask[6], mask[7]);
            withTracedLamps(constants, shadows).push(pass);
        });

        return true;
    }

    /** What the shader has to know about the answers of this frame, for u_Origin.w in {@code lamps_together_surface.glsl}. */
    static int howToReadAnswers(int halvings) {
        return halvings | GridRays.torchShadows().softStep() << SOFT_STEP_SHIFT;
    }

    /** Where a draw has the shadows from. The rays of {@link LampRays} are only sent to what is solid, and to mobs if they are lit after that. */
    private LampShadows shadowsOn(boolean translucent, boolean waitsForAnswers) {
        if (answers != null && !translucent && waitsForAnswers) {
            return LampShadows.answers(GridRays.torchShadows().softEdges(), traced != null);
        }

        return traced != null ? LampShadows.HARDWARE_RAYS : LampShadows.GRID_RAYS;
    }

    /** The driver doesn't take a shader. It may still take the one without hardware rays, or without relief and shine in the next frame. */
    private void fail(RenderPipeline pipeline) {
        if (traced != null) {
            traced = null;
            BlockLightRenderer.giveUpRays();
        } else if (!SurfaceShading.isUsedBy(pipeline)) {
            isBroken = true;
        }
    }

    /** The same for entities. {@link EntityLayers} have to be bound. */
    void renderEntities(RenderPass pass, LightFrame frame, boolean translucent) {
        if (isActive && !drawn.isEmpty()) {
            boolean isEightBits = isEightBits(pass);
            LampShadows shadows = shadowsOn(translucent, litMobsWait());
            drawEntities(pass, frame, drawn, translucent, false, shadows,
                    format -> LightPipelines.lampsTogether(format, translucent, isEightBits, false, shadows, false));
        }
    }

    /** Takes from the game's light on solid entities what the shadows of lamps do, before any light. */
    void shadeEntities(RenderPass pass, LightFrame frame) {
        if (isShading) {
            LampShadows shadows = shadowsOn(false, litMobsWait());
            drawEntities(pass, frame, shading, false, true, shadows, format -> LightPipelines.lampShade(format, shadows));
        }
    }

    private void drawEntities(RenderPass pass, LightFrame frame, List<RaytracedLight> lights, boolean translucent, boolean onlyWithLightLevel, LampShadows shadows,
                              Function<VertexFormat, RenderPipeline> pipelines) {
        boolean[] isLit = findLitEntries(lights, translucent);
        VertexFormat format = null;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (batch.key.isTranslucent() != translucent || onlyWithLightLevel && !batch.hasLightLevel()) {
                continue;
            }

            for (int part = 0; part < batch.size(); part++) {
                if (isLit[batch.entry(part).index]) {
                    batch.collect(part);
                }
            }

            if (QuadDraws.isEmpty()) {
                continue;
            }

            if (batch.key.format() != format) {
                boolean isFirst = format == null;
                format = batch.key.format();

                RenderPipeline pipeline = pipelines.apply(format);

                if (!EntityGeometry.usePipeline(pass, pipeline)) {
                    QuadDraws.clear();
                    fail(pipeline);
                    return;
                }

                if (isFirst) {
                    bind(pass, shadows);
                }
            }

            PushConstants constants = startConstants(
                    (float) (frame.camera.x - frame.camera.intX),
                    (float) (frame.camera.y - frame.camera.intY),
                    (float) (frame.camera.z - frame.camera.intZ),
                    shadows.areAnswers() ? howToReadAnswers(answersHalvings) : 0.0F,
                    0.0F,
                    batch.getLayers(),
                    frame);
            withTracedLamps(constants, shadows).push(pass);
            batch.bindTexture(pass);
            batch.bindMaterial(pass);
            QuadDraws.draw(pass);
        }
    }

    private boolean[] findLitEntries(List<RaytracedLight> lights, boolean translucent) {
        List<EntityGeometry.Entry> entries = EntityGeometry.getEntries();
        boolean[] isLit = new boolean[entries.size()];

        for (EntityGeometry.Entry entry : entries) {
            if (entry.isVisible && entry.hasDraws(translucent)) {
                for (RaytracedLight light : lights) {
                    if (entry.isReachedBy(light)) {
                        isLit[entry.index] = true;
                        break;
                    }
                }
            }
        }

        return isLit;
    }

    /** {@code answersStep} is how many times a pixel's place is halved to find it in what the lamps' rays found. */
    private PushConstants startConstants(float x, float y, float z, float answersStep, float age, float regionOrLayers, LightFrame frame) {
        return PushConstants.begin()
                .vec4(x, y, z, answersStep)
                .vec4(age, regionOrLayers, LightingSettings.specularExponent, RaytracedLight.specularStrength())
                .ints(frame.camera.intX, frame.camera.intY, frame.camera.intZ, grid.getShift());
    }

    private PushConstants withTracedLamps(PushConstants constants, LampShadows shadows) {
        return shadows == LampShadows.HARDWARE_RAYS ? constants.longs(traced.scene(), traced.lamps()) : constants;
    }

    private void bind(RenderPass pass, LampShadows shadows) {
        pass.setUniform("u_Lamps", lamps);
        pass.setUniform("u_LampCells", cells);
        pass.setUniform("u_LampLists", lists);
        pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        bindShadows(pass, shadows, answers);
    }

    /** What the shader needs for its {@link LampShadows}. */
    static void bindShadows(RenderPass pass, LampShadows shadows, @Nullable GpuTextureView answers) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

        if (shadows.areAnswers()) {
            pass.setUniform("u_LampAnswers", answers, sampler);
        } else if (shadows == LampShadows.HARDWARE_RAYS) {
            bindTransmission(pass);
        }
    }

    /** Whether light would be rounded when it is added to the picture. */
    private static boolean isEightBits(RenderPass pass) {
        return pass.layout().attachmentFormats().getFirst() == GpuFormat.RGBA8_UNORM;
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    static void retry() {
        isBroken = false;
        LampRays.retry();
    }

    /** Until the next {@link #prepare}. */
    void stop() {
        drawn.clear();
        shading.clear();
        litSections.clear();
        numbers = new IdentityHashMap<>();
        sorting = null;
        gridVersion = -1;
        isActive = false;
        isShading = false;
        traced = null;
        waitsForRays = false;
        answers = null;
        hadRays.clear();
        rays.forget();
    }

    void close() {
        stop();
        rays.close();

        for (GpuBuffer buffer : new GpuBuffer[] {lamps, cells, lists}) {
            if (buffer != null) {
                buffer.close();
            }
        }

        lamps = null;
        cells = null;
        lists = null;
    }
}
