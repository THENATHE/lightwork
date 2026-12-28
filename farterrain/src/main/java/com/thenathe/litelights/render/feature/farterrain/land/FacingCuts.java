package com.thenathe.litelights.render.feature.farterrain.land;

import org.jspecify.annotations.Nullable;

/**
 * Where a mesh's tops and bottoms can be cut for the camera's height. A top is seen only from above
 * its plane and a bottom only from below, and the mesher writes both buckets row by row from the
 * lowest up (whole faces first, then at level 0 the shaped blocks' faces, row by row again), so the
 * tops above the eye are the end of each run and the bottoms below it the start. The tile's box
 * tells this only for the whole bucket, and a camera standing on the land is inside nearly every
 * tile's rows; without the cut every such face went to the vertex shader to be thrown away there,
 * an eighth to a fifth of all the quads of a view of the horizon (QA, farcost).
 *
 * <p>Each cut keeps every face the vertex shader would keep: it reads the same plane the shader's
 * test reads (far_land.vsh: a whole top's plane lies its inset under its voxel's top, a shaped
 * block's face somewhere within its block), and leaves {@link #MARGIN} for the shader's arithmetic.
 */
final class FacingCuts {
    /** Faces this much nearer the eye's height than the cut are left for the shader to decide, in blocks. */
    static final double MARGIN = 0.125;

    /** Quads of one run, counted up row by row from {@code firstRow}. */
    private record Run(int firstQuad, int quads, int firstRow, int[] upToRow) {
        /** How many of the run's quads lie in rows below {@code row}. */
        int below(int row) {
            if (row <= firstRow) {
                return 0;
            }
            return upToRow[Math.min(row - 1 - firstRow, upToRow.length - 1)];
        }
    }

    /** A direction's whole faces and its shaped blocks' faces; either may be missing. */
    private record Direction(@Nullable Run whole, @Nullable Run detail, int deepestInset) {
    }

    /** The part of a bucket to draw: quads within the mesh. */
    interface Draws {
        void add(int firstQuad, int quads);
    }

    private final @Nullable Direction down;
    private final @Nullable Direction up;

    private FacingCuts(@Nullable Direction down, @Nullable Direction up) {
        this.down = down;
        this.up = up;
    }

    /**
     * The cuts of a mesh's tops and bottoms. A bucket whose quads aren't in the order described
     * above gets none and is drawn whole, so a mesher that orders them otherwise loses the saving,
     * never a face.
     */
    static FacingCuts of(FarMesh mesh) {
        return new FacingCuts(direction(mesh, FarQuad.DOWN), direction(mesh, FarQuad.UP));
    }

    private static @Nullable Direction direction(FarMesh mesh, int face) {
        int[] quads = mesh.quads();
        int first = mesh.firstQuad()[face];
        int end = first + mesh.quadCount()[face];
        int detailFrom = first;
        while (detailFrom < end && !FarQuad.detail(quads, detailFrom * FarQuad.INTS)) {
            detailFrom++;
        }
        int deepestInset = 0;
        for (int quad = first; quad < detailFrom; quad++) {
            deepestInset = Math.max(deepestInset, FarQuad.inset(quads, quad * FarQuad.INTS));
        }
        Run whole = run(quads, first, detailFrom, false);
        Run detail = run(quads, detailFrom, end, true);
        boolean ordered = (whole != null || detailFrom == first) && (detail != null || detailFrom == end);
        return ordered ? new Direction(whole, detail, deepestInset) : null;
    }

    /** The run from {@code first} to {@code end}, or null when it is empty, mixed or out of order. */
    private static @Nullable Run run(int[] quads, int first, int end, boolean detail) {
        if (first == end) {
            return null;
        }
        int firstRow = FarQuad.y(quads, first * FarQuad.INTS);
        int lastRow = FarQuad.y(quads, (end - 1) * FarQuad.INTS);
        if (lastRow < firstRow) {
            return null;
        }
        int[] upToRow = new int[lastRow - firstRow + 1];
        int row = firstRow;
        for (int quad = first; quad < end; quad++) {
            int offset = quad * FarQuad.INTS;
            int quadRow = FarQuad.y(quads, offset);
            if (FarQuad.detail(quads, offset) != detail || quadRow < row || quadRow > lastRow) {
                return null;
            }
            row = quadRow;
            upToRow[row - firstRow]++;
        }
        for (int i = 1; i < upToRow.length; i++) {
            upToRow[i] += upToRow[i - 1];
        }
        return new Run(first, end - first, firstRow, upToRow);
    }

    /** Whether the bucket of {@code face} (tops or bottoms) was found in order, so it can be cut. */
    boolean cuts(int face) {
        return (face == FarQuad.UP ? up : down) != null;
    }

    /**
     * The quads of the mesh's top or bottom bucket ({@code face}) that can face a camera
     * {@code eyeAbove} blocks above the tile's lowest row, in a tile whose voxels are {@code size}
     * blocks. {@code bucketFirst} and {@code bucketQuads} are the whole bucket, drawn when it has no cuts.
     */
    void draw(int face, double eyeAbove, int size, int bucketFirst, int bucketQuads, Draws draws) {
        Direction direction = face == FarQuad.UP ? up : down;
        if (direction == null) {
            draws.add(bucketFirst, bucketQuads);
            return;
        }
        if (face == FarQuad.UP) {
            // A whole top in row y lies at (y + 1) * size less its inset, a shaped block's above y.
            drawBelow(direction.whole, (int) Math.ceil((eyeAbove + direction.deepestInset + MARGIN) / size) - 1, draws);
            drawBelow(direction.detail, (int) Math.ceil(eyeAbove + MARGIN), draws);
        } else {
            // A whole bottom in row y lies at y * size, a shaped block's under y + 1.
            drawFrom(direction.whole, (int) Math.floor((eyeAbove - MARGIN) / size) + 1, draws);
            drawFrom(direction.detail, (int) Math.floor(eyeAbove - MARGIN), draws);
        }
    }

    /** The run's quads in rows below {@code row}. */
    private static void drawBelow(@Nullable Run run, int row, Draws draws) {
        if (run == null) {
            return;
        }
        int quads = run.below(row);
        if (quads > 0) {
            draws.add(run.firstQuad, quads);
        }
    }

    /** The run's quads in {@code row} and above. */
    private static void drawFrom(@Nullable Run run, int row, Draws draws) {
        if (run == null) {
            return;
        }
        int skipped = run.below(row);
        if (skipped < run.quads) {
            draws.add(run.firstQuad + skipped, run.quads - skipped);
        }
    }
}
