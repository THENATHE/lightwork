package com.thenathe.lightwork.farterrain.seedhelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.farterrain.seed.GenerationFingerprint;
import com.thenathe.lightwork.farterrain.seed.GenerationRules;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lightwork on a dedicated server: the seed helper, and nothing else. Lightwork is a client
 * mod; put in a dedicated server's mods folder, this is all of it that runs there (its client
 * entrypoint, mixins and modules never load on a server). A player whose Lightwork asks is sent
 * the world's seed, so their far terrain can predict land they haven't visited, and the server's
 * world-generation fingerprint, so their game can say which mods or data packs differ from its own.
 * Just before the seed they get the world's structure rules ({@link GenerationRules}), read from its
 * registries after every mod has made its edits, and again when a mod says it changed them while the
 * server runs ({@link RulesSignal}); a player who isn't given the seed gets neither.
 * The helper generates nothing, stores nothing and does nothing for players who don't ask
 * (vanilla clients, clients without Lightwork).
 *
 * <p><b>Who gets the seed</b> is the admin's choice, in {@code config/lightwork-seed-helper.json}:
 * {@code "share"} is {@code everyone} (the default: installing the helper is the choice to
 * share it), {@code operators}, {@code players} (only those named in {@code "players"}, by name or
 * UUID) or {@code off}; {@code "allowOfflineMode"} (false by default) lets an offline-mode server,
 * whose connections aren't encrypted, send it at all. A seed lets players work out where
 * structures and ores are; the server's documentation says so. The seed is never written to the
 * log, here or on the client.
 */
public final class SeedHelperServer implements DedicatedServerModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("Lightwork seed helper");
    /** Requests a player may make in a minute; the client asks once a connection. */
    private static final int REQUESTS_PER_MINUTE = 4;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    enum Share { EVERYONE, OPERATORS, PLAYERS, OFF }

    record Settings(Share share, Set<String> players, boolean allowOfflineMode) {
    }

    private volatile Settings settings = new Settings(Share.EVERYONE, Set.of(), false);
    private final Map<UUID, Deque<Long>> requests = new HashMap<>();

    /** What this world generates with: the fingerprint, and the structure rules with their zipped form, null where they couldn't be written. */
    private record Reading(Map<String, String> fingerprint, @Nullable GenerationRules rules, byte @Nullable [] packed) {
    }

    // From here on only touched on the server thread, but for the future itself.
    /** Done with the first reading, which the first players to ask may have to wait for. */
    private final CompletableFuture<Void> firstRead = new CompletableFuture<>();
    private @Nullable Reading latest;
    private boolean reading;
    private boolean readAgain;
    /** The players given the seed, by connection, and the hash of the rules each has ("" for none). */
    private final Map<ServerGamePacketListenerImpl, String> given = new HashMap<>();

    @Override
    public void onInitializeServer() {
        SeedPayloads.register();
        settings = readSettings(settingsFile(FabricLoader.getInstance().getConfigDir()));
        ServerLifecycleEvents.SERVER_STARTED.register(this::read);
        ServerPlayConnectionEvents.DISCONNECT.register((connection, server) -> server.execute(() -> given.remove(connection)));
        RulesSignal.listen(server -> server.execute(() -> rulesChanged(server)));
        for (CustomPacketPayload.Type<SeedPayloads.Request> type : List.of(SeedPayloads.Request.TYPE, SeedPayloads.Request.FORMER_TYPE)) {
            ServerPlayNetworking.registerGlobalReceiver(type, (request, context) -> answer(request, context.player(), context.server()));
        }
        LOG.info("Lightwork is on this server as its seed helper only (sharing: {}{})", settings.share().name().toLowerCase(Locale.ROOT),
            settings.allowOfflineMode() ? ", offline mode allowed" : "");
    }

    /**
     * Works out the fingerprint and the structure rules, off the server thread: once the world is
     * loaded, and again after each change. One reading at a time, however often a change is said.
     */
    private void read(MinecraftServer server) {
        if (reading) {
            readAgain = true;
            return;
        }
        reading = true;
        Thread thread = new Thread(() -> {
            Reading made = new Reading(fingerprint(server), null, null);
            try {
                GenerationRules rules = GenerationRules.of(server.registryAccess());
                made = new Reading(made.fingerprint(), rules, packed(rules));
            } catch (RuntimeException failure) {
                LOG.warn("Couldn't read the world's structure rules; players' far terrain follows their own packs: {}", failure.toString());
            }
            Reading done = made;
            server.execute(() -> finished(server, done));
        }, "Lightwork seed helper fingerprint");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 2);
        thread.start();
    }

    private static Map<String, String> fingerprint(MinecraftServer server) {
        try {
            return GenerationFingerprint.of(server.registryAccess(), server.getPackRepository().getSelectedIds()).entries();
        } catch (RuntimeException failure) {
            LOG.warn("Couldn't work out the world-generation fingerprint; players are told it is unknown: {}", failure.toString());
            return Map.of("format", Integer.toString(GenerationFingerprint.FORMAT), "fingerprint", GenerationFingerprint.UNKNOWN);
        }
    }

    private static byte @Nullable [] packed(GenerationRules rules) {
        try {
            byte[] packed = rules.pack();
            if (packed.length <= RulesPayload.MAX_BYTES) {
                LOG.info("{}, {} KB zipped, for the far terrain of players who are sent the seed", rules, packed.length / 1024);
                return packed;
            }
            LOG.warn("The world's structure rules are too large to send ({} MB zipped); players' far terrain follows their own packs", packed.length >> 20);
        } catch (IOException failure) {
            LOG.warn("Couldn't write the world's structure rules; players' far terrain follows their own packs: {}", failure.toString());
        }
        return null;
    }

    private void finished(MinecraftServer server, Reading made) {
        reading = false;
        latest = made;
        firstRead.complete(null);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (given.containsKey(player.connection)) {
                sendRules(player, made);
            }
        }
        if (readAgain) {
            readAgain = false;
            read(server);
        }
    }

    /** A mod changed the registries. Before the first reading there is nothing to do: that one sees the change. */
    private void rulesChanged(MinecraftServer server) {
        if (latest != null || reading) {
            read(server);
        }
    }

    /** Sends the rules to a player whose Lightwork knows their channel, unless they have them already. */
    private void sendRules(ServerPlayer player, Reading current) {
        given.putIfAbsent(player.connection, "");
        GenerationRules rules = current.rules();
        CustomPacketPayload.Type<RulesPayload> type = ServerPlayNetworking.canSend(player, RulesPayload.TYPE)
            ? RulesPayload.TYPE : RulesPayload.FORMER_TYPE;
        if (rules == null || current.packed() == null || rules.hash().equals(given.get(player.connection))
            || !ServerPlayNetworking.canSend(player, type)) {
            return;
        }
        ServerPlayNetworking.send(player, new RulesPayload(type, current.packed()));
        given.put(player.connection, rules.hash());
    }

    private void answer(SeedPayloads.Request request, ServerPlayer player, MinecraftServer server) {
        String refusal = refusal(request, player, server);
        if (!refusal.isEmpty()) {
            ServerPlayNetworking.send(player, new SeedPayloads.Reply(request.replyType(), SeedPayloads.PROTOCOL, refusal, 0L, Map.of()));
            return;
        }
        long seed = server.overworld().getSeed();
        firstRead.thenRun(() -> server.execute(() -> {
            if (!player.hasDisconnected()) {
                // The rules first, so that the client has them when the seed sets it going.
                sendRules(player, latest);
                ServerPlayNetworking.send(player, new SeedPayloads.Reply(request.replyType(), SeedPayloads.PROTOCOL, "", seed, latest.fingerprint()));
            }
        }));
    }

    /** Why this player isn't sent the seed, or "" when they are. */
    private String refusal(SeedPayloads.Request request, ServerPlayer player, MinecraftServer server) {
        if (request.protocol() < SeedPayloads.PROTOCOL) {
            return "protocol";
        }
        if (tooOften(player.getUUID())) {
            return "too_often";
        }
        Settings current = settings;
        if (current.share() == Share.OFF) {
            return "off";
        }
        if (!server.usesAuthentication() && !current.allowOfflineMode()) {
            return "offline_mode";
        }
        return switch (current.share()) {
            case EVERYONE -> "";
            case OPERATORS -> server.getPlayerList().isOp(player.nameAndId()) ? "" : "not_allowed";
            case PLAYERS -> current.players().contains(player.getPlainTextName().toLowerCase(Locale.ROOT))
                || current.players().contains(player.getUUID().toString()) ? "" : "not_allowed";
            case OFF -> "off";
        };
    }

    private synchronized boolean tooOften(UUID player) {
        long now = System.nanoTime();
        Deque<Long> times = requests.computeIfAbsent(player, ignored -> new ArrayDeque<>());
        while (!times.isEmpty() && now - times.peekFirst() > 60_000_000_000L) {
            times.removeFirst();
        }
        if (times.size() >= REQUESTS_PER_MINUTE) {
            return true;
        }
        times.addLast(now);
        return false;
    }

    /** The file with the settings. One from up to 2.2.3 is renamed, or read where it is if that can't be done. */
    static Path settingsFile(Path configFolder) {
        Path file = configFolder.resolve("lightwork-seed-helper.json");
        Path former = configFolder.resolve("litelights-seed-helper.json");
        if (Files.exists(file) || !Files.exists(former)) {
            return file;
        }
        try {
            return Files.move(former, file);
        } catch (IOException failure) {
            LOG.warn("Couldn't rename {} to {}, reading it where it is: {}", former, file.getFileName(), failure.toString());
            return former;
        }
    }

    /** Reads the settings, writing the defaults with their explanation when there is no file yet. */
    static Settings readSettings(Path file) {
        Settings defaults = new Settings(Share.EVERYONE, Set.of(), false);
        if (!Files.exists(file)) {
            JsonObject root = new JsonObject();
            root.addProperty("_about", "Lightwork's seed helper sends this world's seed to players whose Lightwork asks, so their far "
                + "terrain can show land they haven't visited. A seed lets players work out where structures and ores are. share: "
                + "everyone, operators, players (only those listed below, by name or UUID) or off. allowOfflineMode: send it from an "
                + "offline-mode server, whose connections aren't encrypted.");
            root.addProperty("share", "everyone");
            root.add("players", new JsonArray());
            root.addProperty("allowOfflineMode", false);
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, JSON.toJson(root) + "\n", StandardCharsets.UTF_8);
            } catch (IOException failure) {
                LOG.warn("Couldn't write {}: {}", file, failure.toString());
            }
            return defaults;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            Share share = Share.valueOf(root.get("share").getAsString().trim().toUpperCase(Locale.ROOT));
            Set<String> players = new HashSet<>();
            if (root.has("players")) {
                root.getAsJsonArray("players").forEach(player -> players.add(player.getAsString().trim().toLowerCase(Locale.ROOT)));
            }
            boolean offline = root.has("allowOfflineMode") && root.get("allowOfflineMode").getAsBoolean();
            return new Settings(share, Set.copyOf(players), offline);
        } catch (IOException | RuntimeException unreadable) {
            // A file the admin wrote wrong shares nothing until it is put right.
            LOG.warn("Couldn't read {} ({}); the seed is not shared until it is fixed", file, unreadable.toString());
            return new Settings(Share.OFF, Set.of(), false);
        }
    }
}
