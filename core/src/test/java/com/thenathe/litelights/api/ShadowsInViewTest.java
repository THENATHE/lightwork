package com.thenathe.litelights.api;

import java.util.Random;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShadowsInViewTest {
    private static final Vec3 CAMERA = new Vec3(1000.5, 70, -2000.5);
    /** Looks along -Z. */
    private final Matrix4f matrix = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9.0f, 0.05f, 500);
    private final ShadowsInView view = new ShadowsInView();

    @BeforeEach
    void look() {
        view.look(matrix, CAMERA);
    }

    private static AABB box(double x, double y, double z) {
        return AABB.ofSize(CAMERA.add(x, y, z), 1, 2, 1);
    }

    @Test
    void seesWhatIsInFront() {
        assertTrue(view.sees(box(0, 0, -5)));
        assertFalse(view.sees(box(0, 0, 5)));
        assertFalse(view.sees(box(20, 0, -5)));
    }

    @Test
    void sunShadowsFallAwayFromTheSun() {
        AABB right = box(12, 0, -5);
        assertFalse(view.sees(right));
        assertTrue(view.seesSunShadow(right, new Vector3f(1, 0.3f, 0).normalize(), 64));
        assertFalse(view.seesSunShadow(right, new Vector3f(-1, 0.3f, 0).normalize(), 64));
        assertFalse(view.seesSunShadow(right, new Vector3f(1, 0.3f, 0).normalize(), 2), "too short to get there");
        assertTrue(view.seesSunShadow(box(0, 0, 5), new Vector3f(0, 0.3f, 1).normalize(), 64), "from behind the camera");
        assertFalse(view.seesSunShadow(box(0, 0, 5), new Vector3f(0, 0.3f, -1).normalize(), 64));
    }

    @Test
    void lampShadowsFallAwayFromTheLamp() {
        AABB behind = box(0, 0, 4);
        assertTrue(view.seesLampShadow(behind, CAMERA.x, CAMERA.y, CAMERA.z + 7, 14));
        assertFalse(view.seesLampShadow(behind, CAMERA.x, CAMERA.y, CAMERA.z + 7, 5), "the light ends before");
        assertFalse(view.seesLampShadow(behind, CAMERA.x, CAMERA.y, CAMERA.z - 3, 14), "the lamp is on the other side");
        assertTrue(view.seesLampShadow(behind, CAMERA.x, CAMERA.y, CAMERA.z + 4, 14), "in the middle of it");
    }

    /** Whatever ends up in the picture, on a surface or in the air, has to be found. */
    @Test
    void missesNoShadow() {
        Random random = new Random(26);
        int shown = 0;
        for (int round = 0; round < 20_000; round++) {
            Vec3 center = CAMERA.add(random.nextGaussian() * 12, random.nextGaussian() * 6, random.nextGaussian() * 12);
            AABB box = AABB.ofSize(center, 0.5 + random.nextDouble() * 3, 0.5 + random.nextDouble() * 3, 0.5 + random.nextDouble() * 3);
            Vec3 caster = new Vec3(
                box.minX + random.nextDouble() * box.getXsize(),
                box.minY + random.nextDouble() * box.getYsize(),
                box.minZ + random.nextDouble() * box.getZsize());

            Vector3f toSun = new Vector3f((float) random.nextGaussian(), Math.abs((float) random.nextGaussian()), (float) random.nextGaussian()).normalize();
            Vec3 inSunShadow = caster.subtract(new Vec3(toSun).scale(random.nextDouble() * 64));
            if (isInPicture(inSunShadow)) {
                shown++;
                assertTrue(view.seesSunShadow(box, toSun, 64), () -> box + " in the sun from " + toSun);
            }

            Vec3 lamp = center.add(random.nextGaussian() * 5, random.nextGaussian() * 5, random.nextGaussian() * 5);
            double radius = 1 + random.nextDouble() * 15;
            Vec3 way = caster.subtract(lamp);
            Vec3 inLampShadow = lamp.add(way.scale(1 + random.nextDouble() * 6));
            if (inLampShadow.distanceTo(lamp) <= radius && isInPicture(inLampShadow)) {
                shown++;
                assertTrue(view.seesLampShadow(box, lamp.x, lamp.y, lamp.z, radius), () -> box + " by a lamp at " + lamp);
            }
        }
        assertTrue(shown > 2000, "only " + shown + " to compare with");
    }

    private boolean isInPicture(Vec3 point) {
        Vector4f clip = matrix.transform(new Vector4f((float) (point.x - CAMERA.x), (float) (point.y - CAMERA.y), (float) (point.z - CAMERA.z), 1));
        return clip.w > 0 && Math.abs(clip.x) <= clip.w && Math.abs(clip.y) <= clip.w;
    }
}
