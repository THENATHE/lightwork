package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.dynamic.DynamicLight;
import com.thenathe.lightwork.lighting.dynamic.OwnLights;
import com.thenathe.lightwork.lighting.dynamic.Shiner;
import com.thenathe.lightwork.lighting.rt.LampTable;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.surface.SurfaceShading;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Lights terrain, water and mobs with everything that glows and moves in one go, from the torch in a hand to hundreds of burning
 * arrows: {@code lamps_together_surface.glsl} with MOVING. There is no limit to how many those are, and a pixel only goes
 * through the ones that reach its part of the world ({@link LampGrid}).
 *
 * <p>Up to sixteen of them cast shadows, which are found in the same ways as for the lamps in the world ({@link LampShadows}), with
 * everything the player can choose for those. A lamp that isn't where it was in the frame before has all of its rays sent, so a
 * shadow never lags behind what casts it.
 */
final class MovingLamps {
    private static final int SECTION_MASK_INTS = RenderRegion.REGION_SIZE / Integer.SIZE;
    /** What {@code moving_lamps.glsl} reads of the walls around a lamp, a byte for each direction. */
    private static final int WALL_BYTES = 64;
    private static final int WALLS_SHOWN_SHIFT = 24;
    private static final int NOT_LIT = -1;
    /** How many lamps an entity can be out of sight for, the first ones ({@code moving_lamps.glsl}). */
    static final int HIDDEN_LAMPS = 16;
    /** Where the bits for those are, above {@link #answersHalvings}. */
    static final int HIDDEN_LAMPS_SHIFT = 2;
    /** Models of blocks can reach out of their section by this much. */
    private static final double MODEL_SLACK = 1.0;

    /** Where a lamp was, and who cast no shadow from it, when its rays were sent. */
    private record Answered(double x, double y, double z, int carried) {
    }

    private final LampRays rays = LampRays.ofMovingLamps();
    private final Map<DynamicLight, Answered> hadRays = new IdentityHashMap<>();
    private final Map<DynamicLight, Answered> sending = new IdentityHashMap<>();
    /** The sections that any of them reaches, a bit for each, by where their region is. */
    private final Long2ObjectOpenHashMap<int[]> litSections = new Long2ObjectOpenHashMap<>();
    private int gridVersion = -1;

    private List<Shiner> lamps = List.of();
    private boolean isActive;
    private boolean waitsForRays;
    /** How many of the first lamps cast shadows. */
    private int casting;
    /** Where hardware rays find them, null while none of them has those. */
    private @Nullable LampTable traced;
    private @Nullable GpuTextureView answers;
    private int answersHalvings;

    private @Nullable GpuBuffer lampData;
    private @Nullable GpuBuffer cells;
    private @Nullable GpuBuffer lists;
    private ByteBuffer staging = MemoryUtil.memAlloc(1 << 12);

    /** The driver doesn't take the shaders, not even without hardware rays, relief and shine. */
    private static boolean isBroken;

    /** Outside of render passes, once it is known which lamps have hardware rays in this frame. */
    void prepare(LightFrame frame) {
        if (answers == null) {
            // a frame went by without them
            rays.forget();
            hadRays.clear();
        }

        answers = null;
        waitsForRays = false;
        isActive = false;
        traced = null;
        lamps = OwnLights.shiners();

        if (lamps.isEmpty()) {
            return;
        }

        LampGrid grid = OwnLights.shown().grid();
        int most = RenderSystem.getDevice().getDeviceInfo().limits().maxTexelBufferElements();

        if (isBroken || grid.getTable().length / 2 > most || grid.getListsLength() > most || lamps.size() > most / 8
                || !LampsTogether.isWithinLimits(LightPipelines.movingLamps(null, false, LampShadows.SOFTENED_ANSWERS))) {
            return;
        }

        if (gridVersion != OwnLights.shown().version()) {
            gridVersion = OwnLights.shown().version();
            cells = LampsTogether.write(cells, "Moving lamp cells", bytesOf(grid.getTable(), grid.getTable().length));
            lists = LampsTogether.write(lists, "Moving lamp lists", bytesOf(grid.getLists(), grid.getListsLength()));
            findLitSections();
        }

        boolean isAnyTraced = lamps.stream().anyMatch(lamp -> lamp.light() != null && BlockLightRenderer.isTraced(lamp.light()));
        traced = isAnyTraced ? RayTracing.lampTable() : null;
        writeLamps(frame);
        isActive = true;
        waitsForRays = casting > 0 && rays.canDraw(traced);
    }

    private void writeLamps(LightFrame frame) {
        int walled = (int) lamps.stream().filter(lamp -> lamp.walls() != null).count();
        ByteBuffer data = staging(lamps.size() * LampsTogether.LAMP_BYTES + walled * WALL_BYTES);
        MemoryUtil.memSet(data, 0);
        int walls = lamps.size() * LampsTogether.LAMP_BYTES;
        casting = 0;
        sending.clear();

        for (int number = 0; number < lamps.size(); number++) {
            Shiner lamp = lamps.get(number);
            DynamicLight light = lamp.light();
            boolean hasShadows = light != null;

            if (hasShadows) {
                casting = number + 1;
            }

            Vector3f color = lamp.color(frame);
            int places = 0;

            if (lamp.walls() != null) {
                data.position(walls).put(lamp.walls());
                places = walls / 16 | Math.round(lamp.wallsShown() * 255.0F) << WALLS_SHOWN_SHIFT;
                walls += WALL_BYTES;
            }

            data.position(number * LampsTogether.LAMP_BYTES);
            data.putFloat((float) (lamp.x() - frame.camera.intX)).putFloat((float) (lamp.y() - frame.camera.intY)).putFloat((float) (lamp.z() - frame.camera.intZ));
            data.putFloat(lamp.radius());
            GridRays.Movers movers = hasShadows ? GridRays.moversSeenFrom(lamp.x(), lamp.y(), lamp.z(), RayTracing.isActive()) : LampsTogether.NO_MOVERS;
            int slot = hasShadows ? slotOf(lamp, light, movers) : 0;
            int carried = lamp.count() << 2 | (hasShadows ? light.carried() : 0);
            LampsTogether.putLight(data, color, 0.0F, lamp.level(), lamp.around(), slot & LampsTogether.SLOT_AND_SHADOWS);
            boolean hasRays = hasShadows && traced != null && traced.numbers().containsKey(light) && BlockLightRenderer.isTraced(light);
            data.putInt(hasRays ? LampsTogether.raysOf(light, traced, false) : RayTracing.lampFlagsWithoutRays()).putInt(places).putInt(carried).putInt(0);
            data.putInt(carried).putInt(slot).putInt((int) movers.directions()).putInt((int) (movers.directions() >>> 32));
        }

        lampData = LampsTogether.write(lampData, "Moving lamps", data.rewind());
    }

    /** What {@code lamp_answers.glsl} goes by for a lamp that casts shadows. */
    private int slotOf(Shiner lamp, DynamicLight light, GridRays.Movers movers) {
        int nearest = Math.clamp((int) (movers.nearest() * 4.0F), 0, LampsTogether.MOVERS_FROM_MOST);
        int shadows = Math.round(Math.clamp(lamp.shadowStrength() * light.getLimitFade(), 0.0F, 1.0F) * LampsTogether.SHADOWS_MOST);
        Answered place = new Answered(lamp.x(), lamp.y(), lamp.z(), light.carried());
        sending.put(light, place);
        return light.slot() + 1 | (place.equals(hadRays.get(light)) ? 0 : LampsTogether.SLOT_IS_NEW)
                | nearest << LampsTogether.MOVERS_FROM_SHIFT | shadows << LampsTogether.SHADOWS_SHIFT;
    }

    /** Goes by how far each may move until the grid is made again. */
    private void findLitSections() {
        litSections.clear();

        for (Shiner lamp : lamps) {
            double reach = lamp.radius() + Shiner.MARGIN * 2.0F + MODEL_SLACK;

            for (int chunkX = sectionOf(lamp.x() - reach); chunkX <= sectionOf(lamp.x() + reach); chunkX++) {
                for (int chunkY = sectionOf(lamp.y() - reach); chunkY <= sectionOf(lamp.y() + reach); chunkY++) {
                    for (int chunkZ = sectionOf(lamp.z() - reach); chunkZ <= sectionOf(lamp.z() + reach); chunkZ++) {
                        int[] mask = litSections.computeIfAbsent(
                                BlockPos.asLong(chunkX >> RenderRegion.REGION_WIDTH_SH, chunkY >> RenderRegion.REGION_HEIGHT_SH, chunkZ >> RenderRegion.REGION_LENGTH_SH),
                                unknown -> new int[SECTION_MASK_INTS]);
                        int index = LocalSectionIndex.pack(chunkX, chunkY, chunkZ);
                        mask[index / Integer.SIZE] |= 1 << index % Integer.SIZE;
                    }
                }
            }
        }
    }

    private static int sectionOf(double place) {
        return Mth.floor(place) >> 4;
    }

    private static long keyOf(RenderRegion region) {
        return BlockPos.asLong(
                region.getOriginX() >> 4 + RenderRegion.REGION_WIDTH_SH,
                region.getOriginY() >> 4 + RenderRegion.REGION_HEIGHT_SH,
                region.getOriginZ() >> 4 + RenderRegion.REGION_LENGTH_SH);
    }

    /** See {@link LampsTogether#waitsForRays}. */
    boolean waitsForRays() {
        return waitsForRays;
    }

    /** See {@link LampsTogether#litMobsWait}. */
    boolean litMobsWait() {
        return waitsForRays && GridRays.torchShadows().mobsRead();
    }

    /** Outside of render passes, once the solid world is in {@code target}. */
    void sendRays(RenderTarget target, LightFrame frame) {
        if (!waitsForRays || lampData == null || cells == null || lists == null) {
            return;
        }

        answers = rays.draw(target, frame, lampData, cells, lists, OwnLights.shown().grid().getShift(), casting, traced, SurfaceShading.variant(false).isEmpty());
        answersHalvings = answers == null ? 0 : GridRays.torchShadows().halvings();
        hadRays.clear();
        hadRays.putAll(sending);
    }

    /** How many frames had their rays sent in a pass, for tests. */
    int framesWithRays() {
        return rays.framesDrawn();
    }

    void renderTerrain(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!isActive) {
            return;
        }

        LampShadows shadows = shadowsOn(translucent, true);
        RenderPipeline pipeline = LightPipelines.movingLamps(null, translucent, shadows);

        if (!LightPipelines.use(pass, pipeline)) {
            fail(pipeline);

            if (shadows == LampShadows.HARDWARE_RAYS) {
                renderTerrain(pass, frame, translucent);
            }

            return;
        }

        BlockLightRenderer.bindTerrainTextures(pass);
        bind(pass, shadows);
        pass.disableScissor();
        VisibleTerrain.draw(pass, pipeline, frame.camera, translucent, sections -> litSections.containsKey(keyOf(sections.getRegion())), region -> {
            int[] mask = litSections.get(keyOf(region));
            PushConstants constants = startConstants(
                    region.getOriginX() - frame.camera.intX,
                    region.getOriginY() - frame.camera.intY,
                    region.getOriginZ() - frame.camera.intZ,
                    shadows.areAnswers() ? LampsTogether.howToReadAnswers(answersHalvings) + (GridRays.torchShadows().sparesRays() ? LampsTogether.TEXELS_SHARE : 0) : 0.0F,
                    frame.ageOf(region),
                    region.getId(),
                    frame)
                    .ints(mask[0], mask[1], mask[2], mask[3])
                    .ints(mask[4], mask[5], mask[6], mask[7]);
            withTracedLamps(constants, shadows).push(pass);
        });
    }

    /** See {@link LampsTogether#shadowsOn}. */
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

    /** The same for mobs. {@link EntityLayers} have to be bound. */
    void renderEntities(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!isActive) {
            return;
        }

        LampShadows shadows = shadowsOn(translucent, litMobsWait());
        int[] hidden = findHidden(translucent);
        VertexFormat format = null;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (batch.key.isTranslucent() != translucent) {
                continue;
            }

            // what glows itself isn't lit by its own light, so there is a draw for each set of lamps that leave something out
            for (int lampsLeftOut : hiddenIn(batch, hidden)) {
                for (int part = 0; part < batch.size(); part++) {
                    if (hidden[batch.entry(part).index] == lampsLeftOut) {
                        batch.collect(part);
                    }
                }

                if (QuadDraws.isEmpty()) {
                    continue;
                }

                if (batch.key.format() != format) {
                    boolean isFirst = format == null;
                    format = batch.key.format();
                    RenderPipeline pipeline = LightPipelines.movingLamps(format, translucent, shadows);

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
                        lampsLeftOut << HIDDEN_LAMPS_SHIFT | (shadows.areAnswers() ? LampsTogether.howToReadAnswers(answersHalvings) : 0),
                        0.0F,
                        batch.getLayers(),
                        frame);
                withTracedLamps(constants, shadows).push(pass);
                batch.bindTexture(pass);
                batch.bindMaterial(pass);
                QuadDraws.draw(pass);
            }
        }
    }

    /** For each entity a bit for every lamp that doesn't light it, or {@link #NOT_LIT} if none of the others reaches it either. */
    private int[] findHidden(boolean translucent) {
        List<EntityGeometry.Entry> entries = EntityGeometry.getEntries();
        int[] hidden = new int[entries.size()];

        for (EntityGeometry.Entry entry : entries) {
            hidden[entry.index] = entry.isVisible && entry.hasDraws(translucent) ? hiddenFrom(entry) : NOT_LIT;
        }

        return hidden;
    }

    private int hiddenFrom(EntityGeometry.Entry entry) {
        int hidden = 0;
        boolean isLit = false;

        // past those that can be hidden, any one that reaches it will do
        for (int number = 0; number < lamps.size() && (number < casting || !isLit); number++) {
            Shiner lamp = lamps.get(number);

            if (!CubeShadowProjection.isInRadius(
                    lamp.radius(),
                    entry.bounds.minX - lamp.x(),
                    entry.bounds.minY - lamp.y(),
                    entry.bounds.minZ - lamp.z(),
                    entry.bounds.maxX - lamp.x(),
                    entry.bounds.maxY - lamp.y(),
                    entry.bounds.maxZ - lamp.z())) {
                continue;
            }

            if (number < HIDDEN_LAMPS && lamp.light() != null && lamp.light().isHidden(entry.entityId)) {
                hidden |= 1 << number;
            } else {
                isLit = true;
            }
        }

        return isLit ? hidden : NOT_LIT;
    }

    /** All that {@code hidden} has for the parts of a batch, once each. */
    private static IntSet hiddenIn(EntityBatch batch, int[] hidden) {
        IntSet found = new IntArraySet();

        for (int part = 0; part < batch.size(); part++) {
            int lampsLeftOut = hidden[batch.entry(part).index];

            if (lampsLeftOut != NOT_LIT) {
                found.add(lampsLeftOut);
            }
        }

        return found;
    }

    private PushConstants startConstants(float x, float y, float z, float answersStep, float age, float regionOrLayers, LightFrame frame) {
        return PushConstants.begin()
                .vec4(x, y, z, answersStep)
                .vec4(age, regionOrLayers, LightingSettings.specularExponent, RaytracedLight.specularStrength())
                .ints(frame.camera.intX, frame.camera.intY, frame.camera.intZ, OwnLights.shown().grid().getShift());
    }

    private PushConstants withTracedLamps(PushConstants constants, LampShadows shadows) {
        return shadows == LampShadows.HARDWARE_RAYS ? constants.longs(traced.scene(), traced.lamps()) : constants;
    }

    private void bind(RenderPass pass, LampShadows shadows) {
        pass.setUniform("u_Lamps", lampData);
        pass.setUniform("u_LampCells", cells);
        pass.setUniform("u_LampLists", lists);
        pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        LampsTogether.bindShadows(pass, shadows, answers);
    }

    private ByteBuffer staging(int size) {
        if (staging.capacity() < size) {
            MemoryUtil.memFree(staging);
            staging = MemoryUtil.memAlloc(size + size / 2);
        }

        return staging.clear().limit(size);
    }

    private ByteBuffer bytesOf(int[] data, int length) {
        ByteBuffer bytes = staging(length * Integer.BYTES);
        bytes.asIntBuffer().put(data, 0, length);
        return bytes;
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    static void retry() {
        isBroken = false;
    }

    /** Until the next {@link #prepare}. */
    void stop() {
        lamps = List.of();
        traced = null;
        isActive = false;
        waitsForRays = false;
        answers = null;
        hadRays.clear();
        rays.forget();
    }

    void close() {
        stop();
        rays.close();

        for (GpuBuffer buffer : new GpuBuffer[] {lampData, cells, lists}) {
            if (buffer != null) {
                buffer.close();
            }
        }

        lampData = null;
        cells = null;
        lists = null;
        gridVersion = -1;
    }
}
