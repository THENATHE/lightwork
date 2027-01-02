package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.Backlog;
import com.thenathe.lightwork.engine.network.NetworkRows;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class SlowLinkMixin {
    @Unique
    private static final Counter LIGHTWORK$WAITED = Counter.of("network.slow_links.waited");

    @Shadow
    @Final
    private boolean memoryConnection;

    /** The chunks stay on the list and go out once the connection has taken what is there. */
    @Inject(method = "sendNextChunks", at = @At("HEAD"), cancellable = true)
    private void lightwork$waitForTheConnection(ServerPlayer player, CallbackInfo callback) {
        if (memoryConnection || !NetworkRows.SLOW_LINKS.isActive()) {
            return;
        }
        Connection connection = ((SlowLinkConnectionAccessor) player.connection).lightwork$slowLinkConnection();
        if (Backlog.isOver(((SlowLinkChannelAccessor) connection).lightwork$slowLinkChannel(), Backlog.CHUNKS_WAIT_FROM)) {
            LIGHTWORK$WAITED.add();
            callback.cancel();
        }
    }
}
