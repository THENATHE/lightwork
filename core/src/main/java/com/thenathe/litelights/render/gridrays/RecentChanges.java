package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.render.frame.FrameState;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The blocks that changed a moment ago, for the passes that keep shadow rays' answers over several frames
 * ({@link ShadowMaskPass}): a ray that passes one of them is sent again at once and doesn't wait for its turn. A
 * change counts until every square of the screen has had its turn after it.
 */
public final class RecentChanges {
    /** With changes further apart than this, in blocks, every ray is sent again: one ball around them would say little. */
    private static final float WIDEST = 48.0f;
    /** How many groups of changes the sun's rays are held against, and how large each may get, in blocks from corner to corner. */
    static final int BALLS = 4;
    private static final float BALL_ACROSS = 24.0f;
    /** How far around a changed block a ray counts as passing it, in blocks: the block's own corners, and a soft edge. */
    private static final float AROUND = 1.75f;

    private record Change(int x, int y, int z, int framesLeft) {
        double distanceSquared(int fromX, int fromY, int fromZ) {
            double awayX = x - fromX;
            double awayY = y - fromY;
            double awayZ = z - fromZ;
            return awayX * awayX + awayY * awayY + awayZ * awayZ;
        }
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
     * The balls a ray of the sun has to pass to count, four floats each: the middle, relative to the corner of the camera's
     * block, and how far around it. The last is below 0 for one that isn't there. In a world that is played in some block
     * changes all the time, a crop here and a furnace there. So these are kept apart, and with more of them than there are
     * balls the furthest wait for their rays' turn: if every ray were sent again, the whole picture would lose what it has
     * gathered each time.
     */
    public void write(ByteBuffer push, int at, FrameState frame) {
        List<float[]> balls = balls(frame.cameraBlockX, frame.cameraBlockY, frame.cameraBlockZ);
        for (int i = 0; i < BALLS * 4; i++) {
            push.putFloat(at + i * 4, i / 4 < balls.size() ? balls.get(i / 4)[i % 4] : i % 4 == 3 ? -1.0f : 0.0f);
        }
    }

    List<float[]> balls(int cameraBlockX, int cameraBlockY, int cameraBlockZ) {
        if (framesOfEverything != 0) {
            return List.of(new float[] {0.0f, 0.0f, 0.0f, 1.0e6f});
        }
        List<Group> groups = new ArrayList<>();
        changes.stream().sorted(Comparator.comparingDouble(change -> change.distanceSquared(cameraBlockX, cameraBlockY, cameraBlockZ))).forEach(change -> {
            for (Group group : groups) {
                if (group.across(change) <= BALL_ACROSS) {
                    group.add(change);
                    return;
                }
            }
            if (groups.size() < BALLS) {
                Group group = new Group();
                group.add(change);
                groups.add(group);
            }
        });
        return groups.stream().map(group -> group.ball(cameraBlockX, cameraBlockY, cameraBlockZ)).toList();
    }

    /**
     * One ball around all changes, for the lamps' rays: the middle of the changed blocks, relative to the corner of the
     * camera's block, and how far around it a ray has to pass to count. The last is below 0 without a change.
     */
    float[] ball(int cameraBlockX, int cameraBlockY, int cameraBlockZ) {
        if (framesOfEverything != 0) {
            return new float[] {0.0f, 0.0f, 0.0f, 1.0e6f};
        }
        if (changes.isEmpty()) {
            return new float[] {0.0f, 0.0f, 0.0f, -1.0f};
        }
        Group all = new Group();
        changes.forEach(all::add);
        float[] ball = all.ball(cameraBlockX, cameraBlockY, cameraBlockZ);
        if (ball[3] > WIDEST) {
            ball[3] = 1.0e6f;
        }
        return ball;
    }

    /** The box around some changes. */
    private static final class Group {
        private int lowX = Integer.MAX_VALUE, lowY = Integer.MAX_VALUE, lowZ = Integer.MAX_VALUE;
        private int highX = Integer.MIN_VALUE, highY = Integer.MIN_VALUE, highZ = Integer.MIN_VALUE;

        void add(Change change) {
            lowX = Math.min(lowX, change.x);
            lowY = Math.min(lowY, change.y);
            lowZ = Math.min(lowZ, change.z);
            highX = Math.max(highX, change.x + 1);
            highY = Math.max(highY, change.y + 1);
            highZ = Math.max(highZ, change.z + 1);
        }

        /** How large it would be with another change in it, from corner to corner. */
        float across(Change with) {
            return length(Math.max(highX, with.x + 1) - Math.min(lowX, with.x), Math.max(highY, with.y + 1) - Math.min(lowY, with.y),
                Math.max(highZ, with.z + 1) - Math.min(lowZ, with.z));
        }

        float[] ball(int cameraBlockX, int cameraBlockY, int cameraBlockZ) {
            return new float[] {(lowX + highX) * 0.5f - cameraBlockX, (lowY + highY) * 0.5f - cameraBlockY, (lowZ + highZ) * 0.5f - cameraBlockZ,
                0.5f * length(highX - lowX, highY - lowY, highZ - lowZ) + AROUND};
        }

        private static float length(float x, float y, float z) {
            return (float) Math.sqrt(x * x + y * y + z * z);
        }
    }
}
