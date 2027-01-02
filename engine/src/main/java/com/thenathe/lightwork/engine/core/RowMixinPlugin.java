package com.thenathe.lightwork.engine.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The plugin of every mixin config whose mixins belong to rows. A row that is off (unless it is made to be ready then), stands down or doesn't fit this version
 * of the game or of another mod patches nothing at all, and one that does gets all of its mixins.
 *
 * <p>{@code -Dlightwork.engine.strict=true}, for tests, stops the game over a row that doesn't fit.
 */
public final class RowMixinPlugin implements IMixinConfigPlugin {
    static final String MIXIN_ROOT = "com.thenathe.lightwork.engine.mixin.";
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");

    private final Set<String> applied = new HashSet<>();

    @Override
    public void onLoad(String mixinPackage) {
        EngineCore core = EngineCore.get();
        String folder = (mixinPackage + ".").substring(MIXIN_ROOT.length());
        for (Optimization row : core.rows()) {
            if (!row.needsPatches() || row.mixins().stream().noneMatch(mixin -> mixin.startsWith(folder))) {
                continue;
            }
            String problem = findProblem(core.mods(), row);
            if (problem == null) {
                applied.addAll(row.mixins());
                row.patched();
            } else if (Boolean.getBoolean("lightwork.engine.strict")) {
                throw new IllegalStateException(row.id() + ": " + problem);
            } else {
                row.fail(problem);
            }
        }
    }

    private static String findProblem(InstalledMods mods, Optimization row) {
        for (String mixin : row.mixins()) {
            String problem = MixinFit.findProblem(MIXIN_ROOT + mixin, mods::readClass);
            if (problem != null) {
                return problem;
            }
        }
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String mixin = mixinClassName.substring(MIXIN_ROOT.length());
        if (EngineCore.get().rowOfMixin(mixin) == null) {
            LOGGER.error("The mixin {} belongs to no row and is left out", mixin);
        }
        return applied.contains(mixin);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
