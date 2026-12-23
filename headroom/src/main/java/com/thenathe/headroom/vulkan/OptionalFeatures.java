package com.thenathe.headroom.vulkan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanUtils;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import com.thenathe.headroom.mixin.vulkan.FrontendGpuDeviceAccessor;
import com.thenathe.headroom.mixin.vulkan.VulkanDeviceAccessor;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Vulkan extensions and features the game doesn't ask for itself, such as those for ray tracing, and whether the running
 * game has them. That is decided only by what the device offered and the game enabled. A device without them still starts
 * the game.
 *
 * <p>The game asks for features once, when it makes its device, so {@link #register} has to come before that. A client
 * entrypoint is early enough.
 *
 * <p>For tests there are two system properties for each, with the prefix given to the constructor: {@code <prefix>.disable}
 * leaves the device exactly as the game creates it, and {@code <prefix>.simulateMissing} asks for an extension no device
 * has, which takes the same path as a graphics card without the features.
 */
public final class OptionalFeatures {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final List<OptionalFeatures> REGISTERED = new CopyOnWriteArrayList<>();

    private final String user;
    private final BooleanSupplier isWanted;
    private final boolean isDisabled;
    private final String disableProperty;
    private final boolean simulateMissing;
    private final Supplier<FeatureSet> features;

    /** The device is made only once, with or without the features. */
    private boolean isRequested;
    private @Nullable FeatureSet featureSet;
    private @Nullable VulkanDevice device;
    private @Nullable String unavailableReason;
    private boolean needsRestart;

    /**
     * {@code user} is what needs the features, such as "ray tracing". {@code isWanted} is asked when the device is made: some
     * drivers could have trouble with the features, so only those who use them should get them. {@code features} is only made
     * when a Vulkan device is, so nothing of Vulkan is loaded without one.
     */
    public OptionalFeatures(String user, String propertyPrefix, Supplier<FeatureSet> features, BooleanSupplier isWanted) {
        this.user = user;
        this.isWanted = isWanted;
        this.disableProperty = propertyPrefix + ".disable";
        this.isDisabled = Boolean.getBoolean(disableProperty);
        this.simulateMissing = Boolean.getBoolean(propertyPrefix + ".simulateMissing");
        this.features = features;
    }

    private static FeatureSet withMissingExtension(FeatureSet features) {
        Set<String> extensions = new HashSet<>(features.extensions());
        extensions.add("VK_HEADROOM_not_a_real_extension");
        return new FeatureSet(features.name(), extensions, features.features());
    }

    public void register() {
        if (!REGISTERED.contains(this)) {
            REGISTERED.add(this);
        }
    }

    /** What to add to the game's own optional features. Called when it puts together what it asks the device for. */
    public static Set<FeatureSet> request() {
        Set<FeatureSet> sets = new HashSet<>();
        for (OptionalFeatures features : REGISTERED) {
            features.isRequested = !features.isDisabled && features.isWanted.getAsBoolean();
            if (features.isRequested) {
                sets.add(features.featureSet());
            }
        }
        return sets;
    }

    public synchronized FeatureSet featureSet() {
        if (featureSet == null) {
            featureSet = simulateMissing ? withMissingExtension(features.get()) : features.get();
        }
        return featureSet;
    }

    /** The answer for the running game. Needs the graphics device, so call it from the render thread once the game has started. */
    public boolean isAvailable() {
        detect();
        return device != null;
    }

    /** Whether this device was made with them. On any thread, also before the game knows the device as its own. */
    public boolean areOn(VulkanDevice device) {
        return ((VulkanDeviceAccessor) device).getEnabledFeatures().contains(featureSet());
    }

    /** Why {@link #isAvailable()} is false, or null when it is true. */
    public @Nullable String unavailableReason() {
        detect();
        return unavailableReason;
    }

    /** Whether the device has the features, but was made without them because they were not wanted then. */
    public boolean needsRestart() {
        detect();
        return needsRestart;
    }

    public VulkanDevice device() {
        if (!isAvailable()) {
            throw new IllegalStateException("The features for " + user + " are not available: " + unavailableReason);
        }
        return device;
    }

    /** For the log: which device it is and what was turned on for it. */
    public String describeDevice() {
        var info = RenderSystem.getDevice().getDeviceInfo();
        return "%s (%s, %s), with %s".formatted(info.name(), info.type(), info.driverInfo(), String.join(", ", new TreeSet<>(featureSet().extensions())));
    }

    private void detect() {
        if (device == null && unavailableReason == null) {
            try {
                lookUpDevice();
            } catch (LinkageError | ClassCastException exception) {
                // the classes behind the graphics API are not a stable interface, an update of the game can change them
                unavailableReason = "this version of the game is not supported: " + exception;
            }
        }
    }

    private void lookUpDevice() {
        if (isDisabled) {
            unavailableReason = "turned off with " + disableProperty;
        } else if (!(RenderSystem.getDevice() instanceof FrontendGpuDevice frontend)) {
            unavailableReason = "unknown graphics device " + RenderSystem.getDevice().getClass().getName();
        } else if (!((Object) frontend instanceof FrontendGpuDeviceAccessor accessor)) {
            // a mistake in the build and nothing a player could run into, so it may be loud
            unavailableReason = "headroom-vulkan.mixins.json was not loaded";
            LOGGER.error("No Vulkan features could be asked for, {}", unavailableReason);
        } else if (!(accessor.getBackend() instanceof VulkanDevice vulkan)) {
            unavailableReason = "the game is running on " + frontend.getDeviceInfo().backendName() + ", not Vulkan";
        } else if (!areOn(vulkan)) {
            unavailableReason = describeMissing(vulkan);
        } else {
            device = vulkan;
        }
    }

    private String describeMissing(VulkanDevice vulkan) {
        var physicalDevice = vulkan.vkDevice().getPhysicalDevice();
        try {
            Set<String> missingExtensions = featureSet().unsupportedExtensions(VulkanUtils.enumerateExtensions(physicalDevice));
            if (!missingExtensions.isEmpty()) {
                return "the graphics driver does not offer " + String.join(", ", new TreeSet<>(missingExtensions));
            }
        } catch (BackendCreationException exception) {
            return "the graphics driver's extensions could not be read: " + exception.getMessage();
        }
        Set<VulkanFeature> missingFeatures = featureSet().unsupportedFeatures(physicalDevice);
        if (!missingFeatures.isEmpty()) {
            return "the graphics driver does not support " + missingFeatures;
        }
        if (!isRequested) {
            needsRestart = true;
            return "it was off when the game started, and needs a restart to be turned on";
        }
        return "the game did not enable the features for " + user;
    }
}
