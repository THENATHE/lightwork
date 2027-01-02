package com.thenathe.lightwork.engine.server.structure;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.mixin.server.structure.CompositeEntryAccessor;
import com.thenathe.lightwork.engine.mixin.server.structure.ExplorationMapAccessor;
import com.thenathe.lightwork.engine.mixin.server.structure.LootEntryAccessor;
import com.thenathe.lightwork.engine.mixin.server.structure.LootTableAccessor;
import com.thenathe.lightwork.engine.mixin.server.structure.NestedLootTableAccessor;
import com.thenathe.lightwork.engine.mixin.server.structure.SequenceFunctionAccessor;
import com.thenathe.lightwork.engine.mixin.server.structure.VillagerTradeAccessor;
import com.thenathe.lightwork.engine.server.ServerRows;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;

/**
 * Treasure and explorer maps need their target the moment a chest is opened or a villager gets new trades. Those searches are
 * made ready before that, once a player comes near the chest or starts to trade. The map itself is made by the game as
 * always, so what gets saved is the same, and if a player is faster than the search, the game waits for the rest of it.
 */
public final class MapSearches {
    private static final Counter MAPS = Counter.of("server.structure_search.maps_prepared");
    private static final double NEAR = 48;
    private static final int TICKS_BETWEEN_LOOKS = 20;

    private record Chest(ServerLevel level, BlockPos pos) {
    }

    /** Chests with a map that no player has come near yet. */
    private static final Set<Chest> CHESTS = new HashSet<>();
    private static final Deque<StructureSearch.Request> REQUESTS = new ArrayDeque<>();
    private static final Map<ResourceKey<LootTable>, List<ExplorationMapAccessor>> MAPS_OF_TABLES = new HashMap<>();
    private static boolean isPreparing;
    private static int ticks;

    private MapSearches() {
    }

    public static void onLoad(BlockEntity blockEntity, ServerLevel level) {
        if (ServerRows.STRUCTURE_SEARCH.isActive() && blockEntity instanceof RandomizableContainer container && !mapsOf(level, container).isEmpty()) {
            CHESTS.add(new Chest(level, blockEntity.getBlockPos().immutable()));
        }
    }

    public static void onUnload(BlockEntity blockEntity, ServerLevel level) {
        CHESTS.remove(new Chest(level, blockEntity.getBlockPos()));
    }

    public static void prepareNextTrades(ServerLevel level, Villager villager) {
        VillagerData data = villager.getVillagerData();
        ResourceKey<TradeSet> next = ServerRows.STRUCTURE_SEARCH.isActive() && VillagerData.canLevelUp(data.level())
                ? data.profession().value().getTrades(data.level() + 1) : null;
        if (next == null) {
            return;
        }
        List<ExplorationMapAccessor> maps = new ArrayList<>();
        level.registryAccess().lookupOrThrow(Registries.TRADE_SET).getOptional(next).ifPresent(trades -> {
            for (Holder<VillagerTrade> trade : trades.trades()) {
                collect(((VillagerTradeAccessor) trade.value()).lightwork$modifier(), maps);
            }
        });
        maps.forEach(map -> request(level, map, villager.blockPosition()));
    }

    public static void tick() {
        if (++ticks % TICKS_BETWEEN_LOOKS == 0) {
            CHESTS.removeIf(chest -> {
                BlockPos pos = chest.pos();
                if (!chest.level().hasNearbyAlivePlayer(pos.getX(), pos.getY(), pos.getZ(), NEAR)) {
                    return false;
                }
                if (chest.level().getBlockEntity(pos) instanceof RandomizableContainer container) {
                    mapsOf(chest.level(), container).forEach(map -> request(chest.level(), map, pos));
                }
                return true;
            });
        }
        // these can wait for the searches that somebody asked for
        if (!isPreparing && !REQUESTS.isEmpty() && !StructureSearches.isBusy()) {
            isPreparing = true;
            MAPS.add();
            StructureSearches.prepareAhead(REQUESTS.pollFirst(), () -> isPreparing = false);
        }
    }

    private static void request(ServerLevel level, ExplorationMapAccessor map, BlockPos origin) {
        REQUESTS.addLast(new StructureSearch.Request(level, map.lightwork$destination(), origin, map.lightwork$searchRadius(), map.lightwork$skipsKnownStructures()));
    }

    /** Loot tables can change with a data pack. */
    static void forgetTables() {
        MAPS_OF_TABLES.clear();
    }

    static void forgetAll() {
        forgetTables();
        CHESTS.clear();
        REQUESTS.clear();
        isPreparing = false;
    }

    private static List<ExplorationMapAccessor> mapsOf(ServerLevel level, RandomizableContainer container) {
        ResourceKey<LootTable> key = container.getLootTable();
        if (key == null) {
            return List.of();
        }
        List<ExplorationMapAccessor> known = MAPS_OF_TABLES.get(key);
        if (known == null) {
            known = new ArrayList<>();
            collect(level.getServer().reloadableRegistries().getLootTable(key), known, new HashSet<>());
            MAPS_OF_TABLES.put(key, known);
        }
        return known;
    }

    private static void collect(LootTable table, List<ExplorationMapAccessor> maps, Set<LootTable> seen) {
        if (!seen.add(table)) {
            return;
        }
        LootTableAccessor parts = (LootTableAccessor) table;
        collect(parts.lightwork$modifier(), maps);
        for (LootPool pool : parts.lightwork$pools()) {
            collect(pool.modifier, maps);
            collect(pool.entries, maps, seen);
        }
    }

    private static void collect(Collection<LootPoolEntryContainer> entries, List<ExplorationMapAccessor> maps, Set<LootTable> seen) {
        for (LootPoolEntryContainer entry : entries) {
            collect(((LootEntryAccessor) entry).lightwork$modifier(), maps);
            if (entry instanceof CompositeEntryAccessor composite) {
                collect(composite.lightwork$children(), maps, seen);
            } else if (entry instanceof NestedLootTableAccessor nested) {
                nested.lightwork$tables().forEach(table -> collect(table.value(), maps, seen));
            }
        }
    }

    private static void collect(Optional<Holder<LootItemFunction>> function, List<ExplorationMapAccessor> maps) {
        function.ifPresent(holder -> collect(holder.value(), maps));
    }

    private static void collect(LootItemFunction function, List<ExplorationMapAccessor> maps) {
        if (function instanceof ExplorationMapAccessor map) {
            maps.add(map);
        } else if (function instanceof SequenceFunctionAccessor sequence) {
            sequence.lightwork$functions().forEach(part -> collect(part.value(), maps));
        }
    }
}
