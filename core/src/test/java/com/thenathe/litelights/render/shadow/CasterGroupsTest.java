package com.thenathe.litelights.render.shadow;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.thenathe.litelights.render.shadow.ShadowCasterStore.SectionCasters;
import java.util.List;
import java.util.Random;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CasterGroupsTest {
    /** Buffers on the graphics card are only asked for their size here. */
    private final CasterBufferPool pool = new CasterBufferPool(new CasterBufferPool.Device() {
        @Override
        public GpuBuffer createPage(long bytes) {
            return new CasterBufferPoolTest.FakeBuffer(bytes);
        }

        @Override
        public void write(GpuBuffer page, long offset, byte[] data, int length) {
        }
    });

    private SectionCasters casters(int x, int y, int z) {
        int quads = 10;
        int bytes = quads * CasterMesh.QUAD_SIZE;
        return new SectionCasters(SectionPos.asLong(x, y, z), pool.store(new byte[bytes], bytes), quads, 1L);
    }

    @Test
    void aSectionIsWhereItsTileAndItsVerticesSay() {
        Random random = new Random(3);
        for (int i = 0; i < 2_000; i++) {
            int x = random.nextInt(4_000) - 2_000;
            int y = random.nextInt(200) - 100;
            int z = random.nextInt(4_000) - 2_000;
            CasterGroups groups = new CasterGroups();
            groups.add(casters(x, y, z));
            CasterGroups.Group group = groups.all().getFirst();
            int place = CasterGroups.placeInTile(SectionPos.asLong(x, y, z));
            assertTrue(place >= 0 && place < 1 << 15, "fifteen bits");
            assertEquals(x * 16.0, group.originX() + (place & 31) * 16);
            assertEquals(y * 16.0, group.originY() + (place >> 5 & 31) * 16);
            assertEquals(z * 16.0, group.originZ() + (place >> 10 & 31) * 16);
        }
    }

    @Test
    void aSectionsTileIsTheOneOfItsGroup() {
        Random random = new Random(5);
        for (int i = 0; i < 2_000; i++) {
            long key = SectionPos.asLong(random.nextInt(4_000) - 2_000, random.nextInt(200) - 100, random.nextInt(4_000) - 2_000);
            long near = SectionPos.asLong(SectionPos.x(key) + random.nextInt(5) - 2, SectionPos.y(key) + random.nextInt(5) - 2,
                SectionPos.z(key) + random.nextInt(5) - 2);
            CasterGroups groups = new CasterGroups();
            groups.add(casters(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key)));
            CasterGroups.Group group = groups.all().getFirst();
            assertEquals(group.originX(), CasterGroups.tileOriginX(key));
            assertEquals(group.originY(), CasterGroups.tileOriginY(key));
            assertEquals(group.originZ(), CasterGroups.tileOriginZ(key));
            // sections are in one group when they are in one tile, as they all are in the same buffer here
            groups.add(casters(SectionPos.x(near), SectionPos.y(near), SectionPos.z(near)));
            assertEquals(groups.all().size() == 1, CasterGroups.inSameTile(key, near));
        }
    }

    @Test
    void theOverworldIsOneTileHigh() {
        CasterGroups groups = new CasterGroups();
        for (int y = -4; y < 20; y++) {
            groups.add(casters(3, y, 3));
        }
        assertEquals(1, groups.all().size());
        assertEquals(24, groups.all().getFirst().sections.size());
    }

    @Test
    void whatIsRemovedIsGoneAndTheRestStays() {
        CasterGroups groups = new CasterGroups();
        SectionCasters first = casters(0, 0, 0);
        SectionCasters second = casters(1, 0, 0);
        SectionCasters third = casters(2, 0, 0);
        SectionCasters elsewhere = casters(40, 0, 0);
        groups.add(first);
        groups.add(second);
        groups.add(third);
        groups.add(elsewhere);
        assertEquals(2, groups.all().size());
        groups.remove(first);
        assertEquals(List.of(third, second), groups.all().getFirst().sections);
        groups.remove(third);
        groups.remove(second);
        assertEquals(1, groups.all().size(), "an empty group goes with its last section");
        assertEquals(List.of(elsewhere), groups.all().getFirst().sections);
    }
}
