package com.thenathe.litelights.gui.debug;

import com.thenathe.litelights.api.LiteLightsApi;
import com.thenathe.litelights.config.DimensionOptions.Aspect;
import com.thenathe.litelights.config.RequiredMod;
import com.thenathe.litelights.config.ShadowMapSizes;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.feature.clouds.LayeredClouds;
import com.thenathe.litelights.render.feature.lightpost.LightPost;
import com.thenathe.litelights.render.feature.reflections.Reflections;
import com.thenathe.litelights.render.feature.skyfog.LiteClouds;
import com.thenathe.litelights.render.feature.water.WaterFlags;
import com.thenathe.litelights.render.feature.water.WaterRenderer;
import com.thenathe.litelights.render.frame.DimensionGate;
import com.thenathe.litelights.render.frame.FrameFlags;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.hdr.HdrOutput;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.jspecify.annotations.Nullable;

/**
 * What core's renderer did in the last frame, as far as the debug screen shows it. What Vibrancy's did is in
 * {@link com.thenathe.litelights.api.LightReport}.
 *
 * @param hasSodium     whether Sodium is there in a version that can be used
 * @param mobMap        whether mobs are drawn into a shadow map for the sun or moon
 * @param farDistance   how far far terrain is drawn, in blocks, or 0 while it isn't
 * @param cloudsDrawn   whether the chosen clouds are drawn here
 */
record DrawnEffects(boolean hasSodium, Sun sun, boolean mobMap, int mobReach, Mirrors mirrors, Sunbeams sunbeams,
                    float farDistance, boolean cloudsDrawn, Picture picture) {
    /** Why the sun and moon cast no shadows although they are to. */
    enum SunObstacle { NONE, NO_SUN, DIMENSION, UNDERWATER, FAILED }

    /**
     * @param map       whether the shadow map is drawn and read
     * @param rays      whether rays were asked for, which there may be nothing to send through yet
     * @param keepsPace whether the map follows the light, instead of being kept for a while
     * @param perSecond how often it is drawn then, 0 for every frame
     */
    record Sun(boolean map, boolean rays, boolean keepsPace, boolean glides, int perSecond, int mapSize, int reach, SunObstacle obstacle) {
    }

    enum MirrorKind { NONE, CURRENT, SCREEN_SPACE, RAY_TRACED }

    /** @param failed whether the chosen kind is off because it failed */
    record Mirrors(MirrorKind kind, boolean onSmoothBlocks, boolean failed) {
    }

    /**
     * @param wanted     whether they are on where the camera is, in the air or under water
     * @param inView     whether there are any to see now
     * @param traced     whether rays draw them
     * @param lampShafts whether those rays also draw the light around lamps
     * @param failed     whether the ones without rays are off because they failed
     */
    record Sunbeams(boolean wanted, boolean inView, boolean traced, boolean lampShafts, boolean failed, boolean raysFailed) {
    }

    record Picture(int renderWidth, int renderHeight, int windowWidth, int windowHeight, RenderSettings.AntiAliasing antiAliasing, boolean hdr) {
    }

    static DrawnEffects read(@Nullable Level level) {
        LiteLightsRenderer renderer = LiteLightsRenderer.get();
        RenderSettings settings = RenderSettingsAccess.current();
        FrameState frame = renderer.frame();
        boolean isUnderwater = (frame.featureFlags & FrameFlags.FEATURE_CAMERA_UNDERWATER) != 0;
        return new DrawnEffects(RequiredMod.SODIUM.installed(), sun(renderer, settings.shadows(), level, isUnderwater),
            renderer.drawsCreatureShadows() && !renderer.raysReplaceMaps(), settings.shadows().mobReach(), mirrors(settings.water()),
            sunbeams(settings, isUnderwater), LiteLightsApi.farTerrain().farDistance(), cloudsDrawn(settings), picture(settings, frame));
    }

    /**
     * The one place that says which kinds of shadows the sun has. Without the map while rays do all of it, {@code map} is
     * false and {@code rays} true, and the line leaves out what is about the map.
     */
    private static Sun sun(LiteLightsRenderer renderer, RenderSettings.Shadows shadows, @Nullable Level level, boolean isUnderwater) {
        boolean keepsPace = shadows.redraw() == RenderSettings.ShadowRedraw.EVERY_FRAME;
        return new Sun(renderer.shadowsActive() && !renderer.raysReplaceMaps(), renderer.sunHasRays(), keepsPace, keepsPace && shadows.glide(), shadows.redrawsPerSecond(),
            ShadowMapSizes.inUse(), shadows.reach(), obstacle(renderer, shadows, level, isUnderwater));
    }

    /** What LiteLightsRenderer.beforeLevel stops at, in the same order. */
    private static SunObstacle obstacle(LiteLightsRenderer renderer, RenderSettings.Shadows shadows, @Nullable Level level, boolean isUnderwater) {
        if (renderer.shadowsActive() || !shadows.enabled()) {
            return SunObstacle.NONE;
        }
        if (level == null || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) {
            return SunObstacle.NO_SUN;
        }
        if (!DimensionGate.allows(Aspect.SHADOWS)) {
            return SunObstacle.DIMENSION;
        }
        return isUnderwater && !shadows.inWater() ? SunObstacle.UNDERWATER : SunObstacle.FAILED;
    }

    private static Mirrors mirrors(RenderSettings.Water water) {
        WaterRenderer renderer = WaterRenderer.get();
        Reflections reflections = renderer.reflections();
        boolean hasAny = (renderer.activeFlags() & (WaterFlags.REFLECTIONS | WaterFlags.ICE_REFLECTIONS)) != 0;
        MirrorKind kind = !hasAny ? MirrorKind.NONE : switch (reflections.kind()) {
            case NONE -> MirrorKind.CURRENT;
            case SCREEN -> MirrorKind.SCREEN_SPACE;
            case RAYS -> MirrorKind.RAY_TRACED;
        };
        boolean hasFailed = !RenderFeatureStatus.mayRun(RenderFeature.WATER) || switch (water.reflectionKind()) {
            case CURRENT -> false;
            case SCREEN_SPACE -> !RenderFeatureStatus.mayRun(RenderFeature.SCREEN_REFLECTIONS);
            case RAY_TRACED -> !RenderFeatureStatus.mayRun(RenderFeature.SCREEN_REFLECTIONS)
                || !RenderFeatureStatus.mayRun(RenderFeature.TRACED_REFLECTIONS);
        };
        return new Mirrors(kind, reflections.mirrorsOnSolids(), hasFailed);
    }

    private static Sunbeams sunbeams(RenderSettings settings, boolean isUnderwater) {
        RenderSettings.Lighting lighting = settings.lighting();
        boolean isTraced = LightPost.get().tracesSunbeams(settings);
        RenderFeature withoutRays = isUnderwater ? RenderFeature.UNDERWATER_RAYS : RenderFeature.LIGHT_RAYS;
        return new Sunbeams(isUnderwater ? lighting.underwaterSunbeams() : lighting.sunbeams(), LightPost.get().drawsSunbeams(settings),
            isTraced, isTraced && lighting.lampShafts(), !RenderFeatureStatus.mayRun(withoutRays), !RenderFeatureStatus.mayRun(RenderFeature.LIGHT_SHAFTS));
    }

    /** The game leaves out clouds where the dimension has them see-through, Lightwork's own as well. */
    private static boolean cloudsDrawn(RenderSettings settings) {
        int colour = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cloudColor;
        if (ARGB.alpha(colour) == 0) {
            return false;
        }
        return LayeredClouds.chosen(settings) ? LayeredClouds.get().mayDraw() : LiteClouds.get().activeThisFrame();
    }

    private static Picture picture(RenderSettings settings, FrameState frame) {
        var window = Minecraft.getInstance().getWindow();
        return new Picture((int) frame.screen.x, (int) frame.screen.y, window.getWidth(), window.getHeight(),
            LightPost.get().antiAliasing(settings), HdrOutput.active());
    }
}
