package com.thenathe.litelights.render.feature.farterrain.land;

import org.jspecify.annotations.Nullable;

/**
 * A tile's mesh as the session keeps it. The render thread owns it; the chooser's thread reads what is final or volatile,
 * and keeps its own notes in {@link #choice} and {@link #place} (ChosenTiles).
 */
final class MeshEntry {
    final long key;
    final long revision;
    final int generation;
    /** How many quads it has, 0 for a tile with nothing to draw. */
    final int quads;
    final int[] firstQuad;
    final int[] quadCount;
    final int lowestY;
    final int highestY;
    /** The world y of the tile's lowest row, which its quads' rows count from. */
    final int originY;
    /** Which chunks of a level-0 tile had land when it was made ({@link TileMeta#chunksKnown}). */
    final int chunksKnown;
    /** Which of its tops and bottoms can face a camera at a given height; null for a tile with nothing to draw. */
    final @Nullable FacingCuts cuts;
    /** The appearances its quads show, for marking animated sprites with Sodium; null without Sodium. */
    final int @Nullable [] appearanceIds;
    /** Those of them that are animated, as of this generation of the block atlas (AnimatedFarSprites). */
    int @Nullable [] animatedIds;
    int animatedIdsOf = -1;
    /** Its land changed since it was made. */
    volatile boolean stale;
    /** When a walk of the tiles last wanted it. */
    volatile long wantedAt;
    /** Dropped with no other mesh in its place. */
    volatile boolean letGo;
    /** The last choice it was in, if any, and where in it. The chooser's own while a walk runs. */
    int choice = -1;
    int place;
    /** For QA (FarLandSession.keepQuadsForQa): the quads as uploaded. */
    int @Nullable [] quadsForQa;

    /** Where its quads are, null for a tile with nothing to draw; another place once moved (FarGpu.pageToEmpty). */
    private FarGpu.@Nullable Slot slot;
    private int page;
    private int firstQuadInPage;

    MeshEntry(long key, long revision, int generation, int quads, int[] firstQuad, int[] quadCount, int lowestY, int highestY, int originY,
              int chunksKnown, @Nullable FacingCuts cuts, int @Nullable [] appearanceIds) {
        this.key = key;
        this.revision = revision;
        this.generation = generation;
        this.quads = quads;
        this.firstQuad = firstQuad;
        this.quadCount = quadCount;
        this.lowestY = lowestY;
        this.highestY = highestY;
        this.originY = originY;
        this.chunksKnown = chunksKnown;
        this.cuts = cuts;
        this.appearanceIds = appearanceIds;
    }

    void putIn(FarGpu.Slot slot) {
        this.slot = slot;
        page = slot.page().index;
        firstQuadInPage = slot.firstQuad();
    }

    FarGpu.@Nullable Slot slot() {
        return slot;
    }

    int page() {
        return page;
    }

    int firstQuadInPage() {
        return firstQuadInPage;
    }

    /** Whether it was made before some chunk of the tile was known, whose land it leaves out. */
    boolean lacksChunks(TileMeta meta) {
        return TileKey.level(key) == 0 && (meta.chunksKnown() & ~chunksKnown) != 0;
    }

    /** Whether it is still right for land of this revision, drawn as this generation draws it. */
    boolean current(TileMeta meta, int generationNow) {
        return revision >= meta.revision() && !stale && generation == generationNow;
    }
}
