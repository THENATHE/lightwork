package com.thenathe.vibrancyvulkanized.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

class MobPoseTest {
    private static final float[] UVS = {0, 0, 0.5F, 0, 0.5F, 1, 0, 1};

    private static float[] corners(float x) {
        return new float[] {x, 0, 0, x + 1, 0, 0, x + 1, 0, 1, x, 0, 1};
    }

    @Test
    @DisplayName("quads that stop all light come first")
    void quadsThatStopAllLightComeFirst() {
        MobPose pose = new MobPose();
        pose.addOther(corners(2), UVS, 0x80112233, 0x0000000100000002L, 64, 32, MobPose.KIND_TINT);
        pose.addSolid(corners(-1));

        try (MemoryStack stack = MemoryStack.stackPush()) {
            long positions = MemoryUtil.memAddress(stack.malloc(2 * SectionMesh.POSITION_BYTES_PER_QUAD));
            pose.writePositions(positions);
            assertEquals(-1024, MemoryUtil.memGetShort(positions));
            assertEquals(2048, MemoryUtil.memGetShort(positions + SectionMesh.POSITION_BYTES_PER_QUAD));

            long shading = MemoryUtil.memAddress(stack.malloc(MobPose.SHADING_BYTES_PER_QUAD));
            pose.writeShading(shading);
            assertEquals(32768, MemoryUtil.memGetInt(shading + 4));
            assertEquals(2, MemoryUtil.memGetInt(shading + 16)); // low half first, like a uvec2
            assertEquals(1, MemoryUtil.memGetInt(shading + 20));
            assertEquals(0x80112233, MemoryUtil.memGetInt(shading + 24));
            assertEquals(64 | 32 << 12 | MobPose.KIND_TINT << 24, MemoryUtil.memGetInt(shading + 28));
        }
    }

    @Test
    @DisplayName("breathing barely moves a mob, a step does")
    void breathingBarelyMovesAMobAStepDoes() {
        MobPose built = new MobPose();
        built.addSolid(corners(0));
        MobPose pose = new MobPose();
        pose.addSolid(corners(0.003F));
        assertTrue(pose.isSameAs(built));

        pose.clear();
        pose.addSolid(corners(0.01F));
        assertFalse(pose.isSameAs(built));
    }

    @Test
    @DisplayName("another texture or colour is another pose")
    void anotherTextureIsAnotherPose() {
        MobPose built = new MobPose();
        built.addOther(corners(0), UVS, -1, 100, 64, 64, MobPose.KIND_CUTOUT);
        MobPose pose = new MobPose();
        pose.addOther(corners(0), UVS, -1, 200, 64, 64, MobPose.KIND_CUTOUT);
        assertFalse(pose.isSameAs(built));

        pose.clear();
        pose.addOther(corners(0), UVS, -1, 100, 64, 64, MobPose.KIND_CUTOUT);
        assertTrue(pose.isSameAs(built));
        pose.addSolid(corners(0));
        assertFalse(pose.isSameAs(built));
    }

    @Test
    @DisplayName("the alpha of a quad is that of its part of the texture")
    void theAlphaOfAQuadIsThatOfItsPartOfTheTexture() {
        // left half solid, right half clear but for one texel
        MobTexels texels = new MobTexels(4, 2, new int[] {-1, -1, 0, 0, -1, -1, 0, 0x80FFFFFF});
        assertEquals(1.0F, texels.leastAlpha(UVS));
        float[] right = {0.5F, 0, 1, 0, 1, 1, 0.5F, 1};
        assertEquals(0.0F, texels.leastAlpha(right));
        assertEquals(128 / 255.0F, texels.greatestAlpha(right));
        assertEquals(0.0F, texels.greatestAlpha(new float[] {0.75F, 0.5F, 0.5F, 0.5F, 0.5F, 0, 0.75F, 0}));
    }
}
