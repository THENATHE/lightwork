package net.typho.vibrancy.storage;

import com.thenathe.vibrancyvulkanized.render.SubtleLightAtlas;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.typho.vibrancy.BlockLightType;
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

    // The part of a neighbour that shines into this section's grid. The grid starts one block before the section, and lights
    // reach one block further than their own.
    private static int firstBlock(int offset) {
        return offset == -1 ? 14 : 0;
    }

    private static int lastBlock(int offset) {
        return offset == 1 ? 1 : 15;
    }

    public void update() {
        var level = Minecraft.getInstance().level;

        if (level == null) {
            return;
        }

        var registry = BlockLightType.Subtle.registry;
        SubtleLightAtlas.Grid.clear();

        for (int i = 0; i < SubtleLightStorage.NEIGHBORS; i++) {
            SectionPos neighbor = SubtleLightStorage.neighbor(pos, i);

            if (!SubtleLightStorage.isEmitter(neighbor)) {
                continue;
            }

            var chunk = level.getChunk(neighbor.x(), neighbor.z());
            int yIndex = chunk.getSectionIndexFromSectionY(neighbor.y());

            if (yIndex < 0 || yIndex >= chunk.getSections().length) {
                continue;
            }

            var blocks = chunk.getSection(yIndex);
            int offsetX = neighbor.x() - pos.x();
            int offsetY = neighbor.y() - pos.y();
            int offsetZ = neighbor.z() - pos.z();

            for (int y = firstBlock(offsetY); y <= lastBlock(offsetY); y++) {
                for (int z = firstBlock(offsetZ); z <= lastBlock(offsetZ); z++) {
                    for (int x = firstBlock(offsetX); x <= lastBlock(offsetX); x++) {
                        var info = registry.get(blocks.getBlockState(x, y, z));

                        if (info != null) {
                            SubtleLightAtlas.Grid.add(x + offsetX * 16 + 1, y + offsetY * 16 + 1, z + offsetZ * 16 + 1, info.color(), info.flicker());
                        }
                    }
                }
            }
        }

        if (SubtleLightAtlas.Grid.isEmpty()) {
            freeTile();
        } else {
            if (tile == null) {
                tile = region.allocateTile();
            }

            SubtleLightAtlas.Grid.upload(tile);
        }

        updateDirty = false;
        numUpdates++;
    }
}
