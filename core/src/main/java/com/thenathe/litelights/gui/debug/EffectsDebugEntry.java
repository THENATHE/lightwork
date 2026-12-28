package com.thenathe.litelights.gui.debug;

import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.LightReport;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.config.BoolOption;
import com.thenathe.litelights.config.LiteLightsConfig;
import com.thenathe.litelights.config.OptionValues;
import java.util.List;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugColumn;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugGroups;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/**
 * Lightwork's own entry on the debug screen (F3), which says how its effects are really drawn right now. It is on until the
 * player turns it off in the game's list of debug options, see DebugScreenEntryListMixin. Nothing is worked out while it isn't shown.
 */
public final class EffectsDebugEntry implements DebugScreenEntry {
    /** That list only shows the path of an id, and is searched by it. */
    public static final ResourceKey<DebugScreenEntry> KEY = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY,
        Identifier.fromNamespaceAndPath(LiteLightsClient.MOD_ID, "lightwork_effects"));

    private static final int ACCENT = 0xFFC45A;
    /** As the game has what it calls the value of a fact. */
    private static final int VALUE_COLOUR = 0xFFFFFF;
    public static final DebugGroup GROUP = DebugGroup.Builder.titled(Component.translatable("litelights.debug.title"))
        .withAccentColor(ACCENT).withPreferredColumn(DebugColumn.Side.RIGHT).build();

    /** Nobody reads faster, and reading all of it again took a part of every frame while the debug screen was open. */
    private static final long NANOS_BETWEEN_READS = 100_000_000L;

    private List<EffectLines.Line> lines = List.of();
    private @Nullable Level readIn;
    private long lastRead;

    private EffectsDebugEntry() {
    }

    public static void register() {
        Registry.register(BuiltInClientRegistries.DEBUG_SCREEN_ENTRY, KEY, new EffectsDebugEntry());
    }

    @Override
    public void display(DebugScreenDisplayer displayer, @Nullable Level level, @Nullable LevelChunk clientChunk, @Nullable LevelChunk serverChunk) {
        placeBelowPerformanceImpactors(displayer);
        if (VulkanOnly.switchedOff()) {
            displayer.addToGroup(GROUP, Component.translatable("litelights.debug.needs_vulkan").getString());
            return;
        }
        long now = System.nanoTime();
        if (lines.isEmpty() || level != readIn || now - lastRead >= NANOS_BETWEEN_READS) {
            lines = EffectLines.of(OptionValues.LIVE, DrawnEffects.read(level), LightReport.current(), farTerrainChosen());
            readIn = level;
            lastRead = now;
        }
        for (EffectLines.Line line : lines) {
            displayer.addFactToGroup(GROUP, line.name().getString(), fact -> fact.text(Component.empty().withColor(VALUE_COLOUR).append(line.value())));
        }
    }

    /** Groups are shown in the order they are first named, and this entry comes before all of the game's. Those left empty aren't shown. */
    private static void placeBelowPerformanceImpactors(DebugScreenDisplayer displayer) {
        displayer.addToGroup(DebugGroups.MEMORY, List.of());
        displayer.addToGroup(DebugGroups.SYSTEM_SPECS, List.of());
        displayer.addToGroup(DebugGroups.PERFORMANCE_IMPACTORS, List.of());
    }

    /** Also with less debug info, as none of it says anything about the world. */
    @Override
    public boolean isAllowed(boolean reducedDebugInfo) {
        return true;
    }

    private static @Nullable Boolean farTerrainChosen() {
        return LiteLightsConfig.registry().get("far_terrain.enabled") instanceof BoolOption option ? option.get() && !option.isLeftToAnotherMod() : null;
    }
}
