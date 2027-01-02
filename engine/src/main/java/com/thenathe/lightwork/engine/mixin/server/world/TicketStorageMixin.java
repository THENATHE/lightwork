package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.PickedEntries;
import com.thenathe.lightwork.engine.world.TicketCounts;
import com.thenathe.lightwork.engine.world.WorldRows;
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
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("world.quiet_tickets.counts_left_out");
    @Unique
    private static final Counter LIGHTWORK$COUNTED = Counter.of("world.quiet_tickets.counts");
    @Unique
    private static final Counter LIGHTWORK$LOOKED_AT = Counter.of("world.quiet_tickets.chunks_looked_at");
    @Unique
    private static final Counter LIGHTWORK$PASSED_OVER = Counter.of("world.quiet_tickets.chunks_passed_over");

    /** Counts that another mod had go over something else. */
    @Unique
    private static final Counter LIGHTWORK$NOT_OURS = Counter.of("world.quiet_tickets.counts_changed_by_others");

    @Shadow
    @Final
    private Long2ObjectOpenHashMap<List<Ticket>> tickets;

    /** Chunks with a ticket that can run out, and maybe some whose ticket was taken away since the last count. */
    @Unique
    private LongOpenHashSet lightwork$runningOut = new LongOpenHashSet();
    /** The other set, which takes its turn at the next count. */
    @Unique
    private LongOpenHashSet lightwork$spare = new LongOpenHashSet();
    /** The chunks to look at, only during a count that can pass over the others. */
    @Unique
    private @Nullable LongOpenHashSet lightwork$toLookAt;
    @Unique
    private boolean lightwork$hasCounted;
    /** Whether a ticket that is saved with the world was counted down. */
    @Unique
    private boolean lightwork$changedSaved;
    @Unique
    private long lightwork$leftOut;
    @Unique
    private long lightwork$short;
    @Unique
    private long lightwork$full;

    /** An existing ticket that starts again comes through here as well. */
    @Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)Z", at = @At("HEAD"))
    private void lightwork$noteTicket(long chunk, Ticket ticket, CallbackInfoReturnable<Boolean> callback) {
        if (ticket.getType().hasTimeout()) {
            lightwork$runningOut.add(chunk);
        }
    }

    @WrapMethod(method = "purgeStaleTickets")
    private void lightwork$countOnlyIfNeeded(ChunkMap chunks, Operation<Void> original) {
        LongOpenHashSet known = lightwork$runningOut;
        boolean isKnown = lightwork$hasCounted && WorldRows.QUIET_TICKETS.isActive()
                && (!CheckMode.isOn() || CheckMode.compare(WorldRows.QUIET_TICKETS, "whether every ticket that can run out is known", true,
                        () -> lightwork$knowsAll(known)));
        if (isKnown && known.isEmpty()) {
            LIGHTWORK$LEFT_OUT.add();
            lightwork$leftOut++;
            return;
        }
        LIGHTWORK$COUNTED.add();
        if (!isKnown) {
            lightwork$full++;
        }
        lightwork$changedSaved = !lightwork$hasCounted;
        lightwork$hasCounted = true;
        // the count itself notes those that go on running
        lightwork$runningOut = lightwork$spare;
        lightwork$toLookAt = isKnown ? known : null;
        try {
            original.call(chunks);
        } finally {
            lightwork$toLookAt = null;
            known.clear();
            lightwork$spare = known;
        }
    }

    @Unique
    private boolean lightwork$knowsAll(LongOpenHashSet known) {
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
    private ObjectIterator<Long2ObjectMap.Entry<List<Ticket>>> lightwork$onlyThoseThatRunOut(Long2ObjectMap.FastEntrySet<List<Ticket>> all,
            Operation<ObjectIterator<Long2ObjectMap.Entry<List<Ticket>>>> original) {
        if (lightwork$toLookAt == null) {
            return original.call(all);
        }
        if (all != tickets.long2ObjectEntrySet()) {
            LIGHTWORK$NOT_OURS.add();
            return original.call(all);
        }
        lightwork$short++;
        LIGHTWORK$LOOKED_AT.add(lightwork$toLookAt.size());
        LIGHTWORK$PASSED_OVER.add(Math.max(0, tickets.size() - lightwork$toLookAt.size()));
        return new PickedEntries<>(tickets, lightwork$toLookAt);
    }

    @WrapOperation(method = "purgeStaleTickets", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/TicketStorage;removeTicketIf(Lnet/minecraft/world/level/TicketStorage$TicketPredicate;Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;)V"))
    private void lightwork$watchCount(TicketStorage storage, TicketStorage.TicketPredicate countDown, Long2ObjectOpenHashMap<List<Ticket>> removed,
            Operation<Void> original) {
        TicketStorage.TicketPredicate watched = (ticket, chunk) -> {
            boolean isOver = countDown.test(ticket, chunk);
            if (ticket.getType().hasTimeout()) {
                if (!isOver) {
                    lightwork$runningOut.add(chunk);
                }
                lightwork$changedSaved |= ticket.getType().persist();
            }
            return isOver;
        };
        original.call(storage, watched, removed);
    }

    /** A ticket that ran out has marked the change already. */
    @WrapOperation(method = "purgeStaleTickets", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage;setDirty()V"))
    private void lightwork$saveOnlyChanges(TicketStorage storage, Operation<Void> original) {
        if (lightwork$changedSaved || !WorldRows.QUIET_TICKETS.isActive()) {
            original.call(storage);
        }
    }

    @Override
    public long lightwork$countsLeftOut() {
        return lightwork$leftOut;
    }

    @Override
    public long lightwork$shortCounts() {
        return lightwork$short;
    }

    @Override
    public long lightwork$fullCounts() {
        return lightwork$full;
    }
}
