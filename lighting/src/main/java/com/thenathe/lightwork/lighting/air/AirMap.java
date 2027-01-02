package com.thenathe.lightwork.lighting.air;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;

/**
 * Which pockets of air connect to the camera's. Neither light nor sight gets from one to another that doesn't, so a lamp in
 * there can be left out.
 *
 * <p>It never says no by mistake: a section nobody has told it about is open, and so is everything outside of the ones it
 * knows, which all connects. A way that opens counts in the same frame. One that closes may take a while, as finding out
 * what is cut off means going through everything again, a little in each frame.
 */
public final class AirMap {
    /** How long to wait with going through everything after the last time, while sections keep changing. */
    static final long REST_NANOS = 250_000_000L;
    /** And at least this many times as long as that took, as sections never stop changing in flight. */
    private static final long REST_TIMES_WORK = 200L;
    /** But never longer than this, whatever else the processor was busy with meanwhile. */
    private static final long MOST_REST_NANOS = 4_000_000_000L;
    private static final int STEPS_PER_LOOK_AT_CLOCK = 32;

    private static final int[] SIDE_X = {-1, 1, 0, 0, 0, 0};
    private static final int[] SIDE_Y = {0, 0, -1, 1, 0, 0};
    private static final int[] SIDE_Z = {0, 0, 0, 0, -1, 1};

    static final class Section {
        final int x;
        final int y;
        final int z;
        final Section[] beside = new Section[SectionAir.SIDES];
        SectionAir air = SectionAir.OPEN;
        /** The blocks beside faces that colour light, null as long as that could be all of them. */
        long @Nullable [] tinted;
        boolean isGone;
        /** Whether its air is that of the mesh that is drawn. */
        boolean isBuilt;
        /** For {@link UnbuiltAir}: whether it is about to be read, and how many times it was. */
        boolean isWaiting;
        int request;
        private final Reached first = new Reached();
        private final Reached second = new Reached();

        Section(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private boolean isAtOutside() {
            for (Section other : beside) {
                if (other == null) {
                    return true;
                }
            }

            return false;
        }
    }

    /** Which pockets of a section a {@link Spread} has got to, as long as the turn is its own. */
    private static final class Reached {
        private int turn;
        private long pockets;
        /** Those from the 65th on, for the few sections with so many. */
        private long @Nullable [] more;

        private boolean has(int pocket) {
            return ((pocket < 64 ? pockets : more[(pocket >> 6) - 1]) >>> pocket & 1L) != 0L;
        }

        private void begin(int turn, int count) {
            this.turn = turn;
            pockets = 0L;
            more = count <= 64 ? null : new long[(count - 1) / 64];
        }

        private void add(int pocket) {
            if (pocket < 64) {
                pockets |= 1L << pocket;
            } else {
                more[(pocket >> 6) - 1] |= 1L << pocket;
            }
        }
    }

    /** All that connects to the camera, or the part of it that was found so far. */
    private final class Spread {
        private final boolean isFirst;
        int turn = 1;
        boolean reachesOutside;
        final ObjectArrayList<Section> sections = new ObjectArrayList<>();
        final IntArrayList pockets = new IntArrayList();

        Spread(boolean isFirst) {
            this.isFirst = isFirst;
        }

        private Reached of(Section section) {
            return isFirst ? section.first : section.second;
        }

        void begin() {
            turn++;
            reachesOutside = false;
            sections.clear();
            pockets.clear();
        }

        boolean isReached(Section section, int pocket) {
            Reached reached = of(section);
            return reached.turn == turn && reached.has(pocket);
        }

        void forget(Section section) {
            of(section).turn = 0;
        }

        void reach(Section section, int pocket) {
            Reached reached = of(section);

            if (reached.turn != turn) {
                reached.begin(turn, section.air.count());
            } else if (reached.has(pocket)) {
                return;
            }

            reached.add(pocket);
            sections.add(section);
            pockets.add(pocket);
        }

        void reachOutside() {
            if (reachesOutside) {
                return;
            }

            reachesOutside = true;

            for (Section section : atOutside) {
                for (int side = 0; side < SectionAir.SIDES; side++) {
                    if (section.beside[side] == null) {
                        reachFromOutside(section, side);
                    }
                }
            }
        }

        void reachFromOutside(Section section, int side) {
            for (int pocket = 0; pocket < section.air.count(); pocket++) {
                if (section.air.touches(pocket, side)) {
                    reach(section, pocket);
                }
            }
        }

        /** For a section whose air is new: reaches what connects to something that is reached already. */
        void enter(Section section) {
            for (int side = 0; side < SectionAir.SIDES; side++) {
                Section other = section.beside[side];

                if (other == null) {
                    if (reachesOutside) {
                        reachFromOutside(section, side);
                    }

                    continue;
                }

                for (int pocket = 0; pocket < other.air.count(); pocket++) {
                    if (isReached(other, pocket)) {
                        reachBeyond(other, pocket, side ^ 1);
                    }
                }
            }
        }

        /** Returns whether it is done. */
        boolean go(long until) {
            int steps = 0;

            while (!pockets.isEmpty()) {
                if (++steps % STEPS_PER_LOOK_AT_CLOCK == 0 && System.nanoTime() - until > 0L) {
                    return false;
                }

                Section section = sections.pop();
                int pocket = pockets.removeInt(pockets.size() - 1);

                // its air can be another by now, and then it was entered anew
                if (section.isGone || pocket >= section.air.count() || !isReached(section, pocket)) {
                    continue;
                }

                for (int side = 0; side < SectionAir.SIDES; side++) {
                    if (section.air.touches(pocket, side)) {
                        reachBeyond(section, pocket, side);
                    }
                }
            }

            return true;
        }

        private void reachBeyond(Section section, int pocket, int side) {
            Section other = section.beside[side];

            if (other == null) {
                if (section.air.touches(pocket, side)) {
                    reachOutside();
                }

                return;
            }

            for (int otherPocket = 0; otherPocket < other.air.count(); otherPocket++) {
                if (!isReached(other, otherPocket) && section.air.connects(pocket, side, other.air, otherPocket)) {
                    reach(other, otherPocket);
                }
            }
        }
    }

    private final Long2ObjectOpenHashMap<Section> known = new Long2ObjectOpenHashMap<>();
    /** Those of them with nothing known on some side. */
    private final ReferenceOpenHashSet<Section> atOutside = new ReferenceOpenHashSet<>();
    private Spread answer = new Spread(true);
    private Spread next = new Spread(false);
    /** Whether {@link #answer} was ever finished. Everything counts as connected until then. */
    private boolean hasAnswer;
    private boolean isNextGoing;
    /** Whether something may have closed since {@link #next} began. */
    private boolean isStale = true;
    private long lastBegin = Long.MIN_VALUE;
    /** How long {@link #next} has been at work, in all frames together. */
    private long workNanos;
    private long restNanos = REST_NANOS;

    private final List<AirSpot> camera = new ArrayList<>();
    private boolean isCameraInBlock;

    public @Nullable Section find(int x, int y, int z) {
        return known.get(SectionPos.asLong(x, y, z));
    }

    public int size() {
        return known.size();
    }

    public void add(int x, int y, int z) {
        remove(x, y, z);
        Section section = new Section(x, y, z);

        for (int side = 0; side < SectionAir.SIDES; side++) {
            Section other = find(x + SIDE_X[side], y + SIDE_Y[side], z + SIDE_Z[side]);
            section.beside[side] = other;

            if (other == null) {
                atOutside.add(section);
            } else {
                other.beside[side ^ 1] = section;

                if (!other.isAtOutside()) {
                    atOutside.remove(other);
                }
            }
        }

        known.put(SectionPos.asLong(x, y, z), section);
        enter(section);
    }

    public void remove(int x, int y, int z) {
        Section section = known.remove(SectionPos.asLong(x, y, z));

        if (section == null) {
            return;
        }

        section.isGone = true;
        atOutside.remove(section);
        isStale = true;

        for (int side = 0; side < SectionAir.SIDES; side++) {
            Section other = section.beside[side];

            if (other != null) {
                other.beside[side ^ 1] = null;
                atOutside.add(other);
                leadOutside(answer, other, side ^ 1);

                if (isNextGoing) {
                    leadOutside(next, other, side ^ 1);
                }
            }
        }
    }

    private static void leadOutside(Spread spread, Section section, int side) {
        for (int pocket = 0; pocket < section.air.count(); pocket++) {
            if (spread.isReached(section, pocket) && section.air.touches(pocket, side)) {
                spread.reachOutside();
            }
        }

        if (spread.reachesOutside) {
            spread.reachFromOutside(section, side);
        }
    }

    /** {@code tinted} has a bit for each block beside a face that colours light, in the order of {@link SectionAir}, or is null if all could. */
    public void set(int x, int y, int z, SectionAir air, long @Nullable [] tinted) {
        Section section = find(x, y, z);

        if (section == null) {
            return;
        }

        section.isBuilt = true;
        section.tinted = tinted;
        setAir(section, air);
    }

    /** For a section without a mesh. Nothing in it is drawn, so whether anything there colours light doesn't matter yet. */
    void setUnbuilt(Section section, SectionAir air) {
        if (!section.isGone && !section.isBuilt) {
            setAir(section, air);
        }
    }

    private void setAir(Section section, SectionAir air) {
        // most changes, such as a crop that grows, don't open or close anything
        if (!section.air.equals(air)) {
            section.air = air;
            answer.forget(section);
            next.forget(section);
            enter(section);
        }
    }

    private void enter(Section section) {
        isStale = true;
        answer.enter(section);

        if (isNextGoing) {
            next.enter(section);
        }
    }

    /**
     * Once a frame. The camera is somewhere in {@code minX} to {@code maxX} and so on, with what it could look into. Goes
     * on for {@code budgetNanos} at most, but for a way that has opened.
     */
    public void update(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, long budgetNanos) {
        long now = System.nanoTime();
        place((int) Math.floor(minX), (int) Math.floor(minY), (int) Math.floor(minZ),
                (int) Math.floor(maxX), (int) Math.floor(maxY), (int) Math.floor(maxZ));

        if (isCameraInBlock) {
            return;
        }

        if (hasAnswer) {
            isStale |= reachFromCamera(answer);
            answer.go(now + Long.MAX_VALUE / 2);
        }

        if (!isNextGoing && isStale && (!hasAnswer || now - lastBegin >= restNanos)) {
            isNextGoing = true;
            isStale = false;
            lastBegin = now;
            workNanos = 0L;
            next.begin();
        }

        if (isNextGoing) {
            long started = System.nanoTime();
            reachFromCamera(next);
            boolean isDone = next.go(now + budgetNanos);
            workNanos += System.nanoTime() - started;

            if (isDone) {
                restNanos = Math.clamp(workNanos * REST_TIMES_WORK, REST_NANOS, MOST_REST_NANOS);
                Spread old = answer;
                answer = next;
                next = old;
                hasAnswer = true;
                isNextGoing = false;
            }
        }
    }

    private void place(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        AirSpot first = camera.isEmpty() ? null : camera.getFirst();
        AirSpot last = camera.isEmpty() ? null : camera.getLast();

        if (first == null || first.x != minX || first.y != minY || first.z != minZ || last.x != maxX || last.y != maxY || last.z != maxZ) {
            camera.clear();

            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        camera.add(new AirSpot(x, y, z));
                    }
                }
            }
        }

        isCameraInBlock = false;

        for (AirSpot spot : camera) {
            isCameraInBlock |= spot.look(this) && spot.pocket == SectionAir.CLOSED;
        }
    }

    /** Returns whether it wasn't there before. */
    private boolean reachFromCamera(Spread spread) {
        boolean isNew = false;

        for (AirSpot spot : camera) {
            if (!spot.look(this)) {
                isNew |= !spread.reachesOutside;
                spread.reachOutside();
            } else if (spot.pocket >= 0 && !spread.isReached(spot.section, spot.pocket)) {
                isNew = true;
                spread.reach(spot.section, spot.pocket);
            }
        }

        return isNew;
    }

    /** Whether light from there could get to where the camera sees it. Never false if that is so. */
    boolean isReached(AirSpot spot) {
        if (!hasAnswer || isCameraInBlock) {
            return true;
        }

        if (!spot.look(this)) {
            return answer.reachesOutside;
        }

        if (spot.pocket >= 0) {
            return answer.isReached(spot.section, spot.pocket);
        }

        return spot.pocket != SectionAir.CLOSED && camera.stream().anyMatch(other -> other.section == spot.section && other.pocket == spot.pocket);
    }

    /** Whether everything counts as connected for now, because the camera looks out of a block. */
    public boolean isCameraInBlock() {
        return isCameraInBlock;
    }

    /** Whether nothing is left to find out. */
    public boolean isSettled() {
        return hasAnswer && !isNextGoing && !isStale;
    }
}
