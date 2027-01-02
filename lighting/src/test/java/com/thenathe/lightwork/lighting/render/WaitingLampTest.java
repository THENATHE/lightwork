package com.thenathe.lightwork.lighting.render;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.air.SectionChange;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WaitingLampTest {
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RaytracedLight torch() {
        var info = new BlockLightType.Raytraced.Info(new Vector3f(0.5F), 16.0F, new Vector3f(1.0F), 0.0F);
        return new RaytracedLight(BlockPos.ZERO, Blocks.TORCH.defaultBlockState(), info);
    }

    @Test
    @DisplayName("a new lamp isn't drawn before it is known where its light gets to")
    void newLamp() {
        RaytracedLight torch = torch();
        assertTrue(torch.collectDirty);
        assertFalse(torch.isCollected());
    }

    @Test
    @DisplayName("a lamp stays lit while it waits for its turn after a block near it changed")
    void changedNearby() {
        RaytracedLight torch = torch();
        // what collect() leaves behind, which itself needs a world
        torch.collectDirty = false;
        torch.numCollects++;

        torch.onSectionChanged(null, SectionChange.NONE);
        assertTrue(torch.collectDirty, "it is looked up again");
        assertTrue(torch.isCollected(), "and drawn until then");
    }
}
