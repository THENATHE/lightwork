package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Lets go of the game's pictures for menus and creatures that haven't been drawn for some minutes, such as the panorama of the
 * title while a world is open. The game reads a texture from the resource packs when it is first asked for, and does the same
 * again for one that was let go. Nothing of this mod's own or of another mod's is touched.
 */
public final class IdleTextures {
    /** One of the game's textures, loaded or not. */
    public interface Entry {
        /** Lets go of it if it can be read again and wasn't used since {@code time}. Returns the bytes this frees, or 0. */
        long lightwork$letGoIfIdleSince(long time);

        /** Whether it may be handed out. If not, it was let go and can't be read during a render pass. */
        boolean lightwork$canBeUsed(boolean isInRenderPass);
    }

    /** All textures the game knows by name. */
    public interface Textures {
        long lightwork$letGoIdleSince(long time);
    }

    /** What the graphics card last read, whoever kept it. */
    public interface View {
        long lightwork$lastUse();
    }

    private static final Counter FREED = Counter.of("client.gpu_idle_memory.freed");
    private static final Counter FREED_BYTES = Counter.of("client.gpu_idle_memory.freed_bytes");
    private static final Counter READ_AGAIN = Counter.of("client.gpu_idle_memory.read_again");
    private static final long IDLE_NANOS = TimeUnit.SECONDS.toNanos(Integer.getInteger("lightwork.engine.idle_textures.seconds", 300));
    private static final int TICKS_BETWEEN = 100;
    /** Smaller ones aren't worth the time to read them again. */
    public static final long SMALLEST = 256L << 10;

    /** Of the last tick, which is exact enough and costs nothing to ask for. */
    private static long now = System.nanoTime();
    private static int ticks;

    private IdleTextures() {
    }

    public static long now() {
        return now;
    }

    public static void tick(Minecraft client) {
        now = System.nanoTime();
        if (++ticks % TICKS_BETWEEN == 0 && StartupRows.GPU_IDLE_MEMORY.isActive()) {
            ((Textures) client.getTextureManager()).lightwork$letGoIdleSince(now - IDLE_NANOS);
        }
    }

    public static void noteFreed(long bytes) {
        FREED.add();
        FREED_BYTES.add(bytes);
    }

    public static void noteReadAgain() {
        READ_AGAIN.add();
    }

    /** Textures can only be read between two passes. */
    public static boolean isInRenderPass() {
        return RenderSystem.getDevice().createCommandEncoder() instanceof FrontendCommandEncoder encoder && encoder.isInRenderPass();
    }

    /** Pictures of the game's menus and creatures. Skins of players are kept by others for longer. */
    public static boolean isReadFromPacks(Identifier texture) {
        String path = texture.getPath();
        return texture.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
            && (path.startsWith("textures/gui/") || path.startsWith("textures/entity/") && !path.startsWith("textures/entity/player/"));
    }
}
