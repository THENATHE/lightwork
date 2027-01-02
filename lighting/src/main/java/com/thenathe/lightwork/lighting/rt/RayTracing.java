package com.thenathe.lightwork.lighting.rt;

import com.mojang.logging.LogUtils;
import com.thenathe.lightwork.api.LightReport;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.vulkan.StartGuard;
import com.thenathe.lightwork.lighting.EntityShadowMethod;
import com.thenathe.lightwork.lighting.GlobalIllumination;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.ambient.AmbientTerrain;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.render.LightShadowProvider;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The switch for ray traced shadows, global illumination and reflections, which share a {@link TracedScene}. All of it has to
 * be called on the render thread. While they are turned off, not possible on this device or failed, {@link #provider} and
 * {@link #getIlluminationScene} give null, and shadow maps and the light volume do the work.
 */
public final class RayTracing {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** How far from the camera the sun and moon are ray traced, in blocks. */
    private static final int SUN_REACH = (int) SunCoverage.REACH;

    private static @Nullable TracedScene scene;
    private static @Nullable RayQueryProvider active;
    private static @Nullable ReflectedScene reflected;
    private static @Nullable String failure;
    private static @Nullable String mobFailure;
    private static @Nullable String sunFailure;
    private static boolean hasReportedUnavailable;
    private static boolean wantedShadows;
    private static boolean wantedIllumination;
    private static boolean wantedReflections;
    private static boolean wantsReflections;

    private RayTracing() {
    }

    /**
     * Why ray tracing was given up although the device supports it, or null. Turning
     * {@link LightingSettings#hardwareRayTracing} or ray traced {@link LightingSettings#globalIllumination} off and on again
     * gives it another try, and so does {@link #retry}. Choosing another kind of reflections and Ray Traced again only does
     * where reflections are all that sends rays: beside the other two they don't ask for any while this is set.
     */
    public static @Nullable String getFailure() {
        return failure;
    }

    /**
     * Why mobs were given up, or null. All other rays go on without them. Turning {@link LightingSettings#entityShadowMethod}
     * off and on again gives them another try.
     */
    public static @Nullable String getMobFailure() {
        return mobFailure;
    }

    /** Why rays to the sun and moon were given up, or null. All other rays go on without them. */
    public static @Nullable String getSunFailure() {
        return sunFailure;
    }

    /** Tries again in the next frame after a failure, as turning it off and on would. */
    public static void retry() {
        mobFailure = null;
        sunFailure = null;
        wantedShadows = false;
        wantedIllumination = false;
        wantedReflections = false;
    }

    /** Whether it can be used until the game is closed, no matter if it is turned on. */
    public static boolean isAvailable() {
        return RayTracingSupport.isAvailable();
    }

    /** For the player, such as "the graphics driver does not offer VK_KHR_ray_query". Null if it is available. */
    public static @Nullable String unavailableReason() {
        return RayTracingSupport.unavailableReason();
    }

    /** Whether this start left it out because an earlier one failed with it, see {@link StartGuard}. Null if the device can't do it. */
    public static StartGuard.@Nullable State startState() {
        return RayTracingSupport.startState();
    }

    /** Has the next start of the game try it, whatever happened in earlier ones. */
    public static void tryNextStart() {
        RayTracingSupport.tryNextStart();
    }

    /** Whether lights get their shadows from rays. */
    public static boolean isActive() {
        return active != null;
    }

    /**
     * Whether rays are all there is for shadows, however far away and whatever casts them, so that nobody draws or keeps maps.
     * Once any of the rays failed there are maps again for everything.
     */
    public static boolean replacesMaps() {
        return LightingSettings.sunTracedEverywhere && LightingSettings.enabled && LightingSettings.hardwareRayTracing
                && failure == null && sunFailure == null && mobFailure == null && unavailableReason() == null;
    }

    /**
     * Has the sun or moon ray traced in the frame that comes next, with shadows up to {@code shadowReach} blocks away if there are
     * no maps for that. Returns the address of what shaders need for that, see {@code traced_sun.glsl}, or 0 while there is
     * nothing to send rays through. {@code forAir} is for rays that start in the air and have no grid ray before them.
     */
    private static long placeSun(double shadowReach, boolean forAir) {
        if (active == null || sunFailure != null) {
            return 0L;
        }
        try {
            return active.sun().place(shadowReach, forAir);
        } catch (Throwable problem) {
            failSun(problem);
            return 0L;
        }
    }

    /** How far from the camera the sun's or moon's shadows come from rays, in blocks. */
    public static int sunReach() {
        int farReach = active == null ? 0 : active.sun().farReach();
        return farReach > 0 ? farReach : SUN_REACH;
    }

    /** The same for what the sun shines on, which a grid ray can answer for first. */
    public static long placeSun(double shadowReach) {
        return placeSun(shadowReach, false);
    }

    /** The same for the light shafts, which only need it close by. Their rays find the blocks in their way themselves. */
    public static long placeSunForShafts() {
        return placeSun(0.0, true);
    }

    /** Where that is once the frame is prepared, or 0 while there is nothing to send rays through. */
    public static long sunAddress() {
        return active == null ? 0L : active.sun().filledAddress();
    }

    /** Whether the last frame had the sun's or moon's shadows of mobs from rays, or is to have them as soon as there are mobs. */
    public static boolean hasMobsInSun() {
        return sunAddress() != 0L && wantsMobs();
    }

    /** Whether the last frame had the shadows of all mobs in the sun or moon from rays, so that it had no use for a map of them. */
    public static boolean hasAllMobsInSun() {
        return sunAddress() != 0L && active.sun().hasAllMobs();
    }

    /** Whether the nearest lamps have the shadows of mobs from rays. */
    public static boolean hasMobsByLamps() {
        return active != null && active.hasMobs();
    }

    /**
     * Has reflections ray traced in the frame that comes next. Returns the address of what shaders need for that, see
     * {@code traced_reflections.glsl}, or 0 while there is no scene for it.
     */
    public static long placeReflections(float reach) {
        wantsReflections = true;
        if (reflected == null) {
            return 0L;
        }
        try {
            return reflected.place(reach);
        } catch (Throwable problem) {
            fail(problem);
            return 0L;
        }
    }

    /** Reflections go without rays from the next frame on. */
    public static void stopReflections() {
        wantsReflections = false;
    }

    /** Has the light shafts find the lamps in the frame that comes next. */
    public static void placeShaftLamps() {
        if (active != null) {
            active.shaftLamps().place();
        }
    }

    /** Where shaders find the lamps that are ray traced in this frame, null while there are none. */
    public static @Nullable LampTable lampTable() {
        return active == null ? null : active.lampTable();
    }

    /** What {@code ray_query_term.glsl} calls flags, for a lamp in {@link #lampTable}. */
    public static int lampFlags(boolean hasMobs) {
        return RayQueryProvider.flags(hasMobs);
    }

    /** The same for one that only has shadows and no light. */
    public static int lampFlagsCastingOnly(boolean hasMobs) {
        return RayQueryProvider.flagsCastingOnly(hasMobs);
    }

    /** For a lamp that no ray is sent to: the block grid answers for it, with mobs as their boxes. */
    public static int lampFlagsWithoutRays() {
        return RayQueryProvider.FLAG_ONLY_EDGES;
    }

    /** The {@code ShaftLamps} of this frame, or 0 if there are none. */
    public static long shaftLampsAddress() {
        return active == null ? 0L : active.shaftLamps().address();
    }

    /** Whether rays to the sun or moon have everything around the camera to go by. */
    public static boolean isSunComplete() {
        return active != null && active.sun().isComplete();
    }

    public static void failSun(Throwable problem) {
        sunFailure = messageOf(problem);
        LOGGER.error("(Lightwork lighting) Ray traced shadows of the sun and moon stopped working, using shadow maps for them from now on", problem);
    }

    private static String messageOf(Throwable problem) {
        if (problem instanceof VirtualMachineError error) {
            throw error;
        }
        return problem.getMessage() != null ? problem.getMessage() : problem.getClass().getSimpleName();
    }

    static boolean wantsMobs() {
        if (LightingSettings.entityShadowMethod != EntityShadowMethod.RAY_TRACED) {
            mobFailure = null;
            return false;
        }
        return mobFailure == null;
    }

    static void failMobs(Throwable problem) {
        mobFailure = messageOf(problem);
        LOGGER.error("(Lightwork lighting) Ray traced shadows of mobs stopped working, using shadow maps for them from now on", problem);
    }

    /** What the last frame did for mobs. */
    public static MobScene.Counts mobCounts() {
        MobScene.Counts counts = active == null ? null : active.mobCounts();
        return counts == null ? MobScene.Counts.NONE : counts;
    }

    /** The scene if it has what global illumination needs. */
    public static @Nullable TracedScene getIlluminationScene() {
        return scene != null && scene.hasSurfaces() ? scene : null;
    }

    /** How many rays each spot of a surface sends for global illumination. */
    public static int raysPerSpot() {
        return TracedQuality.fromSettings().rays();
    }

    /** How many times that light is reflected. */
    public static int bounces() {
        return TracedQuality.fromSettings().bounces();
    }

    public static void init() {
        RayTracingSupport.register();
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (!VulkanOnly.switchedOff() && scene != null) {
                scene.chunkLoaded(chunk.getPos().x(), chunk.getPos().z());
            }
        });
    }

    /** Follows the settings. Null when shadow maps should be used. */
    public static @Nullable LightShadowProvider provider() {
        boolean wantsShadows = LightingSettings.hardwareRayTracing;
        boolean wantsIllumination = LightingSettings.globalIllumination == GlobalIllumination.RAY_TRACED && !AmbientTerrain.isUnavailable();
        if (wantsShadows && !wantedShadows || wantsIllumination && !wantedIllumination || wantsReflections && !wantedReflections) {
            failure = null;
            sunFailure = null;
            hasReportedUnavailable = false;
        }
        wantedShadows = wantsShadows;
        wantedIllumination = wantsIllumination;
        wantedReflections = wantsReflections;

        if (!wantsShadows && !wantsIllumination && !wantsReflections) {
            failure = null;
            close();
        } else if (failure == null) {
            start(wantsShadows, wantsIllumination);
        }
        return active;
    }

    private static void start(boolean wantsShadows, boolean wantsIllumination) {
        boolean hasScene = scene != null && scene.hasSurfaces() == wantsIllumination && scene.hasLooks() == wantsReflections;
        if (hasScene && isActive() == wantsShadows) {
            return;
        }

        String reason = unavailableReason();
        if (reason != null) {
            if (!hasReportedUnavailable) {
                LOGGER.info("(Lightwork lighting) Ray tracing is turned on but not available, using {}: {}", describeFallback(), reason);
                hasReportedUnavailable = true;
            }
            return;
        }

        try {
            if (!hasScene) {
                close();
                scene = new TracedScene(RayTracingSupport.device(), wantsIllumination, wantsReflections);
                reflected = wantsReflections ? new ReflectedScene(scene) : null;
                LOGGER.info("(Lightwork lighting) Ray tracing on {}", RayTracingSupport.describeDevice());
            }
            if (active != null) {
                active.close();
            }
            active = wantsShadows ? new RayQueryProvider(scene) : null;
        } catch (Throwable problem) {
            fail(problem);
        }
    }

    private static String describeFallback() {
        List<String> fallbacks = new ArrayList<>();
        if (wantedShadows) {
            fallbacks.add("shadow maps");
        }
        if (wantedIllumination) {
            fallbacks.add("global illumination without it");
        }
        if (wantedReflections) {
            fallbacks.add("reflections of what is on the screen");
        }
        return String.join(" and ", fallbacks);
    }

    /**
     * Prepares the frame, and goes back to shadow maps if that fails. {@code lights} can be anything if only global
     * illumination is on.
     */
    public static void update(List<RaytracedLight> lights, List<RaytracedLight> visible, LightFrame frame) {
        try {
            if (active != null) {
                active.update(lights, visible, frame);
            } else if (scene != null) {
                scene.update(List.of(), false, false, 0, frame);
            }
            if (reflected != null) {
                reflected.update(frame);
            }
        } catch (Throwable problem) {
            fail(problem);
        }
    }

    public static void fail(Throwable problem) {
        failure = messageOf(problem);
        LOGGER.error("(Lightwork lighting) Ray tracing stopped working, using {} from now on", describeFallback(), problem);

        // whatever broke can also be in the way of cleaning up, which must not take the game down
        try {
            close();
        } catch (Throwable second) {
            LOGGER.warn("(Lightwork lighting) Ray tracing could not be cleaned up, its memory stays in use until the game is closed", second);
        }
    }

    public static void blockChanged(BlockPos pos) {
        if (scene != null) {
            scene.blockChanged(pos);
        }
    }

    /** When blocks in a section or the light of the sky there changed. */
    public static void sectionChanged(int x, int y, int z) {
        if (scene != null) {
            scene.lightChanged(SectionPos.asLong(x, y, z));
        }
    }

    /**
     * How many sections within {@code radius} of the one a place is in the scene doesn't show yet although their chunks are
     * there with all around them, for tests. 0 where no terrain is wanted in the scene.
     */
    public static int missingAround(Vec3 place, int radius) {
        TracedTerrain terrain = scene == null ? null : scene.terrain();
        return terrain == null ? 0 : terrain.missingAround(SectionPos.of(BlockPos.containing(place)), radius);
    }

    public static boolean isSettled() {
        return scene != null && scene.isSettled();
    }

    /** For the debug screen, how far the scene is that all rays go through. */
    public static LightReport.Scene sceneState() {
        if (unavailableReason() != null) {
            return LightReport.Scene.UNAVAILABLE;
        }
        if (failure != null) {
            return LightReport.Scene.FAILED;
        }
        if (scene == null) {
            return LightReport.Scene.NONE;
        }
        if (scene.isWithoutTerrain()) {
            return LightReport.Scene.MOBS_ONLY;
        }
        return scene.isSettled() ? LightReport.Scene.COMPLETE : LightReport.Scene.BUILDING;
    }

    /** Numbers for the debug screen and for tests. */
    public static String describe() {
        return scene == null ? "off" : scene.describe() + (active == null ? "" : active.describeMobs() + active.sun().describe())
                + (reflected == null ? "" : reflected.describe());
    }

    public static void close() {
        RayQueryProvider provider = active;
        ReflectedScene oldReflected = reflected;
        TracedScene oldScene = scene;
        active = null;
        reflected = null;
        scene = null;
        if (oldReflected != null) {
            oldReflected.close();
        }
        if (provider != null) {
            provider.close();
        }
        if (oldScene != null) {
            oldScene.close();
        }
    }
}
