package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import org.jspecify.annotations.Nullable;

/**
 * The blocks whose models are flat pictures that can have a thickness, by the game's own classes, so that other mods' ladders
 * and rails belong here too. Grass, flowers and crops don't: there are thousands of them in view, and they sway.
 */
enum FlatBlock {
    /** The thickness is that of the whole sheet, in pixels. */
    LADDER(2.0F),
    /** As high as the game draws them, whatever the setting is, because minecarts stand on them. */
    RAIL(1.0F),
    SUGAR_CANE(2.0F),
    VINE(1.0F),
    /** Glow lichen, sculk veins and resin. */
    CRUST(0.75F),
    LILY_PAD(1.0F),
    CRYSTAL(2.0F),
    CHAIN(1.0F);

    private final float pixels;

    FlatBlock(float pixels) {
        this.pixels = pixels;
    }

    static @Nullable FlatBlock of(Block block) {
        return switch (block) {
            case LadderBlock ladder -> LADDER;
            case BaseRailBlock rail -> RAIL;
            case SugarCaneBlock cane -> SUGAR_CANE;
            case VineBlock vine -> VINE;
            case MultifaceBlock crust -> CRUST;
            case LilyPadBlock pad -> LILY_PAD;
            case SpeleothemBlock dripstone -> CRYSTAL;
            case AmethystClusterBlock crystal -> CRYSTAL;
            case ChainBlock chain -> CHAIN;
            default -> null;
        };
    }

    boolean isOn(RenderSettings.Shapes shapes) {
        return switch (this) {
            case LADDER -> shapes.ladders();
            case RAIL -> shapes.rails();
            case SUGAR_CANE -> shapes.sugarCane();
            default -> shapes.otherBlocks();
        };
    }

    boolean isOn() {
        return isOn(RenderSettingsAccess.current().shapes());
    }

    /** In blocks. */
    float thickness() {
        float share = this == RAIL ? 1.0F : RenderSettingsAccess.current().shapes().blockThickness();
        return pixels * share / 16.0F;
    }
}
