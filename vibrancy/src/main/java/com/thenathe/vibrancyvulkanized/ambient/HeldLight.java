package com.thenathe.vibrancyvulkanized.ambient;

import com.thenathe.vibrancyvulkanized.dynamic.DynamicLight;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLights;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * Lights that move, for Smooth light. The volume only knows lamps, so terrain and entities take these from here, but never
 * more of them than the game's own light has.
 */
final class HeldLight {
    static final int MOST = DynamicLights.MOST;

    private List<DynamicLight> lights = List.of();
    private double cameraX;
    private double cameraY;
    private double cameraZ;

    void follow(List<DynamicLight> lights, double cameraX, double cameraY, double cameraZ) {
        this.lights = lights;
        this.cameraX = cameraX;
        this.cameraY = cameraY;
        this.cameraZ = cameraZ;
    }

    int count() {
        return lights.size();
    }

    /** As u_AmbientHeld in ambient_volume.glsl. */
    void write(ByteBuffer target) {
        for (DynamicLight light : lights) {
            target.putFloat((float) (light.glowX() - cameraX)).putFloat((float) (light.glowY() - cameraY)).putFloat((float) (light.glowZ() - cameraZ))
                    .putFloat(light.luminance());
        }
        for (int rest = lights.size(); rest < MOST; rest++) {
            target.putFloat(0.0F).putFloat(0.0F).putFloat(0.0F).putFloat(0.0F);
        }
    }

    float levelAt(double x, double y, double z) {
        float brightest = 0.0F;
        for (DynamicLight light : lights) {
            brightest = Math.max(brightest, light.levelAt(x, y, z));
        }
        return brightest;
    }
}
