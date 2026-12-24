package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.impl.CompactChunkVertex;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MeshPrintTest {
    private static final int GREY = 0xFF808080;
    private static final int STONE = 7;

    /** The top of a block, {@code firstCorner} being the one that comes first. */
    private static ByteBuffer top(int x, int y, int z, int color, int texture, int light, int firstCorner) {
        ByteBuffer quad = ByteBuffer.allocate(4 * CompactChunkVertex.STRIDE).order(ByteOrder.nativeOrder());

        for (int index = 0; index < 4; index++) {
            int corner = index + firstCorner & 3;
            int cornerX = x + (corner == 1 || corner == 2 ? 1 : 0);
            int cornerZ = z + (corner >= 2 ? 1 : 0);
            quad.putInt(high(cornerX) | high(y + 1) << 10 | high(cornerZ) << 20).putInt(0);
            quad.putInt(color).putInt(texture + corner);
            quad.put((byte) light).put((byte) light).putShort((short) 1);
        }

        return quad.flip();
    }

    /** The upper bits of a position, which start 8 blocks before the section and count in 32nds. */
    private static int high(int position) {
        return (position + 8) * 32;
    }

    private static MeshPrint solid(ByteBuffer... meshes) {
        return MeshPrint.of(List.of(meshes), false);
    }

    @Test
    @DisplayName("light, shading and the order of corners make no difference")
    void lightMakesNoDifference() {
        MeshPrint print = solid(top(3, 3, 3, GREY, STONE, 0, 0));
        assertEquals(0, print.differencesTo(solid(top(3, 3, 3, GREY, STONE, 200, 0))));
        assertEquals(0, print.differencesTo(solid(top(3, 3, 3, GREY, STONE, 200, 1))));
        assertEquals(0, print.differencesTo(solid(top(3, 3, 3, 0xFF404040, STONE, 0, 0))));
    }

    @Test
    @DisplayName("the order of faces and buffers makes no difference")
    void orderMakesNoDifference() {
        ByteBuffer first = top(3, 3, 3, GREY, STONE, 0, 0);
        ByteBuffer second = top(12, 3, 3, GREY, STONE, 0, 0);
        assertEquals(0, solid(first, second).differencesTo(solid(second, first)));
    }

    @Test
    @DisplayName("another place or texture is another shadow, in the eighth it is in")
    void shapesMakeADifference() {
        MeshPrint print = solid(top(3, 3, 3, GREY, STONE, 0, 0), top(12, 3, 3, GREY, STONE, 0, 0));
        assertEquals(0b10, print.differencesTo(solid(top(3, 3, 3, GREY, STONE, 0, 0), top(12, 4, 3, GREY, STONE, 0, 0))));
        assertEquals(0b01, print.differencesTo(solid(top(3, 3, 3, GREY, STONE + 9, 0, 0), top(12, 3, 3, GREY, STONE, 0, 0))));
        assertEquals(0b01, print.differencesTo(solid(top(12, 3, 3, GREY, STONE, 0, 0))));
    }

    @Test
    @DisplayName("a face on the border counts for both sides of it")
    void facesOnTheBorderCountForBoth() {
        assertEquals(0b10000, solid(top(3, 3, 12, GREY, STONE, 0, 0)).differencesTo(MeshPrint.EMPTY));
        assertEquals(0b011, solid(top(7, 3, 3, GREY, STONE, 0, 0)).differencesTo(MeshPrint.EMPTY));
    }

    @Test
    @DisplayName("colour only matters for what colours light")
    void colorMattersForTranslucent() {
        MeshPrint red = MeshPrint.of(List.of(top(3, 3, 3, 0xFF0000FF, STONE, 0, 0)), true);
        MeshPrint blue = MeshPrint.of(List.of(top(3, 3, 3, 0xFFFF0000, STONE, 0, 0)), true);
        assertEquals(1, red.differencesTo(blue));
    }

    @Test
    @DisplayName("a mesh without faces is empty")
    void emptyMeshes() {
        assertTrue(solid().isEmpty());
        assertTrue(solid(ByteBuffer.allocate(0)).isEmpty());
        assertFalse(solid(top(0, 0, 0, GREY, STONE, 0, 0)).isEmpty());
    }
}
