package com.thenathe.lightwork.engine.network;

import com.thenathe.lightwork.engine.client.ClientRows;
import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.StandDown;

/**
 * What goes between the game and a server. None of these change what a game without the mod is sent in a way it could tell:
 * the two that need the mod on both sides ask first and stay out of it otherwise.
 */
public final class NetworkRows {
    private static final String POLYMER = "Polymer sends each player something else";
    private static final String ANTI_XRAY = "AntiXray changes chunks as they are sent";

    /**
     * The game handles everything that has arrived before it draws the next frame. This stops after a few milliseconds and
     * goes on in the next frame, in the same order. Off, as no gain was measured (docs/TIMINGS.md).
     */
    public static final Optimization PACKET_BUDGET = Optimization.onOff("network.packet_budget", false)
            .side(Optimization.Side.CLIENT)
            .in(OptimizationGroup.NETWORK)
            .clientMixins("client.network.PacketBudgetMixin", "client.network.PacketQueueMixin")
            .awaitingNumber()
            .build();

    /**
     * The ping in the player list, which the server works out. It counts the wait until the end of the tick as part of the
     * way, and starts its average from 0. This counts from when the question left and starts with the first answer.
     */
    public static final Optimization ACCURATE_PING = Optimization.onOff("network.accurate_ping", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .mixins("server.network.KeepAliveMixin")
            .build();

    /**
     * Clicks wait for the next tick, up to a twentieth of a second. This handles attacks and uses in the frame they are
     * made in. The server gets the same packets in the same order, as nothing else is sent between two ticks.
     */
    public static final Optimization INPUT_AT_PRESS = Optimization.onOff("network.input_at_press", true)
            .side(Optimization.Side.CLIENT)
            .in(OptimizationGroup.NETWORK)
            .clientMixins("client.network.EarlyInputMixin", "client.network.KeyMappingAccessor")
            .build();

    /**
     * A server sends everyone who joins the same registries and tags, and puts them together anew each time. This keeps
     * them until data packs are loaded again.
     */
    public static final Optimization REGISTRY_CACHE = Optimization.onOff("network.registry_cache", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.clashesWith("polymer-core", "Polymer", POLYMER))
            .mixins("server.network.SynchronizeRegistriesMixin", "server.network.ReloadedTagsMixin")
            .build();

    /**
     * The game reads all of a server's resource pack at every join, to see that it is what the server asked for. This
     * remembers the answer until the file changes. Off by default, as it takes the file's size and time for proof.
     */
    public static final Optimization PACK_HASH = Optimization.onOff("network.pack_hash", false)
            .side(Optimization.Side.CLIENT)
            .in(OptimizationGroup.NETWORK)
            .clientMixins("client.network.PackHashMixin")
            .build();

    /**
     * Light arrives again after every change of a block, though the game has worked it out itself by then. This leaves out
     * light that is there already, and the new meshes for it. ScalableLux keeps light in its own way.
     */
    public static final Optimization LIGHT_SAME_SKIP = Optimization.automaticButOff("network.light_same_skip")
            .side(Optimization.Side.CLIENT)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.to("scalablelux", "ScalableLux").always())
            .clientMixins("client.network.LightPacketMixin", "client.network.LightEngineAccessor", "client.network.LightStorageAccessor")
            .awaitingNumber()
            .partOf(ClientRows.LIGHT_BUDGET)
            .build();

    /**
     * Chunks in a form that compresses better, between a server and a game that both have this on. The game says that it
     * reads them, and is sent the usual packet otherwise. Off by default.
     */
    public static final Optimization CHUNK_LINK = Optimization.onOff("network.chunk_link", false)
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.clashesWith("polymer-core", "Polymer", POLYMER), StandDown.clashesWith("antixray", "AntiXray", ANTI_XRAY))
            .mixins("server.network.SendChunkMixin", "server.network.ReceiveChunkMixin")
            .build();

    /**
     * Sections and light that went to a player once are only named the next time, such as when the player comes back to a
     * place. For as long as the player is connected, and between two sides that both have this on. Off by default.
     */
    public static final Optimization CHUNK_CACHE = Optimization.onOff("network.chunk_cache", false)
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.clashesWith("polymer-core", "Polymer", POLYMER), StandDown.clashesWith("antixray", "AntiXray", ANTI_XRAY),
                    StandDown.clashesWith("almanac", "Almanac", "Almanac changes land that a player already has"))
            .mixins("server.network.SendPiecesMixin", "server.network.ReceivePiecesMixin")
            .partOf(CHUNK_LINK)
            .build();

    /**
     * Where a mob goes is written anew for every player who sees it. This writes it once and copies the bytes. Off,
     * as these packets are small and no gain was measured (docs/TIMINGS.md).
     */
    public static final Optimization SHARED_ENTITY_PACKETS = Optimization.automaticButOff("network.shared_entity_packets")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.clashesWith("polymer-core", "Polymer", POLYMER))
            .mixins("server.network.TrackedEntityMixin", "server.network.ShareableEntityPacketMixin", "server.network.EntitiesWriteMixin")
            .awaitingNumber()
            .build();

    /** Another level than the game's, which any game reads as well. */
    public static final Setting<Boolean> FAST_COMPRESSION = Setting.toggle("network.compression.fast", false);
    public static final int FAST_LEVEL = 2;

    /**
     * Compresses packets without copying them first. The bytes are the same, unless the faster level is chosen. Krypton puts a
     * compressor of its own in the place of the game's, so there is nothing for this to do beside it, also with On.
     */
    public static final Optimization COMPRESSION = Optimization.automatic("network.compression")
            .side(Optimization.Side.BOTH)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.to("krypton", "Krypton").always())
            .with(FAST_COMPRESSION)
            .mixins("server.network.CompressionMixin")
            .build();

    /** A chunk that several players get in the same tick, or a change in it, is put together, written and compressed once. */
    public static final Optimization SHARED_CHUNKS = Optimization.automatic("network.shared_chunks")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.to("moonrise", "Moonrise"),
                    StandDown.clashesWith("polymer-core", "Polymer", POLYMER), StandDown.clashesWith("antixray", "AntiXray", ANTI_XRAY))
            .mixins("server.network.ShareChunkMixin", "server.network.SendChunksMixin", "server.network.ChunkHolderMixin",
                    "server.network.ShareableChunkPacketMixin", "server.network.ChunksWriteMixin")
            .build();

    /**
     * With a slow connection, chunks pile up inside the server, and everything else has to wait behind them. This holds
     * the next chunks back until the connection has taken those before. They come a little later and are the same.
     */
    public static final Optimization SLOW_LINKS = Optimization.onOff("network.slow_links", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .mixins("server.network.SlowLinkMixin", "server.network.SlowLinkConnectionAccessor", "server.network.SlowLinkChannelAccessor")
            .build();

    /** Chunks ahead of a player go out before those behind. C2ME sends chunks in an order of its own. */
    public static final Optimization CHUNK_ORDER = Optimization.automatic("network.chunk_order")
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .givesWay(StandDown.to("c2me", "C2ME"))
            .mixins("server.network.ChunkOrderMixin")
            .partOf(SLOW_LINKS)
            .build();

    /**
     * Every three seconds the server says again where each mob is, also when it hasn't moved. This leaves that out for mobs
     * that a player's game never moves by itself. The full position the game sends now and then stays.
     */
    public static final Optimization STILL_POSITIONS = Optimization.onOff("network.still_positions", true)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .mixins("server.network.StillPositionMixin")
            .build();

    /** Mobs that everyone sees from far away tell where they are a third as often. */
    public static final Optimization FAR_ENTITY_UPDATES = Optimization.onOff("network.far_entity_updates", false)
            .kind(Optimization.Kind.VISUAL)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .mixins("server.network.FarUpdateMixin", "server.network.FarViewersMixin")
            .build();

    /** The speed of a mob that walks is sent along with its position, though the player's game has no use for it. */
    public static final Optimization MOTION_DROP = Optimization.onOff("network.motion_drop", false)
            .kind(Optimization.Kind.VISUAL)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .mixins("server.network.MotionMixin")
            .partOf(FAR_ENTITY_UPDATES)
            .build();

    /** Leaves particles out for a player whose connection doesn't keep up. */
    public static final Optimization SLOW_PARTICLES = Optimization.onOff("network.slow_particles", false)
            .kind(Optimization.Kind.VISUAL)
            .side(Optimization.Side.SERVER)
            .in(OptimizationGroup.NETWORK)
            .mixins("server.network.SlowParticlesMixin", "server.network.SlowParticlesConnectionAccessor", "server.network.SlowParticlesChannelAccessor")
            .build();

    private NetworkRows() {
    }

    public static void register(EngineCore core) {
        core.register(PACKET_BUDGET, ACCURATE_PING, INPUT_AT_PRESS, REGISTRY_CACHE, PACK_HASH, LIGHT_SAME_SKIP, CHUNK_LINK, CHUNK_CACHE,
                SHARED_ENTITY_PACKETS, COMPRESSION, SHARED_CHUNKS, SLOW_LINKS, CHUNK_ORDER, STILL_POSITIONS, FAR_ENTITY_UPDATES,
                MOTION_DROP, SLOW_PARTICLES);
    }
}
