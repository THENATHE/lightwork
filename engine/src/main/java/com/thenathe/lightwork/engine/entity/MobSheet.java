package com.thenathe.lightwork.engine.entity;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * One large texture with those of the mobs in sight, so that mobs of several kinds are in the same draw. It fills up as mobs
 * come into view: a texture is copied before the first render pass of the frame that needs it. When resources are loaded again
 * or the sheet is full, it starts over with the next frame. Only on the render thread.
 */
final class MobSheet {
    /** A texture on the sheet, and what a model needs to be drawn with it. */
    record Tile(GpuTexture source, SheetLayout.Place place, TextureArea area) {
    }

    /** A model's place on the sheet. */
    record Choice(Tile tile, RenderType renderType) {
    }

    private static final Identifier ID = Identifier.fromNamespaceAndPath("lightwork", "mob_sheet");
    private static final Counter TEXTURES = Counter.of("entities.texture_atlas.textures");
    private static final Counter RESTARTS = Counter.of("entities.texture_atlas.restarts");

    /** Textures that came from a file and stay as they are until resources are loaded again. */
    private static final Set<GpuTexture> fromFiles = Collections.newSetFromMap(new WeakHashMap<>());

    private static Predicate<Identifier> isKeptOff = id -> false;

    private final SheetTypes types = new SheetTypes(ID);
    private final Map<Identifier, Tile> tiles = new HashMap<>();
    /** Those that somebody goes by the texture of. Asked once for each, until it is loaded again. */
    private final Map<Identifier, GpuTexture> keptOff = new HashMap<>();
    private final List<Tile> uncopied = new ArrayList<>();
    private SheetLayout layout = new SheetLayout(SheetLayout.SMALLEST);
    private @Nullable GpuTexture texture;
    private @Nullable GpuTextureView view;
    private boolean isOutdated;

    private final TextureHandle handle = new TextureHandle() {
        @Override
        public GpuTextureView textureView() {
            return view;
        }

        @Override
        public GpuSampler sampler() {
            return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    };

    /** The game made this texture from a file. */
    static void onTextureFromFile(TextureResources resources) {
        fromFiles.add(resources.texture());
    }

    static void keepOff(Predicate<Identifier> textures) {
        isKeptOff = isKeptOff.or(textures);
    }

    /** Before the first mob of a frame, when nothing is drawn with the sheet as it was. */
    void startFrame() {
        if (isOutdated || layout.nextSize() != layout.size()) {
            int size = layout.nextSize();
            close();
            layout = new SheetLayout(size);
            RESTARTS.add();
        }
    }

    /** Null if a model with this render type has to use its own texture. */
    @Nullable Choice choose(RenderType renderType) {
        SheetTypes.Sheeted sheeted = types.of(renderType);
        Tile tile = sheeted == null ? null : tileOf(sheeted.texture());
        return tile == null ? null : new Choice(tile, sheeted.onSheet());
    }

    private @Nullable Tile tileOf(Identifier id) {
        TextureHandle current = Minecraft.getInstance().getTextureManager().getTexture(id);
        if (!(current instanceof TextureResources resources) || !canBeCopied(resources)) {
            return null;
        }
        Tile tile = tiles.get(id);
        if (tile != null) {
            isOutdated |= tile.source != resources.texture();
            return tile.source == resources.texture() ? tile : null;
        }
        if (keptOff.get(id) == resources.texture()) {
            return null;
        }
        if (isKeptOff.test(id)) {
            keptOff.put(id, resources.texture());
            return null;
        }
        SheetLayout.Place place = layout.add(resources.texture().getWidth(0), resources.texture().getHeight(0));
        if (place == null) {
            return null;
        }
        if (texture == null) {
            open();
        }
        tile = new Tile(resources.texture(), place, place.areaOn(layout.size()));
        tiles.put(id, tile);
        uncopied.add(tile);
        return tile;
    }

    private static boolean canBeCopied(TextureResources resources) {
        GpuTexture source = resources.texture();
        return fromFiles.contains(source) && (source.usage() & GpuTexture.USAGE_COPY_SRC) != 0 && source.getFormat() == GpuFormat.RGBA8_UNORM
                && source.getMipLevels() == 1 && source.getDepthOrLayers() == 1
                && resources.sampler().getMinFilter() == FilterMode.NEAREST && resources.sampler().getMagFilter() == FilterMode.NEAREST
                && SheetLayout.isSmallEnough(source.getWidth(0), source.getHeight(0));
    }

    private void open() {
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING;
        texture = RenderSystem.getDevice().createTexture("Lightwork engine mob textures", usage, GpuFormat.RGBA8_UNORM, layout.size(), layout.size(), 1, 1);
        view = RenderSystem.getDevice().createTextureView(texture);
        // for the game's command that writes all textures to files as well
        Minecraft.getInstance().getTextureManager().registerProvider(ID, new ExternalTextureProvider(handle, (id, folder) -> {
            if (texture != null && view != null) {
                new TextureResources(texture, view, handle.sampler()).dumpContents(id, folder);
            }
        }));
    }

    /** Outside of render passes, before what uses them is drawn. */
    void copyNew() {
        if (uncopied.isEmpty()) {
            return;
        }
        CommandEncoder commands = RenderSystem.getDevice().createCommandEncoder();
        for (Tile tile : uncopied) {
            // resources can have been loaded again since the mob was submitted
            if (!tile.source.isClosed()) {
                copy(commands, tile);
            }
        }
        TEXTURES.add(uncopied.size());
        uncopied.clear();
    }

    /** Rounding can end up next to a texture, so its outermost pixels are there once more. */
    private void copy(CommandEncoder commands, Tile tile) {
        int x = tile.place.x();
        int y = tile.place.y();
        int width = tile.place.width();
        int height = tile.place.height();
        int edge = SheetLayout.EDGE;
        commands.copyTextureToTexture(tile.source, texture, 0, x, y, 0, 0, width, height);
        commands.copyTextureToTexture(tile.source, texture, 0, x - edge, y, 0, 0, edge, height);
        commands.copyTextureToTexture(tile.source, texture, 0, x + width, y, width - edge, 0, edge, height);
        commands.copyTextureToTexture(tile.source, texture, 0, x, y - edge, 0, 0, width, edge);
        commands.copyTextureToTexture(tile.source, texture, 0, x, y + height, 0, height - edge, width, edge);
    }

    void close() {
        tiles.clear();
        keptOff.clear();
        uncopied.clear();
        isOutdated = false;
        if (texture != null && view != null) {
            Minecraft.getInstance().getTextureManager().release(ID);
            view.close();
            texture.close();
            texture = null;
            view = null;
        }
    }
}
