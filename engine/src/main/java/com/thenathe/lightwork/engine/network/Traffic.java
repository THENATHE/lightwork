package com.thenathe.lightwork.engine.network;

import com.thenathe.lightwork.api.DataFolder;
import io.netty.channel.ChannelPipeline;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.protocol.PacketFlow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes what went to and came from each player to {@code lightwork/traffic-<time>.csv} in the game folder, once a second.
 * Addresses are never written.
 */
public final class Traffic {
    static final String HEADER = "seconds,player,sent_bytes,received_bytes,sent_in_total,received_in_total";
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final long INTERVAL_MILLIS = 1000;

    private record Written(long sent, long received) {
    }

    /** Every open connection, with what its last line said. */
    private static final Map<TrafficMeter, Written> METERS = new ConcurrentHashMap<>();

    /** After the file couldn't be written. */
    private static volatile boolean hasStopped;

    private Traffic() {
    }

    /** From an entrypoint, and only if the row was on when the game started. */
    public static void start(Path gameFolder) {
        Path file = DataFolder.in(gameFolder).resolve("traffic-" + LocalDateTime.now().format(STAMP) + ".csv");
        Thread.ofPlatform().name("Lightwork engine traffic").daemon().start(() -> writeUntilItFails(file));
        LOGGER.info("Counting traffic to {}", file);
    }

    /** Has to come before the game's own handlers, which are the ones that compress and encrypt. */
    public static void watch(ChannelPipeline pipeline, PacketFlow inbound, boolean isLocal) {
        if (isLocal && inbound == PacketFlow.CLIENTBOUND) {
            // the other end of a connection whose server is in this game as well
            return;
        }
        if (hasStopped) {
            return;
        }
        TrafficMeter meter = new TrafficMeter(inbound);
        pipeline.addLast("engine_traffic", meter);
        METERS.put(meter, new Written(0, 0));
        if (hasStopped) {
            // it stopped in between, and nobody will take this one out again
            METERS.remove(meter);
        }
    }

    public static List<TrafficMeter> meters() {
        return List.copyOf(METERS.keySet());
    }

    private static void writeUntilItFails(Path file) {
        long start = System.nanoTime();
        try {
            while (true) {
                Thread.sleep(INTERVAL_MILLIS);
                List<String> lines = takeLines((System.nanoTime() - start) / 1e9);
                if (lines.isEmpty()) {
                    continue;
                }
                if (!Files.exists(file)) {
                    Files.createDirectories(file.getParent());
                    Files.writeString(file, HEADER + "\n");
                }
                Files.write(file, lines, StandardOpenOption.APPEND);
            }
        } catch (IOException problem) {
            LOGGER.error("Couldn't write {}, traffic is no longer written down", file, problem);
            hasStopped = true;
            METERS.clear();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    /** One line for each connection that something went through since the last time. Closed ones are forgotten after that. */
    static List<String> takeLines(double seconds) {
        List<String> lines = new ArrayList<>();
        METERS.forEach((meter, before) -> {
            boolean isLast = meter.isClosed();
            Written now = new Written(meter.sent(), meter.received());
            if (!now.equals(before)) {
                lines.add(line(seconds, meter.name(), now.sent - before.sent, now.received - before.received, now.sent, now.received));
            }
            if (isLast) {
                METERS.remove(meter);
            } else {
                METERS.put(meter, now);
            }
        });
        return lines;
    }

    private static String line(double seconds, String player, long sent, long received, long allSent, long allReceived) {
        return String.format(Locale.ROOT, "%.1f,%s,%d,%d,%d,%d", seconds, player, sent, received, allSent, allReceived);
    }
}
