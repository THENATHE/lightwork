package com.thenathe.lightwork.lighting.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class OwnLightsTest {
    @Test
    void onlyMakesThingsBrighter() {
        int dusk = LightCoordsUtil.pack(6, 9);
        assertEquals(dusk, OwnLights.atLeast(dusk, 0.0F));
        assertEquals(dusk, OwnLights.atLeast(dusk, 6.0F));
        assertEquals(LightCoordsUtil.pack(11, 9), OwnLights.atLeast(dusk, 11.0F));
        assertEquals(LightCoordsUtil.pack(15, 9), OwnLights.atLeast(dusk, 15.0F));
    }

    @Test
    void isSmoothBetweenLevels() {
        assertEquals(LightCoordsUtil.smoothPack(120, 0), OwnLights.atLeast(0, 7.5F));
    }

    @Test
    void whatNoFileHasAColourForIsLikeATorchOfItsLevel() {
        BlockLightType.Raytraced.Info torch = GlowInfo.plain(new Vector3f(0.5F, 0.25F, 0.0F), 14);
        assertEquals(new Vector3f(0.5F, 0.25F, 0.0F), torch.color());
        assertEquals(RaytracedLight.MAX_LIGHT_RADIUS, torch.radius());
        BlockLightType.Raytraced.Info half = GlowInfo.plain(new Vector3f(1.0F, 0.5F, 0.0F), 7);
        assertEquals(new Vector3f(0.25F, 0.125F, 0.0F), half.color());
        assertEquals(RaytracedLight.MAX_LIGHT_RADIUS / 2.0F, half.radius());
        assertEquals(4.0F, GlowInfo.plain(new Vector3f(1.0F), 1).radius());
        assertEquals(new Vector3f(0.5F), GlowInfo.plain(new Vector3f(), 14).color(), "black glows white");
    }
}
