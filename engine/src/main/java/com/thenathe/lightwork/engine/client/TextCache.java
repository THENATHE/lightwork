package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.core.Optimization;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.EmptyArea;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.util.FormattedCharSink;
import org.jspecify.annotations.Nullable;

/**
 * Text that was laid out before. The game makes an object for each letter on the screen every frame, though most text stays
 * where it is and says the same. Text is found again by what it says and how it looks, not by where it comes from, since most
 * of it is put together anew each frame.
 */
public final class TextCache {
    private static final Counter REUSED = Counter.of("client.text_cache.reused");
    private static final Counter LAID_OUT = Counter.of("client.text_cache.laid_out");
    private static final Counter LEFT_ALONE = Counter.of("client.text_cache.left_alone");

    private static final TextKey LOOKUP = new TextKey();
    private static final Store TEXTS = new Store(1024);
    /** The outlines of glowing signs, each as much as eight texts. */
    private static final Store OUTLINES = new Store(512);

    static {
        ClientRows.TEXT_CACHE.onActiveChange(() -> Minecraft.getInstance().execute(TextCache::clear));
        ClientRows.SIGN_OUTLINES.onActiveChange(() -> Minecraft.getInstance().execute(TextCache::clear));
    }

    private static final class Store {
        /** Text that wasn't drawn while this many others were is dropped. */
        private final int generation;
        private Map<TextKey, Font.PreparedText> recent = new HashMap<>();
        private Map<TextKey, Font.PreparedText> older = new HashMap<>();

        private Store(int generation) {
            this.generation = generation;
        }

        private Font.@Nullable PreparedText find(TextKey key) {
            Font.PreparedText text = recent.get(key);
            if (text == null) {
                text = older.get(key);
                if (text != null) {
                    remember(key.copy(), text);
                }
            }
            return text;
        }

        private void remember(TextKey key, Font.PreparedText text) {
            if (recent.size() >= generation) {
                Map<TextKey, Font.PreparedText> dropped = older;
                older = recent;
                recent = dropped;
                recent.clear();
            }
            recent.put(key, text);
        }

        private void clear() {
            recent.clear();
            older.clear();
        }
    }

    private TextCache() {
    }

    /** {@code letters} hands the text's letters to a sink, the way the font would get them. */
    public static Font.PreparedText get(Font font, Consumer<FormattedCharSink> letters, float x, float y, int color, int background,
                                        boolean hasShadow, boolean includesEmpty, Supplier<Font.PreparedText> vanilla) {
        return get(TEXTS, ClientRows.TEXT_CACHE, font, letters, x, y, color, background, (hasShadow ? 1 : 0) | (includesEmpty ? 2 : 0), vanilla);
    }

    /** The eight copies of a glowing sign's line that are its outline. */
    public static Font.PreparedText getOutline(Font font, Consumer<FormattedCharSink> letters, float x, float y, int color, Supplier<Font.PreparedText> vanilla) {
        return get(OUTLINES, ClientRows.SIGN_OUTLINES, font, letters, x, y, color, 0, 0, vanilla);
    }

    private static Font.PreparedText get(Store store, Optimization row, Font font, Consumer<FormattedCharSink> letters, float x, float y, int color,
                                         int background, int flags, Supplier<Font.PreparedText> vanilla) {
        if (!row.isActive() || !RenderSystem.isOnRenderThread()) {
            return vanilla.get();
        }
        LOOKUP.start(font, x, y, color, background, flags);
        letters.accept(LOOKUP);
        if (!LOOKUP.canBeRemembered()) {
            LEFT_ALONE.add();
            return vanilla.get();
        }
        Font.PreparedText known = store.find(LOOKUP);
        if (known == null) {
            LAID_OUT.add();
            // a copy, as laying out text may lead back here
            TextKey key = LOOKUP.copy();
            Font.PreparedText text = vanilla.get();
            store.remember(key, text);
            return text;
        }
        REUSED.add();
        return CheckMode.isOn() ? CheckMode.compare(row, "laid out text", known, vanilla, TextCache::isSame) : known;
    }

    /** The letters belong to textures that go away when fonts are loaded again. */
    public static void clear() {
        TEXTS.clear();
        OUTLINES.clear();
    }

    private static boolean isSame(Font.PreparedText first, Font.PreparedText second) {
        return partsOf(first).equals(partsOf(second)) && Objects.equals(first.bounds(), second.bounds());
    }

    private static List<Object> partsOf(Font.PreparedText text) {
        List<Object> parts = new ArrayList<>();
        text.visit(new Font.GlyphVisitor() {
            @Override
            public void acceptRenderable(TextRenderable renderable) {
                parts.add(renderable);
            }

            @Override
            public void acceptEmptyArea(EmptyArea empty) {
                parts.add(empty);
            }
        });
        return parts;
    }
}
