package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RegionContentsTest {
    private final RegionContents region = new RegionContents(4);

    /** A section with a face whose shadow goes by {@code shape}. */
    private static SectionContents section(int shape, boolean isSkylit) {
        ByteBuffer quad = ByteBuffer.allocate(4 * CompactChunkVertex.STRIDE);
        quad.putInt(CompactChunkVertex.STRIDE + 12, shape);
        return new SectionContents(SectionAir.OPEN, null, isSkylit, MeshPrint.of(List.of(quad), false), MeshPrint.EMPTY, null);
    }

    @Test
    @DisplayName("a mesh with only other light changes no shadows")
    void onlyOtherLight() {
        region.put(0, section(1, false));
        region.takeChange(0);
        int version = region.getCasterVersion();

        region.put(0, section(1, true));
        assertEquals(version, region.getCasterVersion());
        assertTrue(region.takeChange(0).isNone());
        assertTrue(region.isSkylit(0));
    }

    @Test
    @DisplayName("another shape does, and changes add up until somebody asks")
    void anotherShape() {
        region.put(0, section(1, false));
        assertEquals(SectionChange.EVERYTHING, region.takeChange(0));
        int version = region.getCasterVersion();

        region.put(0, section(2, false));
        region.put(0, section(2, false));
        assertNotEquals(version, region.getCasterVersion());
        assertFalse(region.takeChange(0).isNone());
        assertTrue(region.takeChange(0).isNone());
    }

    @Test
    @DisplayName("sections without faces come and go unnoticed")
    void emptySections() {
        int version = region.getCasterVersion();
        region.put(1, SectionContents.EMPTY);
        region.remove(1);
        assertEquals(version, region.getCasterVersion());
    }

    @Test
    @DisplayName("a section that is removed and comes back is new")
    void removedSectionsAreForgotten() {
        region.put(0, section(1, false));
        region.takeChange(0);
        int version = region.getCasterVersion();

        region.remove(0);
        assertNotEquals(version, region.getCasterVersion());
        region.put(0, section(1, false));
        assertEquals(SectionChange.EVERYTHING, region.takeChange(0));
    }

    @Test
    @DisplayName("a mesh that nothing is known of may have changed everywhere")
    void unknownMeshes() {
        region.put(0, section(1, false));
        region.takeChange(0);
        region.put(0, SectionContents.UNKNOWN);
        assertEquals(SectionChange.EVERYTHING, region.takeChange(0));
    }
}
