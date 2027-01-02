package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import com.thenathe.lightwork.api.FrameLog;
import com.thenathe.lightwork.api.GpuSections;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Splits a frame's time on the graphics card among its passes. Wherever one part of the frame gives way to another there is
 * one timestamp, and the time up to the next belongs to the part that is open in between. So the parts add up to the frame,
 * and nothing is counted twice though passes overlap on the card: work counts for the part in which it is finished.
 *
 * <p>The card is a few frames behind, so a frame's timestamps are read when its place in the ring comes round again. Render
 * thread only. While nobody looks at the breakdown nothing is written, and each hook is a look at one field.
 */
public final class GpuStamps {
    /** As many as the card can be behind, and one more. */
    private static final int FRAMES = 4;
    private static final int FEWEST_STAMPS = 256;
    private static final int MOST_STAMPS = 4096;
    /** For the game's way to read timestamps, which has room for a few thousand at once. */
    private static final int READ_AT_ONCE = 512;

    /** Which part was open from each timestamp of a frame on. */
    private static final class Frame {
        private GpuPart[] parts = new GpuPart[FEWEST_STAMPS];
        private int stamps;
        private long number;
        private long logged;
        private boolean isDone;
    }

    private static final GpuSections.Recorder SECTIONS = new GpuSections.Recorder() {
        @Override
        public void push(String name) {
            open(GpuLabels.ofPass(name, open.getLast()));
        }

        @Override
        public void pop() {
            closeLast();
        }
    };

    private static final Frame[] frames = new Frame[FRAMES];
    private static final List<GpuPart> open = new ArrayList<>();
    private static @Nullable GpuQueryPool pool;
    private static int room;
    private static int place;
    private static long frameNumber;
    private static long firstTime;
    private static boolean isRecording;

    private GpuStamps() {
    }

    public static boolean isRecording() {
        return isRecording;
    }

    public static void beginPass(Supplier<String> label) {
        open(GpuLabels.ofPass(label.get(), open.getLast()));
    }

    public static void beginGroup(Supplier<String> label) {
        open(GpuLabels.ofGroup(label.get(), open.getLast()));
    }

    public static void beginSection(String name) {
        SECTIONS.push(name);
    }

    /** Ends what was begun last. */
    public static void end() {
        closeLast();
    }

    /** What comes next is the card's wait for a picture to draw on, until a pass or section begins or ends. */
    public static void beginWaiting() {
        open(GpuPart.WAITING);
    }

    private static void open(GpuPart part) {
        open.add(part);
        stamp(part);
    }

    private static void closeLast() {
        // the frame itself is the first and stays
        if (open.size() > 1) {
            open.removeLast();
            stamp(open.getLast());
        }
    }

    private static void stamp(GpuPart part) {
        Frame frame = frames[place];
        int index = frame.stamps++;
        if (index >= room) {
            return;
        }
        if (index == frame.parts.length) {
            frame.parts = Arrays.copyOf(frame.parts, index * 2);
        }
        frame.parts[index] = part;
        RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, place * room + index);
    }

    /** Right before the frame's commands are handed to the card. */
    public static void frameEnds() {
        if (isRecording) {
            stamp(GpuPart.FRAME);
            Frame frame = frames[place];
            frame.isDone = frame.stamps <= room;
            stopRecording();
        }
    }

    /** Right after that. The first commands from here on are those of the next frame. */
    public static void frameBegins() {
        frameNumber++;
        if (!GpuBreakdown.isMeasuring()) {
            if (pool != null) {
                release();
            }
            return;
        }
        int needed = needed();
        if (pool == null || needed > room) {
            closePool();
            room = needed;
            pool = RenderSystem.getDevice().createTimestampQueryPool(FRAMES * room);
            Arrays.setAll(frames, index -> new Frame());
        }
        place = (place + 1) % FRAMES;
        Frame frame = frames[place];
        if (frame.isDone) {
            read(frame);
        }
        frame.stamps = 0;
        frame.isDone = false;
        frame.number = frameNumber;
        frame.logged = FrameLog.nextFrame();

        isRecording = true;
        GpuSections.recordTo(SECTIONS);
        open.clear();
        open(GpuPart.FRAME);
    }

    /** Twice the room when the last frame had more passes than it holds. */
    private static int needed() {
        int needed = Math.max(room, FEWEST_STAMPS);
        while (pool != null && frames[place].stamps > needed && needed < MOST_STAMPS) {
            needed *= 2;
        }
        return needed;
    }

    private static void read(Frame frame) {
        long[] times = new long[frame.stamps];
        for (int first = 0; first < times.length; first += READ_AT_ONCE) {
            OptionalLong[] values = pool.getValues(place * room + first, Math.min(READ_AT_ONCE, times.length - first));
            for (int index = 0; index < values.length; index++) {
                if (values[index].isEmpty()) {
                    // slower than ever before; one frame less in the average
                    return;
                }
                times[first + index] = values[index].getAsLong();
            }
        }
        double period = RenderSystem.getDevice().getDeviceInfo().timestampPeriod();
        GpuTimes.add(frame.parts, times, period, frame.number);
        if (FrameLog.isOn()) {
            log(frame, times, period);
        }
    }

    private static void log(Frame frame, long[] times, double period) {
        firstTime = firstTime == 0L ? times[0] : firstTime;
        FrameLog.addLater("card from", (times[0] - firstTime) * period / 1.0e6, frame.logged);
        FrameLog.addLater("card to", (times[times.length - 1] - firstTime) * period / 1.0e6, frame.logged);
        for (int index = 0; index + 1 < times.length; index++) {
            FrameLog.addLater("card: " + frame.parts[index].name(), (times[index + 1] - times[index]) * period / 1.0e6, frame.logged);
        }
    }

    private static void stopRecording() {
        isRecording = false;
        GpuSections.recordTo(null);
    }

    /** Also before the graphics device closes. */
    public static void release() {
        stopRecording();
        closePool();
        GpuTimes.forget();
    }

    private static void closePool() {
        if (pool != null) {
            pool.close();
            pool = null;
        }
    }
}
