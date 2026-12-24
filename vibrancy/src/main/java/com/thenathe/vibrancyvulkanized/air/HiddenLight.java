package com.thenathe.vibrancyvulkanized.air;

import com.thenathe.vibrancyvulkanized.VibrancySettings;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.typho.vibrancy.ext.RenderRegionExt;
import org.joml.Matrix4fc;

/**
 * Light that would be drawn for nothing: that of lamps in caves and rooms with no way to the camera, and that of the sun
 * where the sky can't be seen. The picture is the same without. What is known about the sections is kept up to date whether
 * or not anybody asks, so it can be switched on at any time. All of it is on the render thread.
 */
public final class HiddenLight {
    private static final long BUDGET_NANOS = 300_000L;

    private static final AirMap air = new AirMap();
    private static final UnbuiltAir unbuilt = new UnbuiltAir(air);

    private HiddenLight() {
    }

    public static boolean isLeftOut() {
        return VibrancySettings.skipHiddenLight;
    }

    public static AirMap air() {
        return air;
    }

    public static void onSectionAdded(RenderSection section) {
        air.add(section.getChunkX(), section.getChunkY(), section.getChunkZ());
        unbuilt.ask(section.getChunkX(), section.getChunkY(), section.getChunkZ());
    }

    /** When a block in it changed, or beside it. */
    public static void onBlocksChanged(int sectionX, int sectionY, int sectionZ) {
        unbuilt.ask(sectionX, sectionY, sectionZ);
    }

    public static void onSectionBuilt(RenderSection section, SectionContents contents) {
        if (section.getRegion() == null) {
            return;
        }

        air.set(section.getChunkX(), section.getChunkY(), section.getChunkZ(), contents.air(), contents.tinted());
        ((RenderRegionExt) section.getRegion()).vibrancy$getContents().put(section.getSectionIndex(), contents);
    }

    public static void onSectionRemoved(SectionPos pos) {
        air.remove(pos.x(), pos.y(), pos.z());
    }

    public static void onRegionRemoved(RenderRegion region) {
        for (int x = 0; x < RenderRegion.REGION_WIDTH; x++) {
            for (int y = 0; y < RenderRegion.REGION_HEIGHT; y++) {
                for (int z = 0; z < RenderRegion.REGION_LENGTH; z++) {
                    air.remove(region.getChunkX() + x, region.getChunkY() + y, region.getChunkZ() + z);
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
        air.update(
                camera.x + eye.minX(), camera.y + eye.minY(), camera.z + eye.minZ(),
                camera.x + eye.maxX(), camera.y + eye.maxY(), camera.z + eye.maxZ(),
                BUDGET_NANOS);
    }

    /** Whether the sun can light any of the sections of a region that are drawn in this frame. */
    public static boolean isAnySkylit(ChunkRenderList list) {
        if (!isLeftOut()) {
            return true;
        }

        RegionContents region = ((RenderRegionExt) list.getRegion()).vibrancy$getContents();
        ByteIterator sections = list.sectionsWithGeometryIterator(false);

        while (sections != null && sections.hasNext()) {
            if (region.isSkylit(sections.nextByteAsInt())) {
                return true;
            }
        }

        return false;
    }
}
