package com.thenathe.lightwork.gui.widget;

import net.minecraft.network.chat.Component;

/** For actions that can't be undone: the first click arms it, a second within four seconds acts. */
public final class ArmedButton extends PanelButton {
    public ArmedButton(int x, int y, int w, int h, Component label, Runnable action) {
        super(x, y, w, h, label, action);
        twoClicks(Component.translatable("lightwork.confirm"));
    }
}
