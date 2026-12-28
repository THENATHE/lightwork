package com.thenathe.litelights.render.feature.lightpost;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.WorkNames;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.post.PostContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.DynamicAtlasAllocator;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/**
 * The enchantment outline around items in the hotbar and on screens.
 *
 * <p>The game draws every item of the GUI into a texture first, once for all places that show the same one, and then lays out
 * rectangles with it. That picture is the mask here: its glow is worked out once ({@link GlowSheet}) and kept for as long as the
 * item, its colour and the settings stay the same, so a still screen only has one rectangle more for each outlined item. That
 * rectangle is larger than the slot and goes under the items of its layer ({@link MenuLayer}), so it covers no item, count or bar.
 *
 * <p>An item is marked when its model is looked up ({@link #mark}). From there on everything here only happens for marked items.
 */
public final class MenuOutlines {
    /**
     * The glow's sigma in units of the GUI for each step of the Size setting. An item in the hand shows its texels about 50
     * pixels wide, on a screen of 1080 lines, with a sigma of 0.75 pixels a step. In true proportion nothing of it would be
     * left around a slot, so it is thinned by the root of how much smaller the item is, like the outline in the level (see
     * {@link OutlineScale}): 0.15 pixels where a texel has two of them. As a size in units of the GUI it is the same picture at
     * every GUI scale.
     */
    static final float SIGMA_PER_SIZE = 0.075f;
    /** From this GUI scale on the glow is worked out at this many pixels a unit: finer isn't seen on something so soft. */
    static final int MOST_PIXELS_PER_UNIT = 4;
    /** The widest reach in units of the GUI, as far as the blur goes. */
    static final int MOST_REACH = EnchantmentOutline.MAX_TAPS / MOST_PIXELS_PER_UNIT;
    /** Room for half as many again as there are, so the sheet doesn't grow with every new item. */
    private static final float SPARE_PLACES = 1.5f;
    /** So many frames in a row with marked items and no glow, and the game's drawing of them has been replaced. */
    private static final int FRAMES_TO_GIVE_UP = 3;
    /** A part of what the game knows a picture of an item by. */
    private static final Object WITHOUT_SHIMMER = "litelights:without_shimmer";
    private static final String REPLACED = "Another mod draws the items on screens in its own way, so they keep the game's look.";

    private static final GuiPipeline GLOW = GuiPipeline.of(() -> GlowSheet.ON_SCREEN);

    /** The same picture in the same colour has the same glow. */
    private record GlowKey(Object model, int colour) {
    }

    /** An item whose picture is there, before its glow is. */
    private record Waiting(GuiItemRenderState item, MenuLayer layer, GlowKey key, GlowSheet.Picture picture, ScreenRectangle place) {
    }

    /** How glows are drawn now; with another one, all are drawn again. */
    private record Settings(int pixelsPerUnit, int reach, GlowSheet.Look look) {
    }

    /** An item larger than a slot has a sheet for itself. */
    private static final class LargeGlow {
        private final GlowSheet sheet = new GlowSheet();
        private boolean isUsed;
    }

    private final LightPostFrame lightPost;
    private final OutlineMarkers markers;

    private final GlowSheet sheet = new GlowSheet();
    private @Nullable DynamicAtlasAllocator<GlowKey> places;
    private int columns;
    private final Map<GlowKey, LargeGlow> largeGlows = new HashMap<>();
    private @Nullable Settings settings;

    private final List<Waiting> waiting = new ArrayList<>();
    private final Set<MenuLayer> glowingLayers = new HashSet<>();
    private int markedItems;
    private boolean hasGlows;
    private int framesWithout;
    /** For QA. */
    private long glowsDrawn;
    private long glowsShown;

    MenuOutlines(LightPostFrame lightPost, OutlineMarkers markers) {
        this.lightPost = lightPost;
        this.markers = markers;
    }

    /** Decides whether an item that is about to go on the screen gets an outline, and in which colour. */
    public void mark(TrackingItemStackRenderState item, ItemStack stack) {
        if (!stack.hasFoil()) {
            return;
        }
        RenderSettings.Outlines outlines = RenderSettingsAccess.current().outlines();
        if (outlines.enchantmentOutlines() && outlines.inMenus() && outlines.intensity() > 0.0f && lightPost.outlinesAllowed()
            && RenderFeatureStatus.mayRun(RenderFeature.MENU_OUTLINES)) {
            ((MenuItem) item).litelights$outline(markers.glowColour(stack, outlines), outlines.hideShimmer());
            if (outlines.hideShimmer()) {
                // The game may still have the item's picture with the shimmer.
                item.appendModelIdentityElement(WITHOUT_SHIMMER);
            }
        }
    }

    /** An item came into a layer of the screen. */
    public void itemAdded(GuiItemRenderState item, MenuLayer layer) {
        if (glowOf(item) != 0) {
            ((MenuSlot) (Object) item).litelights$setLayer(layer);
            markedItems++;
        }
    }

    /**
     * The game has the picture of an item and puts it on the screen.
     *
     * @param top the picture's upper edge in its texture, which is above its lower one: the first row is at the bottom
     */
    public void itemDrawn(GuiItemRenderState item, GpuTextureView texture, float left, float top, float right, float bottom, ScreenRectangle place) {
        MenuLayer layer = ((MenuSlot) (Object) item).litelights$layer();
        if (layer != null) {
            GlowKey key = new GlowKey(item.itemStackRenderState().getModelIdentity(), glowOf(item));
            waiting.add(new Waiting(item, layer, key, new GlowSheet.Picture(texture, left, bottom, right, top), place));
        }
    }

    private static int glowOf(GuiItemRenderState item) {
        return ((MenuItem) item.itemStackRenderState()).litelights$glow();
    }

    /** All pictures of the frame are there: draws the glows that aren't yet, and lays them out. No render pass is open. */
    public void drawGlows() {
        if (waiting.isEmpty()) {
            return;
        }
        try (var ignored = WorkNames.zone("menu outlines")) {
            useSettings(settingsNow());
            drawSmallGlows(waiting.stream().filter(item -> !isLarge(item)).toList());
            waiting.stream().filter(MenuOutlines::isLarge).forEach(this::drawLargeGlow);
        } catch (RuntimeException error) {
            // Glows already given to a layer aren't drawn unless it is arranged.
            glowingLayers.clear();
            markedItems = 0;
            forgetGlows();
            RenderFeatureStatus.failed(RenderFeature.MENU_OUTLINES, error);
        } finally {
            waiting.clear();
        }
    }

    private static boolean isLarge(Waiting item) {
        return item.item.oversizedItemBounds() != null;
    }

    private static Settings settingsNow() {
        RenderSettings.Outlines outlines = RenderSettingsAccess.current().outlines();
        int guiScale = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.guiScale;
        int pixelsPerUnit = Math.clamp(guiScale, 1, MOST_PIXELS_PER_UNIT);
        float sigma = sigma(outlines);
        int reach = reach(sigma);
        Vector4f edge = new Vector4f();
        EnchantmentOutline.setEdge(outlines, OutlineMarkers.MASK_CLEAR_DEPTH, edge);
        return new Settings(pixelsPerUnit, reach, new GlowSheet.Look(sigma * pixelsPerUnit, reach * pixelsPerUnit, outlines.intensity(), edge));
    }

    /** How far the glow spreads, in units of the GUI. */
    static float sigma(RenderSettings.Outlines outlines) {
        float wanted = SIGMA_PER_SIZE * outlines.size() * outlines.menuSize() * EnchantmentOutline.diffusionScale(outlines);
        return Math.min(wanted, MOST_REACH / EnchantmentOutline.TAPS_PER_SIGMA);
    }

    /** The whole units of the GUI around an item that a glow of this spread needs. */
    static int reach(float sigma) {
        return Math.clamp((int) Math.ceil(EnchantmentOutline.TAPS_PER_SIGMA * sigma), 1, MOST_REACH);
    }

    private void useSettings(Settings now) {
        if (!now.equals(settings)) {
            forgetGlows();
            settings = now;
        }
    }

    /** Every glow is drawn anew the next time it is needed. */
    public void forgetGlows() {
        places = null;
        largeGlows.values().forEach(glow -> glow.sheet.close());
        largeGlows.clear();
    }

    private void drawSmallGlows(List<Waiting> items) {
        if (items.isEmpty()) {
            return;
        }
        int reach = settings.reach();
        int placeSize = (GuiRenderer.DEFAULT_ITEM_SIZE + 2 * reach) * settings.pixelsPerUnit();
        Set<GlowKey> keys = new HashSet<>();
        items.forEach(item -> keys.add(item.key));
        if (places == null || !sheet.isKept() || !places.hasSpaceForAll(keys) && !places.reclaimSpaceFor(keys)) {
            int mostColumns = RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSizeForFormat(GpuFormat.RGBA16_FLOAT) / placeSize;
            columns = Math.clamp((int) Math.ceil(Math.sqrt(keys.size() * SPARE_PLACES)), 1, mostColumns);
            places = new DynamicAtlasAllocator<>(columns, columns);
        }
        int sheetSize = columns * placeSize;
        GpuTextureView glows = sheet.open(sheetSize, sheetSize);

        List<GlowSheet.Order> orders = new ArrayList<>();
        for (Waiting item : items) {
            boolean isMoving = ((MenuItem) item.item.itemStackRenderState()).litelights$hasMovingTexture();
            DynamicAtlasAllocator.Slot place = places.getOrAllocate(item.key, isMoving);
            if (place == null) {
                continue;
            }
            int x = place.x() * placeSize;
            int y = place.y() * placeSize;
            if (place.state() != DynamicAtlasAllocator.SlotState.READY) {
                orders.add(new GlowSheet.Order(item.picture, item.key.colour(), x, y, placeSize, placeSize));
            }
            show(item, glows, (float) x / sheetSize, (float) (y + placeSize) / sheetSize, (float) (x + placeSize) / sheetSize, (float) y / sheetSize);
        }
        drawOn(sheet, orders);
        places.endFrame();
    }

    private void drawLargeGlow(Waiting item) {
        LargeGlow glow = largeGlows.computeIfAbsent(item.key, key -> new LargeGlow());
        int width = (item.place.width() + 2 * settings.reach()) * settings.pixelsPerUnit();
        int height = (item.place.height() + 2 * settings.reach()) * settings.pixelsPerUnit();
        boolean isKept = glow.sheet.isKept() && !((MenuItem) item.item.itemStackRenderState()).litelights$hasMovingTexture();
        GpuTextureView glows = glow.sheet.open(width, height);
        if (!isKept) {
            drawOn(glow.sheet, List.of(new GlowSheet.Order(item.picture, item.key.colour(), 0, 0, width, height)));
        }
        glow.isUsed = true;
        show(item, glows, 0.0f, 1.0f, 1.0f, 0.0f);
    }

    private void drawOn(GlowSheet target, List<GlowSheet.Order> orders) {
        if (!orders.isEmpty()) {
            target.draw(orders, settings.look());
            glowsDrawn += orders.size();
            RenderFeatureStatus.succeeded(RenderFeature.MENU_OUTLINES);
        }
    }

    private void show(Waiting item, GpuTextureView glows, float left, float top, float right, float bottom) {
        int reach = settings.reach();
        ScreenRectangle place = item.place;
        MenuLayer layer = item.layer.litelights$layerForGlow(item.item.bounds());
        layer.litelights$addGlow(new BlitRenderState(GLOW, TextureSetup.singleTexture(glows, PostContext.linearSampler()), item.item.pose(),
            place.left() - reach, place.top() - reach, place.right() + reach, place.bottom() + reach, left, right, top, bottom, -1,
            item.item.scissorArea(), null));
        glowingLayers.add(layer);
        glowsShown++;
    }

    /** The game has sorted what is on the screen. */
    public void arrangeLayers() {
        glowingLayers.forEach(MenuLayer::litelights$arrangeGlows);
        hasGlows |= !glowingLayers.isEmpty();
        glowingLayers.clear();
    }

    /** A screen with items was drawn. */
    public void screenDrawn() {
        if (markedItems > 0) {
            framesWithout = hasGlows ? 0 : framesWithout + 1;
            if (framesWithout == FRAMES_TO_GIVE_UP) {
                RenderFeatureStatus.markUnsupported(RenderFeature.MENU_OUTLINES, REPLACED);
            }
        }
        markedItems = 0;
        hasGlows = false;
        waiting.clear();
        glowingLayers.clear();
        largeGlows.values().removeIf(glow -> {
            boolean isUnused = !glow.isUsed;
            if (isUnused) {
                glow.sheet.close();
            }
            glow.isUsed = false;
            return isUnused;
        });
    }

    /** For QA: glows worked out so far. */
    public long glowsDrawn() {
        return glowsDrawn;
    }

    /** For QA: glows put on the screen so far, one for each item in each frame. */
    public long glowsShown() {
        return glowsShown;
    }

    static RenderPipeline[] pipelines() {
        return GlowSheet.pipelines();
    }
}
