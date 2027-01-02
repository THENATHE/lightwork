# Far terrain: structure rules, for authors of other mods

For a mod (or a data pack) that changes where structures generate on a server: another spacing, sets merged or emptied, structures removed, or a structure's biomes changed.

Lightwork's far terrain shows land and structures a player hasn't visited, worked out from the seed on the player's own computer. To put a village where the server will really build it, it needs the server's rules. It reads them itself. **In most cases you have nothing to do.**

## What you have to do

| When your mod changes the rules | What to do |
|---|---|
| In a data pack, or before `ServerLifecycleEvents.SERVER_STARTED` | Nothing |
| Later, while the server runs | Call the signal once, after your last change |

Put finished values in the server's registries (`worldgen/structure_set` and `worldgen/structure`). Lightwork reads those and nothing else: not your settings, and not your code. So:

- Use the game's own placement types with new numbers. A subclass, or a mixin into the placement check, can't be seen from the registries, and far structures would be in the wrong places.
- Keep to what the game's codecs accept: spacing 4096 at most and separation smaller than spacing. A placement the codec refuses can't be sent.
- On a dedicated server the game lists its usable structure sets when it makes a level. A set that was empty then doesn't begin to generate when you fill it later, though far terrain would show it. Changing the rules at server start avoids that.

### The signal

Lightwork puts one object in Fabric Loader's object share: key `lightwork:generation_rules_changed`, a `java.util.function.Consumer<MinecraftServer>`. You need no Lightwork jar to compile against and no version check. Up to 2.2.3 the key was `litelights:generation_rules_changed`. That one is still there and does the same, so a mod that should work with older versions too can keep to it.

```java
/** Tells Lightwork's far terrain, when it is here, that this server's structure rules have changed. */
@SuppressWarnings("unchecked")
private static void tellFarTerrain(MinecraftServer server) {
    Object changed = FabricLoader.getInstance().getObjectShare().get("lightwork:generation_rules_changed");
    if (changed instanceof Consumer<?> listener) {
        ((Consumer<MinecraftServer>) listener).accept(server);
    }
}
```

- Look the key up when you call it, not at start-up: mods start in any order.
- Call it on the server thread. It returns at once and never throws.
- Calling it when nothing changed is harmless. The rules are read again, found the same, and nothing is sent.
- It works in single player too, where the "server" is the one inside the game.

## What is carried

From a dedicated server with Lightwork on it, to players who have Lightwork and are given the seed (the `share` setting in `config/lightwork-seed-helper.json`). Nobody else is sent anything, because the rules hold the numbers that say where structures are.

They are sent once just before the seed, and again after a signal if they really changed. The channel is `lightwork:generation_rules` (`litelights:generation_rules` to and from versions up to 2.2.3, which Lightwork still speaks), and the packet is zipped JSON:

```json
{
  "format": 1,
  "hash": "9f2c...",
  "structure_sets": {
    "minecraft:villages": {
      "structures": [ { "structure": "minecraft:village_plains", "weight": 1 } ],
      "placement": { "type": "minecraft:random_spread", "salt": 10387312, "spacing": 51, "separation": 12 }
    }
  },
  "structure_biomes": {
    "minecraft:village_plains": [ "minecraft:plains", "minecraft:meadow" ]
  },
  "unreadable": []
}
```

- `structure_sets`: every structure set, as a data pack would hold it.
- `structure_biomes`: every structure and the biomes it may stand in, without tags.
- `unreadable`: sets and structures the server couldn't write.
- `hash`: a SHA-256 of the first two, so that two people can compare what they have. The client works its own out.

Structure templates aren't sent. Buildings come from the player's own copy of the mod or data pack.

## What best effort means

Versions never have to match. What can be understood is used, and anything else falls back to the player's own packs. Each thing left out is named in the player's log once a connection ("of the server's structure rules, left out: ...").

| What differs | What the player sees |
|---|---|
| Lightwork is missing on the server, or too old there | Far structures by the player's own packs, as before |
| The player's Lightwork is older than the server's | The same. The seed still arrives |
| Another `format` | Known parts are used, unknown ones ignored, and missing ones leave the player's own |
| The packet can't be read at all | The player's own packs |
| One set or structure can't be read | That one stays the player's own, and the rest follow the server |
| An unknown field | Ignored |
| An unknown placement type, or numbers the game refuses | The player's own placement, with the server's choice of structures |
| An exclusion zone naming a set the player lacks | Only the zone is dropped |
| A set the player lacks | Skipped |
| A set the server lacks | Nothing of it is shown |
| A structure the player lacks | It keeps its share of the choice, so everything else stands in the right place. Its own places stay empty |
| A biome the player lacks | Skipped. With none left, the structure isn't shown |
| The player's pack is another version | The server's places, with the player's own buildings |

Still not shown on far land, with or without the rules: strongholds, underground structures, and structures further out than 2 km (and nearer at lower Detail). The ground isn't shaped to a structure, so a far village may float a little or be partly buried. On a server, a building piece whose processors need the running world (`minecraft:capped`, as in vanilla's ocean ruins) is left out, and the rest of the structure stands.
