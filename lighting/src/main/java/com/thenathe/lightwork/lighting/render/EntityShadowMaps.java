package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.util.ShadowMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Shadows of entities and block entities from the nearest block lights, redrawn every frame. Independent of where terrain
 * shadows come from, see {@link LightShadowProvider}.
 *
 * <p>The maps of all lights are rows of one texture. As they are drawn again every frame anyway, that takes a single render
 * pass, in which every entity texture is bound once.
 */
public final class EntityShadowMaps {
    private static final int FLAG_ENTITIES = 1;
    private static final int FLAG_TINT = 4;
    private static final int FIRST_ROWS = 4;
    private static final String SOLID_NAME = "Light entity shadow maps";
    private static final String TINT_NAME = "Light entity tint maps";

    private static final BindGroupLayout BIND_GROUP_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_EntityShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_EntityTintTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_EntityTintDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .build();

    private static @Nullable ShadowMap solidMaps;
    /** Created when there are slimes or other translucent models near a light. */
    private static @Nullable ShadowMap tintMaps;

    private static final RecentPeak recentRows = new RecentPeak();

    /** The lights that have a map in this frame, by row. */
    private static final List<RaytracedLight> lit = new ArrayList<>();
    /** For each of {@link #lit}, the faces that every entry can be seen in. 0 is out of reach. */
    private static int[] facesOfEntries = new int[256];

    private EntityShadowMaps() {
    }

    /** Where a light's maps are. */
    public record Row(int index, boolean hasTint) {
        public int flags() {
            return hasTint ? FLAG_ENTITIES | FLAG_TINT : FLAG_ENTITIES;
        }
    }

    public static BindGroupLayout getBindGroupLayout() {
        return BIND_GROUP_LAYOUT;
    }

    public static int getCount() {
        return lit.size();
    }

    /** {@code lights} is the ones about to be drawn, nearest first. At most {@code limit} of them get maps. */
    public static void update(List<RaytracedLight> lights, int limit, LightFrame frame) {
        ShadowMap.getEmpty(); // has to exist before the render pass that binds it
        forgetLights();
        findLitEntries(lights, Math.min(limit, mostRows()));
        int recent = recentRows.step(lit.size(), System.nanoTime());
        solidMaps = shrunk(solidMaps, recent);
        tintMaps = shrunk(tintMaps, recent);

        if (lit.isEmpty()) {
            return;
        }

        solidMaps = withRows(solidMaps, lit.size(), false, SOLID_NAME);
        draw(solidMaps, frame);

        if (hasTint()) {
            tintMaps = withRows(tintMaps, lit.size(), true, TINT_NAME);
            draw(tintMaps, frame);
        }
    }

    private static boolean hasTint() {
        for (RaytracedLight light : lit) {
            if (light.getEntityShadows().hasTint) {
                return true;
            }
        }

        return false;
    }

    private static void forgetLights() {
        for (RaytracedLight light : lit) {
            light.setEntityShadows(null);
        }

        lit.clear();
    }

    private static void findLitEntries(List<RaytracedLight> lights, int limit) {
        List<EntityGeometry.Entry> entries = EntityGeometry.getEntries();
        double distance = LightingSettings.entityShadowDistance;

        if (entries.isEmpty()) {
            return;
        }

        for (RaytracedLight light : lights) {
            if (lit.size() >= limit || light.distanceSquared > distance * distance) {
                break;
            }

            int start = lit.size() * entries.size();
            boolean isLit = false;
            boolean hasTint = false;

            if (facesOfEntries.length < start + entries.size()) {
                facesOfEntries = Arrays.copyOf(facesOfEntries, Math.max(facesOfEntries.length * 2, start + entries.size()));
            }

            for (EntityGeometry.Entry entry : entries) {
                int faces = entry.hasDraws() && entry.castsInBlockLight() && !light.isHidden(entry.entityId) && entry.isReachedBy(light) ? entry.facesSeenFrom(light) : 0;
                facesOfEntries[start + entry.index] = faces;
                isLit = isLit || faces != 0;
                hasTint = hasTint || (faces != 0 && entry.castsTint());
            }

            if (isLit) {
                light.setEntityShadows(new Row(lit.size(), hasTint));
                lit.add(light);
            }
        }
    }

    /** What fits into the largest texture of the device. */
    private static int mostRows() {
        return RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSizeForFormat(GpuFormat.D32_FLOAT) / CubeShadowProjection.FACE_SIZE;
    }

    /** Twice the {@code current} rows if that is enough for {@code needed}, so that a growing crowd doesn't need a new texture every frame. */
    public static int grownRows(int current, int needed, int most) {
        return Math.max(needed, Math.min(Math.max(current * 2, FIRST_ROWS), most));
    }

    /** How many rows a texture of {@code current} keeps when no more than {@code recent} were needed lately: half as many again and again, while that leaves room for twice those. */
    public static int shrunkRows(int current, int recent) {
        int rows = recent == 0 ? 0 : current;

        while (rows / 2 >= Math.max(recent + recent / 2, FIRST_ROWS)) {
            rows /= 2;
        }

        return rows;
    }

    /** A smaller texture in place of {@code maps} when most of it is no longer used, or none. Everything in it is drawn again in every frame anyway. */
    private static @Nullable ShadowMap shrunk(@Nullable ShadowMap maps, int recent) {
        if (maps == null) {
            return null;
        }

        int current = maps.height / CubeShadowProjection.FACE_SIZE;
        int rows = shrunkRows(current, recent);

        if (rows == current) {
            return maps;
        }

        maps.close();
        return rows == 0 ? null : new ShadowMap(
                CubeShadowProjection.MAP_WIDTH, rows * CubeShadowProjection.FACE_SIZE, maps.hasColor, maps.hasColor ? TINT_NAME : SOLID_NAME);
    }

    /** Returns {@code maps} if it is large enough, or else a new texture in its place. */
    private static ShadowMap withRows(@Nullable ShadowMap maps, int rows, boolean hasColor, String name) {
        int current = maps == null ? 0 : maps.height / CubeShadowProjection.FACE_SIZE;

        if (maps != null && current >= rows) {
            return maps;
        }

        if (maps != null) {
            maps.close();
        }

        return new ShadowMap(CubeShadowProjection.MAP_WIDTH, grownRows(current, rows, mostRows()) * CubeShadowProjection.FACE_SIZE, hasColor, name);
    }

    private static void draw(ShadowMap maps, LightFrame frame) {
        boolean isTint = maps.hasColor;

        maps.update(() -> isTint ? "Update light entity tint maps" : "Update light entity shadow maps", pass -> drawBatches(pass, isTint, frame));
    }

    private static void drawBatches(RenderPass pass, boolean isTint, LightFrame frame) {
        VertexFormat format = null;
        boolean isUsable = false;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (isTint && !batch.key.castsTint()) {
                continue;
            }

            if (batch.key.format() != format) {
                format = batch.key.format();
                isUsable = EntityGeometry.usePipeline(pass, LightPipelines.blockLightShadowMap(isTint, format));
            }

            if (isUsable) {
                batch.bindTexture(pass);

                for (int row = 0; row < lit.size(); row++) {
                    drawRow(pass, batch, row, isTint, frame);
                }
            }
        }
    }

    private static void drawRow(RenderPass pass, EntityBatch batch, int row, boolean isTint, LightFrame frame) {
        RaytracedLight light = lit.get(row);
        int start = row * EntityGeometry.getEntries().size();
        int faces = 0;

        for (int part = 0; part < batch.size(); part++) {
            faces |= facesOfEntries[start + batch.entry(part).index];
        }

        for (int face = 0; face < CubeShadowProjection.FACES; face++) {
            if ((faces & (1 << face)) == 0) {
                continue;
            }

            for (int part = 0; part < batch.size(); part++) {
                if ((facesOfEntries[start + batch.entry(part).index] & (1 << face)) != 0) {
                    batch.collect(part);
                }
            }

            pass.setViewport(
                    face * CubeShadowProjection.FACE_SIZE,
                    row * CubeShadowProjection.FACE_SIZE,
                    CubeShadowProjection.FACE_SIZE,
                    CubeShadowProjection.FACE_SIZE);
            PushConstants.begin()
                    .vec4(
                            (float) (frame.camera.x - light.x),
                            (float) (frame.camera.y - light.y),
                            (float) (frame.camera.z - light.z),
                            light.info.radius())
                    .vec4(face, isTint ? EntityGeometry.CUTOUT : batch.getShadowCutoff(), 0.0F, 0.0F)
                    .push(pass);
            QuadDraws.draw(pass);
        }
    }

    /** The same for all lights of a pass, which tell their {@link Row} with their other constants. */
    public static void bind(RenderPass pass) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        ShadowMap solid = solidMaps == null ? ShadowMap.getEmpty() : solidMaps;
        ShadowMap tint = tintMaps == null ? ShadowMap.getEmpty() : tintMaps;

        pass.setUniform("u_EntityShadowTex", solid.getDepth(), sampler);
        pass.setUniform("u_EntityTintTex", tint.getColor(), sampler);
        pass.setUniform("u_EntityTintDepthTex", tint.getDepth(), sampler);
    }

    public static void release(RaytracedLight light) {
        if (light.getEntityShadows() != null) {
            light.setEntityShadows(null);
            lit.remove(light);
        }
    }

    public static void close() {
        forgetLights();

        if (solidMaps != null) {
            solidMaps.close();
            solidMaps = null;
        }

        if (tintMaps != null) {
            tintMaps.close();
            tintMaps = null;
        }
    }
}
