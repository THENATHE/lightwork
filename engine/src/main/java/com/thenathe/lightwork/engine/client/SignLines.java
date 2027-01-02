package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.util.FormattedCharSequence;

/** Which lines of a sign have nothing to draw. */
public final class SignLines {
    private static final Counter DRAWN = Counter.of("client.sign_empty_lines.drawn");
    private static final Counter SKIPPED = Counter.of("client.sign_empty_lines.skipped");

    private SignLines() {
    }

    public static boolean isDrawn(FormattedCharSequence line) {
        if (!ClientRows.SIGN_EMPTY_LINES.isActive()) {
            return true;
        }
        boolean isDrawn = !isEmpty(line);
        if (CheckMode.isOn()) {
            isDrawn = CheckMode.compare(ClientRows.SIGN_EMPTY_LINES, "whether a sign's line has text", isDrawn, () -> countCharacters(line) > 0);
        }
        (isDrawn ? DRAWN : SKIPPED).add();
        return isDrawn;
    }

    /** A sequence stops at the first character that is turned down, and says so. */
    static boolean isEmpty(FormattedCharSequence line) {
        return line == FormattedCharSequence.EMPTY || line.accept((index, style, character) -> false);
    }

    /** The way the game finds out, by going through all of the line. */
    static int countCharacters(FormattedCharSequence line) {
        int[] count = {0};
        line.accept((index, style, character) -> {
            count[0]++;
            return true;
        });
        return count[0];
    }
}
