package com.thenathe.lightwork.gui;

import com.thenathe.lightwork.config.LightingPlan;
import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import com.thenathe.lightwork.config.OptionValues;
import com.thenathe.lightwork.engine.vulkan.SafeStart;
import com.thenathe.lightwork.engine.vulkan.StartWatch;
import com.thenathe.lightwork.gui.widget.PanelButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Over the title screen of a safe start after one that died ({@link SafeStart}): what happened, what is different now, and
 * whether the next start is a normal one. Escape leaves that open, and it is asked again next time.
 */
public final class SafeStartScreen extends Screen {
    private static final int PAD = 10;
    private static final int LINE = 10;
    private static final int BUTTON_H = 20;

    private final Screen parent;
    private final StartWatch watch;
    private List<FormattedCharSequence> text = List.of();
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;

    public SafeStartScreen(Screen parent, StartWatch watch) {
        super(Component.translatable("lightwork.safe_start.title"));
        this.parent = parent;
        this.watch = watch;
    }

    static List<Component> paragraphs(StartWatch watch, LightingMode chosen) {
        String stage = watch.failedStage() == StartWatch.Stage.LOADING ? "loading" : "device";
        return List.of(
                Component.translatable("lightwork.safe_start.what." + stage),
                Component.translatable("lightwork.safe_start.now", LightworkOptions.LIGHTING_MODE.choiceLabel(chosen)),
                Component.translatable("lightwork.safe_start.how"),
                Component.translatable("lightwork.safe_start.report"));
    }

    @Override
    protected void init() {
        panelW = Math.min(420, width - 16);
        int innerW = panelW - 2 * PAD;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component paragraph : paragraphs(watch, LightingPlan.chosenMode(OptionValues.LIVE))) {
            if (!lines.isEmpty()) {
                lines.add(FormattedCharSequence.EMPTY);
            }
            lines.addAll(font.split(paragraph, innerW));
        }
        text = lines;
        panelH = PAD + LINE + 6 + text.size() * LINE + 10 + BUTTON_H + PAD;
        panelX = (width - panelW) / 2;
        panelY = Math.max(4, (height - panelH) / 2);
        int buttonY = panelY + panelH - PAD - BUTTON_H;
        int buttonW = (innerW - 4) / 2;
        addRenderableWidget(new PanelButton(panelX + PAD, buttonY, buttonW, BUTTON_H, Component.translatable("lightwork.safe_start.normal"),
                () -> close(watch::startNormallyNext)));
        addRenderableWidget(new PanelButton(panelX + PAD + innerW - buttonW, buttonY, buttonW, BUTTON_H, Component.translatable("lightwork.safe_start.stay"),
                () -> close(watch::staySafe)));
    }

    private void close(Runnable choice) {
        choice.run();
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        graphics.fill(0, 0, width, height, Theme.WORLD_DIM_DOCKED);
        Surfaces.panel(graphics, panelX, panelY, panelW, panelH);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int x = panelX + PAD;
        int y = panelY + PAD;
        graphics.text(font, title, x, y, Theme.TITLE, true);
        y += LINE + 6;
        for (FormattedCharSequence line : text) {
            graphics.text(font, line, x, y, Theme.TEXT, false);
            y += LINE;
        }
    }

    /** For QA: whether the panel lies wholly inside the window. */
    public boolean fitsWindow() {
        return panelX >= 0 && panelY >= 0 && panelX + panelW <= width && panelY + panelH <= height;
    }
}
