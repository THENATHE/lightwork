package com.thenathe.litelights.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions.SunbeamRate;
import com.thenathe.litelights.render.frame.FrameState;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** When sunbeams are worked out anew, and where those of an earlier frame are found again. */
class KeptSunbeamsTest {
    private static final double MILLISECOND = 1.0e6;

    @Test
    void everyFrameIsEveryFrame() {
        assertTrue(KeptSunbeams.isTime(SunbeamRate.EVERY_FRAME, 0L, 1));
    }

    @Test
    void theRateCapsHowOften() {
        // at 200 frames a second every fourth frame, though that one is a little early
        assertFalse(isTime(SunbeamRate.RATE_60, 5.0));
        assertFalse(isTime(SunbeamRate.RATE_60, 10.0));
        assertTrue(isTime(SunbeamRate.RATE_60, 15.1));
        assertTrue(isTime(SunbeamRate.RATE_120, 8.0));
        assertFalse(isTime(SunbeamRate.RATE_30, 25.0));
    }

    @Test
    void aGameAtTheRateOrBelowLosesNothing() {
        assertTrue(isTime(SunbeamRate.RATE_60, 16.0));
        assertTrue(isTime(SunbeamRate.RATE_30, 33.0));
    }

    private static boolean isTime(SunbeamRate rate, double milliseconds) {
        return KeptSunbeams.isTime(rate, (long) (milliseconds * MILLISECOND), 1);
    }

    @Test
    void theCornersMoveWithATurnAndNotWithAStep() {
        Matrix4f before = view(0.0f);
        assertEquals(0.0f, KeptSunbeams.farthestCorner(before, view(0.0f).invert()), 1.0e-3f);
        // a step to the side leaves what is far where it was
        assertTrue(KeptSunbeams.farthestCorner(new Matrix4f(before).translate(0.2f, 0.0f, 0.0f), view(0.0f).invert()) < 0.003f);
        assertTrue(KeptSunbeams.farthestCorner(before, view(1.0f).invert()) < KeptSunbeams.FARTHEST_TURN);
        assertTrue(KeptSunbeams.farthestCorner(before, view(5.0f).invert()) > KeptSunbeams.FARTHEST_TURN);
        assertEquals(Float.MAX_VALUE, KeptSunbeams.farthestCorner(before, view(180.0f).invert()));
    }

    @Test
    void theShadersFindAPlaceWhereItWas() {
        FrameState then = frame(100, 0.25f, 0.0f);
        KeptSunbeams kept = new KeptSunbeams();
        kept.workedOut(then, "anything");
        // over the border of a block, and turned a little
        FrameState now = frame(101, 0.05f, 2.0f);
        ByteBuffer push = ByteBuffer.allocate(80).order(ByteOrder.nativeOrder());
        kept.write(push, 16, now, true);

        assertEquals(0.8f, push.getFloat(64), 1.0e-6f);
        assertEquals(0.0f, push.getFloat(68));
        assertEquals(1.0f, push.getFloat(76));
        Vector3f fromNow = new Vector3f(3.0f, 1.0f, -20.0f);
        Vector4f where = then.viewProjection.transform(new Vector4f(fromNow.x + 0.8f, fromNow.y, fromNow.z, 1.0f));
        assertEquals(where.x, row(push, 16, fromNow), 1.0e-3f);
        assertEquals(where.y, row(push, 32, fromNow), 1.0e-3f);
        assertEquals(where.w, row(push, 48, fromNow), 1.0e-3f);
    }

    private static float row(ByteBuffer push, int at, Vector3f place) {
        return push.getFloat(at) * place.x + push.getFloat(at + 4) * place.y + push.getFloat(at + 8) * place.z + push.getFloat(at + 12);
    }

    private static FrameState frame(int blockX, float fractionX, float yaw) {
        FrameState frame = new FrameState();
        frame.cameraBlockX = blockX;
        frame.cameraFraction.set(fractionX, 0.5f, 0.5f);
        frame.viewProjection.set(view(yaw));
        return frame;
    }

    /** As the game has it: what is far away has a depth of 0. */
    private static Matrix4f view(float yaw) {
        return new Matrix4f().perspective((float) Math.toRadians(70.0), 16.0f / 9.0f, 1000.0f, 0.05f, true).rotateY((float) Math.toRadians(yaw));
    }
}
