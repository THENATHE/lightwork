package com.thenathe.vibrancyvulkanized.surface;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.SurfaceKind;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SurfaceTexelsTest {
    private final SurfaceMaterial material = new SurfaceMaterial(0.5F, 1.0F, SurfaceKind.GIVEN);
    /** A dark column on a bright block. */
    private final float[] groove = texture((x, y) -> x == 8 ? 0.3F : 0.6F);

    private interface Brightness {
        float at(int x, int y);
    }

    /** A sprite of 16 by 16 texels. */
    private static float[] texture(Brightness brightness) {
        var texture = new float[256];

        for (int i = 0; i < texture.length; i++) {
            texture[i] = brightness.at(i % 16, i / 16);
        }

        return texture;
    }

    private byte[] create(float[] brightness) {
        return create(brightness, material);
    }

    private static byte[] create(float[] brightness, SurfaceMaterial material) {
        return SurfaceTexels.create(16, 16, brightness, null, material);
    }

    private static int at(byte[] texels, int x, int y, int channel) {
        return at(texels, x, y, channel, 16);
    }

    private static int at(byte[] texels, int x, int y, int channel, int width) {
        return texels[(y * width + x) * 4 + channel] & 0xFF;
    }

    @Test
    @DisplayName("an even texture is flat")
    void evenTextureIsFlat() {
        var flat = new byte[1024];
        Arrays.fill(flat, (byte) 128);
        assertArrayEquals(flat, create(texture((x, y) -> 0.7F)));
    }

    @Test
    @DisplayName("dark parts are hollows with slopes on both sides")
    void darkPartsAreHollows() {
        byte[] texels = create(groove);
        assertTrue(at(texels, 8, 5, 3) < 128);
        assertTrue(at(texels, 7, 5, 0) < 128, "falls towards the groove");
        assertTrue(at(texels, 9, 5, 0) > 128, "rises behind it");
        assertEquals(128, at(texels, 8, 5, 1), "nothing changes along it");
    }

    @Test
    @DisplayName("relief can be turned around or off")
    void reliefCanBeTurnedAroundOrOff() {
        byte[] inverted = create(groove, new SurfaceMaterial(0.5F, -1.0F, SurfaceKind.GIVEN));
        assertTrue(at(inverted, 8, 5, 3) > 128);
        assertTrue(at(inverted, 7, 5, 0) > 128);
        byte[] flat = create(groove, new SurfaceMaterial(0.5F, 0.0F, SurfaceKind.GIVEN));
        assertEquals(128, at(flat, 7, 5, 0));
        assertEquals(128, at(flat, 8, 5, 3));
    }

    @Test
    @DisplayName("slopes at the edge look at the other side of the sprite")
    void slopesAtTheEdgeLookAtTheOtherSide() {
        byte[] texels = create(texture((x, y) -> x == 0 ? 0.3F : 0.6F));
        assertTrue(at(texels, 15, 5, 0) < 128);
        assertTrue(at(texels, 1, 5, 0) > 128);
    }

    @Test
    @DisplayName("holes have no edge")
    void holesHaveNoEdge() {
        byte[] texels = create(texture((x, y) -> x < 8 ? Float.NaN : 0.6F));
        assertEquals(128, at(texels, 8, 5, 0));
        assertEquals(128, at(texels, 3, 5, 0));
        create(texture((x, y) -> Float.NaN));
    }

    @Test
    @DisplayName("a material texture makes its bright parts smoother")
    void materialTextureMakesBrightPartsSmoother() {
        float[] shine = texture((x, y) -> y < 8 ? 1.0F : 0.0F);
        byte[] texels = SurfaceTexels.create(16, 16, texture((x, y) -> 0.5F), shine, material);
        assertTrue(at(texels, 3, 2, 2) < at(texels, 3, 12, 2));
        assertEquals(128, at(texels, 3, 12, 2));
    }

    @Test
    @DisplayName("bumps are as steep in a finer texture")
    void bumpsAreAsSteepInFinerTexture() {
        var brightness = new float[64 * 64];

        for (int i = 0; i < brightness.length; i++) {
            brightness[i] = groove[i / 64 / 4 * 16 + i % 64 / 4];
        }

        byte[] fine = SurfaceTexels.create(64, 64, brightness, null, material);
        assertEquals(at(create(groove), 7, 5, 0), at(fine, 30, 20, 0, 64));
    }

    @Test
    @DisplayName("relief is gone in small mip levels")
    void reliefIsGoneInSmallMipLevels() {
        byte[] texels = create(groove);

        for (int size = 16; size > 1; size /= 2) {
            texels = SurfaceTexels.halve(size, size, texels);
        }

        assertEquals(4, texels.length);
        assertEquals(128.0F, at(texels, 0, 0, 0, 1), 2.0F);
        assertEquals(128.0F, at(texels, 0, 0, 3, 1), 2.0F);
    }

    @Test
    @DisplayName("at a softness of 0 the shapes change nothing")
    void softnessOfZeroChangesNothing() {
        float[] heights = texture((x, y) -> y == 4 ? 0.0F : 1.0F);
        assertArrayEquals(create(groove), SurfaceTexels.create(16, 16, groove, null, material, new SurfaceTexels.Model(heights, null, null, 0.0F)));
    }

    @Test
    @DisplayName("soft slopes keep joints and calm single texels")
    void softSlopesFollowShapes() {
        float[] brightness = texture((x, y) -> y == 4 ? 0.3F : (x * 7 + y * 5) % 11 == 0 ? 0.4F : 0.6F);
        float[] heights = texture((x, y) -> y == 4 ? 0.0F : 1.0F);
        byte[] hard = create(brightness);
        byte[] soft = SurfaceTexels.create(16, 16, brightness, null, material, new SurfaceTexels.Model(heights, null, null, 1.0F));
        assertTrue(at(soft, 8, 5, 1) > 145, "rises out of the joint");
        assertTrue(at(soft, 8, 4, 3) < 100, "is deep");
        int hardest = 0;
        int softest = 0;

        for (int x = 0; x < 16; x++) {
            hardest = Math.max(hardest, Math.abs(at(hard, x, 10, 0) - 128));
            softest = Math.max(softest, Math.abs(at(soft, x, 10, 0) - 128));
        }

        assertTrue(softest * 3 < hardest, softest + " and " + hardest);
    }

    @Test
    @DisplayName("depth has each texel's place in the sprite, and is left out if there is nothing to see of it")
    void depthHasPlaces() {
        float[] plain = texture((x, y) -> 0.5F);
        float[] heights = texture((x, y) -> y == 4 ? 0.0F : 1.0F);
        byte[] depth = SurfaceTexels.createDepth(16, 16, heights, plain, material);
        assertEquals(0, depthAt(depth, 9, 4, 0));
        assertEquals(255, depthAt(depth, 9, 5, 0));
        assertEquals(9, depthAt(depth, 9, 5, 2));
        assertEquals(5, depthAt(depth, 9, 5, 4));
        assertEquals(0x44, depthAt(depth, 9, 5, 6));
        assertNull(SurfaceTexels.createDepth(16, 16, texture((x, y) -> 1.0F), plain, material));
        assertNull(SurfaceTexels.createDepth(16, 16, heights, plain, new SurfaceMaterial(0.5F, 0.0F, SurfaceKind.GIVEN)));
        assertEquals(0, depthAt(SurfaceTexels.createDepth(12, 12, heights, plain, material), 9, 5, 6), "not a power of two, so it only has a form");
    }

    @Test
    @DisplayName("joints are darker than edges, and their sides lean to them")
    void formOfJoints() {
        SurfaceForm form = SurfaceForm.of(16, 16, texture((x, y) -> y == 4 ? 0.0F : 1.0F), texture((x, y) -> 0.5F), material);
        assertTrue(form.light()[4 * 16] < -0.1F, "the joint");
        assertTrue(form.light()[5 * 16] > 0.02F, "the edge beside it");
        assertEquals(0.0F, form.light()[9 * 16], 0.001F);
        assertTrue(form.alongV()[5 * 16] > 0.5F, "rises away from the joint");
        assertTrue(form.alongV()[3 * 16] < -0.5F, "rises away from the joint");
    }

    @Test
    @DisplayName("what is drawn with little contrast has a faint form, and one colour and grain have none")
    void formOfDrawnTextures() {
        float[] flat = texture((x, y) -> 1.0F);
        SurfaceForm bars = SurfaceForm.of(16, 16, flat, texture((x, y) -> y / 3 % 2 == 0 ? 0.70F : 0.75F), material);
        assertTrue(largest(bars.alongV()) > 0.1F && largest(bars.alongV()) < 0.4F, "bars: " + largest(bars.alongV()));

        // the most that concrete has
        SurfaceForm concrete = SurfaceForm.of(16, 16, flat, texture((x, y) -> (57 + (x * 7 + y * 13) % 3 / 2) / 255.0F), material);
        assertEquals(0.0F, largest(concrete.light()));
        assertEquals(0.0F, largest(concrete.alongU()));

        var random = new java.util.Random(4);
        float[] noise = texture((x, y) -> 0.4F + random.nextFloat() * 0.2F);
        assertEquals(0.0F, largest(SurfaceForm.of(16, 16, flat, noise, material).alongU()), 0.02F);
    }

    private static float largest(float[] values) {
        float largest = 0.0F;

        for (float value : values) {
            largest = Math.max(largest, Math.abs(value));
        }

        return largest;
    }

    private static int depthAt(byte[] texels, int x, int y, int channel) {
        return texels[(y * 16 + x) * SurfaceTexels.DEPTH_BYTES + channel] & 0xFF;
    }

    @Test
    @DisplayName("a texture that is drawn with twice the contrast doesn't have twice the slopes")
    void contrastIsEvenedOut() {
        var stone = new SurfaceMaterial(0.5F, 1.0F, SurfaceKind.STONE);
        byte[] faint = create(texture((x, y) -> x / 4 % 2 == 0 ? 0.4F : 0.6F), stone);
        byte[] strong = create(texture((x, y) -> x / 4 % 2 == 0 ? 0.2F : 0.8F), stone);
        assertEquals(at(faint, 3, 5, 0), at(strong, 3, 5, 0), 3);
        assertTrue(at(faint, 3, 5, 0) > 150, "but it still has some");
    }

    @Test
    @DisplayName("less relief for a material is less of all of it, and none is none")
    void strengthOfMaterials() {
        float[] flat = texture((x, y) -> 1.0F);
        float[] bars = texture((x, y) -> y / 3 % 2 == 0 ? 0.6F : 0.75F);
        var stone = new SurfaceMaterial(0.5F, 1.0F, SurfaceKind.STONE);
        float usual = largest(SurfaceForm.of(16, 16, flat, bars, stone).alongV());
        float half = largest(SurfaceForm.of(16, 16, flat, bars, stone.adjusted(0.5F, 1.0F)).alongV());
        assertTrue(half < usual * 0.7F && half > usual * 0.3F, half + " of " + usual);
        assertEquals(0.0F, largest(SurfaceForm.of(16, 16, flat, bars, stone.adjusted(0.0F, 1.0F)).alongV()));
        assertEquals(128, at(create(groove, stone.adjusted(0.0F, 1.0F)), 7, 5, 0));
        assertEquals(1.0F, stone.adjusted(1.0F, 2.0F).roughness());
        assertEquals(0.25F, stone.adjusted(1.0F, 0.5F).roughness());
    }

    @Test
    @DisplayName("images in the LabPBR layout")
    void labPbr() {
        // leans to the right, half as deep as this mod's joints
        int[] normals = {0xFFFF8080, 0xDFFF8080, 0xFF808080, 0xFF80FF80};
        float[] heights = SurfaceMaps.heights(normals);
        assertEquals(1.0F, heights[0]);
        assertEquals(0.5F, heights[1], 0.01F);
        assertNull(SurfaceMaps.heights(new int[] {0xFF8080FF, 0xFF8080FF}), "no heights in it");
        assertTrue(SurfaceMaps.slopes(normals).alongU()[0] < -0.9F, "falls to the right");
        assertEquals(0.0F, SurfaceMaps.slopes(normals).alongU()[2], 0.001F);
        assertTrue(SurfaceMaps.slopes(normals).alongV()[3] < -0.9F, "falls downwards");
        assertArrayEquals(new float[] {0.0F, 1.0F}, SurfaceMaps.roughness(new int[] {0xFFFF0000, 0xFF000000}));
    }

    @Test
    @DisplayName("a pack's smoothness shines less than it is smooth")
    void aPacksSmoothnessShinesLessThanItIsSmooth() {
        assertArrayEquals(new int[] {0, 64, 255}, SurfaceMaps.shine(new int[] {0xFF000000, 0xFF80FF00, 0xFFFF0000}));
    }
}
