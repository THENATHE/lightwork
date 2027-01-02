package com.thenathe.lightwork.engine.client;

import java.util.Arrays;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSink;
import org.jspecify.annotations.Nullable;

/** Everything the layout of a piece of text depends on. One is filled again and again for lookups, and copied to be kept. */
final class TextKey implements FormattedCharSink {
    private @Nullable Object font;
    private float x;
    private float y;
    private int color;
    private int background;
    private int flags;
    private int[] letters = new int[64];
    private Style[] styles = new Style[64];
    private int length;
    private int hash;
    private boolean canBeRemembered;

    void start(Object font, float x, float y, int color, int background, int flags) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.color = color;
        this.background = background;
        this.flags = flags;
        length = 0;
        canBeRemembered = true;
        hash = Float.floatToIntBits(x);
        hash = hash * 31 + Float.floatToIntBits(y);
        hash = hash * 31 + color;
        hash = hash * 31 + background;
        hash = hash * 31 + flags;
    }

    @Override
    public boolean accept(int position, Style style, int letter) {
        if (style.isObfuscated() || !(style.getFont() instanceof FontDescription.Resource)) {
            // changes every frame, or is a picture that may
            canBeRemembered = false;
            return false;
        }
        if (length == letters.length) {
            letters = Arrays.copyOf(letters, length * 2);
            styles = Arrays.copyOf(styles, length * 2);
        }
        // the first letter of a part is underlined a little further to the left
        letters[length] = position == 0 ? ~letter : letter;
        styles[length] = style;
        hash = hash * 31 + letters[length];
        length++;
        return true;
    }

    boolean canBeRemembered() {
        return canBeRemembered;
    }

    TextKey copy() {
        TextKey copy = new TextKey();
        copy.start(font, x, y, color, background, flags);
        copy.letters = Arrays.copyOf(letters, length);
        copy.styles = Arrays.copyOf(styles, length);
        copy.length = length;
        copy.hash = hash;
        return copy;
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        return object instanceof TextKey other && hash == other.hash && length == other.length && font == other.font
            && Float.compare(x, other.x) == 0 && Float.compare(y, other.y) == 0
            && color == other.color && background == other.background && flags == other.flags
            && Arrays.equals(letters, 0, length, other.letters, 0, length)
            && Arrays.equals(styles, 0, length, other.styles, 0, length);
    }
}
