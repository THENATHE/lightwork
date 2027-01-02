package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.entity.DrawnModels;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

/**
 * Leaves out what can't be made out on an entity that is a few pixels tall: the shimmer of its armour, and further away the
 * trim and what it holds. Each of these is drawn as a model of its own. Not on an entity whose model shadows and lights share
 * with the game, as they need all of it and would have to build it a second time.
 */
public final class TinyLayers {
    static final byte SHIMMER = 1;
    static final byte DETAILS = 2;

    private static final Counter SHIMMERS = Counter.of("entities.tiny_layers.shimmers_skipped");
    private static final Counter TRIMS_AND_ITEMS = Counter.of("entities.tiny_layers.details_skipped");

    /** Pixels of the entity's height below which a part goes, and from which it comes back. */
    private static final float SHIMMER_GOES = 24;
    private static final float SHIMMER_RETURNS = 28;
    private static final float DETAILS_GO = 12;
    private static final float DETAILS_RETURN = 14;
    /** Lightwork makes the sun shadows of entities out of the game's picture, and up to here they are large enough to show it. */
    private static final double NEAR = 26;

    /** How many pixels a block takes up at a distance of one block, or 0 before the first frame. */
    private static float pixelsPerBlock;
    private static byte leftOut;

    private TinyLayers() {
    }

    /** {@code verticalScale} is the second number on the diagonal of the projection. */
    public static void startFrame(float verticalScale, int pictureHeight) {
        pixelsPerBlock = Math.abs(verticalScale) * pictureHeight / 2;
    }

    public static void decide(Entity entity, EntityRenderState state) {
        byte parts = 0;
        if (ClientRows.TINY_LAYERS.isActive()) {
            parts = decide(((DetailHolder) entity).lightwork$leftOut(), state.boundingBoxHeight, Math.sqrt(state.distanceToCameraSq), pixelsPerBlock);
        }
        ((DetailHolder) entity).lightwork$leaveOut(parts);
        // the outline of a glowing entity shows what it holds from any distance
        ((DetailHolder) state).lightwork$leaveOut(state.appearsGlowing() ? 0 : parts);
    }

    static byte decide(byte before, float height, double distance, float pixelsPerBlock) {
        if (distance < NEAR || pixelsPerBlock == 0) {
            return 0;
        }
        double pixels = height * pixelsPerBlock / distance;
        int parts = 0;
        if (pixels < ((before & SHIMMER) != 0 ? SHIMMER_RETURNS : SHIMMER_GOES)) {
            parts |= SHIMMER;
        }
        if (pixels < ((before & DETAILS) != 0 ? DETAILS_RETURN : DETAILS_GO)) {
            parts |= DETAILS;
        }
        return (byte) parts;
    }

    public static void startEntity(EntityRenderState state) {
        leftOut = DrawnModels.isAskedFor(state) ? 0 : ((DetailHolder) state).lightwork$leftOut();
    }

    public static void endEntity() {
        leftOut = 0;
    }

    /** For an armour piece that shimmers. */
    public static boolean skipsShimmer() {
        if ((leftOut & SHIMMER) == 0) {
            return false;
        }
        SHIMMERS.add();
        return true;
    }

    /** For an armour piece with a trim, or a hand that holds something. */
    public static boolean skipsDetail() {
        if ((leftOut & DETAILS) == 0) {
            return false;
        }
        TRIMS_AND_ITEMS.add();
        return true;
    }
}
