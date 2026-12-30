package com.thenathe.litelights.render.feature.clouds;

import com.thenathe.layeredclouds.ChunkKey;
import com.thenathe.layeredclouds.LayeredBuild;
import com.thenathe.layeredclouds.LayeredLevels;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import org.joml.FrustumIntersection;
import org.joml.Matrix4fc;

/**
 * Which of a build's faces can be on screen. Each chunk's faces lie together in the build's list, so what is in view comes
 * out as a few runs of that list, each one draw.
 */
final class LayeredView {
    /** Round every chunk, in blocks: more than anti-aliasing shifts the picture by at the farthest reach. */
    private static final float MARGIN = 8.0f;
    /** Runs this few faces apart are drawn as one: hidden faces cost less than another draw. */
    static final int SMALLEST_GAP = 512;

    private final FrustumIntersection view = new FrustumIntersection();
    private final IntArrayList runs = new IntArrayList();

    /**
     * The runs of faces to draw, two numbers each: the first face and how many.
     *
     * @param viewProjection from positions relative to the camera to the screen
     * @param originX        the build's origin, relative to the camera, as the shader gets it
     * @param floorY         the clouds' floor, relative to the camera
     */
    IntList inView(LayeredBuild build, Matrix4fc viewProjection, double originX, double floorY, double originZ) {
        view.set(viewProjection, false);
        runs.clear();
        for (LayeredBuild.Chunk chunk : build.chunks()) {
            if (chunk.faceCount() > 0 && isInView(chunk.key(), originX - build.originX(), floorY, originZ - build.originZ())) {
                add(chunk.firstFace(), chunk.faceCount());
            }
        }
        return runs;
    }

    private boolean isInView(ChunkKey key, double offsetX, double floorY, double offsetZ) {
        LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
        double minX = key.minX() + offsetX;
        double minZ = key.minZ() + offsetZ;
        double width = key.widthBlocks();
        return view.testAab((float) minX - MARGIN, (float) (floorY + grid.bottom()) - MARGIN, (float) minZ - MARGIN,
            (float) (minX + width) + MARGIN, (float) (floorY + grid.topBlocks()) + MARGIN, (float) (minZ + width) + MARGIN);
    }

    /** The runs of faces of the chunks within some blocks of the camera, as {@link #inView} gives them, wherever it looks. */
    IntList near(LayeredBuild build, double originX, double floorY, double originZ, double blocks) {
        runs.clear();
        for (LayeredBuild.Chunk chunk : build.chunks()) {
            ChunkKey key = chunk.key();
            LayeredLevels.Grid grid = LayeredLevels.grid(key.grid());
            double x = key.minX() + originX - build.originX();
            double z = key.minZ() + originZ - build.originZ();
            boolean isNear = isWithin(x, key.widthBlocks(), blocks) && isWithin(z, key.widthBlocks(), blocks)
                && isWithin(floorY + grid.bottom(), grid.topBlocks() - grid.bottom(), blocks);
            if (isNear && chunk.faceCount() > 0) {
                add(chunk.firstFace(), chunk.faceCount());
            }
        }
        return runs;
    }

    private static boolean isWithin(double start, double length, double blocks) {
        return start <= blocks && start + length >= -blocks;
    }

    private void add(int firstFace, int faceCount) {
        int last = runs.size() - 2;
        if (last >= 0) {
            int end = runs.getInt(last) + runs.getInt(last + 1);
            if (firstFace >= end && firstFace - end <= SMALLEST_GAP) {
                runs.set(last + 1, firstFace + faceCount - runs.getInt(last));
                return;
            }
        }
        runs.add(firstFace);
        runs.add(faceCount);
    }

    /** All of a build's faces as one run. */
    IntList all(int faceCount) {
        runs.clear();
        runs.add(0);
        runs.add(faceCount);
        return runs;
    }

    static int faces(IntList runs) {
        int faces = 0;
        for (int run = 1; run < runs.size(); run += 2) {
            faces += runs.getInt(run);
        }
        return faces;
    }
}
