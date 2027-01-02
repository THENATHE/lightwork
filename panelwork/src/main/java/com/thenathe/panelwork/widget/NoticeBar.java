package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * What came of the last thing asked for, said on the screen itself: a small panel over the bottom of whatever it
 * is drawn on, which goes by itself after four seconds. The narrator reads it as it appears. For something the
 * player should also see after the screen has closed, use {@link #toast}.
 */
public final class NoticeBar {
    /** How a notice reads: the colour of its edge and words. */
    public enum Tone { PLAIN, GOOD, WARNING, ERROR }

    private Component text;
    private Tone tone = Tone.PLAIN;
    private long until;

    public void say(Component text) {
        say(text, Tone.PLAIN);
    }

    /** Shows a notice; null takes the current one away. */
    public void say(Component text, Tone tone) {
        this.text = text;
        this.tone = tone;
        this.until = Util.getMillis() + Metrics.NOTICE_MS;
        if (text != null) {
            Minecraft.getInstance().getNarrator().saySystemNow(text);
        }
    }

    public boolean isShowing() {
        return text != null && Util.getMillis() < until;
    }

    private int colour(Palette palette) {
        return switch (tone) {
            case PLAIN -> palette.text;
            case GOOD -> palette.good;
            case WARNING -> palette.notice;
            case ERROR -> palette.error;
        };
    }

    /** Draws the notice centred between {@code left} and {@code right}, ending at {@code bottom}, over what is there. */
    public void extract(GuiGraphicsExtractor graphics, Palette palette, int left, int right, int bottom) {
        if (!isShowing()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        int textW = Math.min(font.width(text), right - left - 12);
        int h = font.split(text, textW).size() * Metrics.LINE + 7;
        int x = (left + right - textW) / 2;
        graphics.nextStratum();
        int edge = tone == Tone.PLAIN ? palette.panelEdge : Colours.shade(colour(palette), -0.25F);
        Surfaces.framed(graphics, x - 6, bottom - h, textW + 12, h, Colours.withAlpha(palette.panel, 0xFF), edge);
        graphics.textWithWordWrap(font, text, x, bottom - h + 4, textW, colour(palette), false);
    }

    /** A toast in the game's own style at the top right, which stays when the screen closes. */
    public static void toast(Component title, Component text) {
        SystemToast.add(Minecraft.getInstance().gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, text);
    }
}
