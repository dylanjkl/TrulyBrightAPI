# Truly Bright API

Official documentation and examples for the **Truly Bright** dynamic-lighting engine API — the public Java surface that lets third-party mods register light-emitting items and entities, implement custom light behaviors, add predicate types, and query dynamic light at runtime.

- Mod ID: `trulybright`
- Base package: `dev.trulybright`
- Minecraft: 1.21.1 (NeoForge `21.1.x` and Fabric Loader `0.16.x` + Fabric API `0.116.x`)
- Java: 21
- Engine module: `core` — pure Java, zero Minecraft on the classpath
- Status: v0.1.0
- Last updated: July 2026

Truly Bright makes the world react to light the player carries: held torches, dropped lanterns, burning creepers, glow squid. The engine is built for performance and thread-safety — lock-free reads, copy-on-publish snapshots, exact spatial indexing — and is Embeddium- and Flywheel-compatible. This repository documents everything a mod developer needs to integrate with it.

---

## Table of Contents

- [Overview](#overview)
- [Quick Start](#quick-start)
- [Adding Truly Bright to Your Build](#adding-truly-bright-to-your-build)
- [Getting the Engine](#getting-the-engine)
- [Core Concepts](#core-concepts)
- [Registering Item & Entity Lights](#registering-item--entity-lights)
- [Built-in Vanilla Lights](#built-in-vanilla-lights)
- [Custom Light Behaviors](#custom-light-behaviors)
- [PointLightEntry Reference](#pointlightentry-reference)
- [Custom Spatial Entries (Advanced)](#custom-spatial-entries-advanced)
- [Falloff Curves](#falloff-curves)
- [Light Contributions](#light-contributions)
- [Entity Predicates](#entity-predicates)
- [Entity Context Reference](#entity-context-reference)
- [Data-Driven Definitions (v0.2 Preview)](#data-driven-definitions-v02-preview)
- [Querying the Engine](#querying-the-engine)
- [Configuration](#configuration)
- [Lightmap Writer](#lightmap-writer)
- [Utility Classes](#utility-classes)
- [Diagnostics](#diagnostics)
- [Threading Contract](#threading-contract)
- [Renderer Compatibility](#renderer-compatibility)
- [Versioning & Roadmap](#versioning--roadmap)
- [Examples](#examples)
- [License](#license)

---

## Overview

The API has three related surfaces:

1. **The luminance registry** (`BuiltinLuminance`) — a static table declaring which item and entity-type registry IDs emit light, at what level, and whether water puts them out. This is the one-liner integration: register your modded lantern and Truly Bright handles held, dropped, and displayed forms automatically.
2. **The behavior API** (`LightBehavior`, `LightSource`, `SpatialEntry`, `PointLightEntry`) — for arbitrary programmatic light: pulsing crystals, swept projectile beams, spell volumes, anything whose shape or intensity is decided by your code every tick.
3. **The predicate API** (`EntityPredicate`, `EntityContext`, `EntityLightDefinition`) — JSON-shaped, data-driven rules for when an entity lights up, with an **open registry** of predicate types that third-party mods can extend without forking Truly Bright.

On top of those sits a **query surface** (`LightingEngine.queryAt(...)` and friends) that any mod may call from any render or worker thread to read the current dynamic light at a block position, plus an in-memory **configuration object** (`CoreConfig`).

All of surface 1–3 lives in the `core` module, which has no Minecraft classes on its classpath — the same API works identically on NeoForge and Fabric, and your integration logic is unit-testable without booting Minecraft.

---

## Quick Start

1. Add Truly Bright to your dev environment (see [build setup](#adding-truly-bright-to-your-build)).
2. From your mod's client initialization, register what glows:

   ```java
   import dev.trulybright.core.light.BuiltinLuminance;

   // Your modded lantern glows at level 13 when held, dropped, or displayed,
   // and goes out underwater — exactly like a vanilla torch.
   BuiltinLuminance.registerItem("yourmod:copper_lantern", 13, true);

   // Your custom mob glows at level 11 by its nature.
   BuiltinLuminance.registerEntityType("yourmod:ember_spirit", 11);
   ```

3. For programmatic light, grab the engine and add a source. `LightSource` is a functional interface, so a lambda is enough:

   ```java
   import dev.trulybright.core.engine.LightingEngine;
   import dev.trulybright.core.engine.source.PointLightEntry;
   import dev.trulybright.core.light.Falloff;
   import dev.trulybright.neoforge.TrulyBrightNeoForge; // or dev.trulybright.fabric.TrulyBrightFabric

   LightingEngine engine = TrulyBrightNeoForge.get().engine();

   engine.addSource(sink -> sink.accept(new PointLightEntry(
           0xC0FFEE,                  // stable source id
           128.5, 64.0, -42.5,        // world position
           12.0,                      // luminance, 0–15
           10.0,                      // max radius in blocks
           Falloff.SMOOTHSTEP,        // falloff curve
           1.0f, 0.45f, 0.2f)));      // RGB tint, 0–1 per channel
   ```

That's the whole integration. The engine polls your source on every snapshot rebuild, indexes the light, dirties exactly the chunk sections it touches, and every render path (vanilla, Embeddium, Flywheel) picks it up.

Complete runnable examples live in the [`Examples/`](#examples) directory.

---

## Adding Truly Bright to Your Build

Truly Bright is not yet published to a public Maven repository. Until it is, depend on it one of these ways:

- **Composite build** — clone the Truly Bright repository next to your mod and add `includeBuild("../trulybright")` to your `settings.gradle.kts`, then depend on `dev.trulybright:core` (and the loader module matching your platform).
- **Local Maven** — run `./gradlew publishToMavenLocal` in the Truly Bright checkout and add `mavenLocal()` plus `modImplementation`/`implementation` coordinates:

  ```kotlin
  dependencies {
      // compile against the loader-free API
      compileOnly("dev.trulybright:core:0.1.0")
  }
  ```

- **Jar-in-libs** — drop the built mod jar (from `neoforge/build/libs/` or `fabric/build/libs/`) into a flat-dir repository for development.

Compile against `core` where you can: everything in this document except [Getting the Engine](#getting-the-engine) is loader-free, and coding against `core` keeps your integration portable across both loaders.

At runtime, declare Truly Bright as an **optional dependency** unless your mod requires it — all registration calls are cheap no-ops for players who run without dynamic lighting only in the sense that no light will render; guard your integration behind a mod-loaded check if you want it fully optional.

---

## Getting the Engine

Each loader module exposes a singleton entry point with the same shape:

| Loader | Entry point | Engine | Config |
|--------|-------------|--------|--------|
| NeoForge | `dev.trulybright.neoforge.TrulyBrightNeoForge.get()` | `.engine()` | `.config()` |
| Fabric | `dev.trulybright.fabric.TrulyBrightFabric.get()` | `.engine()` | `.config()` |

```java
LightingEngine engine = TrulyBrightNeoForge.get().engine();
CoreConfig config = TrulyBrightNeoForge.get().config();
```

Rules:

- `get()` throws `IllegalStateException` if called before Truly Bright's own mod initializer has run. Call it from your client-setup event, a tick handler, or anywhere after mod construction — not from a static initializer that might load first.
- The returned instance is published through a `volatile` field, so it is safe to call `get()` from render and chunk-bake worker threads.
- The engine is **client-side**. On NeoForge the entity scan source and tick handler are only wired on `Dist.CLIENT`; on Fabric the entry point is a `ClientModInitializer`. Do not touch the engine from server logic.

---

## Core Concepts

| Concept | Meaning |
|---------|---------|
| **Luminance** | Dynamic block-light value in `[0, 15]`, the same scale as vanilla block light. `double`-typed throughout the engine, so fractional levels interpolate smoothly on the lightmap. |
| **Max radius** | The distance in blocks over which a source's falloff curve is parameterized. The engine indexes each source by its *effective* cutoff radius — the distance where the curve actually reaches zero — which for `LINEAR` is `luminance × maxRadius / 15`. |
| **Snapshot** | An immutable `SpatialIndex` of every active light contribution, rebuilt on the client tick and published with a single `volatile` write. All queries read the current snapshot lock-free. |
| **Source** | A `LightSource` you register once. It is *polled* — the engine calls `emit(sink)` on every rebuild and you push entries describing where light is *right now*. There are no move events to track. |
| **Entry** | A `SpatialEntry` — one contribution at one cell. A torch is one entry; a beam is many entries sharing one source id. |
| **Source ID** | A stable 64-bit identity for a logical source across rebuilds. The engine diffs per-source fingerprints between frames to dirty only the chunk sections that actually changed. |
| **Cell** | The spatial index bucket: 8×8×8 blocks (`blockCoord >> 3`). |
| **Section** | A Minecraft chunk section: 16×16×16 blocks. Dirtying is tracked per section. |
| **Certification** | An entry whose `fingerprint()` covers every query-visible field can declare `supportsSnapshotReuse() == true`, letting completely static scenes skip index construction entirely. `PointLightEntry` is certified; custom entries default to the safe-but-costly `false`. |

The pipeline each client tick: sources emit → scene fingerprint compared → (unchanged: done, zero allocation) → changed: new `SpatialIndex` built and published → union of changed sources' sections handed to the loader, which schedules chunk rebuilds and pokes Flywheel.

Dynamic light **only brightens**. The lightmap writer keeps the vanilla value whenever vanilla block light already meets or beats the dynamic contribution, and never touches sky light.

---

## Registering Item & Entity Lights

`dev.trulybright.core.light.BuiltinLuminance` is the static "what emits light" table. Loader modules consult it during the per-tick entity scan for held items, dropped item entities, and entity types.

```java
// id, luminance 0–15, waterSensitive
BuiltinLuminance.registerItem("yourmod:ember_staff", 14, true);
BuiltinLuminance.registerEntityType("yourmod:will_o_wisp", 12);
```

| Method | Purpose |
|--------|---------|
| `registerItem(String id, int luminance, boolean waterSensitive)` | Register or replace an item light. `waterSensitive = true` means the item emits nothing while its holder is submerged (torch-like). |
| `registerEntityType(String id, int luminance)` | Register or replace an entity-type light (blaze-like: glows by its nature). |
| `forItem(String id, boolean submerged)` | Luminance for an item id, `0` if unregistered or doused. |
| `forEntityType(String id)` | Luminance for an entity type, `0` if unregistered. |
| `entryFor(String id)` / `entityEntry(String id)` | Raw `ItemEntry(int luminance, boolean waterSensitive)` / boxed luminance lookup — used by loaders to build identity-keyed caches once instead of string-converting every tick. |
| `isItemRegistered(String id)` / `isEntityTypeRegistered(String id)` | Presence checks. |
| `registerVanillaDefaults()` | Wires the vanilla table below. Called by Truly Bright's own initializer — you never call this. |

Registration is **idempotent** — registering an id twice replaces the previous entry, so you can also *override* a vanilla default (e.g. dim the torch to 12) by re-registering it from your mod init.

Call `registerItem`/`registerEntityType` any time during client mod init. The table is consulted live during the scan, so ordering against Truly Bright's own initialization does not matter for these two calls.

For items there is also a loader-free description record you can construct and hand to your own tooling:

```java
public record ItemLightDefinition(String itemId, double luminance, boolean waterSensitive,
                                  float red, float green, float blue) {
    public static ItemLightDefinition white(String itemId, double luminance, boolean waterSensitive);
}
```

---

## Built-in Vanilla Lights

Registered by `BuiltinLuminance.registerVanillaDefaults()` at mod init. Water-sensitive entries stop emitting while the holder is submerged.

**Items** (held, dropped, or displayed):

| Item | Luminance | Water-sensitive |
|------|-----------|-----------------|
| `minecraft:torch` | 14 | yes |
| `minecraft:soul_torch` | 10 | yes |
| `minecraft:redstone_torch` | 7 | yes |
| `minecraft:lantern` | 15 | yes |
| `minecraft:soul_lantern` | 10 | yes |
| `minecraft:glowstone` | 15 | no |
| `minecraft:sea_lantern` | 15 | no |
| `minecraft:shroomlight` | 15 | no |
| `minecraft:jack_o_lantern` | 15 | no |
| `minecraft:end_rod` | 14 | no |
| `minecraft:conduit` | 15 | no |
| `minecraft:respawn_anchor` | 15 | no |
| `minecraft:campfire` | 15 | yes |
| `minecraft:soul_campfire` | 10 | yes |
| `minecraft:magma_block` | 3 | no |
| `minecraft:beacon` | 15 | no |
| `minecraft:crying_obsidian` | 10 | no |
| `minecraft:enchanting_table` | 7 | no |
| `minecraft:lava_bucket` | 15 | yes |
| `minecraft:fire_charge` | 10 | no |
| `minecraft:blaze_rod` | 10 | no |
| `minecraft:blaze_powder` | 8 | no |
| `minecraft:nether_star` | 12 | no |
| `minecraft:glow_berries` | 14 | yes |
| `minecraft:glow_ink_sac` | 8 | no |
| `minecraft:glowstone_dust` | 8 | no |
| `minecraft:prismarine_crystals` | 8 | no |
| `minecraft:spectral_arrow` | 8 | no |

**Entity types** (glow by their nature):

| Entity | Luminance |
|--------|-----------|
| `minecraft:blaze` | 10 |
| `minecraft:glow_squid` | 10 |
| `minecraft:allay` | 8 |
| `minecraft:fireball` | 14 |
| `minecraft:small_fireball` | 10 |
| `minecraft:dragon_fireball` | 14 |
| `minecraft:wither_skull` | 8 |
| `minecraft:spectral_arrow` | 8 |
| `minecraft:experience_orb` | 6 |
| `minecraft:end_crystal` | 14 |

Burning entities (on-fire state) are lit by the entity scan independently of this table.

---

## Custom Light Behaviors

`dev.trulybright.core.api.behavior.LightBehavior` is the extension point for arbitrary moving or time-varying light. It is a marker interface over `LightSource`:

```java
public interface LightSource {
    /** Push the entries this source contributes into the sink. */
    void emit(SpatialEntrySink sink);

    /** True once this source should be removed from the registry. */
    default boolean isRemoved() { return false; }

    @FunctionalInterface
    interface SpatialEntrySink {
        void accept(SpatialEntry entry);
        default void acceptAll(Stream<SpatialEntry> entries);
    }
}
```

Lifecycle:

1. **Register** once: `engine.addSource(behavior)`.
2. **Emit** — on every snapshot rebuild the engine calls `emit(sink)` and you push zero or more entries describing the light *this tick*. Most behaviors push `PointLightEntry` instances.
3. **Remove** — either call `engine.removeSource(behavior)`, or return `true` from `isRemoved()` and the engine drops the source at the start of the next rebuild (handy for lights tied to a despawned projectile).

The sink-based design means one behavior callback can emit many entries: a swept beam pushes N points along the path a projectile traveled this tick; a spell volume pushes a filled box; a status glow pushes a single pulsing point.

Rules for `emit`:

- Runs on the **client main thread** during the tick — keep it cheap; no blocking I/O.
- Emit *current* state only. The engine handles diffing, dirtying, and cross-frame identity via source ids and fingerprints — you never track what changed.
- Reuse one **stable `sourceId`** for the same logical light across ticks (all entries of a beam share it). A stable id is what lets the engine dirty only the sections your light actually left or entered when it moves.
- If `emit` throws a `RuntimeException`, the engine drops that source's partial emissions for the tick and re-polls it on the next rebuild. The client tick loop never goes down because one behavior misbehaved — but don't rely on this as flow control.
- **Quantize animated values.** The static-scene skip works on fingerprints; a luminance driven raw by nanotime changes every rebuild and forces a full re-index each time. Rounding a pulse to, say, quarter-levels means rebuilds happen only when visible output changes. (See `PulsingCrystalBehavior.java` in Examples.)

---

## PointLightEntry Reference

`dev.trulybright.core.engine.source.PointLightEntry` is the entry type nearly every integration emits: one immutable point light at a precise world position. It is fully certified (`supportsSnapshotReuse() == true`), participates in the static-scene skip, and overrides every hot path with allocation-free math.

```java
// Full constructor — stable source id first.
new PointLightEntry(long sourceId,
                    double x, double y, double z,
                    double luminance, double maxRadius, Falloff falloff,
                    float red, float green, float blue);

// Convenience — synthesizes a source id from the position quantized to 0.01 blocks.
// For tests and one-off static lights only; moving lights need a stable id.
new PointLightEntry(double x, double y, double z,
                    double luminance, double maxRadius, Falloff falloff,
                    float red, float green, float blue);
```

Construction validates its inputs and throws `IllegalArgumentException` when:

| Condition | Reason |
|-----------|--------|
| `x`, `y`, or `z` non-finite | Position must be a real world coordinate. |
| `maxRadius` negative or non-finite | Radius must be a finite, non-negative block distance. |
| Reach exceeds integer block coordinates | `position ± maxRadius` must stay within `int` block range. |
| Reach exceeds packed cell coordinates | The dilated cell box must stay inside the ±30M-block world border key space. |
| Radius touches more than 32,768 chunk sections | A safety ceiling against absurd radii; ordinary lights (radius ≤ ~100) never approach it. |

Remember the engine catches these throws during `emit` and discards the partial emission — validate your own inputs if you construct entries from untrusted data.

Accessors: `x()`, `y()`, `z()`, `luminance()`, `maxRadius()`, `falloff()`, `red()`, `green()`, `blue()`, plus the `SpatialEntry` contract. `affectingRadius()` returns the *cutoff* radius — for `LINEAR` sources dimmer than 15 this is smaller than `maxRadius`, which is why a soul torch indexes a 5.2-block sphere rather than a 7.75-block one.

Block queries sample at block centers (`+0.5`), so a light at `(x+0.5, y+0.5, z+0.5)` centers exactly on a block.

---

## Custom Spatial Entries (Advanced)

Implement `dev.trulybright.core.engine.spatial.SpatialEntry` directly only when a point light genuinely cannot express your shape (an area glow with directional falloff, a cylinder, a portal plane). The contract:

| Member | Required | Purpose |
|--------|----------|---------|
| `long cellKey()` | yes | The packed 8-block cell containing the entry (see `CellKey`). |
| `LightContribution contributionAt(int x, int y, int z)` | yes | Colored contribution at a block position; return `LightContribution.ZERO` out of range. |
| `void distribute(SectionVisitor)` | yes | Visit every chunk section this entry can affect, with the entry's fingerprint. Drives incremental dirtying. |
| `double luminanceAt(int x, int y, int z)` | recommended | Allocation-free monochrome query; default delegates to `contributionAt`. Override for hot paths — this runs per block during chunk bake. |
| `double affectingRadius()` | recommended | Bounding-sphere radius in blocks. Default is unbounded, which forces the entry into the global candidate list every query checks. |
| `double maxLuminance()` | recommended | Upper bound on output. Candidate lists sort by it descending and early-terminate; default 15. |
| `boolean forEachCoveredCell(CoveredCellConsumer)` | optional | Enumerate every 8-block query cell reachable. Default expands a cube from `affectingRadius()`; return `false` for unbounded reach. |
| `void forEachAffectingPosition(minX..maxZ, PositionConsumer)` | recommended | Visit every lit block in an AABB (the Flywheel bulk path). Default brute-forces the box; override with a bounded walk. |
| `long fingerprint()` | recommended | 64-bit hash of all query-visible state. Used for per-source section diffs. |
| `boolean supportsSnapshotReuse()` | careful | Certify only if `fingerprint()` covers *every* field that can affect queries, coverage, or dirtying. |

On certification: the default `false` is always safe but never free — **one uncertified entry disables the static-scene skip for the whole scene** and re-dirties its sections every rebuild, re-baking chunks even when nothing moved. The engine exposes `lastUncertifiedEntryCount()` so this is attributable. If your entry is immutable and its fingerprint is complete, return `true`.

Entries must be **immutable once emitted**. The snapshot is shared across threads without locks; mutating an emitted entry is a data race.

---

## Falloff Curves

`dev.trulybright.core.light.Falloff` — chosen **per source**, not globally.

| Curve | Shape | Character |
|-------|-------|-----------|
| `LINEAR` | `luminance − dist × 15 / maxRadius` | Simplest; matches how vanilla block light steps. Reaches zero at `luminance × maxRadius / 15`, so dim sources have a proportionally tighter effective sphere. |
| `INVERSE_SQUARE` | `luminance × (1 − (d/r)²)` | Physically motivated; brighter core, longer tail. Best-looking for point sources like torches. Evaluates entirely on squared distance — no `sqrt` in the inner loop. |
| `SMOOTHSTEP` | `luminance × smoothstep(1 − d/r)` | Soft taper to zero at the edge; minimizes visible chunk-rebuild "pop" when a moving source crosses a cell boundary. |

The evaluation API is squared-distance-first so per-cell loops defer `Math.sqrt` until a curve genuinely needs it:

```java
double evaluateSq(double distSq, double luminance, double maxRadiusSq, double invMaxRadius);
double cutoffRadius(double luminance, double maxRadius, double invMaxRadius);
```

`cutoffRadius` returns a radius beyond which the curve is provably non-positive; everything that *locates* a source (index coverage, section dirtying, bulk walks) is bounded by it instead of the nominal radius. You only interact with these methods if you implement a custom `SpatialEntry`.

`CoreConfig.defaultFalloff` (default `LINEAR`) is what built-in item/entity lights use.

---

## Light Contributions

`dev.trulybright.core.light.LightContribution` — the value type all queries return:

```java
public record LightContribution(double luminance, float red, float green, float blue) {
    public static final LightContribution ZERO;      // luminance 0
    public static final LightContribution WHITE_15;  // full white

    public static LightContribution white(double luminance);
    public static LightContribution colored(double luminance, float r, float g, float b);
    public LightContribution combine(LightContribution other); // saturating max
}
```

- `luminance` is `[0, 15]`; the RGB channels are `[0, 1]` multipliers.
- `combine` keeps whichever contribution is brighter (max, not additive) — the same rule the engine applies when several sources reach one block.
- Color is tracked through the whole engine even though today's lightmap output is monochrome. It collapses to grayscale only at the `LightmapWriter` boundary, and the planned Iris/Oculus path will route the same records to a shader-side buffer instead. Set real colors now; they will light up when the shader path ships.

---

## Entity Predicates

`dev.trulybright.core.api.predicate.EntityPredicate` decides *when* an entity lights up. It is JSON-driven with an **open type registry** — mods register new predicate types by string id, and resource packs / definitions reference them without Truly Bright knowing about your mod.

```java
@FunctionalInterface
public interface EntityPredicate {
    boolean test(EntityContext ctx);

    default EntityPredicate and(EntityPredicate other);
    default EntityPredicate or(EntityPredicate other);
    default EntityPredicate negate();

    static void register(String typeId, Function<JsonObject, EntityPredicate> factory);
    static EntityPredicate fromJson(JsonObject json);
}
```

Register your own type at mod init:

```java
EntityPredicate.register("yourmod:health_below", json -> {
    float threshold = json.get("threshold").getAsFloat();
    return ctx -> ctx.health() < threshold;
});
```

JSON form — the `type` field selects the registered factory; every other key is yours:

```json
{ "type": "yourmod:health_below", "threshold": 6.0 }
```

**Built-in predicate types** (registered by Truly Bright at init):

| Type | Extra fields | Matches when |
|------|--------------|--------------|
| `trulybright:always` | — | Always. Also the default when `type` is omitted. |
| `trulybright:never` | — | Never. |
| `trulybright:type` | `entity_type` | The entity's registry id equals `entity_type`. |
| `trulybright:on_fire` | — | The entity is burning. |
| `trulybright:in_water` | — | The entity is in water. |
| `trulybright:moving` | `min_speed` (default `0.05`) | Velocity magnitude ≥ `min_speed`. |
| `trulybright:dimension` | `dimension` | The entity is in the given dimension id. |
| `trulybright:flag` | `key` | The loader adapter set the named boolean flag. |

`fromJson` throws `IllegalArgumentException` for an unregistered type — register your types before anything parses definitions that use them (mod init is early enough; the JSON definition loader ships in v0.2).

Combinators compose in code: `burning.and(inOverworld).or(isBoss.negate())`.

---

## Entity Context Reference

Predicates evaluate against `dev.trulybright.core.api.predicate.EntityContext` — a loader-agnostic snapshot of the entity, not a Minecraft `Entity`. This keeps predicate logic unit-testable and portable across loaders.

| Method | Returns |
|--------|---------|
| `typeId()` | Entity registry id, e.g. `"minecraft:creeper"`. |
| `inTags(String... tags)` | Whether the entity type is in all given tags. |
| `isOnFire()` / `isInWater()` / `isWet()` / `isInvisible()` | State flags. |
| `posX()` / `posY()` / `posZ()` | World position. |
| `velocityMagnitude()` | Speed in blocks/tick. |
| `age()` | Ticks alive. |
| `health()` | Current health. |
| `dimensionId()` / `biomeId()` | Location ids, e.g. `"minecraft:the_nether"`. |
| `flag(String key)` | Arbitrary loader-set boolean flag. |
| `attribute(String key, double fallback)` | Arbitrary loader-set numeric attribute. |

`flag` and `attribute` are the escape hatch: loader adapters (or your mod, if you provide the adapter) can expose modded state — "is charged", "mana level" — without core API changes.

---

## Data-Driven Definitions (v0.2 Preview)

> The JSON definition **loader** ships in v0.2 (see [roadmap](#versioning--roadmap)). The record types and predicate JSON format below are stable API today; the file-loading pipeline is not yet wired.

An entity light rule pairs a predicate with a luminance provider:

```java
public record EntityLightDefinition(String id, EntityPredicate match, LuminanceProvider luminance) {}

@FunctionalInterface
public interface LuminanceProvider {
    LightContribution lightFor(EntityContext ctx);

    static LuminanceProvider constant(double luminance);
    static LuminanceProvider colored(double luminance, float r, float g, float b);
}
```

Definitions will load from `data/<namespace>/dynamiclights/entity/*.json` and stack — the first matching definition in load order wins per entity per tick:

```json
{
  "id": "yourmod:burning_creeper",
  "match": {
    "type": "trulybright:on_fire"
  },
  "luminance": {
    "type": "colored",
    "value": 14,
    "color": [1.0, 0.55, 0.15]
  }
}
```

v0.5 adds the optional `trulybright:sources` network channel: servers broadcast definition JSON to connecting clients, merged at lower priority than client-local resource packs, so server admins can tag modded items as light sources without every player installing a pack. Clients on vanilla servers, and servers without the mod, fall back to client-local definitions only.

Until the loader ships, build `EntityLightDefinition` objects in code and drive them from your own `LightBehavior`.

---

## Querying the Engine

All queries read one `volatile` snapshot reference and then operate on immutable state — **safe from any thread, lock-free, no allocation on a miss**.

| Method | Returns | Use for |
|--------|---------|---------|
| `queryAt(int x, int y, int z)` | `LightContribution` | Colored contribution at a block. Allocates one record when lit. |
| `queryLuminanceAt(int x, int y, int z)` | `double` | Allocation-free monochrome query — the hot path. |
| `queryLuminanceAbove(int x, int y, int z, double floor)` | `double` | Best dynamic luminance **strictly above** `floor`, or `0` when nothing beats it. Pass the vanilla block light as the floor and skip work when dynamic light can't improve the result — this is what Truly Bright's own render mixins do. |
| `forEachActiveContribution(minX, maxX, minY, maxY, minZ, maxZ, PositionConsumer)` | — | Visit every lit block in an inclusive AABB, primitive-typed (`x, y, z, luminance, r, g, b`). The bulk path Flywheel uses to fill an 18³ section buffer without 5,832 point queries. |
| `currentSnapshot()` | `SpatialIndex` | Pin one immutable snapshot across a multi-query pass so all reads see one consistent scene. |

On a pinned snapshot, `SpatialIndex` additionally offers `mayAffect(x, y, z)` / `mayAffect(minX..maxZ)` (cheap scene-bounds rejection), `entryCount()`, `entry(int)`, `maxBlockRadius()`, `maxLuminance()`, `isEmpty()`, and `entryCountAt(cellX, cellY, cellZ)` for debug overlays.

```java
// Example: mob AI that prefers dark paths (client-side visualization)
double dyn = engine.queryLuminanceAt(pos.getX(), pos.getY(), pos.getZ());
int effective = Math.max(vanillaBlockLight, (int) dyn);
```

Queries are point-in-time: two calls may observe different snapshots if a rebuild published in between. Pin `currentSnapshot()` when consistency across calls matters.

**Loader-owned methods** — `rebuildSnapshot()` and `clearSnapshot()` are called by Truly Bright's own tick handlers (rebuild cadence, quality gating, dirty-section draining). Do not call them from an integrating mod; register sources and let the engine drive.

---

## Configuration

`dev.trulybright.core.config.CoreConfig` is the in-memory config shape (loader modules own serialization and GUI; a config screen ships in v0.2). Read it via `TrulyBrightNeoForge.get().config()`.

| Field | Default | Meaning |
|-------|---------|---------|
| `quality` | `FANCY` | Master rebuild-cadence knob (below). |
| `entitiesEmitLight` | `true` | Entity scan on/off. |
| `selfEmitsLight` | `true` | The player's own held light. |
| `waterSensitivityChecks` | `true` | Honor per-item water sensitivity. |
| `enableColoredLight` | `true` | Carry RGB through the engine (collapsed to mono until a shader path is active). |
| `enableServerSyncedSources` | `true` | Accept server-broadcast definitions (v0.5). |
| `defaultFalloff` | `LINEAR` | Curve for built-in item/entity lights. |
| `debugDisplayLightLevels` | `0` | Debug overlay radius around the player; `0` = off. |
| `debugDisplayCellGrid` | `0` | Debug cell-grid overlay radius. |
| `debugDisplayChunkRebuilds` | `0` | Debug chunk-rebuild flash radius. |

`Quality` values gate how often the tick handler rebuilds the snapshot:

| Quality | Min rebuild interval | Enabled |
|---------|---------------------|---------|
| `OFF` | — | no (engine publishes an empty snapshot; every query becomes a constant-time miss) |
| `FASTEST` | 500 ms | yes |
| `FAST` | 200 ms | yes |
| `FANCY` | 50 ms | yes (default) |
| `REALTIME` | 0 ms (every tick) | yes |

The interval is a floor consulted by the tick handler, treated per-source in fast modes — a fast-moving nearby entity can still update every tick while a slow distant one is throttled. The query path itself is never gated on config: `OFF` works by publishing an empty snapshot, keeping render mixins branch-free.

Treat the config as read-mostly from integrating mods. If you must flip a field at runtime, do it on the client main thread; the tick handler picks it up on the next tick.

---

## Lightmap Writer

`dev.trulybright.core.engine.LightmapWriter` — the pure function that merges a dynamic contribution into Minecraft's packed lightmap coordinate. You only need it if you render custom geometry with your own lightmap coordinates and want it to honor dynamic light:

```java
int packed = LightmapWriter.apply(vanillaLightmap, dynamicLuminance); // primitive hot path
int packed = LightmapWriter.apply(vanillaLightmap, contribution);     // record overload
```

Semantics:

- Returns the vanilla value untouched when the dynamic luminance is `<= 0` or does not beat the vanilla block-light level (**only-brighten** rule).
- Preserves the sky-light bits exactly.
- Multiplies by `16.0` instead of bit-shifting by 4, preserving fractional intensity in the lightmap texture's interpolation — this is what makes fractional luminance render as a smooth gradient rather than integer steps.

---

## Utility Classes

| Class | Purpose |
|-------|---------|
| `spatial.CellKey` | Packed 8-block cell coordinates. Layout `23/18/23` bits (X/Y/Z, signed) — covers the full ±30M-block world border without aliasing; distinct cells can never share a key. `pack`, `fromBlockPos`, `blockToCell`, `unpackX/Y/Z`, `isPackable`. |
| `scheduler.Sections` | Packed 16-block chunk-section coordinates, layout `22/20/22` bits — deliberately self-contained so `core` stays Minecraft-free; loaders convert to `SectionPos` at the boundary. `pack`, `unpackX/Y/Z`, `blockToSection`, `collectSphereSections`. |
| `scheduler.ChunkRebuildScheduler` | Strategy interface for deciding which sections to rebuild between snapshots. Ships `Simple` (every touched section) and `Culling` (Chebyshev-radius cull around the camera). Currently reserved — the live pipeline dirties incrementally inside `rebuildSnapshot()`. |

Note the two packing schemes are different (cells 8-wide `23/18/23`, sections 16-wide `22/20/22`) — never mix their keys.

---

## Diagnostics

`LightingEngine` exposes counters for debug HUDs and profiling:

| Method | Meaning |
|--------|---------|
| `performedRebuilds()` / `skippedRebuilds()` | Lifetime rebuild vs. static-scene-skip counts. A healthy static scene skips almost everything. |
| `lastEntryCount()` | Entries in the last emission. |
| `lastChangedSourceCount()` | Logical sources whose fingerprint changed last rebuild. |
| `lastDirtiedSectionCount()` | Chunk sections dirtied last rebuild. |
| `lastUncertifiedEntryCount()` | Entries without certified fingerprints last emission. **Nonzero means the static-scene skip is disabled and their sections re-bake every rebuild** — if your integration shows up here, look at `supportsSnapshotReuse()`. |
| `averageRebuildNanos()` | Rolling average over the last 40 rebuilds. |
| `sourcesView()` | Live view of registered sources. |

A typical F3-style overlay: `entries=42 rebuilds=118/9,204 skipped dirty=3 uncertified=0 avg=41µs`.

---

## Threading Contract

The engine's rules, in one place:

| Operation | Allowed threads |
|-----------|-----------------|
| `addSource` / `removeSource` | Client main thread (the source set is a `CopyOnWriteArraySet`, but registration order interacts with the rebuild). |
| `emit(...)` callbacks | Called by the engine on the client main thread. |
| `rebuildSnapshot()` / `clearSnapshot()` | Client main thread, and only by Truly Bright's tick handler. |
| `queryAt` / `queryLuminanceAt` / `queryLuminanceAbove` / `forEachActiveContribution` / `currentSnapshot` | **Any thread.** Lock-free volatile-read of an immutable snapshot. |
| Reading config | Any thread (plain fields; treat as eventually consistent). |

Entries you emit must be immutable, and anything your `SpatialEntry` implementation touches during a query must be safe for concurrent readers — queries run on chunk-bake workers and render threads simultaneously.

---

## Renderer Compatibility

What your registered lights automatically work with:

- **Vanilla** — `LevelRenderer.getLightColor(...)` and entity self-light are hooked with floor-aware, allocation-free queries.
- **Embeddium** — its NeoForge 1.21.1 light lookup delegates through the same `getLightColor` path; no extra work.
- **Flywheel instanced rendering** (Create, Create Aeronautics contraptions, Colorwheel) — Truly Bright layers dynamic luminance into Flywheel's GPU section-light buffer via `LightDataCollector.collectSection` and pushes synthetic light updates so affected sections re-collect. Any mod rendering through Flywheel's `BlockEntityVisual`/`EntityVisual` inherits this for free — including light your behaviors emit.
- **Iris / Oculus** — planned; will expose the RGB channel via shader-side buffers. Colored contributions you register today are forward-compatible.
- **Other dynamic-lighting mods** — incompatible by nature; install one or the other.

---

## Versioning & Roadmap

| Version | Contents |
|---------|----------|
| **v0.1** (current) | Engine, behavior/predicate/luminance API, NeoForge + Fabric clients, vanilla/Embeddium/Flywheel paths, built-in source table, core unit tests. |
| v0.2 | JSON definition loader (`data/<ns>/dynamiclights/`), config screen. |
| v0.3 | Per-source fast/fancy modes, debug HUD, in-game toggle. |
| v0.5 | Server-driven definitions over the `trulybright:sources` channel, shader-side RGB output. |
| v1.0 | Datapack biome/dimension scoping, additional loader ports as demanded. |

Pre-1.0, minor versions may adjust API details; the surfaces documented here (`BuiltinLuminance`, `LightSource`/`LightBehavior`, `PointLightEntry`, `EntityPredicate`, engine queries) are considered stable in shape.

---

## Examples

Runnable, self-contained examples live in [`Examples/`](Examples/README.md). None of them require anything beyond a standard mod-dev environment with Truly Bright on the classpath.

| File | Language | What it demonstrates |
|------|----------|----------------------|
| `RegisterGlowingItems.java` | Java | One-liner integration: modded items & entity types via `BuiltinLuminance`, including overriding a vanilla default |
| `PulsingCrystalBehavior.java` | Java | A time-varying `LightBehavior` with fingerprint-friendly luminance quantization |
| `SweptBeamBehavior.java` | Java | A projectile tracer beam emitting many entries under one source id, with `isRemoved()` lifecycle |
| `CustomPredicateType.java` | Java | Registering JSON predicate types and composing predicates with combinators |
| `LightLevelQuery.java` | Java | Reading dynamic light back out of the engine, snapshot pinning, and the diagnostics counters |
| `entity-light-definition.json` | JSON | v0.2-preview data-driven entity light definition |

---

## License

All Rights Reserved. Truly Bright is proprietary software; see [LICENSE](LICENSE). The examples in `Examples/` may be used as a reference for building integrations with Truly Bright.
