package com.thenathe.litelights.render.hdr;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.thenathe.headroom.vulkan.OptionalFeatures;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.config.IntOption;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.mixin.hdr.RenderTargetAccessor;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.EXTHdrMetadata;
import org.lwjgl.vulkan.EXTSwapchainColorspace;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkHdrMetadataEXT;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;

/**
 * HDR output (docs/ARCHITECTURE.md, "HDR"): whether it is wanted, whether the window's surface and
 * the screen can, and whether the swapchain in use is an HDR10 one. The last is what everything else
 * follows: while it is, the picture is drawn in half floats, where light may pass white, and
 * {@link HdrPicture} turns it into HDR10's signal on the way to the screen.
 *
 * <p>Soft highlights draws the picture in half floats without HDR: the tonemap pass then brings what is
 * brighter than white under it, and the window gets an ordinary picture. {@link #halfFloats} covers both.
 *
 * <p>Neither starts before the first resource load is done ({@link EncoderCheck}): the loading screen is the game's own,
 * in its own format and swapchain, whatever the settings say.
 *
 * <p>With both settings off, or HDR on a screen without it, the swapchain and every texture are the
 * game's own and nothing here draws. The render thread only.
 */
public final class HdrOutput {
    private static final long LOOK_AT_SCREEN_EVERY_NANOS = 500_000_000L;
    /** Tells the compositor how bright the picture gets. HDR works without it, so it is asked for on its own. */
    private static final OptionalFeatures METADATA = new OptionalFeatures("HDR metadata", "litelights.hdr.metadata",
        () -> new FeatureSet("Lightwork HDR metadata", Set.of(EXTHdrMetadata.VK_EXT_HDR_METADATA_EXTENSION_NAME), Set.of()), () -> true);

    /** The surface's HDR10 format, or {@code VK_FORMAT_UNDEFINED}. */
    private static int surfaceFormat = VK10.VK_FORMAT_UNDEFINED;
    private static boolean refused;
    private static final EncoderCheck ENCODER = new EncoderCheck();
    private static boolean saidItWaits;
    private static boolean active;
    /** Soft highlights, as it was when the frame began: the picture's format can't change in the middle of one. */
    private static boolean softHighlights;
    private static boolean announced;
    private static long swapchain;
    private static @Nullable VkDevice device;
    private static DisplayLight display = DisplayLight.STANDARD;
    private static HdrLevels levels = new HdrLevels(HdrLevels.REFERENCE_WHITE, HdrLevels.USUAL_PEAK);
    private static long lastLookNanos;
    private static boolean looked;

    private HdrOutput() {
    }

    public static void register() {
        METADATA.register();
    }

    /** Whether the picture goes to the screen as HDR right now. */
    public static boolean active() {
        return active;
    }

    /** Whether the picture is drawn in half floats, so that light may pass white until the tonemap pass at least. */
    public static boolean halfFloats() {
        return active || softHighlights;
    }

    /** Whether what is brighter than white has to be brought under it for a screen without HDR. */
    public static boolean softensHighlights() {
        return softHighlights && !active;
    }

    /** The format of anything that holds the picture: the game's own, or half floats. */
    public static GpuFormat pictureFormat() {
        return halfFloats() ? GpuFormat.RGBA16_FLOAT : GpuFormat.RGBA8_UNORM;
    }

    public static HdrLevels levels() {
        return levels;
    }

    /** What the world's glowing texels are multiplied by, 1 without HDR. */
    public static float glowScale() {
        return active ? levels.glowScale(LiteLightsOptions.HDR_GLOW.value()) : 1.0f;
    }

    private static boolean wanted() {
        return LiteLightsOptions.HDR.on() && !VulkanOnly.switchedOff();
    }

    /** The surface was made: remembers which HDR10 format it takes, if any. */
    public static void lookForFormat(VkSurfaceFormatKHR.Buffer formats) {
        surfaceFormat = VK10.VK_FORMAT_UNDEFINED;
        for (int index = 0; index < formats.limit(); index++) {
            VkSurfaceFormatKHR format = formats.get(index);
            if (format.colorSpace() == EXTSwapchainColorspace.VK_COLOR_SPACE_HDR10_ST2084_EXT
                && (format.format() == VK10.VK_FORMAT_A2B10G10R10_UNORM_PACK32 || format.format() == VK10.VK_FORMAT_A2R10G10B10_UNORM_PACK32)) {
                surfaceFormat = format.format();
                return;
            }
        }
    }

    /** The game is about to make its swapchain: makes it an HDR10 one if it should be. Returns whether it did. */
    public static boolean request(VkSwapchainCreateInfoKHR swapchainInfo) {
        lookAtScreen();
        if (!shouldBeActive()) {
            if (isPossible() && !ENCODER.hasShaders() && !saidItWaits) {
                saidItWaits = true;
                LiteLightsClient.LOG.info("HDR comes on once the game has loaded");
            }
            return false;
        }
        swapchainInfo.imageFormat(surfaceFormat).imageColorSpace(EXTSwapchainColorspace.VK_COLOR_SPACE_HDR10_ST2084_EXT);
        return true;
    }

    /** The driver wouldn't make the HDR swapchain it offered; not asked again until the setting is switched. */
    public static void refused(int result) {
        refused = true;
        LiteLightsClient.LOG.warn("The graphics driver didn't make an HDR swapchain (result {}); staying with the usual one", result);
    }

    public static void swapchainMade(VkDevice madeBy, long made, boolean hdr) {
        device = madeBy;
        swapchain = made;
        active = hdr;
        if (hdr) {
            describePicture();
        }
        if (hdr != announced) {
            announced = hdr;
            LiteLightsClient.LOG.info(hdr ? "HDR is on: white at {} nits, highlights up to {}" : "HDR is off",
                Math.round(levels.paperWhite()), Math.round(levels.peak()));
        }
    }

    /**
     * A resource reload has put new shaders in place, and no frame is being drawn. HDR's own may work now, or no longer,
     * and the swapchain has to follow before the next frame.
     */
    public static void shadersLoaded() {
        ENCODER.shadersLoaded();
        if (shouldBeActive() != active) {
            Minecraft.getInstance().invalidateSurfaceConfiguration();
        }
    }

    /** The signal couldn't be made for the frame that is on its way out: the next one goes without HDR. */
    static void encoderFailed() {
        ENCODER.failed();
    }

    /**
     * First thing in every frame, with the swapchain already made for it: gives the picture the
     * format the swapchain needs, and asks for another swapchain when the setting or the screen changed.
     */
    public static void frameStarting(GameRenderer gameRenderer) {
        if (!LiteLightsOptions.HDR.on()) {
            refused = false;
        }
        if (LiteLightsOptions.HDR.on() || active) {
            HdrLevels before = levels;
            if (System.nanoTime() - lastLookNanos > LOOK_AT_SCREEN_EVERY_NANOS) {
                lookAtScreen();
            }
            levels = chosenLevels();
            if (shouldBeActive() != active) {
                Minecraft.getInstance().invalidateSurfaceConfiguration();
            } else if (active && !levels.equals(before)) {
                describePicture();
            }
        }
        softHighlights = LiteLightsOptions.SOFT_HIGHLIGHTS.on() && !VulkanOnly.switchedOff() && ENCODER.hasShaders();
        RenderTarget picture = gameRenderer.mainRenderTarget();
        if (picture.getColorTexture() != null && picture.getColorTexture().getFormat() != pictureFormat()) {
            ((RenderTargetAccessor) picture).litelights$setColorFormat(pictureFormat());
            picture.resize(picture.width, picture.height);
        }
    }

    private static HdrLevels chosenLevels() {
        return HdrLevels.of(chosen(LiteLightsOptions.HDR_WHITE), chosen(LiteLightsOptions.HDR_PEAK), display);
    }

    /** A brightness setting's nits, or 0 on its lowest step, Automatic. */
    private static int chosen(IntOption brightness) {
        return brightness.value() > brightness.min() ? brightness.value() : 0;
    }

    private static boolean shouldBeActive() {
        return isPossible() && ENCODER.works(HdrPicture::encoderCompiles);
    }

    /** Whether HDR is wanted and the window and the screen can. */
    private static boolean isPossible() {
        return wanted() && !refused && surfaceFormat != VK10.VK_FORMAT_UNDEFINED && display.hdr();
    }

    private static void lookAtScreen() {
        lastLookNanos = System.nanoTime();
        if (!LiteLightsOptions.HDR.on()) {
            return;
        }
        DisplayLight now = DisplayLight.of(Minecraft.getInstance().getWindow().handle());
        if (!looked || !now.equals(display)) {
            looked = true;
            LiteLightsClient.LOG.info("The screen is {}, brightest {} times its white; the window {} HDR10", now.hdr() ? "in HDR" : "not in HDR",
                now.headroom(), surfaceFormat != VK10.VK_FORMAT_UNDEFINED ? "can show" : "has no format for");
        }
        display = now;
        levels = chosenLevels();
    }

    /** Tells the compositor and the screen how bright the picture gets, so they needn't dim it to fit. */
    private static void describePicture() {
        if (device == null || swapchain == 0L || device.getCapabilities().vkSetHdrMetadataEXT == 0L) {
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkHdrMetadataEXT.Buffer metadata = VkHdrMetadataEXT.calloc(1, stack).sType$Default();
            // BT.2020's primaries and white, which the signal is in.
            metadata.displayPrimaryRed().set(0.708f, 0.292f);
            metadata.displayPrimaryGreen().set(0.170f, 0.797f);
            metadata.displayPrimaryBlue().set(0.131f, 0.046f);
            metadata.whitePoint().set(0.3127f, 0.3290f);
            metadata.minLuminance(0.0f).maxLuminance(levels.peak());
            metadata.maxContentLightLevel(levels.peak()).maxFrameAverageLightLevel(levels.paperWhite());
            EXTHdrMetadata.vkSetHdrMetadataEXT(device, stack.longs(swapchain), metadata);
        }
    }

    /**
     * Windows can also show the game through DXGI, which has a swapchain of its own that this knows
     * nothing about; with HDR chosen the window is given a Vulkan one.
     */
    public static boolean needsVulkanSurface() {
        return wanted();
    }

    /** The line under the HDR row, or null while it is off. */
    public static @Nullable Component status() {
        if (!wanted()) {
            return null;
        }
        if (active) {
            return Component.translatable("litelights.hdr.on", Math.round(levels.paperWhite()), Math.round(levels.peak()));
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.windowSurface() != null && minecraft.windowSurface().isDXGI()) {
            return Component.translatable("litelights.hdr.needs_restart");
        }
        if (refused) {
            return Component.translatable("litelights.hdr.refused");
        }
        if (ENCODER.isBroken()) {
            return Component.translatable("litelights.hdr.broken_shader");
        }
        return Component.translatable(surfaceFormat == VK10.VK_FORMAT_UNDEFINED ? "litelights.hdr.no_format" : "litelights.hdr.screen_off");
    }

    /** The line under the Soft highlights row while HDR does its work, or null. */
    public static @Nullable Component softHighlightsStatus() {
        return softHighlights && active ? Component.translatable("litelights.soft_highlights.hdr") : null;
    }

    /** The device is closing: whatever comes after it starts without HDR. */
    public static void deviceClosing() {
        active = false;
        device = null;
        swapchain = 0L;
    }
}
