package com.thenathe.lightwork.lighting.air;

import com.thenathe.lightwork.api.ArrivalBudget;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.ext.RenderRegionExt;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4fc;

/**
 * Light that would be drawn for nothing: that of lamps in caves and rooms with no way to the camera, and that of the sun
 * where the sky can't be seen. The picture is the same without. What is known about the sections is kept up to date whether
 * or not anybody asks, so it can be switched on at any time. All of it is on the render thread.
 */
public final class HiddenLight {
    /** What finding out which air connects may take of a frame, by how much of the {@link ArrivalBudget} there is. */
    private static final long LEAST_NANOS = 100_000L;
    private static final long MOST_NANOS = 300_000L;

    private static final AirMap air = new AirMap();
    private static final UnbuiltAir unbuilt = new UnbuiltAir(air);
    private static final int MOST_ADDED = 4096;
    /** New sections that the map isn't told about yet, by the frame they came in. They count as open until then, so no lamp is missing. */
    private static final Long2IntLinkedOpenHashMap added = new Long2IntLinkedOpenHashMap();

    private HiddenLight() {
    }

    public static boolean isLeftOut() {
        return LightingSettings.skipHiddenLight;
    }

    public static AirMap air() {
        return air;
    }

    public static void onSectionAdded(RenderSection section) {
        long pos = SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ());
        // what was known there is from before
        air.remove(section.getChunkX(), section.getChunkY(), section.getChunkZ());
        added.putAndMoveToLast(pos, ArrivalBudget.shared().frame());

        // a whole world that comes in, or one without any lamp to ask for it
        if (added.size() > MOST_ADDED) {
            tellOf(takeAdded());
        }
    }

    private static long takeAdded() {
        long pos = added.firstLongKey();
        added.removeFirstInt();
        return pos;
    }

    private static void tellOf(long pos) {
        air.add(SectionPos.x(pos), SectionPos.y(pos), SectionPos.z(pos));
        unbuilt.ask(SectionPos.x(pos), SectionPos.y(pos), SectionPos.z(pos));
    }

    /** Tells the map of as many new sections as there is time for. Every frame, with lamps or without, or they would pile up. */
    public static void tellOfAdded() {
        if (added.isEmpty()) {
            return;
        }

        try (ArrivalBudget.Part part = ArrivalBudget.shared().begin(added.size(), added.get(added.firstLongKey()))) {
            while (!added.isEmpty() && part.hasRoom()) {
                tellOf(takeAdded());
            }
        }
    }

    /** When a block in it changed, or beside it. */
    public static void onBlocksChanged(int sectionX, int sectionY, int sectionZ) {
        unbuilt.ask(sectionX, sectionY, sectionZ);
    }

    public static void onSectionBuilt(RenderSection section, SectionContents contents) {
        if (section.getRegion() == null) {
            return;
        }

        long pos = SectionPos.asLong(section.getChunkX(), section.getChunkY(), section.getChunkZ());

        if (added.containsKey(pos)) {
            added.remove(pos);
            tellOf(pos);
        }

        air.set(section.getChunkX(), section.getChunkY(), section.getChunkZ(), contents.air(), contents.tinted());
        ((RenderRegionExt) section.getRegion()).lightwork$getContents().put(section.getSectionIndex(), contents);
    }

    public static void onSectionRemoved(SectionPos pos) {
        added.remove(pos.asLong());
        air.remove(pos.x(), pos.y(), pos.z());
    }

    public static void onRegionRemoved(RenderRegion region) {
        for (int x = 0; x < RenderRegion.REGION_WIDTH; x++) {
            for (int y = 0; y < RenderRegion.REGION_HEIGHT; y++) {
                for (int z = 0; z < RenderRegion.REGION_LENGTH; z++) {
                    onSectionRemoved(SectionPos.of(region.getChunkX() + x, region.getChunkY() + y, region.getChunkZ() + z));
                }
            }
        }
    }

    /** Once a frame, before anything asks about lamps. */
    public static void update(CameraTransform camera, Matrix4fc viewProjection) {
        ClientLevel level = Minecraft.getInstance().level;

        if (level != null) {
            unbuilt.update(level);
        }

        EyeBox eye = EyeBox.of(viewProjection);
        long started = System.nanoTime();
        air.update(
                camera.x + eye.minX(), camera.y + eye.minY(), camera.z + eye.minZ(),
                camera.x + eye.maxX(), camera.y + eye.maxY(), camera.z + eye.maxZ(),
                Math.clamp(ArrivalBudget.shared().left(), LEAST_NANOS, MOST_NANOS));
        ArrivalBudget.shared().spend(System.nanoTime() - started);
    }

    /** Whether the sun can light any of the sections of a region that are drawn in this frame. */
    public static boolean isAnySkylit(ChunkRenderList list) {
        if (!isLeftOut()) {
            return true;
        }

        RegionContents region = ((RenderRegionExt) list.getRegion()).lightwork$getContents();
        ByteIterator sections = list.sectionsWithGeometryIterator(false);

        while (sections != null && sections.hasNext()) {
            if (region.isSkylit(sections.nextByteAsInt())) {
                return true;
            }
        }

        return false;
    }
}
