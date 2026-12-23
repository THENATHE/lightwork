package com.thenathe.headroom.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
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
    /** Text that wasn't drawn while this many others were is dropped. */
    private static final int GENERATION = 1024;

    private static final Counter REUSED = Counter.of("client.text_cache.reused");
    private static final Counter LAID_OUT = Counter.of("client.text_cache.laid_out");
    private static final Counter LEFT_ALONE = Counter.of("client.text_cache.left_alone");

    private static final TextKey LOOKUP = new TextKey();
    private static Map<TextKey, Font.PreparedText> recent = new HashMap<>();
    private static Map<TextKey, Font.PreparedText> older = new HashMap<>();

    static {
        ClientRows.TEXT_CACHE.onActiveChange(() -> Minecraft.getInstance().execute(TextCache::clear));
    }

    private TextCache() {
    }

    /** {@code letters} hands the text's letters to a sink, the way the font would get them. */
    public static Font.PreparedText get(Font font, Consumer<FormattedCharSink> letters, float x, float y, int color, int background,
                                        boolean hasShadow, boolean includesEmpty, Supplier<Font.PreparedText> vanilla) {
        if (!ClientRows.TEXT_CACHE.isActive() || !RenderSystem.isOnRenderThread()) {
            return vanilla.get();
        }
        LOOKUP.start(font, x, y, color, background, (hasShadow ? 1 : 0) | (includesEmpty ? 2 : 0));
        letters.accept(LOOKUP);
        if (!LOOKUP.canBeRemembered()) {
            LEFT_ALONE.add();
            return vanilla.get();
        }
        Font.PreparedText known = find(LOOKUP);
        if (known == null) {
            LAID_OUT.add();
            // a copy, as laying out text may lead back here
            TextKey key = LOOKUP.copy();
            Font.PreparedText text = vanilla.get();
            remember(key, text);
            return text;
        }
        REUSED.add();
        return CheckMode.isOn() ? CheckMode.compare(ClientRows.TEXT_CACHE, "laid out text", known, vanilla, TextCache::isSame) : known;
    }

    private static Font.@Nullable PreparedText find(TextKey key) {
        Font.PreparedText text = recent.get(key);
        if (text == null) {
            text = older.get(key);
            if (text != null) {
                remember(key.copy(), text);
            }
        }
        return text;
    }

    private static void remember(TextKey key, Font.PreparedText text) {
        if (recent.size() >= GENERATION) {
            Map<TextKey, Font.PreparedText> dropped = older;
            older = recent;
            recent = dropped;
            recent.clear();
        }
        recent.put(key, text);
    }

    /** The letters belong to textures that go away when fonts are loaded again. */
    public static void clear() {
        recent.clear();
        older.clear();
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
