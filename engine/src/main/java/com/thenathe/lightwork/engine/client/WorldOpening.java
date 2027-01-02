package com.thenathe.lightwork.engine.client;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the loading screen of a world until what the picture needs is there, which would otherwise be seen as a few long
 * frames or change under the player's eyes. The world opens after {@link #MOST_NANOS} whatever is missing, or before if the
 * next frame could go past that. Render thread only.
 *
 * <p>The server is told that the player is there when the screen goes, and lets nothing happen to them until then.
 */
public final class WorldOpening {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    /** The server itself stops waiting for a player after three seconds. */
    static final long MOST_NANOS = 2_500_000_000L;

    private static final List<Part> PARTS = new ArrayList<>();
    private static WeakReference<Object> opened = new WeakReference<>(null);
    private static @Nullable Hold hold;

    /** Something to wait for, with a name for the log. */
    record Part(String name, BooleanSupplier isReady) {
    }

    private WorldOpening() {
    }

    /** {@code isReady} also has to be true once it won't get ready any more, and while it isn't needed. */
    public static void expect(String name, BooleanSupplier isReady) {
        PARTS.add(new Part(name, isReady));
    }

    /** Asked in every tick from when the game itself would open the world. Another dimension of the same one opens at once. */
    public static boolean mayOpen() {
        Object connection = Minecraft.getInstance().getConnection();
        if (connection == null || connection == opened.get() || !StartupRows.WORLD_OPENING.isActive()) {
            return true;
        }
        if (hold == null || hold.connection != connection) {
            hold = new Hold(connection, PARTS, System.nanoTime());
        }
        if (!hold.isOver(System.nanoTime())) {
            return false;
        }
        LOGGER.info("The loading screen stayed for another {} ms{}", (System.nanoTime() - hold.started) / 1_000_000, hold.describe());
        opened = new WeakReference<>(connection);
        hold = null;
        return true;
    }

    /** One world that is about to open. */
    static final class Hold {
        private final Object connection;
        private final List<Part> waiting;
        private final List<String> waitedFor = new ArrayList<>();
        private final long started;
        private long lastAsked;
        /** Between two times it was asked, which is what the longest frame so far took. */
        private long longestGap;

        Hold(Object connection, List<Part> parts, long now) {
            this.connection = connection;
            waiting = new ArrayList<>(parts);
            started = now;
            lastAsked = now;
        }

        boolean isOver(long now) {
            // what was ready once is not asked again: it may start on the next thing
            waiting.removeIf(part -> part.isReady.getAsBoolean());
            waiting.stream().map(Part::name).filter(name -> !waitedFor.contains(name)).forEach(waitedFor::add);
            longestGap = Math.max(longestGap, now - lastAsked);
            lastAsked = now;
            // nobody asks while a frame is drawn, so a world that has had long ones opens as long as another before the time is up
            return waiting.isEmpty() || now - started + longestGap >= MOST_NANOS;
        }

        String describe() {
            String all = waitedFor.isEmpty() ? "" : ", for " + String.join(", ", waitedFor);
            return waiting.isEmpty() ? all : all + "; not ready by then: " + waiting.stream().map(Part::name).collect(Collectors.joining(", "));
        }
    }
}
