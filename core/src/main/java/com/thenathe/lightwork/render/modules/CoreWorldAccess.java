package com.thenathe.lightwork.render.modules;

import com.thenathe.lightwork.api.DataFolder;
import com.thenathe.lightwork.api.WorldAccess;
import com.thenathe.lightwork.api.WorldIdentity;
import com.thenathe.lightwork.util.WorldSeedHash;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.Locale;
import java.util.OptionalLong;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/**
 * Which world the player is in. In single player, data goes inside the world's save folder; in
 * multiplayer, under the game folder by server address and a hash of the world's seed hash, so an
 * address that starts a new world gets a new folder. 26.4's servers no longer send that hash: without
 * it (no seed helper on the server) the address's newest folder is used (WorldSeedHash).
 */
final class CoreWorldAccess implements WorldAccess {
    /**
     * The last answer, with the level and the seed hash it was worked out for. Far terrain asks in every frame, and on
     * a server without a known seed the answer takes a look through the servers folder. Weak, so that a level that was
     * left isn't kept. Render thread.
     */
    private WeakReference<ClientLevel> answeredFor = new WeakReference<>(null);
    private OptionalLong answeredSeedHash = OptionalLong.empty();
    private @Nullable WorldIdentity answer;

    @Override
    public @Nullable WorldIdentity current() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return null;
        }
        IntegratedServer server = minecraft.getSingleplayerServer();
        // A server's seed can get known after the world was joined (the seed helper's reply), and changes the folder.
        OptionalLong seedHash = server != null ? OptionalLong.empty() : WorldSeedHash.known();
        if (answer == null || answeredFor.get() != level || !answeredSeedHash.equals(seedHash)) {
            answer = identityOf(minecraft, level, server, seedHash);
            answeredFor = new WeakReference<>(level);
            answeredSeedHash = seedHash;
        }
        return answer;
    }

    private static WorldIdentity identityOf(Minecraft minecraft, ClientLevel level, @Nullable IntegratedServer server, OptionalLong seedHash) {
        String dimension = level.dimension().identifier().toString();
        if (server != null) {
            Path save = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            String key = fileSafe(save.getFileName() == null ? "world" : save.getFileName().toString());
            return new WorldIdentity(key, DataFolder.in(save), true, dimension);
        }
        ServerData serverData = minecraft.getCurrentServer();
        String address = serverData == null ? "unknown-server" : serverData.ip;
        Path servers = DataFolder.in(FabricLoader.getInstance().getGameDir()).resolve("servers");
        String key = seedHash.isPresent() ? fileSafe(address) + "-" + seedTag(seedHash.getAsLong()) : keyWithoutSeed(servers, fileSafe(address));
        return new WorldIdentity(key, servers.resolve(key), false, dimension);
    }

    @Override
    public OptionalLong seedHash() {
        return WorldSeedHash.known();
    }

    @Override
    public void learnSeed(long seed) {
        ServerData serverData = Minecraft.getInstance().getCurrentServer();
        if (serverData != null) {
            WorldSeedHash.learn(serverData.ip, seed);
        }
    }

    /**
     * The folder for a server whose seed this client can't know (26.4 servers no longer send its hash): the one it
     * used last, so data kept by 26.3 under the address and the seed's tag is found again, or a new one for the address.
     */
    static String keyWithoutSeed(Path servers, String address) {
        String prefix = address + "-";
        String newest = null;
        long newestTime = Long.MIN_VALUE;
        try (DirectoryStream<Path> folders = Files.newDirectoryStream(servers, prefix + "*")) {
            for (Path folder : folders) {
                String name = folder.getFileName().toString();
                // Only this address's folders: "<address>-<eight hex digits>", nothing longer.
                if (!Files.isDirectory(folder) || name.length() != prefix.length() + 8) {
                    continue;
                }
                long time = Files.getLastModifiedTime(folder).toMillis();
                if (time > newestTime) {
                    newestTime = time;
                    newest = name;
                }
            }
        } catch (IOException | DirectoryIteratorException noFolders) {
            // No servers folder yet: a new one below.
        }
        return newest != null ? newest : prefix + seedTag(0L);
    }

    /** Eight hex digits of a mix of the seed hash: enough to tell worlds apart, nothing to recover. */
    static String seedTag(long seedHash) {
        long mixed = seedHash * 0x9E3779B97F4A7C15L;
        mixed ^= mixed >>> 29;
        return HexFormat.of().toHexDigits((int) (mixed >>> 32));
    }

    /** Letters, digits, dots, dashes and underscores only, at most 64 characters. */
    static String fileSafe(String name) {
        StringBuilder safe = new StringBuilder();
        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) {
            boolean plain = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_';
            safe.append(plain ? c : '_');
            if (safe.length() == 64) {
                break;
            }
        }
        return safe.isEmpty() ? "world" : safe.toString();
    }
}
