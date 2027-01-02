package com.thenathe.lightwork.lighting.rt;

import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.SunGlide;
import com.thenathe.lightwork.engine.vulkan.DeviceMemory;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.SkyLight;
import com.thenathe.lightwork.lighting.render.LightFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * What the world's shaders need to send rays to the sun or moon, in a record of its own for each frame. Shaders are given its
 * address before the level is drawn, when the scene of that frame isn't known yet, and it is filled in once it is. Until then,
 * and in a frame where something is missing, it is empty and maps do the work.
 */
final class SunRays implements AutoCloseable {
    /**
     * Half the width of the sun seen from a block away, which makes the edges of a shadow 24 cm wide for something ten blocks
     * above. That is two and a half times the real sun, whose shadows look as hard as from a map at the size of blocks.
     */
    static final float SUN_SIZE = 0.012F;

    /**
     * How far a ray jumps when it follows the sun in steps, in radians. Shadows locked to the pixels of a texture would go from
     * one row of them to the next at once, so rays take turns in jumping and count for nothing while they do. At the usual
     * speed of the day a step takes two seconds, and the edge of a shadow ten blocks away is as wide as a pixel.
     */
    private static final float STEP = (float) Math.toRadians(0.6);

    private final TracedScene scene;
    /** Only for whether the light is on the move. */
    private final SunGlide movement = new SunGlide(1.0F);
    private DeviceMemory.@Nullable Buffer record;
    private boolean isPlaced;
    /** Whether somebody sends rays from the air in this frame, which no grid ray goes before. */
    private boolean isForAir;
    /** How far shadows reach where rays have to find all of them, 0 where they only do so close by. */
    private int farReach;

    private @Nullable TracedTerrain coveredTerrain;
    private long coveredVersion;
    private @Nullable SectionPos coveredCenter;
    private @Nullable SunCoverage coverage;
    private boolean isFarComplete;
    private boolean hasMobs;

    SunRays(TracedScene scene) {
        this.scene = scene;
    }

    /**
     * Before the level is drawn, in every frame whose sun is to be ray traced. Returns the address of its record, which is the
     * same one for all who ask in a frame. {@code shadowReach} only matters where there are no maps. {@code forAir} is for the
     * light shafts, whose rays find the blocks in their way themselves.
     */
    long place(double shadowReach, boolean forAir) {
        isForAir |= forAir;
        if (isPlaced && record != null) {
            return record.address;
        }
        farReach = RayTracing.replacesMaps() ? Mth.ceil(shadowReach) : 0;
        release();
        DeviceMemory.Buffer created = scene.memory.upload(SunRecord.BYTES, DeviceMemory.STORAGE);
        SunRecord.clear(created.mapped);
        record = created;
        isPlaced = true;
        return created.address;
    }

    /** Whether the frame that is being prepared wants rays. */
    boolean isPlaced() {
        return isPlaced;
    }

    int farReach() {
        return farReach;
    }

    /**
     * Whether a ray of the frame that is being prepared can meet a block, which then has to be in the scene. One that follows a
     * grid ray never does: that one knows every block, and only the mob whose box it met is left to ask about.
     */
    boolean meetsBlocks() {
        return isPlaced && (isForAir || farReach > 0 || !LightingSettings.sunRaysOnlyAtShadowEdges || !GridRays.inUse());
    }

    /** The record once it is filled in, 0 in a frame that has nothing to send rays through. */
    long filledAddress() {
        return record == null || coverage == null ? 0L : record.address;
    }

    /** Fills in the record, once nothing about the scene changes any more in this frame. */
    void update(@Nullable MobScene mobs, LightFrame frame) {
        if (!isPlaced || record == null) {
            coverage = null;
            return;
        }
        isPlaced = false;
        isForAir = false;

        TracedTerrain terrain = scene.terrain();
        if (terrain == null && !scene.isWithoutTerrain() || scene.structures.sceneAddress() == 0L) {
            coverage = null;
            return;
        }
        SectionPos center = SectionPos.of(BlockPos.containing(frame.camera.x, frame.camera.y, frame.camera.z));
        if (terrain == null) {
            // mobs are in a scene of their own that is all there, so rays go as far as they ever do
            coverage = SunCoverage.withoutTerrain(center);
            coveredTerrain = null;
            coveredCenter = center;
        } else if (farReach > 0) {
            // there is nobody else to ask about what isn't in the scene yet, so none of it is left out
            coverage = SunCoverage.everything(center, farReach, terrain.minSectionY(), terrain.maxSectionY());
            coveredCenter = null;
            isFarComplete = terrain.hasAllInSun();
        } else {
            updateCoverage(terrain, center);
        }
        if (coverage == null) {
            return;
        }

        int flags = 0;
        hasMobs = mobs != null && (mobs.coversSun() || farReach > 0);
        if (hasMobs) {
            flags |= SunRecord.HAS_ALL_MOBS;
            if (mobs.hasMobsInSun()) {
                flags |= SunRecord.HAS_MOBS;
            }
        }
        if (LightingSettings.sunRaysOnlyAtShadowEdges && farReach == 0) {
            flags |= SunRecord.ONLY_EDGES;
        }
        BlockPos origin = scene.origin();
        float angle = SkyLight.getLightAngle();
        Vector3f turn = movement.isTurning(angle, System.nanoTime()) ? SkyLight.directionAt(angle + Mth.HALF_PI).mul(STEP) : new Vector3f();
        SunRecord.write(record.mapped, scene.structures.sceneAddress(), scene.structures.sectionTableAddress(),
                scene.structures.farSceneAddress(), scene.structures.farSectionTableAddress(),
                mobs == null ? 0L : mobs.sceneAddress(), mobs == null ? 0L : mobs.tableAddress(),
                relative(frame.camera.x, frame.camera.y, frame.camera.z, origin.getX(), origin.getY(), origin.getZ()), SUN_SIZE,
                relative(coverage.minX() * 16, coverage.minY() * 16, coverage.minZ() * 16, frame.camera.x, frame.camera.y, frame.camera.z),
                farReach > 0 ? coverage.reachWithoutMaps(farReach, frame.camera.y) : SunCoverage.REACH,
                relative(coverage.maxX() * 16 + 16, coverage.maxY() * 16 + 16, coverage.maxZ() * 16 + 16, frame.camera.x, frame.camera.y, frame.camera.z),
                flags, LightingSettings.raysPerShadow, turn, Mth.frac(angle / STEP));
    }

    private void updateCoverage(TracedTerrain terrain, SectionPos center) {
        if (terrain == coveredTerrain && terrain.buildVersion() == coveredVersion && center.equals(coveredCenter) && coverage != null) {
            return;
        }
        coverage = SunCoverage.around(center, terrain::isBuilt);
        coveredTerrain = terrain;
        coveredVersion = terrain.buildVersion();
        coveredCenter = center;
    }

    private static Vector3f relative(double x, double y, double z, double fromX, double fromY, double fromZ) {
        return new Vector3f((float) (x - fromX), (float) (y - fromY), (float) (z - fromZ));
    }

    /** Whether the last frame had rays for all there is around the camera. */
    boolean isComplete() {
        if (farReach > 0) {
            return coverage != null && isFarComplete;
        }
        return coverage != null && coveredCenter != null && coverage.isComplete(coveredCenter);
    }

    /** Whether rays had the shadows of every mob in the sun in the last frame that was filled in. */
    boolean hasAllMobs() {
        return hasMobs;
    }

    String describe() {
        if (coverage == null) {
            return "";
        }
        return " sun=%dx%dx%d sections%s%s".formatted(coverage.maxX() - coverage.minX() + 1, coverage.maxY() - coverage.minY() + 1,
                coverage.maxZ() - coverage.minZ() + 1, scene.isWithoutTerrain() ? " without terrain" : "", hasMobs ? " with mobs" : "");
    }

    private void release() {
        if (record != null) {
            record.release();
            record = null;
        }
    }

    @Override
    public void close() {
        release();
        coverage = null;
        isPlaced = false;
        isForAir = false;
    }
}
