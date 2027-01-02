package com.thenathe.lightwork.engine.server.items;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TouchyBlocksTest {
    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @DisplayName("an item doesn't rest on or in what reacts to it")
    void reacts() {
        for (Block block : List.of(Blocks.OAK_PRESSURE_PLATE, Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE, Blocks.HOPPER, Blocks.WATER, Blocks.LAVA, Blocks.TRIPWIRE,
                Blocks.NETHER_PORTAL, Blocks.END_PORTAL, Blocks.COBWEB, Blocks.FIRE, Blocks.CACTUS, Blocks.BUBBLE_COLUMN, Blocks.POWDER_SNOW, Blocks.SCULK_SENSOR,
                Blocks.MOVING_PISTON, Blocks.SHULKER_BOX, Blocks.CHEST, Blocks.DETECTOR_RAIL, Blocks.SEAGRASS, Blocks.LAVA_CAULDRON)) {
            assertTrue(TouchyBlocks.reacts(block.defaultBlockState()), block.toString());
        }
    }

    @Test
    @DisplayName("but on ordinary ground it does")
    void ordinary() {
        for (Block block : List.of(Blocks.AIR, Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.OAK_PLANKS, Blocks.STONE_SLAB, Blocks.OAK_FENCE, Blocks.SHORT_GRASS)) {
            assertFalse(TouchyBlocks.reacts(block.defaultBlockState()), block.toString());
        }
    }

    @Test
    @DisplayName("solid entities are told by their class")
    void solidEntities() {
        assertTrue(TouchyBlocks.overrides(Boat.class, "canBeCollidedWith", Entity.class));
        assertFalse(TouchyBlocks.overrides(ItemEntity.class, "canBeCollidedWith", Entity.class));
        assertFalse(TouchyBlocks.overrides(Entity.class, "canBeCollidedWith", Entity.class));
    }

    @Test
    @DisplayName("the tiny movement of a lying item goes on as in the game")
    void movement() {
        assertEquals(new Vec3(0.0001 * 0.4F, 0, -0.0002 * 0.4F), ItemRest.movementAfterFalling(new Vec3(0.0001, -0.16, -0.0002), 0.4F));
    }
}
