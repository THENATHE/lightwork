package com.thenathe.litelights.render.feature.clouds;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.layeredclouds.LayeredBuild;
import com.thenathe.layeredclouds.LayeredLevels;
import com.thenathe.layeredclouds.LayeredUnderside;
import com.thenathe.litelights.config.LiteLightsOptions;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * The Layered clouds' boxes round the camera, for the shaders that see through them (include/clouds/near_clouds.glsl): a
 * window of the shown build and, while it takes over, of the build before it. It is filled again when the camera has moved
 * a few blocks in it or another build is shown, and goes to the card only while there is cloud that near. Render thread only.
 */
final class NearClouds implements AutoCloseable {
    /** Within this many blocks of the eye a face gives way to the cloud behind it, by layered.fsh up to half as far again. */
    static final float FACES_GIVE_WAY = 12.0f;
    static final float FACES_REACH = FACES_GIVE_WAY * 1.5f;
    /** How thick a cloud is, per block: a line of sight through 8 blocks of it still shows two fifths of what lies behind. */
    private static final float THICKNESS = 0.12f;
    /** The shaders follow a line of sight for 36 blocks. The rest is for the camera to move in before the window has to follow. */
    private static final int HALF_WIDTH = 48;
    private static final int MOVES_WITHIN = 10;
    private static final int COLUMN = LayeredBuild.SHARED_COLUMN;
    private static final int STEP = LayeredLevels.STEP;
    private static final int COLUMNS = 2 * HALF_WIDTH / COLUMN;
    private static final int STEPS = 2 * HALF_WIDTH / STEP;
    /** This and the size of a box are in the shader as well. */
    private static final int LAYERS_ACROSS = 4;
    private static final int LAYERS_DOWN = Math.ceilDiv(STEPS, LAYERS_ACROSS);
    private static final int BOXES = COLUMNS * COLUMNS * STEPS;
    private static final int INFO_SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().get();

    static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
        .withUniform("LayeredCloudsNear", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("LayeredNearInfo", UniformType.UNIFORM_BUFFER)
        .build();

    /**
     * A build and where the camera is in it.
     *
     * @param cloudX    the camera in cloud space, by the build's own drift
     * @param overFloor the camera's height over the build's floor
     */
    record Place(LayeredBuild build, double cloudX, double overFloor, double cloudZ) {
        private LayeredUnderside underside() {
            return LayeredUnderside.around(build, cloudX, overFloor, cloudZ);
        }
    }

    /**
     * The clouds' colour in this frame's light, and what the weather leaves of it inside a cloud.
     *
     * @param moonlight how full the moon is
     */
    record Light(float red, float green, float blue, float inWeather, float moonlight) {
    }

    /** How far off the build before lies in the window of the shown one, in columns and steps: it may ride another wind. */
    record Offset(long x, int step, long z) {
        static final Offset NONE = new Offset(0L, 0, 0L);

        static Offset between(Place now, @Nullable Place from) {
            return from == null ? NONE : new Offset(Math.round((from.cloudX - now.cloudX) / COLUMN),
                (int) Math.round((from.overFloor - now.overFloor) / STEP), Math.round((from.cloudZ - now.cloudZ) / COLUMN));
        }
    }

    private final byte[] shownBoxes = new byte[BOXES];
    private final byte[] beforeBoxes = new byte[BOXES];
    private final byte[] depths = new byte[BOXES];
    private @Nullable LayeredBuild shown;
    private @Nullable LayeredBuild before;
    private Offset beforeOffset = Offset.NONE;
    /** The window's corner in cloud space, in columns and steps. */
    private long firstX;
    private long firstZ;
    private int firstStep;
    private boolean isUploaded;
    private boolean isNear;
    private boolean isAround;

    private @Nullable GpuTexture texture;
    private @Nullable GpuTextureView view;
    private @Nullable MappableRingBuffer info;

    /**
     * Follows the camera.
     *
     * @param now        the shown build
     * @param from       the one it takes over from, or null when it has or when that was an empty sky
     * @param shownShare how much of the shown build shows, 0 to 1
     */
    void update(Place now, @Nullable Place from, float shownShare, Light light) {
        double overFloor = now.overFloor();
        LayeredBuild earlier = from == null ? null : from.build();
        Offset offset = Offset.between(now, from);
        if (now.build() != shown || earlier != before || !offset.equals(beforeOffset) || !isInTheMiddle(now)) {
            shown = now.build();
            before = earlier;
            beforeOffset = offset;
            firstX = Math.floorDiv((long) Math.floor(now.cloudX()), COLUMN) - COLUMNS / 2;
            firstZ = Math.floorDiv((long) Math.floor(now.cloudZ()), COLUMN) - COLUMNS / 2;
            firstStep = (int) Math.floor(overFloor / STEP) - STEPS / 2;
            now.build().markClouds(firstX, firstStep, firstZ, COLUMNS, STEPS, shownBoxes);
            if (from != null) {
                from.build().markClouds(firstX + offset.x(), firstStep + offset.step(), firstZ + offset.z(), COLUMNS, STEPS, beforeBoxes);
            }
            isUploaded = false;
        }
        double x = now.cloudX() - firstX * COLUMN;
        double y = overFloor - firstStep * STEP;
        double z = now.cloudZ() - firstZ * COLUMN;
        isNear = hasCloudWithin(x, y, z, FACES_REACH + 1.0);
        // The near plane and view bobbing put what is seen first a little off the camera's place.
        isAround = isNear && hasCloudWithin(x, y, z, 1.0);
        if (!isNear) {
            return;
        }
        if (!isUploaded) {
            upload();
            isUploaded = true;
        }
        LayeredUnderside underside = from == null ? now.underside() : now.underside().over(from.underside(), shownShare);
        writeInfo(-x, -y, -z, shownShare, light, underside);
    }

    /** Whether there is cloud so near that its faces give way ({@link #FACES_GIVE_WAY}). */
    boolean isNear() {
        return isNear;
    }

    /** Whether the eye may be in a cloud. */
    boolean isAround() {
        return isAround;
    }

    private boolean isInTheMiddle(Place now) {
        return Math.abs(now.cloudX() - (firstX * COLUMN + HALF_WIDTH)) <= MOVES_WITHIN
            && Math.abs(now.cloudZ() - (firstZ * COLUMN + HALF_WIDTH)) <= MOVES_WITHIN
            && Math.abs(now.overFloor() - (firstStep * STEP + HALF_WIDTH)) <= MOVES_WITHIN;
    }

    private boolean hasCloudWithin(double x, double y, double z, double blocks) {
        int toX = (int) ((x + blocks) / COLUMN);
        int toY = (int) ((y + blocks) / STEP);
        int toZ = (int) ((z + blocks) / COLUMN);
        for (int step = (int) ((y - blocks) / STEP); step <= toY; step++) {
            for (int row = (int) ((z - blocks) / COLUMN); row <= toZ; row++) {
                for (int column = (int) ((x - blocks) / COLUMN); column <= toX; column++) {
                    int box = column + (row + step * COLUMNS) * COLUMNS;
                    if (shownBoxes[box] != 0 || before != null && beforeBoxes[box] != 0) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void upload() {
        int width = COLUMNS * LAYERS_ACROSS;
        int height = COLUMNS * LAYERS_DOWN;
        if (texture == null) {
            var device = RenderSystem.getDevice();
            texture = device.createTexture("LiteLights layered clouds near", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
                GpuFormat.RGBA8_UNORM, width, height, 1, 1);
            view = device.createTextureView(texture);
        }
        CloudDepths.work(COLUMNS, STEPS, STEP / COLUMN, shownBoxes, before == null ? null : beforeBoxes, depths);
        ByteBuffer texels = MemoryUtil.memCalloc(width * height * 4);
        try {
            for (int step = 0; step < STEPS; step++) {
                int corner = (step % LAYERS_ACROSS + step / LAYERS_ACROSS * width) * COLUMNS;
                for (int row = 0; row < COLUMNS; row++) {
                    for (int column = 0; column < COLUMNS; column++) {
                        int box = column + (row + step * COLUMNS) * COLUMNS;
                        int at = (corner + column + row * width) * 4;
                        texels.put(at, (byte) -shownBoxes[box]);
                        if (before != null) {
                            texels.put(at + 1, (byte) -beforeBoxes[box]);
                        }
                        texels.put(at + 2, depths[box]);
                    }
                }
            }
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, texels, 0, 0, 0, 0, width, height);
        } finally {
            MemoryUtil.memFree(texels);
        }
    }

    private void writeInfo(double cornerX, double cornerY, double cornerZ, float shownShare, Light light, LayeredUnderside underside) {
        if (info == null) {
            info = new MappableRingBuffer(() -> "LiteLights layered clouds near info", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, INFO_SIZE);
        }
        info.rotate();
        float opacity = LiteLightsOptions.CLOUD_OPACITY.value();
        try (var mapped = info.currentBuffer().map(false, true)) {
            Std140Builder.intoBuffer(mapped.data())
                .putVec4((float) cornerX, (float) cornerY, (float) cornerZ, shownShare)
                .putVec4(COLUMNS, STEPS, light.moonlight(), Math.min((1.0f + opacity) * 0.5f, 1.0f))
                .putVec4(light.red() * light.inWeather(), light.green() * light.inWeather(), light.blue() * light.inWeather(), THICKNESS * opacity)
                .putVec4(underside.near(), underside.stepsOver(), underside.storm(), 1.0f / light.inWeather());
        }
    }

    void bind(RenderPass pass) {
        pass.setUniform("LayeredCloudsNear", view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        pass.setUniform("LayeredNearInfo", info.currentBuffer());
    }

    @Override
    public void close() {
        if (view != null) {
            view.close();
            texture.close();
            view = null;
            texture = null;
        }
        if (info != null) {
            info.close();
            info = null;
        }
        shown = null;
        before = null;
        isNear = false;
        isAround = false;
    }
}
