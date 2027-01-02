package com.thenathe.lightwork.farterrain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * The far-terrain shaders' maths, mirrored in Java (shaders/include/farterrain/far_light.glsl and
 * farterrain/far_terrain.fsh), and the Java side's encodings. Keep the mirrors in step with the
 * shaders.
 */
class FarTerrainMathTest {
    /** lightwork_far_shadow_own: pixel - (pixel - air) * (1 - ratio), per channel. */
    private static float shadowOwn(float pixel, float air, float ratio) {
        return Math.max(pixel - (pixel - air) * (1.0f - ratio), 0.0f);
    }

    /** lightwork_fog: surface * (1 - hidden) + air colour * hidden, then the edge fade the same way. */
    private static float fogged(float surface, float airColour, float hidden, float edgeColour, float edge) {
        float hazed = surface * (1.0f - hidden) + airColour * hidden;
        return hazed * (1.0f - edge) + edgeColour * edge;
    }

    @Test
    void darkeningAFoggedPixelMatchesShadingTheSurfaceBeforeTheFog() {
        Random random = new Random(7);
        for (int i = 0; i < 10_000; i++) {
            float surface = random.nextFloat();
            float airColour = random.nextFloat();
            float hidden = random.nextFloat();
            float edgeColour = random.nextFloat();
            float edge = random.nextFloat();
            float ratio = 0.3f + 0.7f * random.nextFloat();
            float pixel = fogged(surface, airColour, hidden, edgeColour, edge);
            // lightwork_far_air_in_pixel: the air's weighted share of the pixel.
            float air = airColour * hidden * (1.0f - edge) + edgeColour * edge;
            float expected = fogged(surface * ratio, airColour, hidden, edgeColour, edge);
            assertEquals(expected, shadowOwn(pixel, air, ratio), 1.0e-5f);
        }
    }

    @Test
    void aFullyFoggedPixelKeepsItsColourUnderAFarShadow() {
        float air = 0.62f;
        assertEquals(air, shadowOwn(air, air, 0.4f), 1.0e-6f);
    }

    /** lightwork_far_shadow_at's weight for one half-resolution texel. */
    private static float upsampleWeight(float bilinear, float texelDistance, float pixelDistance) {
        return bilinear / (Math.abs(texelDistance - pixelDistance) + 0.02f * pixelDistance + 0.5f);
    }

    @Test
    void theUpsamplePrefersTexelsAtThePixelsOwnDistance() {
        float pixel = 900.0f;
        float sameSurface = upsampleWeight(0.25f, 905.0f, pixel);
        float hillInFront = upsampleWeight(0.25f, 300.0f, pixel);
        assertTrue(sameSurface > 20.0f * hillInFront, sameSurface + " vs " + hillInFront);
    }

    @Test
    void heightfieldTexelsHoldTheTopAboveTheFloorAndWrap() {
        assertEquals(0, FarHeightfield.encode(-64, -64));
        assertEquals(135, FarHeightfield.encode(71, -64));
        assertEquals(0, FarHeightfield.encode(-70, -64));
        assertEquals((short) 65535, FarHeightfield.encode(70_000, 0));
        assertEquals(FarHeightfield.texel(5), FarHeightfield.texel(5 + FarHeightfield.SIZE));
        assertEquals(FarHeightfield.SIZE - 1, FarHeightfield.texel(-1));
    }

    @Test
    void pushConstantsFollowTheShaderBlock() {
        FarValues values = new FarValues();
        values.shadowTexelX = 0.25f;
        values.shadowFadeStart = 230.4f;
        values.seaSurfaceHeight = -40.0f;
        values.heightfieldReach = 1008.0f;
        values.playerReach = 1.9f;
        ByteBuffer buffer = ByteBuffer.allocate(FarValues.BYTES).order(ByteOrder.nativeOrder());
        values.writeForTerrain(buffer);
        assertEquals(0.25f, buffer.getFloat(8));
        assertEquals(230.4f, buffer.getFloat(32));
        assertEquals(-40.0f, buffer.getFloat(40));
        values.writeForShadows(buffer);
        assertEquals(1008.0f, buffer.getFloat(20));
        assertEquals(1.9f, buffer.getFloat(60));
    }

    private static final float OVERLAP = 0.01f;

    /** lightwork_far_overlap (far_land.vsh): how far a corner goes out along the face's two axes, in blocks, for a pixel this many blocks wide. */
    private static Vector2f overlap(Vector3f position, Vector3f axisA, Vector3f axisB, float pixel) {
        Vector3f view = new Vector3f(position).normalize();
        float flatness = Math.max(Math.abs(new Vector3f(axisA).cross(axisB).dot(view)), OVERLAP);
        return new Vector2f(new Vector3f(axisB).cross(view).length(), new Vector3f(axisA).cross(view).length()).mul(pixel * OVERLAP / flatness);
    }

    /** How far a step leaves the line through the place along the edge, as seen: the step's share across the line of sight and the edge. */
    private static float seenAcross(Vector3f position, Vector3f step, Vector3f edge) {
        Vector3f view = new Vector3f(position).normalize();
        Vector3f across = new Vector3f(edge).cross(view).normalize();
        return Math.abs(across.dot(step));
    }

    @Test
    void edgesOfFarFacesOverlapByTheSameOnTheScreenHoweverFlatTheyAreSeen() {
        Random random = new Random(11);
        Vector3f[] axes = {new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1)};
        for (int i = 0; i < 2_000; i++) {
            Vector3f position = new Vector3f(random.nextFloat() * 8_000 - 4_000, random.nextFloat() * 500 - 400, random.nextFloat() * 8_000 - 4_000);
            float pixel = position.length() / 983.0f;
            int without = random.nextInt(3);
            Vector3f axisA = axes[without == 0 ? 1 : 0];
            Vector3f axisB = axes[without == 2 ? 1 : 2];
            Vector2f out = overlap(position, axisA, axisB, pixel);
            float flatness = Math.abs(new Vector3f(axisA).cross(axisB).dot(new Vector3f(position).normalize()));
            if (flatness > OVERLAP) {
                assertEquals(OVERLAP, seenAcross(position, new Vector3f(axisA).mul(out.x), axisB) / pixel, 5.0e-4f);
                assertEquals(OVERLAP, seenAcross(position, new Vector3f(axisB).mul(out.y), axisA) / pixel, 5.0e-4f);
            }
            assertTrue(out.x <= pixel * 1.001f && out.y <= pixel * 1.001f, "no more than a pixel's width in blocks");
        }
    }

    /** lightwork_far_smoothing (far_smooth.fsh, FarSmoothing) for a picture this high, the projection's scale and how far out land is made of single blocks. */
    private static float smoothing(float distance, float height, float scale, float levelDistance) {
        float blockPixels = scale * height * 0.5f * Math.max(1.0f / distance, 0.7f / levelDistance);
        float t = Math.clamp((blockPixels - 1.5f) / 1.5f, 0.0f, 1.0f);
        return 1.0f - t * t * (3.0f - 2.0f * t);
    }

    @Test
    void landIsSmoothedWhereItsBlocksAreSmallAndNotThroughASpyglass() {
        float wide = (float) (1.0 / Math.tan(Math.toRadians(35.0)));
        float spyglass = (float) (1.0 / Math.tan(Math.toRadians(3.5)));
        assertEquals(0.0f, smoothing(256.0f, 1376.0f, wide, 2_048.0f));
        assertEquals(1.0f, smoothing(700.0f, 1376.0f, wide, 2_048.0f));
        assertEquals(1.0f, smoothing(4_096.0f, 1376.0f, wide, 2_048.0f));
        assertEquals(0.0f, smoothing(3_000.0f, 1376.0f, spyglass, 2_048.0f));
        float unrefined = smoothing(4_096.0f, 1376.0f, wide, 256.0f);
        assertTrue(unrefined > 0.0f && unrefined < 0.5f, "larger blocks are smoothed less, however far off: " + unrefined);
    }

    /** One over the distance along the view, which lightwork_far_block_pixels takes from the inverse matrix's last row. */
    @Test
    void theMatrixsLastRowGivesTheDistance() {
        Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(70.0), 2.5f, 4_608.0f, 0.05f, true);
        Matrix4f inverse = new Matrix4f(projection).rotateX(0.3f).rotateY(2.0f).translate(0.1f, -0.2f, 0.05f).invert();
        for (float distance : new float[] {300.0f, 1_000.0f, 4_096.0f}) {
            Vector4f clip = projection.transform(new Vector4f(0.0f, 0.0f, -distance, 1.0f));
            float nearness = inverse.m23() * (clip.z / clip.w) + inverse.m33();
            assertEquals(1.0f, nearness * distance, 0.01f);
        }
    }
}
