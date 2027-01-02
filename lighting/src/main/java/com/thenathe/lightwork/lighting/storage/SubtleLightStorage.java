package com.thenathe.lightwork.lighting.storage;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.minecraft.core.SectionPos;
import org.jspecify.annotations.Nullable;

/** All sections that subtle lights shine into: the ones that have any, and the ones next to those. */
public final class SubtleLightStorage {
    /** How many sections {@link #neighbor} counts through. */
    public static final int NEIGHBORS = 27;

    /** The lights of all sections that have any. */
    private static final Long2ObjectOpenHashMap<SubtleLights> emitters = new Long2ObjectOpenHashMap<>();
    public static final Long2ObjectOpenHashMap<SubtleLightSection> sections = new Long2ObjectOpenHashMap<>();
    /** The same by region, so that one lookup is enough for all that Sodium draws of it. */
    private static final Long2ObjectOpenHashMap<SubtleLightRegion> regions = new Long2ObjectOpenHashMap<>();

    private SubtleLightStorage() {
    }

    /** Called for every new mesh, most of which only have other light. */
    public static void setLights(SectionPos pos, SubtleLights lights) {
        SubtleLights before = lights.isEmpty() ? emitters.remove(pos.asLong()) : emitters.put(pos.asLong(), lights);

        if (!lights.equals(before == null ? SubtleLights.NONE : before)) {
            updateAround(pos);
        } else if (!sections.containsKey(pos.asLong()) && hasEmitterAround(pos)) {
            // it was unloaded and came back, while the section with the lights stayed
            add(pos);
        }
    }

    public static void onSectionRemoved(SectionPos pos) {
        if (emitters.remove(pos.asLong()) != null) {
            updateAround(pos);
        }

        remove(pos.asLong());
    }

    public static void onRegionRemoved(RenderRegion region) {
        // sections next to the region can belong to none, so nothing else would remove them
        for (long pos : emitters.keySet().toLongArray()) {
            if (isInRegion(pos, region)) {
                onSectionRemoved(SectionPos.of(pos));
            }
        }

        SubtleLightRegion lights = getRegion(region);

        for (int i = 0; lights != null && i < RenderRegion.REGION_SIZE; i++) {
            SubtleLightSection section = lights.get(i);

            if (section != null) {
                remove(section.pos.asLong());
            }
        }
    }

    private static boolean isInRegion(long pos, RenderRegion region) {
        int x = SectionPos.x(pos) - region.getChunkX();
        int y = SectionPos.y(pos) - region.getChunkY();
        int z = SectionPos.z(pos) - region.getChunkZ();

        return x >= 0 && x < RenderRegion.REGION_WIDTH && y >= 0 && y < RenderRegion.REGION_HEIGHT && z >= 0 && z < RenderRegion.REGION_LENGTH;
    }

    private static void updateAround(SectionPos pos) {
        for (int i = 0; i < NEIGHBORS; i++) {
            SectionPos neighbor = neighbor(pos, i);

            if (hasEmitterAround(neighbor)) {
                add(neighbor).updateDirty = true;
            } else {
                remove(neighbor.asLong());
            }
        }
    }

    /** Null if no subtle light shines into any of its sections. */
    public static @Nullable SubtleLightRegion getRegion(RenderRegion region) {
        return regions.get(RenderRegion.key(region.getX(), region.getY(), region.getZ()));
    }

    private static long regionKey(int x, int y, int z) {
        return RenderRegion.key(x >> RenderRegion.REGION_WIDTH_SH, y >> RenderRegion.REGION_HEIGHT_SH, z >> RenderRegion.REGION_LENGTH_SH);
    }

    /** The one that is there already, if there is one. */
    private static SubtleLightSection add(SectionPos pos) {
        return sections.computeIfAbsent(pos.asLong(), key -> {
            SubtleLightRegion region = regions.computeIfAbsent(regionKey(pos.x(), pos.y(), pos.z()), regionKey -> new SubtleLightRegion());
            SubtleLightSection section = new SubtleLightSection(pos, region);
            region.add(section);
            return section;
        });
    }

    private static void remove(long pos) {
        SubtleLightSection section = sections.remove(pos);

        if (section == null) {
            return;
        }

        section.close();
        long key = regionKey(SectionPos.x(pos), SectionPos.y(pos), SectionPos.z(pos));
        SubtleLightRegion region = regions.get(key);
        region.remove(section);

        if (region.isEmpty()) {
            regions.remove(key);
        }
    }

    private static boolean hasEmitterAround(SectionPos pos) {
        for (int i = 0; i < NEIGHBORS; i++) {
            if (isEmitter(neighbor(pos, i))) {
                return true;
            }
        }

        return false;
    }

    static SubtleLights getLights(SectionPos pos) {
        SubtleLights lights = emitters.get(pos.asLong());
        return lights == null ? SubtleLights.NONE : lights;
    }

    private static boolean isEmitter(SectionPos pos) {
        return emitters.containsKey(pos.asLong());
    }

    /** One of the {@link #NEIGHBORS} sections around {@code pos}, which include {@code pos} itself. */
    public static SectionPos neighbor(SectionPos pos, int index) {
        return pos.offset(index / 9 - 1, index / 3 % 3 - 1, index % 3 - 1);
    }
}
