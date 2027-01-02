package com.thenathe.lightwork.engine.server.structure;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Throws an eye of ender once the search for the stronghold is ready. Nothing is used up before that. */
public final class EyeThrows {
    /** Who walked further than this since asking for the throw doesn't expect it any more. */
    private static final double LONGEST_WALK = 16;

    private static final Set<UUID> WAITING = new HashSet<>();
    private static boolean isThrowing;

    private EyeThrows() {
    }

    /** If not, the throw is done again when it can. */
    public static boolean canThrowNow(ServerLevel level, ServerPlayer player, InteractionHand hand, TagKey<Structure> tag, BlockPos origin, int radius) {
        if (isThrowing) {
            return true;
        }
        UUID id = player.getUUID();
        if (WAITING.contains(id)) {
            return false;
        }
        boolean isReady = StructureSearches.prepare(level, tag, origin, radius, () -> {
            WAITING.remove(id);
            throwAgain(level, player, hand, origin);
        });
        if (!isReady) {
            WAITING.add(id);
        }
        return isReady;
    }

    /** What the server does when a player uses an item, see {@code ServerGamePacketListenerImpl.handleUseItem}. */
    private static void throwAgain(ServerLevel level, ServerPlayer player, InteractionHand hand, BlockPos origin) {
        ItemStack eye = player.getItemInHand(hand);
        if (player.hasDisconnected() || !player.isAlive() || player.level() != level || !eye.is(Items.ENDER_EYE)
                || player.distanceToSqr(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5) > LONGEST_WALK * LONGEST_WALK) {
            return;
        }
        SwingAnimation swing = eye.getInteractAnimation();
        isThrowing = true;
        try {
            if (player.gameMode.useItem(player, level, eye, hand) instanceof InteractionResult.Success success && success.shouldSwing()) {
                player.swingAndResetAttackStrength(hand, swing, success.swingSource() != InteractionResult.SwingSource.PREDICTED);
            }
        } finally {
            isThrowing = false;
        }
    }

    static void forgetAll() {
        WAITING.clear();
    }
}
