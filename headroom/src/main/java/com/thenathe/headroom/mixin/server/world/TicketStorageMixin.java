package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.world.PickedEntries;
import com.thenathe.headroom.world.TicketCounts;
import com.thenathe.headroom.world.WorldRows;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tickets keep chunks loaded, and only a few kinds run out. The game looks at the tickets of every chunk in every tick to count
 * those down, and marks them as changed for the next save each time. Where players are there is nearly always one that runs out,
 * as every chunk that is asked for gets one for a tick, so the chunks that have one are remembered and only those looked at.
 * The first count after the world was loaded is always the game's own.
 */
@Mixin(TicketStorage.class)
abstract class TicketStorageMixin implements TicketCounts {
    @Unique
    private static final Counter HEADROOM$LEFT_OUT = Counter.of("world.quiet_tickets.counts_left_out");
    @Unique
    private static final Counter HEADROOM$COUNTED = Counter.of("world.quiet_tickets.counts");
    @Unique
    private static final Counter HEADROOM$LOOKED_AT = Counter.of("world.quiet_tickets.chunks_looked_at");
    @Unique
    private static final Counter HEADROOM$PASSED_OVER = Counter.of("world.quiet_tickets.chunks_passed_over");

    /** Counts that another mod had go over something else. */
    @Unique
    private static final Counter HEADROOM$NOT_OURS = Counter.of("world.quiet_tickets.counts_changed_by_others");

    @Shadow
    @Final
    private Long2ObjectOpenHashMap<List<Ticket>> tickets;

    /** Chunks with a ticket that can run out, and maybe some whose ticket was taken away since the last count. */
    @Unique
    private LongOpenHashSet headroom$runningOut = new LongOpenHashSet();
    /** The other set, which takes its turn at the next count. */
    @Unique
    private LongOpenHashSet headroom$spare = new LongOpenHashSet();
    /** The chunks to look at, only during a count that can pass over the others. */
    @Unique
    private @Nullable LongOpenHashSet headroom$toLookAt;
    @Unique
    private boolean headroom$hasCounted;
    /** Whether a ticket that is saved with the world was counted down. */
    @Unique
    private boolean headroom$changedSaved;
    @Unique
    private long headroom$leftOut;
    @Unique
    private long headroom$short;
    @Unique
    private long headroom$full;

    /** An existing ticket that starts again comes through here as well. */
    @Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)Z", at = @At("HEAD"))
    private void headroom$noteTicket(long chunk, Ticket ticket, CallbackInfoReturnable<Boolean> callback) {
        if (ticket.getType().hasTimeout()) {
            headroom$runningOut.add(chunk);
        }
    }

    @WrapMethod(method = "purgeStaleTickets")
    private void headroom$countOnlyIfNeeded(ChunkMap chunks, Operation<Void> original) {
        LongOpenHashSet known = headroom$runningOut;
        boolean isKnown = headroom$hasCounted && WorldRows.QUIET_TICKETS.isActive()
                && (!CheckMode.isOn() || CheckMode.compare(WorldRows.QUIET_TICKETS, "whether every ticket that can run out is known", true,
                        () -> headroom$knowsAll(known)));
        if (isKnown && known.isEmpty()) {
            HEADROOM$LEFT_OUT.add();
            headroom$leftOut++;
            return;
        }
        HEADROOM$COUNTED.add();
        if (!isKnown) {
            headroom$full++;
        }
        headroom$changedSaved = !headroom$hasCounted;
        headroom$hasCounted = true;
        // the count itself notes those that go on running
        headroom$runningOut = headroom$spare;
        headroom$toLookAt = isKnown ? known : null;
        try {
            original.call(chunks);
        } finally {
            headroom$toLookAt = null;
            known.clear();
            headroom$spare = known;
        }
    }

    @Unique
    private boolean headroom$knowsAll(LongOpenHashSet known) {
        for (Long2ObjectMap.Entry<List<Ticket>> entry : tickets.long2ObjectEntrySet()) {
            if (!known.contains(entry.getLongKey()) && entry.getValue().stream().anyMatch(ticket -> ticket.getType().hasTimeout())) {
                return false;
            }
        }
        return true;
    }

    /**
     * The game's own count goes on from here, only over fewer chunks. A mod can have it go over something else than all tickets, and
     * then it stays as it is.
     */
    @WrapOperation(method = "removeTicketIf", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectMap$FastEntrySet;fastIterator()Lit/unimi/dsi/fastutil/objects/ObjectIterator;"))
    private ObjectIterator<Long2ObjectMap.Entry<List<Ticket>>> headroom$onlyThoseThatRunOut(Long2ObjectMap.FastEntrySet<List<Ticket>> all,
            Operation<ObjectIterator<Long2ObjectMap.Entry<List<Ticket>>>> original) {
        if (headroom$toLookAt == null) {
            return original.call(all);
        }
        if (all != tickets.long2ObjectEntrySet()) {
            HEADROOM$NOT_OURS.add();
            return original.call(all);
        }
        headroom$short++;
        HEADROOM$LOOKED_AT.add(headroom$toLookAt.size());
        HEADROOM$PASSED_OVER.add(Math.max(0, tickets.size() - headroom$toLookAt.size()));
        return new PickedEntries<>(tickets, headroom$toLookAt);
    }

    @WrapOperation(method = "purgeStaleTickets", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/TicketStorage;removeTicketIf(Lnet/minecraft/world/level/TicketStorage$TicketPredicate;Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;)V"))
    private void headroom$watchCount(TicketStorage storage, TicketStorage.TicketPredicate countDown, Long2ObjectOpenHashMap<List<Ticket>> removed,
            Operation<Void> original) {
        TicketStorage.TicketPredicate watched = (ticket, chunk) -> {
            boolean isOver = countDown.test(ticket, chunk);
            if (ticket.getType().hasTimeout()) {
                if (!isOver) {
                    headroom$runningOut.add(chunk);
                }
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

    @Override
    public long headroom$countsLeftOut() {
        return headroom$leftOut;
    }

    @Override
    public long headroom$shortCounts() {
        return headroom$short;
    }

    @Override
    public long headroom$fullCounts() {
        return headroom$full;
    }
}
