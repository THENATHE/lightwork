package com.thenathe.lightwork.engine.charts;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.InputType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The mouse cursor in play, without a screen: it points at the debug charts and the camera stands still, while the keyboard
 * does what it always does. The game knows this state itself, as a window that hasn't taken the mouse yet. So it is only asked
 * to let go and later to take the mouse again, and whatever else makes it take the mouse or open a screen ends this as well.
 */
public final class FreeCursor {
    private static boolean isFree;
    /** To end as soon as the window has the keyboard again, as the game doesn't take the mouse before that. */
    private static boolean isEnding;

    private FreeCursor() {
    }

    public static boolean isFree() {
        Minecraft client = Minecraft.getInstance();
        return isFree && client.gui.screen() == null && !client.mouseHandler.isMouseGrabbed();
    }

    static void toggle() {
        if (isFree()) {
            giveBack();
        } else if (mayBeFree()) {
            isFree = true;
            isEnding = false;
            Minecraft client = Minecraft.getInstance();
            letGoOfButtons(client);
            client.mouseHandler.releaseMouse();
            // the cursor stays hidden after a menu that was steered by keys
            client.setLastInputType(InputType.MOUSE);
        }
    }

    /** Returns whether there was anything to give back. */
    public static boolean giveBack() {
        if (!isFree()) {
            return false;
        }
        isFree = false;
        Minecraft.getInstance().mouseHandler.grabMouse();
        return true;
    }

    /** Called once a tick. */
    static void endIfOver() {
        Minecraft client = Minecraft.getInstance();
        if (!isFree() || client.level == null) {
            isFree = false;
            return;
        }
        boolean hasFocus = client.isWindowActive();
        isEnding |= !hasFocus || !mayBeFree();
        if (isEnding && hasFocus) {
            giveBack();
        }
    }

    private static boolean mayBeFree() {
        Minecraft client = Minecraft.getInstance();
        return ChartRows.CHART_CONTROLS.isActive() && client.level != null && client.gui.screen() == null && client.debugEntries.isOverlayVisible()
                && client.getDebugOverlay().showDebugScreen();
    }

    /** A button that is held down would go on using what is in the hand. */
    private static void letGoOfButtons(Minecraft client) {
        for (KeyMapping key : new KeyMapping[] {client.options.keyAttack, client.options.keyUse, client.options.keyPickItem}) {
            InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
            if (bound.getType() == InputConstants.Type.MOUSE) {
                KeyMapping.set(bound, false);
            }
        }
    }
}
