package com.thenathe.vibrancyvulkanized.dynamic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.litelights.api.MovingLights;
import com.thenathe.litelights.api.ShadowDepth;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.render.LightFrame;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * What is needed besides the light of a lamp for moving lights that are drawn here, see {@link DynamicLight#isOwn}. A lamp in
 * the world is in the game's own light as well. These aren't, so terrain gets that part from the shader, in the shadows of the
 * light, and everything else by its light coordinates.
 */
public final class OwnLights {
    private static final int LEVEL = 16;
    private static final int BRIGHTEST = 240;
    /** Around the levels that a torch gives, this power of a change in brightness is that in level. */
    private static final double LEVEL_OF_BRIGHTNESS = 0.4;
    /** Their number, and for each where it is and how bright. As in {@code held_lights.glsl}. */
    private static final int UNIFORM_BYTES = 16 + DynamicLights.MOST * 16;

    private static final BindGroupLayout BIND_GROUP_LAYOUT = BindGroupLayout.builder()
            .withUniform("u_HeldLights", UniformType.UNIFORM_BUFFER)
            .build();

    /** One that other threads can read. */
    private record Shining(double x, double y, double z, float level) {
        float levelAt(double atX, double atY, double atZ) {
            return Math.max(level - (float) Vector3d.distance(x, y, z, atX, atY, atZ) * Glow.FALLOFF, 0.0F);
        }
    }

    private static List<DynamicLight> lights = List.of();
    private static @Nullable GpuBuffer uniforms;

    private OwnLights() {
    }

    public static BindGroupLayout getBindGroupLayout() {
        return BIND_GROUP_LAYOUT;
    }

    /** Once their places for this frame are known, and before anything asks for its light. */
    static void show(List<DynamicLight> shown) {
        lights = List.copyOf(shown);

        if (lights.isEmpty()) {
            MovingLights.show(null);
            return;
        }

        List<Shining> shining = new ArrayList<>();

        for (DynamicLight light : lights) {
            shining.add(new Shining(light.glow().fromX(), light.glow().fromY(), light.glow().fromZ(), light.shownLevel()));
        }

        Shining[] all = shining.toArray(Shining[]::new);
        MovingLights.show((coords, x, y, z) -> {
            float level = 0.0F;

            for (Shining light : all) {
                level = Math.max(level, light.levelAt(x, y, z));
            }

            return atLeast(coords, level);
        });
    }

    /** Once a tick, to follow what is in the way of the light on mobs and the like. */
    static void tick(Level level) {
        for (DynamicLight light : lights) {
            light.tickSight(level);
        }
    }

    /** The light coordinates of an entity. Walls keep the light away from all of it, as it is as bright all over. */
    public static int lightCoords(Entity entity, Vec3 place, int coords) {
        float level = 0.0F;

        for (DynamicLight light : lights) {
            float reached = light.shownLevelAt(place);

            // whoever carries it is always in it
            if (reached > level) {
                level = Math.max(level, light.entityId == entity.getId() ? reached : reached * withShade(light, light.sightOf(entity, place)));
            }
        }

        return atLeast(coords, level);
    }

    /** The same for a chest, a sign or the like. */
    public static int lightCoords(Level world, BlockPos pos, int coords) {
        if (lights.isEmpty()) {
            return coords;
        }

        Vec3 place = Vec3.atCenterOf(pos);
        float level = 0.0F;

        for (DynamicLight light : lights) {
            float reached = light.shownLevelAt(place);

            if (reached > level) {
                level = Math.max(level, reached * withShade(light, light.sightOf(world, pos, place)));
            }
        }

        return atLeast(coords, level);
    }

    /** What is left of the level in the shadow of the light, as on the ground around it. */
    private static float withShade(DynamicLight light, float sight) {
        float kept = 1.0F - ShadowDepth.forExtraDarkness(VibrancySettings.extraShadowDarkness) * VibrancySettings.shadowDarkness;
        float inShade = (float) Math.pow(kept, LEVEL_OF_BRIGHTNESS) * light.goingAround();
        return Math.max(sight, inShade);
    }

    static int atLeast(int coords, float level) {
        int block = Math.min(Math.round(level * LEVEL), BRIGHTEST);
        return block <= LightCoordsUtil.smoothBlock(coords) ? coords : LightCoordsUtil.smoothPack(block, LightCoordsUtil.smoothSky(coords));
    }

    /** Outside of render passes, once shadows are where they are in this frame. The place of a light in {@code drawn} is its number. */
    static void upload(List<DynamicLight> drawn, LightFrame frame) {
        if (drawn.isEmpty()) {
            return;
        }

        if (uniforms == null) {
            uniforms = RenderSystem.getDevice().createBuffer(() -> "Held lights", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
        }

        ByteBuffer data = ByteBuffer.allocateDirect(UNIFORM_BYTES).order(ByteOrder.nativeOrder());
        data.putInt(drawn.size()).position(16);

        for (int number = 0; number < drawn.size(); number++) {
            DynamicLight light = drawn.get(number);
            light.number = number;
            data.putFloat((float) (light.x - frame.camera.x)).putFloat((float) (light.y - frame.camera.y)).putFloat((float) (light.z - frame.camera.z))
                    .putFloat(light.shownLevel());
        }

        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), data.rewind());
    }

    /** What the shader reads besides what it does for a lamp. */
    public static void bind(RenderPass pass) {
        pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        pass.setUniform("u_HeldLights", uniforms);
    }

    static void close() {
        show(List.of());

        if (uniforms != null) {
            uniforms.close();
            uniforms = null;
        }
    }
}
