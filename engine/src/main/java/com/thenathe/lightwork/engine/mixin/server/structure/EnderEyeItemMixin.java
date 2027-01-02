package com.thenathe.lightwork.engine.mixin.server.structure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.server.structure.EyeThrows;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnderEyeItem.class)
abstract class EnderEyeItemMixin {
    /** Without a stronghold nothing is thrown or used up, so that is the answer until the search is ready and the throw is done again. */
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;findNearestMapStructure(Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZ)Lnet/minecraft/core/BlockPos;"))
    private BlockPos lightwork$throwLater(ServerLevel level, TagKey<Structure> tag, BlockPos origin, int radius, boolean createReference,
                                         Operation<BlockPos> original, Level sameLevel, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer thrower && !createReference && !EyeThrows.canThrowNow(level, thrower, hand, tag, origin, radius)) {
            return null;
        }
        return original.call(level, tag, origin, radius, createReference);
    }
}
