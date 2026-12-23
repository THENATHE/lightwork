package com.thenathe.headroom.meshterrain;

import com.thenathe.litelights.api.MovingTextures;
import org.jspecify.annotations.Nullable;

/**
 * What mesh terrain keeps of one of Sodium's regions: the meshlets of every section, for the solid and the cutout pass, and
 * for each pass the tasks that draw what is visible of it. Only used on the render thread.
 */
final class RegionMeshlets {
    static final int SECTIONS = 256;
    /** Solid and cutout, which are the first two of Sodium's passes. */
    static final int PASSES = 2;

    /** The meshlets of a section, and where they are in the buffer. Without a piece there are none. */
    record Section(Meshlets meshlets, SharedWords.@Nullable Piece piece) {
    }

    /**
     * Good for as long as Sodium's own draws are. Without a piece nothing is visible.
     *
     * @param version of {@link CountedBatch}
     * @param isPossible false if Sodium has to draw the region
     */
    record Tasks(int version, boolean isPossible, SharedWords.@Nullable Piece piece, int count, int meshletCount) {
    }

    private final SharedWords meshletWords;
    private final SharedWords taskWords;
    private final @Nullable Section[][] sections = new Section[PASSES][SECTIONS];
    private final @Nullable Tasks[] tasks = new Tasks[PASSES];

    RegionMeshlets(SharedWords meshletWords, SharedWords taskWords) {
        this.meshletWords = meshletWords;
        this.taskWords = taskWords;
    }

    /** Null for a section without faces. */
    void set(int pass, int section, @Nullable Meshlets meshlets) {
        Section old = sections[pass][section];
        if (old != null && old.piece() != null) {
            meshletWords.remove(old.piece());
        }
        sections[pass][section] = meshlets == null ? null : new Section(meshlets, meshlets.count() == 0 ? null : meshletWords.add(meshlets.words()));
        setTasks(pass, null);
    }

    @Nullable Section get(int pass, int section) {
        return sections[pass][section];
    }

    void setTasks(int pass, @Nullable Tasks newTasks) {
        Tasks old = tasks[pass];
        if (old != null && old.piece() != null) {
            taskWords.remove(old.piece());
        }
        tasks[pass] = newTasks;
    }

    @Nullable Tasks tasks(int pass) {
        return tasks[pass];
    }

    /** Once it is known which textures move, for the sections that were built before that. */
    void findMotion(MovingTextures.Grid moving) {
        for (Section[] ofPass : sections) {
            for (int i = 0; i < SECTIONS; i++) {
                Section section = ofPass[i];
                if (section != null && section.meshlets().textures() != null) {
                    ofPass[i] = new Section(MeshletBuilder.findMotion(section.meshlets(), moving), section.piece());
                    if (section.piece() != null) {
                        // a frame that is still being drawn may already see it, which is as right as what was there
                        meshletWords.write(section.piece());
                    }
                }
            }
        }
    }

    void clear() {
        for (int pass = 0; pass < PASSES; pass++) {
            for (int section = 0; section < SECTIONS; section++) {
                set(pass, section, null);
            }
        }
    }
}
