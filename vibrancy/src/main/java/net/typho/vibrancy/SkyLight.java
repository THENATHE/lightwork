package net.typho.vibrancy;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.litelights.api.GridRays;
import com.thenathe.litelights.api.SunGlide;
import com.thenathe.litelights.api.SunShadows;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import com.thenathe.vibrancyvulkanized.render.BlockLightRenderer;
import com.thenathe.vibrancyvulkanized.render.EntityBatch;
import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import com.thenathe.vibrancyvulkanized.render.EntityLayers;
import com.thenathe.vibrancyvulkanized.render.LightFrame;
import com.thenathe.vibrancyvulkanized.render.LightPipelines;
import com.thenathe.vibrancyvulkanized.render.PushConstants;
import com.thenathe.vibrancyvulkanized.render.QuadDraws;
import com.thenathe.vibrancyvulkanized.render.SkyShadowMapProvider;
import com.thenathe.vibrancyvulkanized.render.SkyShadowProvider;
import com.thenathe.vibrancyvulkanized.render.VisibleTerrain;
import com.thenathe.vibrancyvulkanized.ambient.AmbientTerrain;
import com.thenathe.vibrancyvulkanized.render.SunTint;
import com.thenathe.vibrancyvulkanized.rt.RayTracing;
import com.thenathe.vibrancyvulkanized.surface.SurfaceShading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Light from the sun, the moon or an End flash.
 *
 * <p>LiteLights asks for the light of the sun and moon ({@link #lightWithoutShadows}) before the level is drawn, adds it as
 * the world is drawn and has the shadows for it. Only what colours it on the way is on maps from here then. Where it doesn't
 * ask, as for an End flash, the light is drawn in passes of its own, with shadows from here.
 */
public final class SkyLight {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final float PI = (float) Math.PI;

    /** Half the width of the shadow map in blocks, or more if shadows are to reach further. */
    private static final float SHADOW_DISTANCE = 256f;
    /** How far the sun moves on at once for its maps when they don't glide: steps this large, less than a pixel of a block 30 blocks away. */
    private static final float ANGLE_STEP = 0.1f;

    private static final Vector3f LUMINANCE = new Vector3f(0.2126f, 0.7152f, 0.0722f);

    /** Next to the brightness of the game's own flash. Upstream's value. */
    private static final float END_FLASH_BRIGHTNESS = 1.5f;

    private static SkyShadowProvider shadows = new SkyShadowMapProvider();

    private static boolean isRendered;
    /** Whether the light was asked for by {@link #lightWithoutShadows} for the frame that is about to be drawn. */
    private static boolean isAdded;
    private static boolean isAddedByTerrain;
    /** Where the maps that colour that light were placed for the frame that is about to be drawn, or null if they weren't. */
    private static SunShadows.@Nullable Placement tintPlacement;
    /** How those maps glide, or null if they don't. */
    private static SkyShadowProvider.@Nullable Glide tintGlide;
    /** Only for whether the light is on the move, which part of the map is drawn is up to the provider. */
    private static final SunGlide MOVEMENT = new SunGlide(1.0F);
    /** Where the light is, in radians from where it rises. */
    private static float lightAngle;
    private static Vector3f lightDirection = new Vector3f(0f, 0f, 1f);
    private static final Vector3f lightColor = new Vector3f(0f);

    private static final Matrix4f skyMatrix = new Matrix4f();

    private SkyLight() {
    }

    public static SkyShadowProvider getShadows() {
        return shadows;
    }

    /** Replaces shadow maps with another provider, the old one is closed. Keeps what it has if the new one doesn't work here. */
    public static void setShadows(SkyShadowProvider provider) {
        String reason = provider.unavailableReason();

        if (reason != null) {
            LOGGER.warn("(Vibrancy) Keeping {}, {} is not available: {}", shadows.getClass().getSimpleName(), provider.getClass().getSimpleName(), reason);
            return;
        }

        shadows.close();
        shadows = provider;
    }

    /** Whether light is drawn in passes of its own. */
    public static boolean isRendered() {
        return isRendered;
    }

    /** Whether terrain and everything on it is drawn with the light already in it, which is how Realtime and Ray Traced do it. */
    public static boolean isAddedByTerrain() {
        return isAddedByTerrain;
    }

    /**
     * The light alone, for a lighting mode that adds it while the world is drawn. Null if there is none. Of the shadows only what
     * colours the light is placed, see {@link SunTint}.
     */
    public static @Nullable Vector3fc lightWithoutShadows(SunShadows.Placement placement) {
        var level = Minecraft.getInstance().level;

        if (!VibrancySettings.enabled || !VibrancySettings.skyLightEnabled || level == null || level.dimensionType().hasEndFlashes()) {
            return null;
        }

        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        if (!updateSunOrMoon(level, placement.sunAngle(), partialTick)) {
            return null;
        }

        isAdded = true;

        // Hardware rays find out about colours by themselves. Grid rays know none, and no map is drawn to make up for it.
        if (!GridRays.inUse() && !RayTracing.replacesMaps() && VibrancySettings.skyLightTranslucentEnabled && Vibrancy.getSectionManager() != null && shadows.useOnlyTints(true)) {
            placeTints(placement);
            tintPlacement = placement;
        }

        return lightColor.mul(VibrancySettings.skyLightBrightness, new Vector3f());
    }

    private static void placeTints(SunShadows.Placement placement) {
        float halfWidth = Math.max(SHADOW_DISTANCE, placement.reach());
        boolean isTurning = placement.glides() && MOVEMENT.isTurning(lightAngle, System.nanoTime());
        float shownAngle = isTurning ? lightAngle : inSteps(lightAngle);
        turnSky(shownAngle, skyMatrix);

        if (placement.glides()) {
            tintGlide = shadows.placeGliding(angle -> turnSky(angle, new Matrix4f()).scale(1f / halfWidth), shownAngle, isTurning,
                    placement.x(), placement.y(), placement.z());
        } else {
            tintGlide = null;
            shadows.place(new Matrix4f(skyMatrix).scale(1f / halfWidth), placement.x(), placement.y(), placement.z());
        }
    }

    /** From positions relative to the camera to a map, as the provider's matrices are for the camera's block. */
    private static Matrix4f fromCamera(Matrix4fc fromBlock, SunShadows.Placement placement) {
        return fromBlock.translate(
                (float) (placement.x() - (int) placement.x()),
                (float) (placement.y() - (int) placement.y()),
                (float) (placement.z() - (int) placement.z()),
                new Matrix4f());
    }

    private static void updateTint(LightFrame frame) {
        SunShadows.Placement placement = tintPlacement;
        tintPlacement = null;

        if (placement == null) {
            SunTint.close();
            return;
        }

        shadows.update(frame);
        Matrix4f toLeft = fromCamera(shadows.getShadowMatrix(), placement);

        if (tintGlide == null) {
            SunTint.update(toLeft, toLeft, 0f, shadows.hasTints());
        } else {
            SunTint.update(toLeft, fromCamera(tintGlide.toRightMap(), placement), tintGlide.rightShare(), shadows.hasTints());
        }
    }

    /** The matrix turns the world so that the light comes from -Z, this is the way back. */
    private static Vector3f towardsLight(Matrix4fc sky) {
        return new Vector4f(0f, 0f, -1f, 0f).mul(sky.invert(new Matrix4f())).xyz(new Vector3f());
    }

    private static float inSteps(float angle) {
        float step = (float) Math.toRadians(ANGLE_STEP);
        return (float) Math.rint(angle / step) * step;
    }

    /** Turns the world so that a light at an angle over the horizon comes from -Z. */
    private static Matrix4f turnSky(float angle, Matrix4f matrix) {
        return matrix.rotationX(-angle).rotateY((float) Math.toRadians(90));
    }

    public static Vector3f getLightDirection() {
        return lightDirection;
    }

    /** Where the sun or moon really is, in radians from where it rises. {@link #getLightDirection} can be half a step off. */
    public static float getLightAngle() {
        return lightAngle;
    }

    /** The direction of the sun or moon when it is at an angle like that of {@link #getLightAngle}. */
    public static Vector3f directionAt(float angle) {
        return towardsLight(turnSky(angle, new Matrix4f()));
    }

    public static Vector3f getLightColor() {
        return lightColor;
    }

    /** The game's own End flash lights everything evenly, it is left out when this draws one with shadows. */
    public static boolean replacesEndFlash(ClientLevel level) {
        return VibrancySettings.enabled && !RayTracing.replacesMaps() && VibrancySettings.hideEndFlash && VibrancySettings.skyLightEnabled && level.dimensionType().hasEndFlashes();
    }

    /** Returns false if there is no light at the moment. */
    private static boolean updateLight(ClientLevel level, float partialTick) {
        var sky = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.skyRenderState;

        if (level.dimensionType().hasEndFlashes()) {
            if (!updateEndFlash(level, partialTick)) {
                return false;
            }
        } else {
            if (!updateSunOrMoon(level, sky.sunAngle, partialTick)) {
                return false;
            }

            turnSky(inSteps(lightAngle), skyMatrix);
        }

        return finishLight(SHADOW_DISTANCE);
    }

    /** Returns false if there is nothing to see of the light. */
    private static boolean finishLight(float halfWidth) {
        // in the other lighting modes it only bounces, which the slider for the light that is drawn has no say in
        if (VibrancySettings.skyLightEnabled) {
            lightColor.mul(VibrancySettings.skyLightBrightness);
        }

        lightDirection = towardsLight(skyMatrix);
        skyMatrix.scale(1f / halfWidth);

        return lightColor.x + lightColor.y + lightColor.z > 1e-3f;
    }

    private static boolean updateEndFlash(ClientLevel level, float partialTick) {
        var minecraft = Minecraft.getInstance();
        var state = level.endFlashState();

        if (minecraft.options.hideLightningFlash().get() || state == null) {
            return false;
        }

        float intensity = state.getIntensity(partialTick);

        if (minecraft.gui.hud.getBossOverlay().shouldCreateWorldFog()) {
            intensity /= 3;
        }

        skyMatrix.rotationX((float) Math.toRadians(state.getXAngle()));
        skyMatrix.rotateY((float) Math.toRadians((double) state.getYAngle() + 180));
        minecraft.gameRenderer.gameRenderState().lightmapRenderState.skyLightColor.mul(END_FLASH_BRIGHTNESS * intensity, lightColor);
        return true;
    }

    private static boolean updateSunOrMoon(ClientLevel level, float sunAngle, float partialTick) {
        var info = SkyLightInfoLoader.getRegistry().get(level.dimension().identifier());
        var sky = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.skyRenderState;

        if (info == null || sky.skybox != DimensionType.Skybox.OVERWORLD) {
            return false;
        }

        float horizonAngle = Mth.positiveModulo((float) (Math.PI / 2) + sunAngle, 2 * PI);
        boolean isDay = horizonAngle < PI;
        lightAngle = isDay ? horizonAngle : horizonAngle - PI;

        if (isDay) {
            var sunriseColor = sky.sunriseAndSunsetColor;
            info.sunColor().lerp(new Vector3f(sunriseColor.x(), sunriseColor.y(), sunriseColor.z()), Math.clamp(sunriseColor.w(), 0f, 1f), lightColor);
        } else {
            info.moonColor().mul(DimensionType.MOON_BRIGHTNESS_PER_PHASE[sky.moonPhase.index()], lightColor);
        }

        float grey = lightColor.dot(LUMINANCE);
        lightColor.set(
                Math.max(Mth.lerp(VibrancySettings.skyLightColour, grey, lightColor.x), 0f),
                Math.max(Mth.lerp(VibrancySettings.skyLightColour, grey, lightColor.y), 0f),
                Math.max(Mth.lerp(VibrancySettings.skyLightColour, grey, lightColor.z), 0f));
        lightColor.mul((float) Math.sqrt(Math.max((float) Math.sin(lightAngle), 0f)));
        lightColor.mul(Math.clamp(1 - level.getRainLevel(partialTick) * 0.75f - level.getThunderLevel(partialTick) * 0.75f, 0f, 1f));
        lightColor.mul(info.brightness());
        return true;
    }

    /** Frees the shadow maps, until the next {@link #prepare} that has light. */
    public static void stop() {
        isRendered = false;
        SunTint.close();
        shadows.close();
    }

    /** For everything that happens outside of render passes. */
    public static void prepare(LightFrame frame) {
        isAddedByTerrain = isAdded;
        isAdded = false;
        boolean isTinted = tintPlacement != null;
        updateTint(frame);

        var level = Minecraft.getInstance().level;
        // light that isn't drawn still bounces
        boolean hasLight = level != null && updateLight(level, frame.partialTick);

        if (!hasLight) {
            lightColor.zero();
        }

        // light of its own would need maps, and goes without them only by not being there
        if (!VibrancySettings.skyLightEnabled || isAddedByTerrain || RayTracing.replacesMaps()) {
            if (isTinted) {
                isRendered = false;
            } else {
                stop();
            }

            return;
        }

        isRendered = hasLight;

        if (isRendered) {
            shadows.useOnlyTints(false);
            shadows.place(skyMatrix, frame.camera.x, frame.camera.y, frame.camera.z);
            shadows.update(frame);
        }
    }

    public static void render(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!isRendered && (!SurfaceShading.hasSkySheen() || !translucent && AmbientTerrain.hasSunOnSurfaces())) {
            return;
        }

        if (!VisibleTerrain.hasAny(translucent, HiddenLight::isAnySkylit)) {
            return;
        }

        var pipeline = isRendered ? LightPipelines.skyLight(shadows, null, translucent) : LightPipelines.skySheen(translucent);

        if (!LightPipelines.use(pass, pipeline)) {
            return;
        }

        BlockLightRenderer.bindTerrainTextures(pass);

        int flags = isRendered ? shadows.bind(pass) : 0;

        VisibleTerrain.draw(pass, pipeline, frame.camera, translucent, HiddenLight::isAnySkylit, region -> PushConstants.begin()
                .mat4(shadows.getShadowMatrix())
                .vec4(
                        region.getOriginX() - frame.camera.intX,
                        region.getOriginY() - frame.camera.intY,
                        region.getOriginZ() - frame.camera.intZ,
                        flags
                )
                .vec4(lightDirection.x, lightDirection.y, lightDirection.z, frame.ageOf(region))
                .vec4(lightColor.x, lightColor.y, lightColor.z, region.getId())
                .push(pass));
    }

    public static void renderEntities(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!isRendered || !VibrancySettings.skyLightOnEntities) {
            return;
        }

        var camera = new Vec3(frame.camera.x, frame.camera.y, frame.camera.z);
        int flags = shadows.bind(pass);
        EntityLayers.bind(pass);
        VertexFormat format = null;
        boolean isUsable = false;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (batch.key.isTranslucent() != translucent || !batch.hasLightLevel()) {
                continue;
            }

            if (batch.key.format() != format) {
                format = batch.key.format();
                isUsable = EntityGeometry.usePipeline(pass, LightPipelines.skyLight(shadows, format, translucent));
            }

            if (isUsable) {
                renderBatch(pass, batch, camera, flags);
            }
        }
    }

    private static void renderBatch(RenderPass pass, EntityBatch batch, Vec3 camera, int flags) {
        batch.bindTexture(pass);

        // most are close enough to get all of the light and can be drawn together
        for (int part = 0; part < batch.size(); part++) {
            var entity = batch.entry(part);

            if (entity.isVisible && entityStrength(entity, camera) == 1f) {
                batch.collect(part);
            }
        }

        if (!QuadDraws.isEmpty()) {
            pushEntityConstants(pass, flags, 1f, batch.getLayers());
            QuadDraws.draw(pass);
        }

        for (int part = 0; part < batch.size(); part++) {
            var entity = batch.entry(part);
            float strength = entityStrength(entity, camera);

            if (entity.isVisible && strength > 0f && strength < 1f) {
                batch.collect(part);
                pushEntityConstants(pass, flags, strength, batch.getLayers());
                QuadDraws.draw(pass);
            }
        }
    }

    private static void pushEntityConstants(RenderPass pass, int flags, float strength, float layers) {
        PushConstants.begin()
                .mat4(shadows.getShadowMatrix())
                .vec4(0f, 0f, 0f, flags)
                .vec4(lightDirection.x, lightDirection.y, lightDirection.z, layers)
                .vec4(lightColor.x * strength, lightColor.y * strength, lightColor.z * strength, 0f)
                .push(pass);
    }

    /** Entities further away than their shadows reach are not lit, so the light on them fades out before that. */
    private static float entityStrength(EntityGeometry.Entry entity, Vec3 camera) {
        float distance = (float) Math.sqrt(entity.bounds.distanceToSqr(camera));
        float end = VibrancySettings.skyLightEntityShadowDistance;
        return Math.clamp((end - distance) / (end * 0.25f), 0f, 1f);
    }
}
