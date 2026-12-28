package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.render.frame.FrameState;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * The blocks that changed a moment ago, for the passes that keep shadow rays' answers over several frames
 * ({@link ShadowMaskPass}): a ray that passes one of them is sent again at once and doesn't wait for its turn. A
 * change counts until every square of the screen has had its turn after it.
 */
public final class RecentChanges {
    /** With changes further apart than this, in blocks, every ray is sent again: one ball around them would say little. */
    private static final float WIDEST = 48.0f;
    /** How far around a changed block a ray counts as passing it, in blocks: the block's own corners, and a soft edge. */
    private static final float AROUND = 1.75f;

    private record Change(int x, int y, int z, int framesLeft) {
    }

    private final List<Change> changes = new ArrayList<>();
    /** Frames for which every ray is sent again, after more changes than the list holds; -1 when that began in this frame. */
    private int framesOfEverything;

    public void add(int blockX, int blockY, int blockZ) {
        if (changes.size() >= 256) {
            framesOfEverything = -1;
            return;
        }
        changes.add(new Change(blockX, blockY, blockZ, -1));
    }

    public void clear() {
        changes.clear();
        framesOfEverything = 0;
    }

    /** After the passes of a frame. A change from this frame is new for as many frames as all squares take, and two more for the picture to follow. */
    public void endFrame(int framesForAll) {
        List<Change> left = new ArrayList<>(changes.size());
        for (Change change : changes) {
            int framesLeft = change.framesLeft < 0 ? framesForAll + 2 : change.framesLeft - 1;
            if (framesLeft > 0) {
                left.add(new Change(change.x, change.y, change.z, framesLeft));
            }
        }
        changes.clear();
        changes.addAll(left);
        framesOfEverything = framesOfEverything < 0 ? framesForAll + 2 : Math.max(0, framesOfEverything - 1);
    }

    /**
     * Four floats: the middle of the changed blocks, relative to the corner of the camera's block, and how far around it
     * a ray has to pass to count. The last is below 0 without a change.
     */
    public void write(ByteBuffer push, int at, FrameState frame) {
        float[] ball = ball(frame.cameraBlockX, frame.cameraBlockY, frame.cameraBlockZ);
        for (int i = 0; i < 4; i++) {
            push.putFloat(at + i * 4, ball[i]);
        }
    }

    float[] ball(int cameraBlockX, int cameraBlockY, int cameraBlockZ) {
        if (framesOfEverything != 0) {
            return new float[] {0.0f, 0.0f, 0.0f, 1.0e6f};
        }
        if (changes.isEmpty()) {
            return new float[] {0.0f, 0.0f, 0.0f, -1.0f};
        }
        int lowX = Integer.MAX_VALUE, lowY = Integer.MAX_VALUE, lowZ = Integer.MAX_VALUE;
        int highX = Integer.MIN_VALUE, highY = Integer.MIN_VALUE, highZ = Integer.MIN_VALUE;
        for (Change change : changes) {
            lowX = Math.min(lowX, change.x);
            lowY = Math.min(lowY, change.y);
            lowZ = Math.min(lowZ, change.z);
            highX = Math.max(highX, change.x + 1);
            highY = Math.max(highY, change.y + 1);
            highZ = Math.max(highZ, change.z + 1);
        }
        float sizeX = highX - lowX;
        float sizeY = highY - lowY;
        float sizeZ = highZ - lowZ;
        float radius = 0.5f * (float) Math.sqrt(sizeX * sizeX + sizeY * sizeY + sizeZ * sizeZ) + AROUND;
        if (radius > WIDEST) {
            radius = 1.0e6f;
        }
        return new float[] {
            (lowX + highX) * 0.5f - cameraBlockX, (lowY + highY) * 0.5f - cameraBlockY, (lowZ + highZ) * 0.5f - cameraBlockZ, radius};
    }
}
