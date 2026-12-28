package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.LampPatches.Found;
import com.thenathe.vibrancyvulkanized.render.LampPatches.Sharing;
import com.thenathe.vibrancyvulkanized.render.ShadowSpots.Glowing;
import com.thenathe.vibrancyvulkanized.render.ShadowSpots.Spot;
import com.thenathe.vibrancyvulkanized.resources.ShadowCasters.Caster;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LampPatchesTest {
    private static final int REACH = 16;
    // bits of closedSides
    private static final int DOWN = 1 << 2;
    private static final int NORTH = 1 << 4;
    private static final int SOUTH = 1 << 5;

    private final Set<BlockPos> closed = new HashSet<>();
    private final List<Glowing> lamps = new ArrayList<>();

    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void stone(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        BlockPos.betweenClosed(fromX, fromY, fromZ, toX, toY, toZ).forEach(pos -> closed.add(pos.immutable()));
    }

    private void lamps(int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
        BlockPos.betweenClosed(fromX, fromY, fromZ, toX, toY, toZ).forEach(pos -> {
            closed.add(pos.immutable());
            lamps.add(new Glowing(pos.immutable(), Blocks.REDSTONE_LAMP.defaultBlockState(), new Caster(REACH, true)));
        });
    }

    private Found find() {
        return LampPatches.find(lamps, (x, y, z) -> closed.contains(new BlockPos(x, y, z)));
    }

    @Test
    @DisplayName("a ceiling of a hundred lamps has one point for every four by four")
    void ceiling() {
        stone(-3, 0, -3, 12, 1, 12);
        lamps(0, 0, 0, 9, 0, 9);
        Found found = find();
        assertEquals(100, found.lamps().size());
        assertEquals(9, found.spots().size());

        for (Sharing sharing : found.lamps().values()) {
            assertEquals(LampPatches.ALL_SIDES & ~DOWN, sharing.closedSides(), "light only leaves it downwards");
            assertEquals(-1, sharing.axis());
            assertNotNull(sharing.spot());
            assertEquals(-0.45, sharing.spot().y(), 1e-9, "in front of the lamps");
        }
    }

    @Test
    @DisplayName("a point reaches every place that one of its lamps does")
    void reachesAll() {
        stone(-3, 0, -3, 12, 1, 12);
        lamps(0, 0, 0, 9, 0, 9);

        find().lamps().forEach((pos, sharing) -> {
            Spot spot = sharing.spot();
            assertTrue(spot.level() >= REACH + Vec3.atCenterOf(pos).distanceTo(new Vec3(spot.x(), spot.y(), spot.z())) - 1e-3);
        });
    }

    @Test
    @DisplayName("one lamp and two beside each other keep their own shadows")
    void fewLamps() {
        stone(-3, 0, -3, 12, 1, 12);
        lamps(0, 0, 0, 0, 0, 0);
        lamps(8, 0, 0, 9, 0, 0);
        Found found = find();
        assertTrue(found.lamps().isEmpty());
        assertTrue(found.spots().isEmpty());
    }

    @Test
    @DisplayName("in a wall with both sides free light goes by the point on the side it leaves on")
    void thinWall() {
        stone(-3, -3, 0, 7, 7, 0);
        lamps(0, 0, 0, 3, 3, 0);
        Found found = find();
        assertEquals(2, found.spots().size());

        for (Sharing sharing : found.lamps().values()) {
            assertEquals(2, sharing.axis());
            assertEquals(-0.45, sharing.spot().z(), 1e-9);
            assertEquals(1.45, sharing.upwards().z(), 1e-9);
            assertEquals(LampPatches.ALL_SIDES & ~(NORTH | SOUTH), sharing.closedSides());
        }
    }

    @Test
    @DisplayName("a lamp with blocks on all sides needs no ray")
    void enclosed() {
        lamps(0, 0, 0, 2, 2, 2);
        Sharing middle = find().lamps().get(new BlockPos(1, 1, 1));
        assertEquals(LampPatches.ALL_SIDES, middle.closedSides());
        assertNull(middle.spot());
    }

    @Test
    @DisplayName("lamps on a post, which shine all around, have their own")
    void post() {
        lamps(0, 0, 0, 0, 5, 0);
        assertTrue(find().lamps().isEmpty());
    }

    @Test
    @DisplayName("every point is one that a lamp goes by, and none is in a block")
    void noPointForNobody() {
        lamps(0, 0, 0, 5, 4, 0);
        stone(-3, -1, -3, 9, -1, 3);
        Found found = find();
        Set<Spot> used = new HashSet<>();
        found.lamps().values().forEach(sharing -> {
            used.add(sharing.spot());
            used.add(sharing.upwards());
        });
        used.remove(null);
        assertEquals(used, found.spots());
        found.spots().forEach(spot -> assertFalse(closed.contains(BlockPos.containing(spot.x(), spot.y(), spot.z())), spot.toString()));
    }

    @Test
    @DisplayName("redstone lamps and copper bulbs can share, and what light shines through or only reaches a little can't")
    void whichLamps() {
        assertTrue(LampPatches.canShare(Blocks.REDSTONE_LAMP.defaultBlockState(), 0.5, 0.5, 0.5, 16.0F));
        assertTrue(LampPatches.canShare(Blocks.FURNACE.defaultBlockState(), 0.5, 0.5, 0.5, 16.0F));
        assertFalse(LampPatches.canShare(Blocks.BLAST_FURNACE.defaultBlockState(), 0.5, 0.5, 0.5, 4.0F));
        assertFalse(LampPatches.canShare(Blocks.FURNACE.defaultBlockState(), 0.5, 0.25, 0.5, 16.0F));
        assertFalse(LampPatches.canShare(Blocks.BEACON.defaultBlockState(), 0.5, 0.5, 0.5, 16.0F));
        assertFalse(LampPatches.canShare(Blocks.LANTERN.defaultBlockState(), 0.5, 0.5, 0.5, 16.0F));
    }
}
