package com.thenathe.panelwork.list;

import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** In search results: the name of the tab the rows under it come from. */
public final class PageHeader extends ListEntry {
    private final Component name;

    public PageHeader(Component name) {
        this.name = name;
    }

    @Override
    public int height(Font font, int listW) {
        return 22;
    }

    @Override
    public void draw(Frame frame) {
        int y = frame.top() + frame.h() - 11;
        Component text = Component.literal(name.getString().toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD);
        frame.graphics().text(frame.font(), text, frame.x(), y, frame.palette().accent, false);
        frame.graphics().fill(frame.x() + frame.font().width(text) + 6, y + 3, frame.x() + frame.w(), y + 5, frame.palette().accentDeep);
    }

    @Override
    public boolean isGrouped() {
        return false;
    }
}
