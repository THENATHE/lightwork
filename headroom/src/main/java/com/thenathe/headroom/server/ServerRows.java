package com.thenathe.headroom.server;

import com.thenathe.headroom.core.HeadroomCore;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.core.OptimizationGroup;
import com.thenathe.headroom.core.StandDown;

/** Work of the server, both the dedicated one and the one inside a singleplayer game. */
public final class ServerRows {
    /**
     * Looking for a structure can go through thousands of chunks while the whole world waits. This does that work on other
     * threads and asks the game once it only has to look the answer up.
     */
    public static final Optimization STRUCTURE_SEARCH = Optimization.automatic("server.structure_search")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("asynclocator", "Async Locator"), StandDown.to("afterburner", "Afterburner"))
            .mixins("server.structure.StructureCheckMixin", "server.structure.ServerLevelAccessor", "server.structure.CommandsMixin",
                    "server.structure.CommandSourceStackAccessor", "server.structure.LocateCommandMixin", "server.structure.EnderEyeItemMixin",
                    "server.structure.DolphinTreasureMixin",
                    "server.structure.VillagerMixin", "server.structure.VillagerTradeAccessor", "server.structure.ExplorationMapAccessor",
                    "server.structure.SequenceFunctionAccessor", "server.structure.LootTableAccessor", "server.structure.LootEntryAccessor",
                    "server.structure.CompositeEntryAccessor", "server.structure.NestedLootTableAccessor")
            .build();

    /**
     * Writes players, statistics and advancements in the background, and leaves out files that would stay the same. The
     * save itself is taken at the same moment as always. Off by default, as it is about the player's data.
     */
    public static final Optimization PLAYER_SAVES = Optimization.onOff("server.player_saves", false)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.saves.PlayerDataStorageMixin", "server.saves.ServerStatsCounterMixin", "server.saves.PlayerAdvancementsMixin",
                    "server.saves.MinecraftServerMixin")
            .build();

    /** Every move of a player brings the locator bars of all the others up to date, several times in a tick. This does it once. */
    public static final Optimization LOCATOR_BAR = Optimization.onOff("server.locator_bar", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.waypoints.ServerWaypointManagerMixin", "server.waypoints.MinecraftServerMixin")
            .build();

    /**
     * An item that lies still looks for water, for blocks it is stuck in and for ground to fall on in every tick. This leaves
     * those looks out for as long as nothing around it changes. Off until there is a measurement for it.
     */
    public static final Optimization RESTING_ITEMS = Optimization.onOff("server.resting_items", false)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.items.ItemEntityMixin")
            .awaitingNumber()
            .build();

    /**
     * A command that asks for one field of an entity makes the game encode all of them. This leaves the others out before
     * they are encoded. Only for commands that read, never for those that change something.
     */
    public static final Optimization SELECTIVE_DATA = Optimization.automatic("server.selective_data")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("bellows", "Bellows"))
            .mixins("server.data.DataCommandsMixin", "server.data.ExecuteCommandMixin", "server.data.NbtPredicateMixin",
                    "server.data.EntitySelectorOptionsMixin", "server.data.EntitySelectorParserAccessor", "server.data.EntityDataAccessorAccessor",
                    "server.data.BlockDataAccessorAccessor")
            .build();

    private ServerRows() {
    }

    public static void register(HeadroomCore core) {
        core.register(STRUCTURE_SEARCH, PLAYER_SAVES, LOCATOR_BAR, RESTING_ITEMS, SELECTIVE_DATA);
    }
}
