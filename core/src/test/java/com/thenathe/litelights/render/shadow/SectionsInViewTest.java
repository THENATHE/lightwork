package com.thenathe.litelights.render.shadow;

import com.thenathe.litelights.api.ShadowsInView;
import java.util.Random;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SectionsInViewTest {
    private static final double LENGTH = 1_000.0;

    private static Matrix4f view(float yaw, float pitch) {
        return new Matrix4f().setPerspective((float) Math.toRadians(70), 16f / 9f, 0.05f, 1_000f, true).rotateX(pitch).rotateY(yaw);
    }

    @Test
    void leavesOutNoSectionWhoseShadowCanBeSeen() {
        Random random = new Random(7);
        SectionsInView sections = new SectionsInView();
        ShadowsInView exact = new ShadowsInView();
        int leftOut = 0;
        for (int round = 0; round < 200; round++) {
            Matrix4f view = view(random.nextFloat() * 7, random.nextFloat() * 3 - 1.5f);
            Vector3d camera = new Vector3d(random.nextInt(20_000) - 10_000, random.nextInt(200), random.nextInt(20_000));
            Vector3f light = new Vector3f(random.nextFloat() - 0.5f, random.nextFloat() * 0.5f + 0.05f, 0f).normalize();
            sections.look(view, camera, light, LENGTH);
            exact.look(view, new Vec3(camera.x, camera.y, camera.z));
            for (int i = 0; i < 100; i++) {
                double x = camera.x + random.nextInt(400) - 200;
                double y = camera.y + random.nextInt(200) - 100;
                double z = camera.z + random.nextInt(400) - 200;
                AABB section = new AABB(x - 8, y - 8, z - 8, x + 8, y + 8, z + 8);
                if (exact.seesSunShadow(section, light, LENGTH)) {
                    assertTrue(sections.seesShadowOf(x, y, z), "round " + round + ", section " + i);
                } else if (!sections.seesShadowOf(x, y, z)) {
                    leftOut++;
                }
            }
        }
        assertTrue(leftOut > 3_000, "but many whose shadow can't be: " + leftOut);
    }

    @Test
    void behindTheCameraOnlyWhatTheLightComesPastCounts() {
        SectionsInView sections = new SectionsInView();
        // looking along -Z
        sections.look(view(0, 0), new Vector3d(), new Vector3f(0, 0.6f, 0.8f), LENGTH);
        assertTrue(sections.seesShadowOf(0, 60, 80), "the light is behind the camera, and so is what is in its way");
        sections.look(view(0, 0), new Vector3d(), new Vector3f(0, 0.6f, -0.8f), LENGTH);
        assertFalse(sections.seesShadowOf(0, 60, 80), "the light is in front, and the shadow goes further back");
    }
}
