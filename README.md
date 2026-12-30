# Truly Bright API

Documentation and examples for the public API of [Truly Bright](https://www.curseforge.com/minecraft/mc-mods/truly-bright), the dynamic lighting mod. With it, your mod can make its items and entities glow, add light sources of its own, and tell Truly Bright about inventory slots it does not know.

- **API version:** 0.2.0, in every Truly Bright 1.0.0 jar
- **Package:** `dev.trulybright.api`
- **Mod ID:** `trulybright`
- **Side:** client only
- **Last updated:** December 2026

The API is the same on every loader and Minecraft version:

| Minecraft | Loaders | Java |
|-----------|---------|------|
| 1.20.1 | Forge, Fabric (the Fabric jar also runs on Quilt) | 17 |
| 1.21.1 | NeoForge, Forge, Fabric, Quilt | 21 |
| 26.1, 26.2, 26.3, 26.4 (and 26.4.1) | NeoForge, Forge, Fabric, Quilt | 25 |

No type in the API names a Minecraft class, so code that only uses the API works unchanged on all of them. The few places where Minecraft itself differs are listed under [Minecraft version differences](#minecraft-version-differences).

> **Used an earlier version of this page?** It described the internals of 0.1.0 (`BuiltinLuminance`, `LightSource`, `PointLightEntry`, `LightingEngine`). Those are not part of the API. See [Migrating from the 0.1.0 docs](#migrating-from-the-010-docs).

---

## Table of Contents

- [Quick Start](#quick-start)
- [Adding Truly Bright to Your Build](#adding-truly-bright-to-your-build)
- [Optional Dependency](#optional-dependency)
- [When and Where to Call the API](#when-and-where-to-call-the-api)
- [Items](#items)
- [Entities](#entities)
- [Entity Predicates](#entity-predicates)
- [Entity Context](#entity-context)
- [Light Behaviors](#light-behaviors)
- [Falloff Curves](#falloff-curves)
- [Inventory Scanners](#inventory-scanners)
- [JSON Definitions](#json-definitions)
- [Which Definition Wins](#which-definition-wins)
- [Reading Definitions Back](#reading-definitions-back)
- [Player Settings](#player-settings)
- [When Your Code Throws](#when-your-code-throws)
- [Minecraft Version Differences](#minecraft-version-differences)
- [What Is Not in the API](#what-is-not-in-the-api)
- [Built-in Lights](#built-in-lights)
- [Migrating from the 0.1.0 Docs](#migrating-from-the-010-docs)
- [Examples](#examples)
- [License](#license)

---

## Quick Start

Everything starts at `TrulyBrightAPI`. Each builder does nothing until you call `register()`.

```java
import dev.trulybright.api.EntityContext;
import dev.trulybright.api.TrulyBrightAPI;

// Glows at level 13 when held, dropped or in an item frame, and goes out under water.
TrulyBrightAPI.item("yourmod:copper_torch")
        .luminance(13)
        .waterSensitive(true)
        .register();

// An entity that always glows.
TrulyBrightAPI.entity("yourmod:ember_spirit")
        .luminance(11)
        .register();

// An entity that glows only under a condition.
TrulyBrightAPI.entity("yourmod:golem")
        .luminance(8)
        .when(ctx -> ctx.health() < 10)
        .register();
```

If your item is a block item whose block gives off light, you need none of this: without a definition, a block item glows as brightly as its block does when placed.

If fixed values are all you need, you can also ship [JSON files](#json-definitions) in your mod's assets and write no code at all.

---

## Adding Truly Bright to Your Build

The API classes are inside the mod jar. There is no separate API artifact in a public Maven repository, so compile against the mod jar through [CurseMaven](https://www.cursemaven.com/):

```kotlin
// build.gradle.kts
repositories {
    maven("https://www.cursemaven.com") {
        content { includeGroup("curse.maven") }
    }
}

dependencies {
    // truly-bright-<project ID>:<file ID>, here Forge 1.20.1
    compileOnly("curse.maven:truly-bright-1527377:10525830")
}
```

File IDs of the 1.0.0 jars:

| Minecraft | NeoForge | Forge | Fabric | Quilt |
|-----------|----------|-------|--------|-------|
| 1.20.1 | n/a | `10525830` | `10525831` | use Fabric |
| 1.21.1 | `10546794` | `10546791` | `10546770` | `10546785` |
| 26.1 | `10558478` | `10558474` | `10558469` | `10558462` |
| 26.2 | `10583647` | `10583643` | `10583638` | `10583640` |
| 26.3 | `10583669` | `10583667` | `10583653` | `10583660` |
| 26.4, 26.4.1 | `10586777` | `10586775` | `10586773` | `10586768` |

Plain `compileOnly` is enough to compile, on every toolchain, because the API names no Minecraft classes and so needs no remapping. To also have Truly Bright running in your development client, add it through your toolchain's configuration for mods, such as Loom's `modLocalRuntime`.

Use only `dev.trulybright.api` and `dev.trulybright.api.builders`. The jar also contains `dev.trulybright.core` and the loader packages; those are internal and change without notice. Do not bundle the API classes in your own jar.

---

## Optional Dependency

Keep every call to the API in one class, and touch that class only once you know that Truly Bright is installed. The JVM then never tries to load the missing API classes.

```java
// Fabric and Quilt, in your ClientModInitializer
if (FabricLoader.getInstance().isModLoaded("trulybright")) {
    TrulyBrightCompat.register();
}

// Forge and NeoForge, in your client setup
if (ModList.get().isLoaded("trulybright")) {
    TrulyBrightCompat.register();
}
```

[RegisterGlowingItems.java](Examples/RegisterGlowingItems.java) is such a class.

---

## When and Where to Call the API

- **When:** any time from your own mod's initialization on. It does not matter which mod starts first: what you register before Truly Bright is ready is kept and handed over once it is.
- **Thread:** any. Registering is safe from the parallel mod loading of Forge and NeoForge.
- **Side:** the client. Truly Bright has no server part, so register from client initialization.

The code you hand over (predicates, luminance functions, behaviors, scanners) is always called on the client thread, up to 20 times a second. Keep it quick, and do not change the world from it.

Nothing can be unregistered, except that a light behavior ends when its `isRemoved()` returns `true`.

IDs given without a namespace mean `minecraft:`. The exception is the type ID of a predicate, which is used exactly as you write it.

---

## Items

`TrulyBrightAPI.item(String itemId)` returns an `ItemBuilder`. The light applies when the item is held in either hand, dropped, in an item frame, or worn in an accessory slot that a [scanner](#inventory-scanners) covers.

| Method | Default | Meaning |
|--------|---------|---------|
| `luminance(double level)` | `0` | Light level, 0 to 15, fractions allowed. Throws `IllegalArgumentException` outside that range. |
| `waterSensitive(boolean v)` | `false` | Water puts it out: for a holder, when their eyes are under water; for a dropped or framed item, when it is in water. |
| `color(float red, float green, float blue)` | white | Tint, 0 to 1 per channel. See [Color](#color). |
| `dynamicLuminance(StackLuminanceFunction fn)` | none | Decide the level per stack. Replaces `luminance`. |
| `build()` | | Returns the `ItemLightDefinition` without registering it. |
| `register()` | | Builds and registers it. |

Registering an item again replaces your earlier registration. Built-in values can be replaced the same way; registering with `luminance(0)` makes an item dark.

### Light that depends on the stack

```java
TrulyBrightAPI.item("yourmod:battery_lamp")
        .dynamicLuminance(stack -> stack.boolTag("Lit", false)
                ? stack.intTag("Charge", 0) * 15 / 100
                : 0)
        .register();
```

`StackLuminanceFunction` is `int apply(ItemStackContext stack)`. Return 0 for no light; results outside 0 to 15 are clamped. It runs for each such stack nearby on every scan.

`ItemStackContext` offers:

| Method | Returns |
|--------|---------|
| `itemId()` | Registry ID of the item |
| `count()`, `isEmpty()` | Size of the stack, and whether it is empty |
| `hasTag(String key)` | Whether the stack's data has this key |
| `intTag(String key, int fallback)` | The number under this key |
| `stringTag(String key, String fallback)` | The text under this key |
| `boolTag(String key, boolean fallback)` | The boolean under this key |

The `fallback` is returned if the key is missing or has another type. Only top-level keys can be read. Which data this is depends on the Minecraft version: see [Minecraft version differences](#minecraft-version-differences).

---

## Entities

`TrulyBrightAPI.entity(String entityTypeId)` returns an `EntityBuilder`. It describes how an entity of that type glows by itself.

| Method | Default | Meaning |
|--------|---------|---------|
| `luminance(double level)` | `0` | Light level, 0 to 15. Throws `IllegalArgumentException` outside that range. |
| `color(float red, float green, float blue)` | white | Tint, 0 to 1 per channel. |
| `when(EntityPredicate predicate)` | always | Which entities of this type it applies to. |
| `providedLuminance(LuminanceProvider provider)` | none | Compute level and color per entity. Replaces `luminance` and `color`. |
| `build()` | | Returns the `EntityLightDefinition` without registering it. |
| `register()` | | Builds and registers it. |

```java
// Brighter the more it is hurt.
TrulyBrightAPI.entity("yourmod:magma_beast")
        .providedLuminance(ctx -> LightContribution.colored(
                15 - Math.min(10, ctx.health() / 4), 1f, 0.5f, 0.2f))
        .register();
```

`LuminanceProvider` is `LightContribution lightFor(EntityContext ctx)`; `LuminanceProvider.constant(level)` and `LuminanceProvider.colored(level, r, g, b)` make fixed ones. A `LightContribution` is a level and a color: use `LightContribution.white(level)`, `LightContribution.colored(level, r, g, b)` or `LightContribution.ZERO`. Levels outside 0 to 15 are clamped.

How an entity's light is decided:

1. The first definition that matches the entity decides, even if it says 0. That is how you switch off a built-in glow.
2. If none matches and the entity is on fire, it glows at 15.
3. Otherwise the [built-in value](#built-in-lights) of its type counts, if there is one.
4. If something it holds or wears is brighter than that, the item's light is used instead.

**Fire is special.** While an entity burns, only definitions whose predicate calls `ctx.isOnFire()` are considered. A definition that does not ask about fire does not dim a burning entity.

You can register several definitions for one type. They are asked from the latest registration to the earliest, so register the general one first and the special ones after it.

---

## Entity Predicates

An `EntityPredicate` decides whether a definition applies. In code, a lambda is enough, and predicates combine with `and`, `or` and `negate`:

```java
EntityPredicate hurt = ctx -> ctx.health() < 6;
EntityPredicate burning = EntityContext::isOnFire;

TrulyBrightAPI.entity("minecraft:creeper")
        .luminance(12)
        .when(hurt.and(burning.negate()))
        .register();
```

`EntityPredicate.ALWAYS` and `EntityPredicate.NEVER` are there too.

### Your own types for JSON

`TrulyBrightAPI.predicateType` makes a predicate available to [JSON definitions](#json-definitions), including those in resource packs. The function gets the JSON object that names the type:

```java
TrulyBrightAPI.predicateType("yourmod:health_below", json -> {
    float threshold = json.get("threshold").getAsFloat();
    return ctx -> ctx.health() < threshold;
});
```

```json
{ "type": "yourmod:health_below", "threshold": 6.0 }
```

Register types during mod initialization, so that they are there when the game first loads its resources.

### Built-in types

| Type | Fields | Matches when |
|------|--------|--------------|
| `trulybright:always` | | Always. Also used if `type` is left out. |
| `trulybright:never` | | Never. |
| `trulybright:type` | `entity_type` | The entity is of this type. |
| `trulybright:on_fire` | | It is on fire. |
| `trulybright:in_water` | | It is in water. |
| `trulybright:moving` | `min_speed`, default `0.05` | It moved at least this many blocks in this tick. |
| `trulybright:dimension` | `dimension` | It is in this dimension. |

There is no built-in type that combines others. For that, register your own type and combine them in code.

---

## Entity Context

What predicates and luminance providers see of an entity:

| Method | Returns |
|--------|---------|
| `typeId()` | Registry ID of the entity type, such as `minecraft:creeper` |
| `inTags(String... tags)` | Whether the entity type is in **any** of these tags, such as `minecraft:raiders` |
| `isOnFire()` | Whether it burns |
| `isInWater()` | Whether it touches water |
| `isWet()` | Whether it is in water or rain |
| `isInvisible()` | Whether it is invisible |
| `posX()`, `posY()`, `posZ()` | Position |
| `velocityMagnitude()` | How far it moved in this tick, in blocks |
| `age()` | Ticks since the client first saw it |
| `health()` | Health, or 0 if it is not a living entity |
| `dimensionId()`, `biomeId()` | IDs of the dimension and the biome it is in |
| `attribute(String key, double fallback)` | Current value of an attribute, or `fallback` if it has none by this ID |
| `flag(String key)` | Reserved. Always `false` for now. |

The client knows only the attributes the server sends. For others, such as attack damage, `attribute` returns the base value.

The context is valid only during the call. Truly Bright reuses the object for the next entity, so do not keep it.

---

## Light Behaviors

A `LightBehavior` is for light that belongs to no item or entity: beams, spells, pulsing crystals. Truly Bright asks it regularly where its light is right now.

```java
public interface LightBehavior {
    void emit(LightEntrySink sink);

    default boolean isRemoved() { return false; }
}
```

```java
TrulyBrightAPI.behavior(sink -> sink.accept(
        LightEntry.whitePoint("yourmod:beacon", 128.5, 71.5, -204.5, 12, 8, Falloff.SMOOTHSTEP)))
        .register();
```

In `emit`, pass one `LightEntry` to the sink for each point of light. An entry you do not emit the next time is gone.

| `LightEntry` component | Meaning |
|------------------------|---------|
| `String sourceId` | A name for this light that stays the same while it exists. Not null. |
| `double x, y, z` | Position in the world. Blocks are lit by the distance to their center. |
| `double luminance` | Level above 0, up to 15. Higher is cut to 15; 0 and below is left out. |
| `double radius` | Radius in blocks. Cut to 64; negative or NaN is left out. |
| `Falloff falloff` | [Falloff curve](#falloff-curves). Not null. |
| `float r, g, b` | Tint, 0 to 1 per channel |

`LightEntry.whitePoint(sourceId, x, y, z, luminance, radius, falloff)` is the short form for white light.

**When `emit` is called:** once per light update, which the player's quality setting puts at 2 to 20 times a second. It is not called while there is no world, while quality is off, or in a dimension the player has excluded.

**Good behavior:**

- **Keep `sourceId` stable, and unique for each entry.** Give the points of a beam `yourmod:beam/7/0`, `yourmod:beam/7/1` and so on. Truly Bright compares each light with its previous state to redraw only the chunk sections that changed.
- **Round values that change all the time.** Each change redraws every chunk section the light touches. A pulse rounded to quarter levels looks the same as a smooth one and redraws far less.
- **Keep the radius small,** 8 blocks or less where you can.
- **End it.** Return `true` from `isRemoved()` when the light is over. The behavior is then dropped for good.
- **Mind the world.** A behavior outlives leaving the world or changing dimension, and its coordinates then light the wrong place. Check that you are still in the right level, and otherwise emit nothing or end it.

Registering the same object twice gives two lights.

---

## Falloff Curves

How a `LightEntry` gets dimmer with distance `d`, for luminance `L` and radius `r`:

| Curve | Level at distance `d` | Character |
|-------|-----------------------|-----------|
| `LINEAR` | `L - 15 * d / r` | Fades like the game's own light. Below level 15 it ends before the radius, at `r * L / 15`. |
| `INVERSE_SQUARE` | `L * (1 - (d / r)²)` | Stays bright for longer, then drops off towards the edge. Despite the name, not the physical law. |
| `SMOOTHSTEP` | `L * (3t² - 2t³)` with `t = 1 - d / r` | Soft edge. Best for lights that move. |

All of them are 0 from the radius on. `Falloff` also has the public methods `evaluateSq` and `cutoffRadius`, which Truly Bright itself calculates with.

This choice is only for behaviors. Items and entities use the curve and the reach from the player's settings.

### Color

Truly Bright keeps the color of every light, but the game's lightmap has no color for block light, so for now **all light is drawn white**. Set the colors you want anyway: a colored output for shader packs is planned, and your definitions will not need to change.

### Several lights in one place

Lights do not add up: the brightest one counts. Dynamic light also never makes a block darker than the game has it.

---

## Inventory Scanners

A scanner tells Truly Bright about items in slots it does not know, such as those of your own backpack or trinket system. It only finds the items; how brightly they glow comes from their item definitions.

Covered already: both hands, dropped items, item frames, and these accessory mods:

| Mod | Loaders | Minecraft |
|-----|---------|-----------|
| Curios | Forge on 1.20.1, NeoForge from 1.21.1 | All versions |
| Trinkets | Fabric, Quilt | All versions |
| Accessories | Fabric, Quilt | 1.20.1, 1.21.1 |

```java
public interface InventoryScanner {
    String id();                          // "yourmod:backpack"
    void scan(InventoryScanContext ctx);
}
```

| `InventoryScanContext` method | Meaning |
|-------------------------------|---------|
| `owner()` | The entity as an [`EntityContext`](#entity-context) |
| `rawEntity()` | The Minecraft `Entity`, as an `Object`. Cast it to reach your inventory. |
| `visitItem(String itemId, ItemStackContext stack)` | Report a stack that is not empty |

```java
TrulyBrightAPI.scanner(new HelmetScanner()).register();
```

[HelmetScanner.java](Examples/HelmetScanner.java) is a complete one. You implement `ItemStackContext` yourself, because the one Truly Bright uses is internal.

Things to know:

- `scan` is called for every entity within the player's scan distance, not only for players and mobs. Return early for those you have nothing for.
- It is skipped for entities that already glow at 15.
- All scanners but the one for hands, dropped items and item frames are off while the player has *Worn accessories* switched off.
- Do not keep the context after the call.

---

## JSON Definitions

Mods and resource packs can define lights without code. The files belong in `assets`, not `data`:

```
assets/<namespace>/dynamiclights/item/<any name>.json
assets/<namespace>/dynamiclights/entity/<any name>.json
```

They are read again when the player reloads resources with F3+T. A file with a mistake is skipped, and the log says which one and why.

### Items

```json
{
  "item": "yourmod:copper_torch",
  "luminance": 13,
  "water_sensitive": true,
  "color": [1.0, 0.8, 0.5]
}
```

| Field | Required | Meaning |
|-------|----------|---------|
| `item` | yes | ID of the item |
| `luminance` | yes | A number from 0 to 15, `"block"` for the light of the item's own block, or a block ID such as `"minecraft:lava"` for the light of that block |
| `water_sensitive` | no | Water puts it out. Default `false`. |
| `color` | no | `[red, green, blue]`, 0 to 1 each. Default white. |

### Entities

```json
{
  "id": "minecraft:creeper",
  "match": { "type": "trulybright:on_fire" },
  "luminance": 14,
  "color": [1.0, 0.55, 0.15]
}
```

| Field | Required | Meaning |
|-------|----------|---------|
| `id` | yes | ID of the entity type. If `match` is of the type `trulybright:type`, its `entity_type` counts instead, and `id` can be any name. |
| `match` | no | An [entity predicate](#entity-predicates). Default: always. |
| `luminance` | yes | A number from 0 to 15 |
| `color` | no | `[red, green, blue]`, 0 to 1 each. Default white. |

---

## Which Definition Wins

From strongest to weakest:

1. JSON in resource packs, from the top of the player's list down
2. JSON in mods
3. The Java API
4. Built-in values, including the light of placed blocks

For an item, the strongest definition is used. For an entity, definitions are asked in this order until one matches.

So the player's resource packs always have the last word over your mod. It also means that if you ship JSON and register the same item in code, the JSON wins.

---

## Reading Definitions Back

| Method | Returns |
|--------|---------|
| `TrulyBrightAPI.viewItem(String itemId)` | `Optional<ItemLightDefinition>`: the definition in effect for this item, whoever made it |
| `TrulyBrightAPI.viewEntityDefinitions()` | `List<EntityLightDefinition>`: all definitions, in the order in which they are asked |
| `TrulyBrightAPI.viewInventoryScanners()` | `List<InventoryScanner>`: all scanners, including the built-in ones |

The lists cannot be changed. Before Truly Bright is ready, all three are empty. JSON definitions and the light of placed blocks appear once the game has loaded its resources, and items the player has excluded are missing. The built-in values of entity types are not in the list.

---

## Player Settings

Players can change what your registrations look like, in the settings screen or in `config/trulybright.properties`:

| Setting | Effect on |
|---------|-----------|
| Brightness, reach, falloff | Items and entities. Behaviors are drawn as you emit them. |
| Scan distance (default 32 blocks) | Items, entities and scanners. Behaviors have no distance limit. |
| Quality | How often light is updated. Off means no dynamic light at all. |
| Switches for held, dropped, framed and worn items, burning and glowing entities | Items, entities and scanners |
| Water sensitivity | `waterSensitive` items |
| Excluded items and entities | Those items and entities, whoever defined them |
| Excluded dimensions | Everything |

With the default settings, a light of level 15 reaches 7.75 blocks, and dimmer ones reach proportionally less.

The API gives no access to the settings.

---

## When Your Code Throws

An exception in your code does not crash the game. Truly Bright logs it and goes on:

| What throws | What happens |
|-------------|--------------|
| A `StackLuminanceFunction` | That stack gives no light this time |
| An entity predicate or `LuminanceProvider` | That definition is skipped this time |
| `LightBehavior.emit` | All light of that behavior is left out this time |
| `LightBehavior.isRemoved` | The behavior is removed |
| `InventoryScanner.scan` | The scanner is removed until the game restarts |
| A predicate type's function | The JSON file that uses it is skipped |

A position that is infinite or NaN in a `LightEntry` counts as a failure of `emit`.

---

## Minecraft Version Differences

| | 1.20.1 | 1.21.1 | 26.x |
|---|---|---|---|
| `ItemStackContext` tag methods read | The stack's NBT | The `minecraft:custom_data` component | The `minecraft:custom_data` component |
| Attribute IDs, as in `ctx.attribute(...)` | `minecraft:generic.armor` | `minecraft:generic.armor` | `minecraft:armor` |

The tag methods cannot read other data components. If your item keeps its state in a component of its own on 1.21.1 or later, also write what the light depends on to `custom_data`.

---

## What Is Not in the API

- **Reading the light at a position.** There is no public method for it.
- **Settings, and the lighting engine itself.** Everything in `dev.trulybright.core` and the loader packages is internal.
- **Sending definitions from a server.** Truly Bright runs on the client only.

These are public in `dev.trulybright.api` only because Java requires it. Truly Bright calls them itself; do not use them: `TrulyBrightAPI.Backend`, `TrulyBrightAPI.installBackend`, `EntityPredicate.registerBuiltins`, `EntityPredicate.REGISTRY`, and the constructors of the builders.

---

## Built-in Lights

Items. Those marked with a drop go out under water.

| Item | Level | | Item | Level | |
|------|-------|---|------|-------|---|
| `minecraft:torch` | 14 | 💧 | `minecraft:crying_obsidian` | 10 | |
| `minecraft:soul_torch` | 10 | 💧 | `minecraft:enchanting_table` | 7 | |
| `minecraft:redstone_torch` | 7 | 💧 | `minecraft:lava_bucket` | 15 | 💧 |
| `minecraft:lantern` | 15 | | `minecraft:fire_charge` | 10 | |
| `minecraft:soul_lantern` | 10 | | `minecraft:blaze_rod` | 10 | |
| `minecraft:glowstone` | 15 | | `minecraft:blaze_powder` | 8 | |
| `minecraft:sea_lantern` | 15 | | `minecraft:nether_star` | 12 | |
| `minecraft:shroomlight` | 15 | | `minecraft:glow_berries` | 14 | 💧 |
| `minecraft:jack_o_lantern` | 15 | | `minecraft:glow_ink_sac` | 8 | |
| `minecraft:end_rod` | 14 | | `minecraft:glowstone_dust` | 8 | |
| `minecraft:conduit` | 15 | | `minecraft:prismarine_crystals` | 8 | |
| `minecraft:campfire` | 15 | 💧 | `minecraft:spectral_arrow` | 8 | |
| `minecraft:soul_campfire` | 10 | 💧 | `minecraft:magma_block` | 3 | |
| `minecraft:beacon` | 15 | | | | |

Every other block item, from Minecraft or a mod, has the level its block has when placed.

Entities:

| Entity | Level | Entity | Level |
|--------|-------|--------|-------|
| `minecraft:blaze` | 10 | `minecraft:dragon_fireball` | 14 |
| `minecraft:glow_squid` | 10 | `minecraft:wither_skull` | 8 |
| `minecraft:allay` | 8 | `minecraft:spectral_arrow` | 8 |
| `minecraft:fireball` | 14 | `minecraft:experience_orb` | 6 |
| `minecraft:small_fireball` | 10 | `minecraft:end_crystal` | 14 |

Anything on fire glows at 15.

---

## Migrating from the 0.1.0 Docs

| Then | Now |
|------|-----|
| `BuiltinLuminance.registerItem(id, level, water)` | `TrulyBrightAPI.item(id).luminance(level).waterSensitive(water).register()` |
| `BuiltinLuminance.registerEntityType(id, level)` | `TrulyBrightAPI.entity(id).luminance(level).register()` |
| `engine.addSource(source)` | `TrulyBrightAPI.behavior(behavior).register()` |
| `engine.removeSource(source)` | Return `true` from `isRemoved()` |
| `dev.trulybright.core.api.behavior.LightBehavior`, `emit(SpatialEntrySink)` | `dev.trulybright.api.LightBehavior`, `emit(LightEntrySink)` |
| `new PointLightEntry(long id, ...)` | `new LightEntry(String id, ...)`, with an ID of its own for each entry |
| Your own `SpatialEntry` | Several `LightEntry` points |
| `dev.trulybright.core.light.Falloff`, `LightContribution` | `dev.trulybright.api.Falloff`, `LightContribution` |
| `dev.trulybright.core.api.predicate.*` | `dev.trulybright.api.*` |
| `EntityPredicate.register(type, factory)` | `TrulyBrightAPI.predicateType(type, factory)`. The old method still exists and does the same. |
| Predicate type `trulybright:flag` | Removed |
| `inTags(...)` matched if the entity was in all tags | Matches if it is in any of them |
| `TrulyBrightNeoForge.get()`, `TrulyBrightFabric.get()` | None. You no longer need the engine. |
| `queryLuminanceAt(...)` and the other queries, `LightmapWriter`, `CoreConfig` | None. Internal. |
| `data/<ns>/dynamiclights/entity/` | `assets/<ns>/dynamiclights/entity/` |
| `"luminance": { "type": "colored", "value": 14, "color": [...] }` | `"luminance": 14, "color": [...]` |

---

## Examples

| File | What it shows |
|------|---------------|
| [RegisterGlowingItems.java](Examples/RegisterGlowingItems.java) | Items and entities, light that depends on the stack, replacing a built-in value |
| [CustomPredicateType.java](Examples/CustomPredicateType.java) | A predicate type for JSON, and predicates combined in code |
| [PulsingCrystalBehavior.java](Examples/PulsingCrystalBehavior.java) | A light that changes over time |
| [SweptBeamBehavior.java](Examples/SweptBeamBehavior.java) | A beam of several lights that ends by itself |
| [HelmetScanner.java](Examples/HelmetScanner.java) | An inventory scanner |
| [item-light-definition.json](Examples/item-light-definition.json) | An item in JSON |
| [entity-light-definition.json](Examples/entity-light-definition.json) | An entity in JSON |

---

## License

All Rights Reserved. Truly Bright is proprietary software; see [LICENSE](LICENSE). You may use and adapt the code in `Examples/` to integrate with Truly Bright.
