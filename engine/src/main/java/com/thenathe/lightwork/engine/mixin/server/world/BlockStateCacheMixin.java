package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.world.WorldRows;
import com.thenathe.lightwork.engine.world.block.SturdyFaces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FerriteCore replaces what comes out of here with something smaller afterwards, so both can be on. */
@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
abstract class BlockStateCacheMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/SupportType;isSupporting(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
    private boolean lightwork$askShape(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction direction, Operation<Boolean> original) {
        if (!WorldRows.BLOCK_SETUP.isActive()) {
            return original.call(type, state, level, pos, direction);
        }
        boolean carries = SturdyFaces.carries(state.getBlockSupportShape(level, pos), type, direction,
                (otherType, otherDirection) -> original.call(otherType, state, level, pos, otherDirection));
        if (CheckMode.isOn()) {
            return CheckMode.compare(WorldRows.BLOCK_SETUP, "a side of a block", carries, () -> original.call(type, state, level, pos, direction));
        }
        return carries;
    }
}
