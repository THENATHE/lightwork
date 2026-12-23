package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.world.WorldRows;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tickets keep chunks loaded, and only a few kinds run out. The game counts all of them down in every tick, and marks them
 * as changed for the next save each time. The first count after the world was loaded is always the game's own.
 */
@Mixin(TicketStorage.class)
abstract class TicketStorageMixin {
    @Unique
    private static final Counter HEADROOM$LEFT_OUT = Counter.of("world.quiet_tickets.counts_left_out");
    @Unique
    private static final Counter HEADROOM$COUNTED = Counter.of("world.quiet_tickets.counts");

    @Shadow
    @Final
    private Long2ObjectOpenHashMap<List<Ticket>> tickets;

    @Unique
    private boolean headroom$mayRunOut = true;
    @Unique
    private boolean headroom$hasCounted;
    /** Whether a ticket that is saved with the world was counted down. */
    @Unique
    private boolean headroom$changedSaved;

    /** An existing ticket that starts again comes through here as well. */
    @Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)Z", at = @At("HEAD"))
    private void headroom$noteTicket(long chunk, Ticket ticket, CallbackInfoReturnable<Boolean> callback) {
        headroom$mayRunOut |= ticket.getType().hasTimeout();
    }

    @WrapMethod(method = "purgeStaleTickets")
    private void headroom$countOnlyIfNeeded(ChunkMap chunks, Operation<Void> original) {
        if (WorldRows.QUIET_TICKETS.isActive() && !headroom$mayRunOut) {
            boolean canSkip = !CheckMode.isOn() || CheckMode.compare(WorldRows.QUIET_TICKETS, "whether no ticket can run out", true,
                    () -> tickets.values().stream().flatMap(List::stream).noneMatch(ticket -> ticket.getType().hasTimeout()));
            if (canSkip) {
                HEADROOM$LEFT_OUT.add();
                return;
            }
        }
        HEADROOM$COUNTED.add();
        headroom$mayRunOut = false;
        headroom$changedSaved = !headroom$hasCounted;
        headroom$hasCounted = true;
        original.call(chunks);
    }

    @WrapOperation(method = "purgeStaleTickets", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/TicketStorage;removeTicketIf(Lnet/minecraft/world/level/TicketStorage$TicketPredicate;Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;)V"))
    private void headroom$watchCount(TicketStorage storage, TicketStorage.TicketPredicate countDown, Long2ObjectOpenHashMap<List<Ticket>> removed,
            Operation<Void> original) {
        TicketStorage.TicketPredicate watched = (ticket, chunk) -> {
            boolean isOver = countDown.test(ticket, chunk);
            if (ticket.getType().hasTimeout()) {
                headroom$mayRunOut |= !isOver;
                headroom$changedSaved |= ticket.getType().persist();
            }
            return isOver;
        };
        original.call(storage, watched, removed);
    }

    /** A ticket that ran out has marked the change already. */
    @WrapOperation(method = "purgeStaleTickets", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage;setDirty()V"))
    private void headroom$saveOnlyChanges(TicketStorage storage, Operation<Void> original) {
        if (headroom$changedSaved || !WorldRows.QUIET_TICKETS.isActive()) {
            original.call(storage);
        }
    }
}
