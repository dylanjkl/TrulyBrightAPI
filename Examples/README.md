# Truly Bright API Usage Examples

This directory contains self-contained examples for the Truly Bright dynamic-lighting engine API.

All examples are **loader-portable** — apart from the single `TrulyBrightNeoForge.get()` / `TrulyBrightFabric.get()` entry-point line, every import comes from the loader-free `dev.trulybright.core` package, so the same code compiles against NeoForge and Fabric. None of them depend on any code outside the Truly Bright API and the standard mod-dev toolchain.

## Quick Start

1. Add Truly Bright to your dev environment (see the main README's [build setup](../README.md#adding-truly-bright-to-your-build)).
2. Copy the example class into your mod's client source set and adjust the package name.
3. Call the example's `register(...)` / `install(...)` method from your client initializer (NeoForge client-setup event, or Fabric `ClientModInitializer.onInitializeClient`).
4. Launch the dev client and hold a torch next to your new light source to compare.

All examples use the placeholder namespace `examplemod` — replace it with your mod id.

## Examples

| File | What it demonstrates | Key API |
|------|----------------------|---------|
| `RegisterGlowingItems.java` | The one-liner integration: modded items and entity types that glow, plus overriding a vanilla default | `BuiltinLuminance` |
| `PulsingCrystalBehavior.java` | A stationary, time-varying light with luminance quantization so the static-scene skip still works between visible changes | `LightBehavior`, `PointLightEntry`, `Falloff` |
| `SweptBeamBehavior.java` | A projectile tracer beam emitting many entries under one stable source id, self-removing via `isRemoved()` | `LightBehavior`, `SpatialEntrySink` |
| `CustomPredicateType.java` | Registering new JSON predicate types and composing predicates with `and`/`or`/`negate` | `EntityPredicate`, `EntityContext` |
| `LightLevelQuery.java` | Reading dynamic light back out of the engine from any thread, snapshot pinning, and the diagnostics counters | `LightingEngine`, `SpatialIndex`, `LightContribution` |
| `entity-light-definition.json` | The v0.2-preview data-driven entity light definition format | `EntityLightDefinition` |

## Tips for Writing Your Own Integration

- Luminance is `[0, 15]` on the vanilla block-light scale; fractional values render as smooth gradients.
- Reuse one **stable `sourceId`** per logical light across ticks. Random or position-derived ids on a moving light defeat incremental section dirtying.
- **Quantize animated luminance** (quarter-levels are plenty). A raw `sin(nanoTime)` drive changes the scene fingerprint every rebuild and forces a full re-index each time.
- `emit(...)` runs on the client main thread every rebuild — keep it allocation-light and never block in it.
- Emitted entries must be immutable; queries read them concurrently from render and chunk-bake threads.
- Prefer `PointLightEntry` over a custom `SpatialEntry`. It is certified for the static-scene skip and has optimized hot paths; a custom uncertified entry disables the skip for the whole scene.
- `PointLightEntry` construction throws `IllegalArgumentException` on non-finite positions or absurd radii — validate inputs you don't control.
- Query with `queryLuminanceAbove(x, y, z, vanillaBlockLight)` when you only care whether dynamic light *improves* the vanilla value — it early-exits when it can't.
- Register predicate types at mod init, before anything parses JSON that references them.
- Colors are worth setting today: they collapse to monochrome on the current lightmap but flow through unchanged to the planned Iris/Oculus shader path.

## Need an SDK?

The API *is* the SDK — it's plain Java interfaces and records in `dev.trulybright.core`, deliberately small and loader-free. Compile against `core` and everything here works on both loaders.

Happy lighting!
