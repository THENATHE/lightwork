package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.api.GridRays;
import com.thenathe.lightwork.api.RealShadows;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.SkyLight;
import com.thenathe.lightwork.lighting.ext.EntityRenderStateExt;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * What the round shadows that the game draws under entities have to know about the real ones from here, see
 * {@link com.thenathe.lightwork.api.RoundShadows}. Goes by the lights of the last frame, as entities are extracted before
 * those of this one are known.
 */
public final class VanillaEntityShadows implements RealShadows {

    /** From 0 for an entity that no light casts a shadow of to 1 for one that has a clear shadow. */
    @Override
    public float strengthFor(EntityRenderState state) {
        if (!LightingSettings.enabled || !LightingSettings.hideVanillaEntityShadows || !LightingSettings.entityShadowsEnabled
                || EntityGeometry.isLeftOut(state.entityType) || GridRays.inUse() && !GridRays.boxes(state.entityType)) {
            return 0.0F;
        }

        int skyLevel = state.lightCoords >> 20 & 0xF;
        int skyShadowDistance = LightingSettings.skyLightEntityShadowDistance;

        // a real shadow that is hardly there takes the place of nothing
        float darkness = Math.min(LightingSettings.shadowDarkness * 4, 1);

        if (castsInSkyLight() && skyLevel > 0
                && state.distanceToCameraSq < skyShadowDistance * skyShadowDistance) {
            Vector3f color = SkyLight.getLightColor();
            float strength = skyLevel / 4.0F * Math.max(color.x, Math.max(color.y, color.z)) * 10;

            if (strength >= 1) {
                return darkness;
            }
        }

        if (!LightingSettings.entityShadowsInBlockLight) {
            return 0.0F;
        }

        float strongest = 0.0F;

        for (RaytracedLight light : BlockLightRenderer.getVisible()) {
            if (BlockLightRenderer.castsEntityShadows(light) && !light.isHidden(((EntityRenderStateExt) state).lightwork$getEntityId())) {
                strongest = Math.max(strongest, strengthOf(light, state));
            }
        }

        return strongest * darkness;
    }

    /** Only the sun and moon count here. */
    @Override
    public boolean isCasting() {
        return LightingSettings.enabled && LightingSettings.entityShadowsEnabled && castsInSkyLight();
    }

    /** Shadows from Lightwork's own map of mobs are none of these, it knows about them itself. */
    private static boolean castsInSkyLight() {
        return LightingSettings.entityShadowsInSkyLight && (SkyLight.isRendered() ? SkyLight.getShadows().hasEntityShadows() : RayTracing.hasMobsInSun());
    }

    /** Reaches 1 well inside of the light, which keeps the game's shadow from appearing at once on the way out. */
    private static float strengthOf(RaytracedLight light, EntityRenderState state) {
        float distance = (float) Math.sqrt(new Vec3(light.x, light.y, light.z).distanceToSqr(state.x, state.y, state.z));
        return Math.clamp((1 - distance / light.info.radius()) * 4, 0.0F, 1.0F);
    }
}
