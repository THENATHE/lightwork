# Vulkan only

Vibrancy ran on both of the game's graphics backends up to 0.3.1. LiteLights draws on Vulkan only on Minecraft 26.4, and as a part of it Vibrancy now does the same. On OpenGL the whole mod switches itself off and the game looks as it does without it. The older records in this folder still describe runs on OpenGL. They are left as they were written.

## On OpenGL

| What | Where |
|---|---|
| Every mixin handler asks `VulkanOnly` first and then does what the game would do | `mixin/`, `ambient/mixin/`, `rt/mixin/` |
| Render events, ticks, resource listeners and the lines on the debug screen do nothing | `Vibrancy.java`, `VibrancyDebugInfo.java` |
| No light files are read, no atlases are made, no thread is started | Follows from the above |
| `vibrancy_vulkanized.json` is read but never written, and neither is `lightwork.json` | core's `ConfigFile.save` |
| F7 opens the screen that says why, the same as LiteLights' settings | `VibrancyConfig.java`, `VulkanOnly.explanation` |
| One line in the log and one toast on the title screen, for the whole mod | LiteLights' `VulkanOnlyNotice` |

Headroom's `VulkanFeatureSetsMixin`, through which ray tracing asks for its extensions, has no such check. The game calls it while it makes a Vulkan device, so it is never reached on OpenGL, and the backend isn't known yet at that moment.

The backend is known once the graphics device exists. What runs earlier, such as reading the config file and registering listeners, still happens.

## Removed

In a commit of its own, so that it can be taken back:

| Removed | Why it can't be needed on Vulkan |
|---|---|
| The draw modes `SEPARATE` and `SINGLE` | The game's Vulkan device never offers separate multi draws. It always has indirect draws, which it requires to start |
| `include/clip_space.glsl` | Clip space always goes from 0 to 1 |
| Checks for indirect draws and persistent mapping in `DeviceTier` | The Vulkan device always reports both |
| The text "Needs the Vulkan graphics backend" and the check behind it | Nothing can show it any more |
| "The game is running on OpenGL" as a reason for no ray tracing | The same |
| `--gpu-display` in `qa/run_client.py` | It gave OpenGL the graphics card. `--api opengl` stays for the scenario `stand-down` |

Kept, because devices with Vulkan can need them:

- `INDIRECT` draws, for drivers without `VK_EXT_multi_draw`.
- Shadow maps as the fallback for ray tracing, and the two versions of the block light shader.
- The limits for texture sizes and for draws per call.

## Checking it

`qa/run_client.py <label> stand-down --api opengl` starts with every effect turned on in a config file written by hand. It looks for light files, atlases, lights, rays and threads, presses F7, reloads resources and changes a setting. Both config files have to be the same bytes afterwards. LiteLights' `MixinAudit` lists any handler that doesn't ask `VulkanOnly`.
