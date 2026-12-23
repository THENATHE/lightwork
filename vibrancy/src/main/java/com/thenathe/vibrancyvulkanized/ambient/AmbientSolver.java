package com.thenathe.vibrancyvulkanized.ambient;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.core.SectionPos;

/**
 * Keeps the blocks around the camera and works out what light does in them, one section at a time and nearest first. Knows
 * what has to be worked out again when something changes. Does not know about threads, see {@link AmbientWorker}.
 */
final class AmbientSolver {
    private static final int SUN_REACH = 4;
    /** The bits of what lamps and the sun light, and of all surfaces. */
    private static final int DIRECT = 1;
    private static final int ALL_SURFACES = (1 << BounceQuality.MAX_BOUNCES) - 1;

    private static final class Section {
        final long key;
        final int x;
        final int y;
        final int z;
        final VoxelSection blocks;
        int[] lamps = new int[0];
        /** Lit by lamps and the sun only, and then with the light of other surfaces once more in each. Null if not known yet. */
        LitSurfaces[] surfaces = new LitSurfaces[BounceQuality.MAX_BOUNCES];
        /** A bit for each of {@link #surfaces} that has to be worked out again. */
        int dirtySurfaces = ALL_SURFACES;
        boolean areLevelsDirty = true;
        boolean isBounceDirty = true;
        /** On screen lately, which puts it before all that aren't. */
        boolean isWanted;

        Section(long key, VoxelSection blocks) {
            this.key = key;
            this.blocks = blocks;
            x = SectionPos.x(key);
            y = SectionPos.y(key);
            z = SectionPos.z(key);
        }
    }

    final VoxelKinds kinds = new VoxelKinds();

    private final int minSectionY;
    private final int maxSectionY;
    private final VoxelGrid grid = new VoxelGrid(kinds);
    private final RoundLight roundLight = new RoundLight(grid);
    private final BounceLight bounceLight;

    private final Long2ObjectOpenHashMap<Section> sections = new Long2ObjectOpenHashMap<>();
    private AmbientOptions options = new AmbientOptions(false, false, 1.0F, 1.0F, null, BounceQuality.fromSettings());
    private int centerX;
    private int centerY;
    private int centerZ;
    /** The section that the grid was filled for. */
    private long loaded = Long.MIN_VALUE;
    private boolean isIdle = true;

    private final byte[] blockLevels = new byte[RoundLight.CELLS];
    private final byte[] skyLevels = new byte[RoundLight.CELLS];
    private final float[] bounce = new float[BounceLight.CELLS * 3];
    private final boolean[] isLit = new boolean[BounceLight.CELLS];

    /** Takes the lowest and the highest section of the level, both included. */
    AmbientSolver(int minSectionY, int maxSectionY) {
        this.minSectionY = minSectionY;
        this.maxSectionY = maxSectionY;
        bounceLight = new BounceLight(grid, options.quality().rays());
    }

    void setCenter(long center) {
        centerX = SectionPos.x(center);
        centerY = SectionPos.y(center);
        centerZ = SectionPos.z(center);
    }

    void setOptions(AmbientOptions options) {
        AmbientOptions old = this.options;
        this.options = options;

        boolean isLightNew = !Objects.equals(options.sun(), old.sun())
                || options.lightBrightness() != old.lightBrightness()
                || options.glowBrightness() != old.glowBrightness();
        boolean areRaysNew = options.quality().rays() != old.quality().rays();
        boolean isQualityNew = !options.quality().equals(old.quality());

        if (areRaysNew) {
            bounceLight.setRays(options.quality().rays());
        }

        for (Section section : sections.values()) {
            section.areLevelsDirty |= options.smooth() && !old.smooth();

            if (options.bounce() && !old.bounce()) {
                section.isBounceDirty = true;
                section.dirtySurfaces = ALL_SURFACES;
            } else if (isLightNew) {
                section.dirtySurfaces |= DIRECT;
            }

            if (isQualityNew) {
                // those with fewer bounces stay right if only the number of these has changed
                section.dirtySurfaces |= areRaysNew ? ALL_SURFACES & ~DIRECT : 0;
                section.isBounceDirty = true;
                Arrays.fill(section.surfaces, options.quality().bounces(), BounceQuality.MAX_BOUNCES, null);
                section.dirtySurfaces |= ALL_SURFACES & ~usedSurfaces();
            }
        }
    }

    void setWanted(long key) {
        Section section = sections.get(key);

        if (section != null) {
            section.isWanted = true;
        }
    }

    /** Works out the light of a section again although nothing has changed. */
    void redo(long key) {
        Section section = sections.get(key);

        if (section != null) {
            section.areLevelsDirty = true;
            section.isBounceDirty = true;
        }
    }

    void put(long key, VoxelSection blocks) {
        Section old = sections.get(key);

        if (old != null && old.blocks.hasSameBlocks(blocks)) {
            if (!old.blocks.hasSameSky(blocks)) {
                replace(old, blocks);
                forEachAround(key, section -> section.areLevelsDirty = true);
                sections.get(key).dirtySurfaces |= DIRECT;
            }

            return;
        }

        replace(old == null ? new Section(key, blocks) : old, blocks);
        forEachAround(key, section -> {
            section.areLevelsDirty = true;
            section.dirtySurfaces = ALL_SURFACES;
            section.isBounceDirty = true;
        });
        invalidateShade(key);
    }

    private void replace(Section old, VoxelSection blocks) {
        var section = new Section(old.key, blocks);
        section.lamps = blocks.find(kind -> kinds.get(kind).light() != null);
        section.surfaces = old.surfaces;
        section.dirtySurfaces = old.dirtySurfaces;
        section.areLevelsDirty = old.areLevelsDirty;
        section.isWanted = old.isWanted;
        section.isBounceDirty = old.isBounceDirty;
        sections.put(old.key, section);
        loaded = Long.MIN_VALUE;
    }

    void remove(long key) {
        sections.remove(key);
        loaded = Long.MIN_VALUE;
    }

    int sectionCount() {
        return sections.size();
    }

    /** Main memory for the light on surfaces, which grows with the number of bounces. */
    long surfaceBytes() {
        long bytes = 0;

        for (Section section : sections.values()) {
            for (LitSurfaces surfaces : section.surfaces) {
                bytes += surfaces == null ? 0 : surfaces.bytes();
            }
        }

        return bytes;
    }

    private void forEachAround(long key, Consumer<Section> action) {
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    Section section = sections.get(SectionPos.offset(key, x, y, z));

                    if (section != null) {
                        action.accept(section);
                    }
                }
            }
        }
    }

    /** Sections that the changed one could be keeping the sun from. */
    private void invalidateShade(long key) {
        VoxelSun sun = options.sun();

        if (sun == null) {
            return;
        }

        for (Section section : sections.values()) {
            int dx = SectionPos.x(key) - section.x;
            int dy = SectionPos.y(key) - section.y;
            int dz = SectionPos.z(key) - section.z;
            float along = dx * sun.x() + dy * sun.y() + dz * sun.z();

            if (along > 0 && along <= SUN_REACH + 1) {
                float away = Math.max(
                        Math.abs(dx - sun.x() * along),
                        Math.max(Math.abs(dy - sun.y() * along), Math.abs(dz - sun.z() * along))
                );

                if (away <= 1.5F) {
                    section.dirtySurfaces |= DIRECT;
                }
            }
        }
    }

    /** Does the most urgent piece of work. Returns null if that has nothing to show, {@link #isIdle} says if there is more to do. */
    AmbientResult step() {
        Section section = next();
        isIdle = section == null;

        if (section == null) {
            return null;
        }

        if (options.bounce()) {
            updateSurfaces(section, options.quality().bounces() - 1);
        }

        boolean needsLevels = options.smooth() && section.areLevelsDirty;
        boolean needsBounce = options.bounce() && section.isBounceDirty;

        if (section.blocks.isAllAir() || !isReady(section) || (!needsLevels && !needsBounce)) {
            return null;
        }

        byte[] levels = needsLevels ? solveLevels(section) : null;
        byte[] bounce = needsBounce ? solveBounce(section) : null;
        return new AmbientResult(section.key, levels, bounce, options.quality().brightest());
    }

    boolean isIdle() {
        return isIdle;
    }

    /** The bits of the surfaces that the number of bounces asks for. */
    private int usedSurfaces() {
        return (1 << options.quality().bounces()) - 1;
    }

    private Section next() {
        Section best = null;
        int bestDistance = Integer.MAX_VALUE;

        for (Section section : sections.values()) {
            boolean needsSurfaces = options.bounce() && (section.dirtySurfaces & usedSurfaces()) != 0;
            // air has nothing in it that could be lit, but can have the floor of the section below in front of it
            boolean needsResult = !section.blocks.isAllAir()
                    && ((options.smooth() && section.areLevelsDirty) || (options.bounce() && section.isBounceDirty));

            if (!needsSurfaces && !needsResult) {
                continue;
            }

            int distance = Math.max(Math.abs(section.x - centerX), Math.abs(section.z - centerZ))
                    + Math.abs(section.y - centerY)
                    + (section.isWanted ? 0 : 100);

            if (distance < bestDistance && (needsSurfaces || isReady(section))) {
                best = section;
                bestDistance = distance;
            }
        }

        return best;
    }

    /** Whether everything next to it is known, as far as there is anything. */
    private boolean isReady(Section section) {
        for (int y = section.y - 1; y <= section.y + 1; y++) {
            if (y < minSectionY || y > maxSectionY) {
                continue;
            }

            for (int z = section.z - 1; z <= section.z + 1; z++) {
                for (int x = section.x - 1; x <= section.x + 1; x++) {
                    if (!sections.containsKey(SectionPos.asLong(x, y, z))) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    private void load(Section section) {
        if (loaded == section.key) {
            return;
        }

        var blocks = new VoxelSection[27];

        for (int i = 0; i < blocks.length; i++) {
            Section neighbor = neighbor(section, i);
            blocks[i] = neighbor == null ? null : neighbor.blocks;
        }

        grid.load(blocks);
        loaded = section.key;
    }

    /** One of the 27 sections around one, numbered y, z, x. Null if it isn't known. */
    private Section neighbor(Section section, int index) {
        return sections.get(SectionPos.asLong(section.x + index % 3 - 1, section.y + index / 9 - 1, section.z + index / 3 % 3 - 1));
    }

    private byte[] solveLevels(Section section) {
        load(section);
        roundLight.solveBlockLight(blockLevels);
        roundLight.solveSkyLight(skyLevels);
        section.areLevelsDirty = false;

        var tile = new byte[AmbientTile.BYTES];
        int cell = 0;

        for (int y = 0; y < RoundLight.SIZE; y++) {
            for (int z = 0; z < RoundLight.SIZE; z++) {
                for (int x = 0; x < RoundLight.SIZE; x++) {
                    int index = VoxelGrid.index(RoundLight.FIRST + x, RoundLight.FIRST + y, RoundLight.FIRST + z);

                    if (!VoxelGrid.isSolid(grid.closedToLight, index)) {
                        int target = AmbientTile.index(x, y, z);
                        tile[target] = blockLevels[cell];
                        tile[target + 1] = skyLevels[cell];
                        tile[target + 3] = -1;
                    }

                    cell++;
                }
            }
        }

        return tile;
    }

    private void updateDirect(Section section) {
        if ((section.dirtySurfaces & DIRECT) == 0) {
            return;
        }

        section.dirtySurfaces &= ~DIRECT;

        if (section.blocks.isAllAir() && areNeighborsAir(section)) {
            section.surfaces[0] = LitSurfaces.DARK;
            return;
        }

        load(section);

        LitSurfaces direct = bounceLight.light(lampsAround(section), options.sun(), options.glowBrightness(), (x, y, z) -> {
            Section far = sections.get(SectionPos.asLong(section.x + (x >> 4), section.y + (y >> 4), section.z + (z >> 4)));
            return far == null ? 0 : kinds.closedToRays()[far.blocks.kindAt(VoxelSection.index(x & 15, y & 15, z & 15))];
        });

        setSurfaces(section, 0, direct);
    }

    /** Has everything worked out again that depends on these surfaces, if they look different now. */
    private void setSurfaces(Section section, int bounce, LitSurfaces surfaces) {
        LitSurfaces old = section.surfaces[bounce];

        if (old != null && old.isSameAs(surfaces)) {
            return;
        }

        section.surfaces[bounce] = surfaces;

        if (bounce + 1 < options.quality().bounces()) {
            forEachAround(section.key, neighbor -> neighbor.dirtySurfaces |= 1 << bounce + 1);
        } else {
            forEachAround(section.key, neighbor -> neighbor.isBounceDirty = true);
        }
    }

    private ArrayList<PlacedLight> lampsAround(Section section) {
        var lamps = new ArrayList<PlacedLight>();
        float brightness = options.lightBrightness();

        for (int i = 0; i < 27; i++) {
            Section neighbor = neighbor(section, i);

            if (neighbor == null) {
                continue;
            }

            for (int cell : neighbor.lamps) {
                VoxelLight light = kinds.get(neighbor.blocks.kindAt(cell)).light();
                lamps.add(new PlacedLight(
                        new VoxelLight(
                                light.red() * brightness,
                                light.green() * brightness,
                                light.blue() * brightness,
                                light.radius(),
                                light.offsetX(),
                                light.offsetY(),
                                light.offsetZ()
                        ),
                        (neighbor.x - section.x) * 16 + (cell & 15) + light.offsetX(),
                        (neighbor.y - section.y) * 16 + (cell >> 8) + light.offsetY(),
                        (neighbor.z - section.z) * 16 + (cell >> 4 & 15) + light.offsetZ()
                ));
            }
        }

        return lamps;
    }

    /** Brings the surfaces up to date that have the light of others that many times, and all that these need. */
    private void updateSurfaces(Section section, int bounce) {
        if (bounce == 0) {
            updateDirect(section);
            return;
        }

        updateSurfaces(section, bounce - 1);

        if ((section.dirtySurfaces >> bounce & 1) == 0) {
            return;
        }

        LitSurfaces[] around = surfacesAround(section, bounce - 1);
        section.dirtySurfaces &= ~(1 << bounce);
        load(section);
        LitSurfaces own = section.surfaces[0] == null ? LitSurfaces.DARK : section.surfaces[0];
        setSurfaces(section, bounce, bounceLight.bounce(own, around));
    }

    /** The surfaces of the 27 sections around one, brought up to date. Those that aren't known are dark. */
    private LitSurfaces[] surfacesAround(Section section, int bounce) {
        var surfaces = new LitSurfaces[27];

        for (int i = 0; i < surfaces.length; i++) {
            Section neighbor = neighbor(section, i);

            if (neighbor != null) {
                updateSurfaces(neighbor, bounce);
            }

            surfaces[i] = neighbor == null || neighbor.surfaces[bounce] == null ? LitSurfaces.DARK : neighbor.surfaces[bounce];
        }

        return surfaces;
    }

    private boolean areNeighborsAir(Section section) {
        for (int i = 0; i < 27; i++) {
            Section neighbor = neighbor(section, i);

            if (neighbor != null && !neighbor.blocks.isAllAir()) {
                return false;
            }
        }

        return true;
    }

    private byte[] solveBounce(Section section) {
        LitSurfaces[] surfaces = surfacesAround(section, options.quality().bounces() - 1);
        float brightest = options.quality().brightest();
        load(section);
        bounceLight.gather(surfaces, bounce, isLit);
        section.isBounceDirty = false;

        var tile = new byte[AmbientTile.BYTES];
        // the tile has a wider margin than the result
        int offset = (AmbientTile.SIZE - BounceLight.SIZE) / 2;
        int cell = 0;

        for (int y = 0; y < BounceLight.SIZE; y++) {
            for (int z = 0; z < BounceLight.SIZE; z++) {
                for (int x = 0; x < BounceLight.SIZE; x++) {
                    if (isLit[cell]) {
                        int target = AmbientTile.index(x + offset, y + offset, z + offset);
                        AmbientTile.putBounce(tile, target, bounce[cell * 3], bounce[cell * 3 + 1], bounce[cell * 3 + 2], brightest);
                        tile[target + 3] = -1;
                    }

                    cell++;
                }
            }
        }

        return tile;
    }
}
