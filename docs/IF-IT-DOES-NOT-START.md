# If the game does not start

For a game that freezes, closes or crashes with Lightwork before the title screen.

## First

1. **Start it once more.** If the last start ended before the title screen, Lightwork notices and starts safely: with Vanilla lighting and without anything extra from the graphics card. The title screen says so and has a button that makes the next start a normal one. No setting is changed by it. If the last start ended before the first picture, ray tracing alone is left out first, and the start after that is a safe one if it wasn't enough.
2. **Update the graphics driver,** then choose "Start normally next" on the title screen, or under Safe start on the General page of Lightwork's settings.
3. **Start safely by hand** with the switch below, if the game never gets to the point where it notices.

## Switches

They go into the launcher's Java arguments (JVM arguments), each for as long as it stands there. None changes a setting.

| Switch | What it does |
|---|---|
| `-Dlightwork.safe=true` | A safe start: Vanilla lighting without shadows, and everything below but the last row is off. No shader from an earlier start is used, and none is prepared while a world loads. **Try this one first** |
| `-Dlightwork.lighting.rt.disable=true` | The graphics card isn't asked for ray tracing |
| `-Dlightwork.gridrays.disable=true` | No grid rays, and so no shadows from them |
| `-Dlightwork.engine.pose.disable=true` | Mobs' models are never worked out on the graphics card |
| `-Dlightwork.hdr.metadata.disable=true` | The display isn't told about HDR brightness |
| `-Dlightwork.engine.off=client.kept_shaders` | Shaders from earlier starts aren't used. `-Dlightwork.engine.off=*` turns every optimization off |
| `-Dlightwork.off=general.shader_loop_caps` | Shaders are built without the limits that keep a loop from running on when its data arrives corrupted. Those limits change no picture and are always on: only for a driver that can't build the shaders with them. Without them such data can freeze the game. It had a row on the General page until 2.2.0. A safe start leaves the limits on |

If the game starts with the first one, try the others one at a time without it: the one that helps names the part that is at fault. If it doesn't start with the first one either, add `-Dlightwork.engine.off=*`; and if that doesn't help, the cause is most likely elsewhere, which taking Lightwork out of the mods folder settles.

## What to send

- `logs/latest.log`, taken **right after the start that failed.** The next start moves it to a file ending in `.log.gz` in the same folder, so after a safe start the newest of those is the one that matters.
- The newest file in `crash-reports`, and `hs_err_pid....log` from the game's folder, if there are any.
- `config/lightwork-start.json` and `config/lightwork-ray-tracing-start.json`, if they are there.
- The other mods, and the launcher.

Useful lines in the log, all starting with "Lightwork:":

- `version ...`: Lightwork, the system and Java. If it isn't there, the game stopped before any mod ran.
- `making the graphics device on ..., with ...`: the card, its driver and what Lightwork asks of it, written before the driver is asked. If it is the last one, the driver stopped there.
- `still building ... after 3 s`: a shader the driver is stuck in, or slow with.
- `building ...`: each shader before it is built. Only in the start after a failed one, whose last such line names where it stopped. So the log of a **second** failed start says the most: choose "Start normally next" once, and send the log of that one.
