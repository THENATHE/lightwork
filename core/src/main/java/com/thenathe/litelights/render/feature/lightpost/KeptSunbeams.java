package com.thenathe.litelights.render.feature.lightpost;

import com.thenathe.litelights.config.LiteLightsOptions.SunbeamRate;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.post.PostContext;
import java.nio.ByteBuffer;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

/**
 * When sunbeams have to be worked out anew, and from where the last ones were ("Sunbeam updates"). They cost the same in
 * every frame, so at 200 frames a second a player paid for them 200 times. In the frames in between, those of the last time
 * are blended onto the picture again, each pixel taking them from where its place was on the screen then
 * (light_post/rays_composite.glsl).
 *
 * <p>That is right as long as little has changed. So whatever makes a difference that could be seen has them worked out at
 * once, whatever the rate: a camera that moves fast or turns so far that a part of the picture is new, another world, a jump
 * in time, other settings.
 */
final class KeptSunbeams {
    /** For tests: worked out in every so many frames, however long those take, where the rate isn't Every frame. */
    private static final int FRAMES_FOR_TESTS = Integer.getInteger("litelights.debug.sunbeamFrames", 0);
    /** A frame that comes this share of the time too early counts as on time, as no two frames take equally long. */
    private static final double EARLY = 0.1;
    /** How far the camera may move before what is near and what is far have parted too much on the screen, in blocks. */
    static final double FARTHEST_MOVE = 0.2;
    /** How far a corner of the picture may move, as a share of the screen: that much at the edge has no beams of its own then. */
    static final float FARTHEST_TURN = 0.04f;
    /** How far the sun may turn, as the cosine of a quarter of a degree. */
    private static final float SUN_MOVED = 0.99999f;

    private final FrameTrail trail = new FrameTrail();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Vector3d camera = new Vector3d();
    private final Vector3f sun = new Vector3f();
    private final Vector3f light = new Vector3f();
    /** What the beams were worked out for. With anything else those that are kept are of no use. */
    private @Nullable Object kind;
    private long workedOutAt;
    private int framesSince;
    private boolean hasHistory;

    /** Once in every frame that shows beams. Whether they are to be worked out in this one. */
    boolean isDue(PostContext context, Object wanted, SunbeamRate rate) {
        FrameState frame = context.frame();
        boolean followsOn = trail.followsOn(context) && wanted.equals(kind);
        hasHistory = followsOn;
        framesSince++;
        return !followsOn || isTime(rate, System.nanoTime() - workedOutAt, framesSince)
            || camera.distance(cameraOf(frame)) > FARTHEST_MOVE
            || farthestCorner(fromHere(frame), frame.inverseViewProjection) > FARTHEST_TURN
            || directionOf(frame.sunDirection).dot(sun) < SUN_MOVED || directionOf(frame.shadowLightDirection).dot(light) < SUN_MOVED;
    }

    static boolean isTime(SunbeamRate rate, long nanosSince, int framesSince) {
        if (rate == SunbeamRate.EVERY_FRAME) {
            return true;
        }
        return FRAMES_FOR_TESTS > 0 ? framesSince >= FRAMES_FOR_TESTS : nanosSince >= 1.0e9 / rate.perSecond() * (1.0 - EARLY);
    }

    /**
     * How far any corner of the picture is from where it was, as a share of the screen. What is far away counts here, which
     * only turning and zooming move.
     */
    static float farthestCorner(Matrix4fc fromHere, Matrix4fc inverseViewProjection) {
        float farthest = 0.0f;
        for (int corner = 0; corner < 4; corner++) {
            float x = (corner & 1) * 2 - 1;
            float y = (corner & 2) - 1;
            Vector3f far = inverseViewProjection.transformProject(new Vector3f(x, y, 0.001f));
            float ahead = fromHere.m03() * far.x + fromHere.m13() * far.y + fromHere.m23() * far.z + fromHere.m33();
            if (ahead <= 0.0f) {
                return Float.MAX_VALUE;
            }
            Vector3f before = fromHere.transformProject(far);
            farthest = Math.max(farthest, Math.max(Math.abs(before.x - x), Math.abs(before.y - y)) * 0.5f);
        }
        return farthest;
    }

    /** Whether what was gathered over the last times goes on from there. After {@link #isDue}. */
    boolean hasHistory() {
        return hasHistory;
    }

    /** They were worked out in this frame. */
    void workedOut(FrameState frame, Object kind) {
        this.kind = kind;
        viewProjection.set(frame.viewProjection);
        camera.set(cameraOf(frame));
        sun.set(directionOf(frame.sunDirection));
        light.set(directionOf(frame.shadowLightDirection));
        workedOutAt = System.nanoTime();
        framesSince = 0;
    }

    /** This frame shows them, whether they are its own or not. */
    void shown() {
        trail.drawn();
    }

    void forget() {
        trail.forget();
        kind = null;
    }

    /** From a place relative to the camera to where it was on the screen when the beams were worked out. */
    private Matrix4f fromHere(FrameState frame) {
        Vector3d now = cameraOf(frame);
        return new Matrix4f(viewProjection).translate((float) (now.x - camera.x), (float) (now.y - camera.y), (float) (now.z - camera.z));
    }

    /**
     * That matrix for the shaders, 64 bytes: its rows for x, y and w, and how far the camera has moved since. The last number
     * is 1 if these beams are {@code kept} from an earlier frame, and 0 if they are this frame's own.
     */
    void write(ByteBuffer push, int at, FrameState frame, boolean kept) {
        writeRows(push, at, frame);
        Vector3d moved = cameraOf(frame).sub(camera);
        push.putFloat(at + 48, (float) moved.x).putFloat(at + 52, (float) moved.y).putFloat(at + 56, (float) moved.z);
        push.putFloat(at + 60, kept ? 1.0f : 0.0f);
    }

    /** The first 48 bytes of that alone. */
    void writeRows(ByteBuffer push, int at, FrameState frame) {
        Matrix4f fromHere = fromHere(frame);
        int[] rows = {0, 1, 3};
        for (int i = 0; i < rows.length; i++) {
            for (int column = 0; column < 4; column++) {
                push.putFloat(at + i * 16 + column * 4, fromHere.get(column, rows[i]));
            }
        }
    }

    private static Vector3d cameraOf(FrameState frame) {
        return new Vector3d(frame.cameraBlockX + (double) frame.cameraFraction.x, frame.cameraBlockY + (double) frame.cameraFraction.y,
            frame.cameraBlockZ + (double) frame.cameraFraction.z);
    }

    private static Vector3f directionOf(Vector4fc direction) {
        return new Vector3f(direction.x(), direction.y(), direction.z());
    }
}
