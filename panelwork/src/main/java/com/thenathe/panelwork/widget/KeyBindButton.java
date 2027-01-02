package com.thenathe.panelwork.widget;

import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.panelwork.draw.Surfaces;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Shows the key something is bound to. A press makes it listen: the next key or mouse button becomes the binding,
 * and Escape clears it. While it listens it is amber and says so.
 *
 * <p>Only one listens at a time, and the screen has to hand it the next input before anything else:
 * {@link com.thenathe.panelwork.screen.KitScreen} does; another screen calls {@link #takeKey} and
 * {@link #takeMouse} first in its own {@code keyPressed} and {@code mouseClicked}.
 */
public class KeyBindButton extends PlateButton {
    private static KeyBindButton listening;

    private final Supplier<Component> keyName;
    private final Consumer<InputConstants.Key> bind;

    /**
     * @param name    what the key does, for the narrator
     * @param keyName the words for the key it is bound to now
     * @param bind    takes the new key; {@link InputConstants#UNKNOWN} means none
     */
    public KeyBindButton(int w, int h, Component name, Supplier<Component> keyName, Consumer<InputConstants.Key> bind) {
        super(0, 0, w, h, name, () -> { });
        this.keyName = keyName;
        this.bind = bind;
        chosenWhen(this::isListening);
    }

    /** A button for one of the game's own key bindings, saved with the game's options. */
    public static KeyBindButton of(int w, int h, KeyMapping mapping) {
        return new KeyBindButton(w, h, Component.translatable(mapping.getName()), mapping::getTranslatedKeyMessage, key -> {
            mapping.setKey(key);
            KeyMapping.resetMapping();
            Minecraft.getInstance().options.save();
        });
    }

    public boolean isListening() {
        return listening == this;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        listening = isListening() ? null : this;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused && isListening()) {
            listening = null;
        }
    }

    /** Gives a key to the button that listens. True when one did, and the key is used up. */
    public static boolean takeKey(KeyEvent event) {
        if (listening == null) {
            return false;
        }
        listening.bind.accept(event.key() == InputConstants.KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
        listening = null;
        return true;
    }

    /** Gives a mouse button to the button that listens. True when one did. */
    public static boolean takeMouse(MouseButtonEvent event) {
        if (listening == null) {
            return false;
        }
        listening.bind.accept(InputConstants.Type.MOUSE.getOrCreate(event.button()));
        listening = null;
        return true;
    }

    /** Stops any listening, as when the screen closes. */
    public static void stopListening() {
        listening = null;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        boolean hot = lit();
        boolean isListening = isListening();
        Surfaces.plate(graphics, getX(), getY(), width, height, face(hot, isListening));
        if (hot && !isListening) {
            Surfaces.outline(graphics, getX(), getY(), width, height, palette.accentDeep);
        }
        Component shown = isListening ? Component.translatable("panelwork.key.listening") : keyName.get();
        Component name = getMessage();
        setMessage(shown);
        drawLabel(graphics, textColour(hot, isListening), 0);
        setMessage(name);
    }

    @Override
    protected net.minecraft.network.chat.MutableComponent createNarrationMessage() {
        return Component.translatable("panelwork.narrate.value", getMessage(), keyName.get());
    }
}
