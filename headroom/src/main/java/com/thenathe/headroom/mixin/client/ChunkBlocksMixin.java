package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.BlockChanges;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game has these chunks on the server's side of a singleplayer world too, which are left alone. */
@Mixin(LevelChunk.class)
abstract class ChunkBlocksMixin {
    @Shadow
    @Final
    private Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void headroom$noteBlock(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> callback) {
        headroom$noteChange();
    }

    @Inject(method = "replaceWithPacketData", at = @At("RETURN"))
    private void headroom$noteChunk(CallbackInfo callback) {
        headroom$noteChange();
    }

    private void headroom$noteChange() {
        if (level.isClientSide()) {
            BlockChanges.changed(((LevelChunk) (Object) this).getPos().x(), ((LevelChunk) (Object) this).getPos().z());
        }
    }
}
