package com.thenathe.litelights.render.pipeline;

import com.thenathe.headroom.client.PackedGlyphs;
import com.thenathe.headroom.client.StartupRows;
import com.thenathe.headroom.client.TextureCap;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Loads the game's resources again for settings that are read while they load. One changed in a menu has them loaded once
 * the player is back in the game or at the title or pause screen, a single time for however many were changed, and not at
 * all if everything in use was loaded with what the settings say by then. Changes made in code (QA resetting options) wait
 * for the next reload.
 */
public final class MenuReload {
    private static final MenuReload INSTANCE = new MenuReload();

    private final List<BooleanSupplier> outdated = new CopyOnWriteArrayList<>();
    private boolean changedInMenus;

    MenuReload() {
    }

    public static void registerEvents() {
        INSTANCE.watch(TextureCap::isOutdated);
        StartupRows.TEXTURE_CAP.setting().onChange(MenuReload::changed);
        StartupRows.TEXTURE_SIZE.onChange(MenuReload::changed);
        INSTANCE.watch(PackedGlyphs::isOutdated);
        StartupRows.PACKED_UNIFONT.setting().onChange(MenuReload::changed);
        INSTANCE.watch(ReloadDefines::isOutdated);
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::onTick);
    }

    /** A setting that loading reads was changed. */
    public static void changed() {
        INSTANCE.changed(Minecraft.getInstance().gui.screen() != null);
    }

    /** {@code isOutdated} says whether something in use was loaded with another value than its setting has now. */
    void watch(BooleanSupplier isOutdated) {
        outdated.add(isOutdated);
    }

    void changed(boolean isInMenu) {
        changedInMenus |= isInMenu;
    }

    /** Whether to reload now, which is the answer once. {@code isResting}: every settings screen has closed. */
    boolean takeReload(boolean isResting, boolean isLoading) {
        if (!changedInMenus || !isResting || isLoading) {
            return false;
        }
        changedInMenus = false;
        return outdated.stream().anyMatch(BooleanSupplier::getAsBoolean);
    }

    private void onTick(Minecraft minecraft) {
        if (VulkanOnly.switchedOff() || !takeReload(isResting(minecraft.gui.screen()), minecraft.gui.overlay() != null)) {
            return;
        }
        SystemToast.addOrUpdate(minecraft.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
            Component.translatable("litelights.toast.reloading"), null);
        minecraft.reloadResourcePacks();
    }

    private static boolean isResting(@Nullable Screen screen) {
        return screen == null || screen instanceof PauseScreen || screen instanceof TitleScreen;
    }
}
