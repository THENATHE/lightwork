package com.thenathe.lightwork.lighting.storage;

import com.thenathe.lightwork.lighting.render.SubtleLightAtlas;
import com.thenathe.lightwork.lighting.render.SubtleLightGrid;
import java.util.concurrent.CompletableFuture;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

public class SubtleLightSection implements AutoCloseable {
    public static final int SIZE = 16 + 2; // padding

    private static int count;

    public final SectionPos pos;
    /** Its place in the region, by Sodium's LocalSectionIndex. */
    public final int index;
    private final SubtleLightRegion region;

    private SubtleLightAtlas.@Nullable Tile tile;
    public boolean updateDirty = true;
    private @Nullable CompletableFuture<SubtleLightGrid> work;
    private boolean isClosed;

    // debug info
    public int numUpdates;

    SubtleLightSection(SectionPos pos, SubtleLightRegion region) {
        this.pos = pos;
        this.region = region;
        index = LocalSectionIndex.pack(pos.x(), pos.y(), pos.z());
        count++;
    }

    /** How many there are at the moment. */
    public static int getCount() {
        return count;
    }

    /** Null as long as no light reaches the section. */
    public SubtleLightAtlas.@Nullable Tile getTile() {
        return tile;
    }

    @Override
    public void close() {
        count--;
        isClosed = true;
        freeTile();
    }

    private void freeTile() {
        if (tile != null) {
            SubtleLightAtlas.free(tile);
            tile = null;
        }
    }

    public double distanceSquared(CameraTransform camera) {
        return Mth.square(pos.minBlockX() + 8 - camera.x) + Mth.square(pos.minBlockY() + 8 - camera.y) + Mth.square(pos.minBlockZ() + 8 - camera.z);
    }

    /** Whether a worker has it at the moment. What changes meanwhile has to wait for that. */
    public boolean isWorkedOn() {
        return work != null;
    }

    /** Has its grid worked out by another thread, from what is known now. */
    public void startUpdate() {
        SubtleLights[] lights = new SubtleLights[SubtleLightStorage.NEIGHBORS];

        for (int i = 0; i < lights.length; i++) {
            lights[i] = SubtleLightStorage.getLights(SubtleLightStorage.neighbor(pos, i));
        }

        updateDirty = false;
        work = CompletableFuture.supplyAsync(() -> fill(lights), Util.backgroundExecutor());
    }

    private static SubtleLightGrid fill(SubtleLights[] lights) {
        SubtleLightGrid grid = SubtleLightGrid.acquire();

        for (int i = 0; i < lights.length; i++) {
            SectionPos offset = SubtleLightStorage.neighbor(SectionPos.of(0L), i);
            grid.add(lights[i], offset.x(), offset.y(), offset.z());
        }

        return grid;
    }

    /** Whether the worker is done with it. */
    public boolean hasUpdate() {
        return work != null && work.isDone();
    }

    /** Takes what the worker came up with, once it {@link #hasUpdate}. */
    public void finishUpdate() {
        SubtleLightGrid grid = work.join();
        work = null;

        // it can be gone by now
        if (!isClosed) {
            show(grid);
        }

        grid.release();
    }

    private void show(SubtleLightGrid grid) {
        if (grid.isEmpty()) {
            freeTile();
        } else {
            if (tile == null) {
                tile = region.allocateTile();
            }

            tile.write(grid);
        }

        numUpdates++;
    }
}
