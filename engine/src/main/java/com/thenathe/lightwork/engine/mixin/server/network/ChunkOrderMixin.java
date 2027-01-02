package com.thenathe.lightwork.engine.mixin.server.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.ChunkOrder;
import com.thenathe.lightwork.engine.network.NetworkRows;
import java.util.Comparator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class ChunkOrderMixin {
    @Unique
    private static final Counter LIGHTWORK$ORDERED = Counter.of("network.chunk_order.batches");

    @Unique
    private @Nullable ChunkOrder lightwork$order;

    @Inject(method = "sendNextChunks", at = @At("HEAD"))
    private void lightwork$lookAhead(ServerPlayer player, CallbackInfo callback) {
        lightwork$order = NetworkRows.CHUNK_ORDER.isActive() ? ChunkOrder.of(player.chunkPosition(), player.getYRot()) : null;
    }

    /** The game compares positions when it picks some of many chunks, and the chunks themselves when it sends all. */
    @ModifyExpressionValue(method = "collectChunksToSend", at = @At(value = "INVOKE",
            target = "Ljava/util/Comparator;comparingInt(Ljava/util/function/ToIntFunction;)Ljava/util/Comparator;"))
    private Comparator<?> lightwork$aheadFirst(Comparator<?> nearestFirst) {
        ChunkOrder order = lightwork$order;
        if (order == null) {
            return nearestFirst;
        }
        LIGHTWORK$ORDERED.add();
        return Comparator.comparingInt(chunk -> {
            if (chunk instanceof LevelChunk levelChunk) {
                return order.rank(levelChunk.getPos().x(), levelChunk.getPos().z());
            }
            long position = (Long) chunk;
            return order.rank(ChunkPos.getX(position), ChunkPos.getZ(position));
        });
    }
}
