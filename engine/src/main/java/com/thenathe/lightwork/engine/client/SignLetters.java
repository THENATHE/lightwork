package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * Whether the letters of signs can stay in the order they come in. The game hands over whole lines from the farthest sign to
 * the nearest, and the letters of a line lie side by side, so sorting them again changes nothing that can be seen. Only used
 * on the render thread.
 */
public final class SignLetters {
    private static final Counter UNSORTED = Counter.of("client.sign_letters.unsorted_draws");
    /** The way signs are drawn with letters that are pixels. Smooth ones let some of what is behind them through at their edges. */
    private static final String SIGN_LETTERS = "text_polygon_offset";

    private static boolean areOnlySigns;

    private SignLetters() {
    }

    /** Before a group of texts is built. */
    public static void start(List<TextFeatureRenderer.Submit> texts) {
        areOnlySigns = ClientRows.SIGN_LETTERS.isActive() && texts.stream().allMatch(SignLetters::canStay);
    }

    public static void end() {
        areOnlySigns = false;
    }

    /** Text displays are drawn like signs, but with a shadow or a background, which has to be behind the letters. */
    private static boolean canStay(TextFeatureRenderer.Submit text) {
        return text.displayMode() != Font.DisplayMode.POLYGON_OFFSET
                || text.content() instanceof TextFeatureRenderer.Content.Text content && !content.dropShadow() && content.backgroundColor() == 0;
    }

    public static boolean keepOrder(RenderType type) {
        if (!areOnlySigns || !type.toString().startsWith(SIGN_LETTERS, "RenderType[".length())) {
            return false;
        }
        UNSORTED.add();
        return true;
    }
}
