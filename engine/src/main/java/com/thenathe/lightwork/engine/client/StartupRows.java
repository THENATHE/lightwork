package com.thenathe.lightwork.engine.client;

import com.sun.management.OperatingSystemMXBean;
import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.StandDown;
import java.lang.management.ManagementFactory;

/** What the client does while it starts and loads, and what it keeps in memory afterwards. */
public final class StartupRows {
    /** Computers with less than this start with savings of memory that cost a little time. */
    private static final long LITTLE_MEMORY = 9L << 30;

    /** The one row for how shaders are prepared. */
    public static final Optimization KEPT_SHADERS = Optimization.automatic("client.kept_shaders")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("client.KeptShadersMixin")
            .build();
    public static final Optimization LAZY_SHADERS = Optimization.automatic("client.lazy_shaders")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.PipelineUseMixin", "client.PrecompiledPipelinesMixin", "client.RenderPipelineMixin")
            .partOf(KEPT_SHADERS)
            .build();
    /** Core gets the shaders that the last worlds needed ready while the next one loads. */
    public static final Optimization EARLY_SHADERS = Optimization.onOff("client.early_shaders", true)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .partOf(KEPT_SHADERS)
            .build();
    public static final Optimization IDLE_SHADER_COMPILER = (hasLittleMemory()
            ? Optimization.automatic("client.idle_shader_compiler") : Optimization.automaticButOff("client.idle_shader_compiler"))
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.ShaderCompilerMixin")
            .build();
    public static final Optimization LATE_MODELS = Optimization.automatic("client.late_models")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(StandDown.to("modernfix", "ModernFix"), ClientRows.AFTERBURNER)
            .mixins("client.ModelManagerMixin", "client.PacksClosingMixin", "client.LevelModelsMixin")
            .build();
    public static final Optimization WORLD_OPENING = Optimization.onOff("client.world_opening", false)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("client.LevelLoadTrackerMixin")
            .build();
    public static final Optimization MIPMAPS = Optimization.automatic("client.mipmaps")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.AtlasMipmapsMixin", "client.MipmapCoverageMixin")
            .alwaysOn()
            .build();
    public static final Optimization PACKED_UNIFONT = Optimization.automatic("client.packed_unifont")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.UnihexFontMixin", "client.UnihexGlyphMixin")
            .alwaysOn()
            .build();
    public static final Optimization GPU_IDLE_MEMORY = Optimization.onOff("client.gpu_idle_memory", true)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.TextureEntryMixin", "client.TextureManagerMixin", "client.TextureViewMixin", "client.CubeMapMixin")
            .build();
    public static final Optimization SPRITE_PIXELS_FREED = Optimization.onOff("client.sprite_pixels_freed", false)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .mixins("client.AtlasUploadMixin", "client.NativeImageMixin", "client.SpriteImagesAccessor")
            .build();
    public static final Setting<TextureSize> TEXTURE_SIZE = Setting.choice("client.texture_cap.size", TextureSize.PIXELS_64);
    public static final Optimization TEXTURE_CAP = Optimization.automaticButOff("client.texture_cap")
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .with(TEXTURE_SIZE)
            .mixins("client.SpriteSizeMixin")
            .readyWhileOff()
            .build();
    public static final Optimization MEMORY_TRIM = Optimization.automatic("client.memory_trim")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .alwaysOn()
            .build();
    public static final Optimization LOADING_SCREEN_CAP = Optimization.automatic("client.loading_screen_cap")
            .in(OptimizationGroup.RENDERING)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.LoadingLimitMixin")
            .alwaysOn()
            .build();
    /** The game's workers come after the frame, but not while resources are loaded (WorkerThreads). */
    public static final Optimization WORKER_PRIORITY = Optimization.automatic("client.worker_priority")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.WorkerThreadsMixin", "client.WorkerThreadsLoadingMixin")
            .alwaysOn()
            .build();
    public static final Optimization SERVER_LIST = Optimization.automatic("client.server_list")
            .in(OptimizationGroup.WORLD_AND_MEMORY)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.ServerPingerMixin")
            .alwaysOn()
            .build();
    public static final Optimization GPU_HINT = Optimization.automatic("client.gpu_hint")
            .in(OptimizationGroup.RENDERING)
            .givesWay(ClientRows.AFTERBURNER)
            .mixins("client.GraphicsCardMixin")
            .alwaysOn()
            .build();

    private StartupRows() {
    }

    private static boolean hasLittleMemory() {
        return ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean system && system.getTotalMemorySize() < LITTLE_MEMORY;
    }

    public static void register(EngineCore core) {
        core.register(KEPT_SHADERS, LAZY_SHADERS, EARLY_SHADERS, IDLE_SHADER_COMPILER, MIPMAPS, PACKED_UNIFONT, TEXTURE_CAP, MEMORY_TRIM, LOADING_SCREEN_CAP, WORKER_PRIORITY,
                SERVER_LIST, GPU_HINT);
        core.register(LATE_MODELS, WORLD_OPENING, GPU_IDLE_MEMORY, SPRITE_PIXELS_FREED);
    }
}
