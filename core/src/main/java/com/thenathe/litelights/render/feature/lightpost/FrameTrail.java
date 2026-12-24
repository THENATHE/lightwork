package com.thenathe.litelights.render.feature.lightpost;

import com.thenathe.litelights.render.frame.FrameClock;
import com.thenathe.litelights.render.frame.FrameState;
import com.thenathe.litelights.render.post.PostContext;
import net.minecraft.client.Minecraft;
import org.joml.Vector3d;

/** Whether a pass that gathers over frames can go on from what it drew the frame before. */
final class FrameTrail {
    /** A camera that moved further than this in one frame was teleported. */
    private static final double CAMERA_JUMP_BLOCKS = 6.0;

    private final Vector3d lastCamera = new Vector3d();
    private long lastFrame = Long.MIN_VALUE;
    private Object lastLevel;

    /** Whether the last frame had it too, from about the same place. Remembers this frame's for the next. */
    boolean followsOn(PostContext context) {
        FrameState state = context.frame();
        double cameraX = state.cameraBlockX + state.cameraFraction.x;
        double cameraY = state.cameraBlockY + state.cameraFraction.y;
        double cameraZ = state.cameraBlockZ + state.cameraFraction.z;
        Object level = Minecraft.getInstance().level;
        boolean followsOn = level == lastLevel && lastFrame == FrameClock.frameNumber() - 1
            && lastCamera.distance(cameraX, cameraY, cameraZ) < CAMERA_JUMP_BLOCKS;
        lastLevel = level;
        lastCamera.set(cameraX, cameraY, cameraZ);
        return followsOn;
    }

    /** It was drawn this frame. */
    void drawn() {
        lastFrame = FrameClock.frameNumber();
    }

    /** What was drawn before is no use: the world was left, or drawing failed. */
    void forget() {
        lastFrame = Long.MIN_VALUE;
        lastLevel = null;
    }
}
