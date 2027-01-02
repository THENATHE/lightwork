package com.thenathe.lightwork.render;

import com.thenathe.lightwork.LightworkClient;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * How many texels a block has in the resource packs in use, for the effects that can't tell from the
 * surface they are on. On a block's face the shaders lock to the texture drawn there by themselves
 * (include/pixel_lock.glsl); water, lava and glass each take one grid from their own texture, read
 * here whenever the block atlas is stitched, and particles, which fly between blocks of every kind,
 * take the resolution most of the pack is drawn at.
 *
 * <p>An animated texture's strip holds many frames; the width is that of one.
 */
public final class PackResolution {
    public static final int VANILLA = 16;
    /** The largest grid the shaders' packed value can hold; no texture atlas takes a larger sprite. */
    private static final int LARGEST = 4095;
    /** Blocks seen everywhere, whose middle size stands for a pack that mixes several. */
    private static final String[] COMMON_BLOCKS = {"stone", "dirt", "grass_block_top", "sand", "oak_planks", "cobblestone", "oak_log"};
    /** Of a PNG file: the signature and the first chunk's length and name, then the picture's width. */
    private static final int BYTES_BEFORE_WIDTH = 16;

    private static volatile int waterStill = VANILLA;
    private static volatile int waterFlow = 2 * VANILLA;
    private static volatile int lavaStill = VANILLA;
    private static volatile int glass = VANILLA;
    private static volatile int mostBlocks = VANILLA;

    private PackResolution() {
    }

    /** The block atlas was stitched (start-up, a change of packs). */
    public static void onBlockAtlasUploaded(Map<Identifier, TextureAtlasSprite> regions) {
        waterStill = frameWidth(regions, "water_still", VANILLA);
        waterFlow = frameWidth(regions, "water_flow", 2 * waterStill);
        lavaStill = frameWidth(regions, "lava_still", VANILLA);
        glass = frameWidth(regions, "glass", VANILLA);
        mostBlocks = middle(Arrays.stream(COMMON_BLOCKS).mapToInt(block -> frameWidth(regions, block, VANILLA)).toArray());
    }

    private static int frameWidth(Map<Identifier, TextureAtlasSprite> regions, String texture, int fallback) {
        TextureAtlasSprite sprite = regions.get(Identifier.withDefaultNamespace("block/" + texture));
        return sprite == null ? fallback : Math.clamp(sprite.contents().width(), 1, LARGEST);
    }

    /** Texels to a block of the still water, which everything on top of water is locked to. */
    public static int waterStill() {
        return waterStill;
    }

    public static int lavaStill() {
        return lavaStill;
    }

    public static int glass() {
        return glass;
    }

    /** The resolution most of the blocks in the atlas are drawn at. */
    public static int mostBlocks() {
        return mostBlocks;
    }

    /** LightworkFeatureValuesD.x: the still water's texels to a block, and above bit 12 the falling water's. */
    static float packedWaterGrid() {
        return packWaterGrid(waterStill, waterFlow);
    }

    /** Falling water's texture is two blocks wide. */
    static float packWaterGrid(int still, int flow) {
        return still + (Math.max(1, flow / 2) << 12);
    }

    /**
     * The resolution most of the packs' blocks are drawn at. Reads the first bytes of a few textures,
     * so it can be asked for on any thread, before any atlas is stitched.
     */
    public static int mostBlocks(ResourceManager resources) {
        int[] widths = new int[COMMON_BLOCKS.length];
        int known = 0;
        for (String block : COMMON_BLOCKS) {
            int width = width(resources, block);
            if (width > 0) {
                widths[known++] = width;
            }
        }
        return middle(Arrays.copyOf(widths, known));
    }

    /** As {@link #waterStill}, for packs whose atlases aren't stitched yet. */
    public static int stillWater(ResourceManager resources) {
        int width = width(resources, "water_still");
        return width > 0 ? width : VANILLA;
    }

    static int middle(int[] widths) {
        if (widths.length == 0) {
            return VANILLA;
        }
        Arrays.sort(widths);
        return widths[widths.length / 2];
    }

    private static int width(ResourceManager resources, String block) {
        Resource texture = resources.getResource(Identifier.withDefaultNamespace("textures/block/" + block + ".png")).orElse(null);
        if (texture == null) {
            return 0;
        }
        try (DataInputStream picture = new DataInputStream(texture.open())) {
            picture.skipNBytes(BYTES_BEFORE_WIDTH);
            return picture.readInt();
        } catch (IOException unreadable) {
            LightworkClient.LOG.warn("Couldn't read the size of {} in {}", block, texture.sourcePackId(), unreadable);
            return 0;
        }
    }
}
