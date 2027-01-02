package com.thenathe.lightwork.engine.world;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.StandDown;
import com.thenathe.lightwork.engine.core.Switch;
import com.thenathe.lightwork.engine.server.ServerRows;

/**
 * Making, ticking and saving the world with less work. The land, the structures and what is saved stay exactly the same,
 * except for the two rows that say that they change how the game plays.
 */
public final class WorldRows {
    /** Moonrise puts methods of its own in the place of the game's, and a patch inside one of those stops the game. */
    private static final StandDown MOONRISE_CHUNKS = StandDown.clashesWith("moonrise", "Moonrise", "Moonrise loads and saves chunks in its own way");

    /**
     * Villages and other structures of many pieces keep the space that is still free as a grid that grows with every piece.
     * This keeps the taken boxes instead. Stronghold positions are only worked out once new land is made, and pieces that
     * weren't used for a while leave the memory.
     */
    public static final Optimization STRUCTURES = Optimization.automatic("world.structures")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("structure_layout_optimizer", "Structure Layout Optimizer"))
            .mixins("server.world.JigsawPlacerMixin", "server.world.StructureStateMixin", "server.world.StructureTemplatesMixin")
            .build();

    /** New chunks no longer make lists of what biomes do to their surroundings, unless something in them asks. */
    public static final Optimization LOOKUPS = Optimization.onOff("world.lookups", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.WorldGenRegionMixin")
            .partOf(STRUCTURES)
            .build();

    /**
     * Counts the tickets that keep chunks loaded only while there is one that can run out, and saves them only when one
     * that is saved has changed. C2ME has chunk loading of its own.
     */
    public static final Optimization QUIET_TICKETS = Optimization.automatic("world.quiet_tickets")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("c2me", "C2ME"), MOONRISE_CHUNKS)
            .mixins("server.world.TicketStorageMixin")
            .build();

    /** Automatic packs quickly on a computer with one or two processor cores. The files get larger, and any game reads them. */
    public static final Setting<Switch> FAST_REGIONS = Setting.choice("world.region_deflate.fast", Switch.AUTOMATIC);
    private static final int FEW_CORES = 2;

    /**
     * Keeps the tool that packs chunks for the next chunk, instead of making one for each. The files are the same to the
     * byte, unless they are packed quickly. C2ME writes chunks in its own way.
     */
    public static final Optimization REGION_DEFLATE = Optimization.automatic("world.region_deflate")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("c2me", "C2ME"))
            .with(FAST_REGIONS)
            .mixins("server.world.RegionFileVersionMixin")
            .build();

    /**
     * Between the big saves the game saves up to 20 changed chunks in a tick. This makes it 4, so the others are written
     * some ticks later. Off, as no gain was measured (docs/TIMINGS.md).
     */
    public static final Optimization EAGER_SAVE_CAP = Optimization.automaticButOff("world.eager_save_cap")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("c2me", "C2ME"), MOONRISE_CHUNKS)
            .mixins("server.world.EagerSavesMixin")
            .awaitingNumber()
            .build();

    /** The numbers that pick a variant of a sound come from a source that doesn't have to look out for other threads. */
    public static final Optimization PLAIN_RANDOM = Optimization.automatic("world.plain_random")
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("moonrise", "Moonrise"))
            .mixins("server.world.SoundSeedMixin")
            .alwaysOn()
            .build();

    /** Players who are too far away to see a mob are left out before the game looks at anything else. */
    public static final Optimization FAST_TRACKING = Optimization.automatic("world.fast_tracking")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("moonrise", "Moonrise"))
            .mixins("server.world.TrackedEntityDistanceMixin", "server.world.ChunkMapAccessor")
            .partOf(ServerRows.LOCATOR_BAR)
            .build();

    /**
     * Every change in a player's inventory is held against all advancements and recipes that wait for an item. This stops
     * at the first item that is missing. Off, as no gain was measured (docs/TIMINGS.md).
     */
    public static final Optimization INVENTORY_TRIGGER = Optimization.onOff("world.inventory_trigger", false)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.InventoryTriggerMixin", "server.world.InventoryCriterionMixin")
            .awaitingNumber()
            .build();

    /** Villagers and others sort all mobs around them by distance, and work the distances out again and again for it. */
    public static final Optimization NEAREST_SORT = Optimization.onOff("world.nearest_sort", false)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.NearestLivingSensorMixin")
            .awaitingNumber()
            .partOf(INVENTORY_TRIGGER)
            .build();

    /**
     * Lit TNT that lies still looks for water and for ground to fall on in every tick until it goes off. This leaves those
     * looks out for as long as nothing around it changes.
     */
    public static final Optimization RESTING_TNT = Optimization.onOff("world.resting_tnt", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.RestingTntMixin")
            .partOf(ServerRows.RESTING_ITEMS)
            .build();

    /** An explosion looks each block around it up once, in place of once for every ray that goes through it. */
    public static final Optimization BLAST_BLOCKS = Optimization.automatic("world.blast_blocks")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("lithium", "Lithium"))
            .mixins("server.world.ServerExplosionMixin")
            .partOf(ServerRows.RESTING_ITEMS)
            .build();

    /** Mobs without a player within 64 blocks look for something new to do a quarter as often, and those with a brain a third as often. */
    public static final Optimization FAR_MOB_AI = Optimization.onOff("world.far_mob_ai", false)
            .kind(Optimization.Kind.BEHAVIOUR)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.FarMobMixin", "server.world.FarBrainMixin")
            .build();

    /** Dropped items stand still while nobody is in their dimension. */
    public static final Optimization DIMENSION_ITEMS = Optimization.onOff("world.dimension_items", false)
            .kind(Optimization.Kind.BEHAVIOUR)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.DimensionItemMixin")
            .build();

    /** At the start the game works out for every state of every block which sides carry something. This does it per shape. */
    public static final Optimization BLOCK_SETUP = Optimization.onOff("world.block_setup", true)
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("server.world.BlockStateCacheMixin")
            .alwaysOn()
            .build();

    /**
     * Finds chunks again whose place in their file was lost, so that the land there isn't made anew. Copies the file first.
     * Off by default, as it writes to the player's world.
     */
    public static final Optimization REGION_REPAIR = Optimization.onOff("world.region_repair", false)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(MOONRISE_CHUNKS)
            .mixins("server.world.RegionFileStorageMixin")
            .build();

    private WorldRows() {
    }

    public static boolean packsRegionsFast() {
        return switch (FAST_REGIONS.get()) {
            case ON -> true;
            case OFF -> false;
            case AUTOMATIC -> Runtime.getRuntime().availableProcessors() <= FEW_CORES;
        };
    }

    public static void register(EngineCore core) {
        core.register(STRUCTURES, LOOKUPS, QUIET_TICKETS, REGION_DEFLATE, EAGER_SAVE_CAP, PLAIN_RANDOM, FAST_TRACKING, INVENTORY_TRIGGER,
                NEAREST_SORT, RESTING_TNT, BLAST_BLOCKS, FAR_MOB_AI, DIMENSION_ITEMS, BLOCK_SETUP, REGION_REPAIR);
    }
}
