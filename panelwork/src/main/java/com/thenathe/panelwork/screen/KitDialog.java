package com.thenathe.panelwork.screen;

import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.layout.DialogLayout;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.widget.PlateButton;
import com.thenathe.panelwork.widget.ScrollArea;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A notice or a question: a panel in the middle of the window with a heading, paragraphs and a row of buttons.
 * Text that is too tall for the window scrolls, and the buttons stay in view. Escape does what the dialog was
 * told is harmless, which is nothing but closing unless {@link #onEscape} says otherwise.
 *
 * <pre>{@code
 * minecraft.gui.setScreen(KitDialog.confirm(this, Flavour.FIELD, Component.literal("Remove this sign?"),
 *         Component.literal("Travellers can no longer come here."), Component.literal("Remove"), this::remove));
 * }</pre>
 */
public class KitDialog extends Screen {
    private record Choice(Component words, Runnable action, boolean chosen, boolean twoClicks) {
    }

    private final Screen parent;
    private final Palette palette;
    private final List<Component> paragraphs = new ArrayList<>();
    private final List<Choice> choices = new ArrayList<>();
    private final ScrollArea scrollArea = new ScrollArea();
    private int mostW = 420;
    private Runnable onEscape = () -> { };
    private DialogLayout layout;
    private List<FormattedCharSequence> lines = List.of();

    public KitDialog(Screen parent, Flavour flavour, Component title) {
        super(title);
        this.parent = parent;
        this.palette = flavour.palette();
    }

    /** A question with two answers: the one given, in amber, and Cancel. Either way the parent comes back. */
    public static KitDialog confirm(Screen parent, Flavour flavour, Component title, Component question, Component yes, Runnable onYes) {
        return new KitDialog(parent, flavour, title).paragraph(question).chosenButton(yes, onYes).button(CommonComponents.GUI_CANCEL, () -> { });
    }

    /** A notice with one button. */
    public static KitDialog notice(Screen parent, Flavour flavour, Component title, Component text) {
        return new KitDialog(parent, flavour, title).paragraph(text).button(CommonComponents.GUI_DONE, () -> { });
    }

    public KitDialog paragraph(Component text) {
        paragraphs.add(text);
        return this;
    }

    /** A button that runs its action and goes back to the parent screen. */
    public KitDialog button(Component words, Runnable action) {
        choices.add(new Choice(words, action, false, false));
        return this;
    }

    /** The answer most people should take, in the accent colour. */
    public KitDialog chosenButton(Component words, Runnable action) {
        choices.add(new Choice(words, action, true, false));
        return this;
    }

    /** An answer that can't be undone, which takes two clicks. */
    public KitDialog twoClickButton(Component words, Runnable action) {
        choices.add(new Choice(words, action, false, true));
        return this;
    }

    public KitDialog mostWidth(int mostW) {
        this.mostW = mostW;
        return this;
    }

    /** What Escape does before the dialog closes: the same as its harmless button. */
    public KitDialog onEscape(Runnable onEscape) {
        this.onEscape = onEscape;
        return this;
    }

    @Override
    protected void init() {
        int textW = DialogLayout.width(width, mostW) - 2 * DialogLayout.PAD - 6;
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (int i = 0; i < paragraphs.size(); i++) {
            if (i > 0) {
                wrapped.add(FormattedCharSequence.EMPTY);
            }
            wrapped.addAll(font.split(paragraphs.get(i), textW));
        }
        lines = wrapped;
        layout = DialogLayout.of(width, height, mostW, lines.size(), !choices.isEmpty());
        int[][] places = layout.buttons(choices.size());
        for (int i = 0; i < choices.size(); i++) {
            Choice choice = choices.get(i);
            PlateButton button = new PlateButton(places[i][0], layout.buttonY(), places[i][1], DialogLayout.BUTTON_H, choice.words(), () -> {
                minecraft.gui.setScreen(parent);
                choice.action().run();
            });
            button.usePalette(palette);
            if (choice.chosen()) {
                button.chosenWhen(() -> true);
            }
            if (choice.twoClicks()) {
                button.twoClicks(Component.translatable("panelwork.confirm"));
            }
            addRenderableWidget(button);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        graphics.fill(0, 0, width, height, palette.worldDimDocked);
        Surfaces.panel(graphics, palette, layout.x(), layout.y(), layout.w(), layout.h());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int x = layout.x() + DialogLayout.PAD;
        graphics.text(font, title, x, layout.y() + DialogLayout.PAD, palette.title, true);
        scrollArea.place(x, layout.textY(), layout.inner(), layout.textH(), lines.size() * DialogLayout.LINE);
        graphics.enableScissor(x, layout.textY(), x + layout.inner(), layout.textY() + layout.textH());
        int y = layout.textY() - scrollArea.scroll();
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, x, y, palette.text, false);
            y += DialogLayout.LINE;
        }
        graphics.disableScissor();
        scrollArea.drawBar(graphics, palette);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return scrollArea.mousePressed(event.x(), event.y()) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return scrollArea.mouseDragged(event.y()) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return scrollArea.mouseReleased() || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scrollArea.scrollByNotches(vertical);
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
        onEscape.run();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
