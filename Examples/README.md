# Truly Bright API Examples

Small, complete examples for the [Truly Bright API](../README.md), version 0.2.0 (Truly Bright 1.0.0). They use the placeholder mod ID `examplemod`.

| File | What it shows | Main types |
|------|---------------|------------|
| `RegisterGlowingItems.java` | Items and entities, light that depends on the stack, replacing a built-in value | `TrulyBrightAPI`, `ItemBuilder`, `EntityBuilder` |
| `CustomPredicateType.java` | A predicate type for JSON, and predicates combined in code | `EntityPredicate`, `EntityContext` |
| `PulsingCrystalBehavior.java` | A light that changes over time | `LightBehavior`, `LightEntry` |
| `SweptBeamBehavior.java` | A beam of several lights that ends by itself | `LightBehavior`, `LightEntrySink` |
| `HelmetScanner.java` | An inventory scanner | `InventoryScanner`, `ItemStackContext` |
| `item-light-definition.json` | An item in JSON | |
| `entity-light-definition.json` | An entity in JSON | |

All but `HelmetScanner.java` use only the API, so they compile for every loader and Minecraft version. `HelmetScanner.java` also names Minecraft classes, by their official (Mojang) names.

## Using them

1. [Add Truly Bright to your build](../README.md#adding-truly-bright-to-your-build).
2. Copy the class to your client code and change the package and the IDs.
3. Call it from your client initialization, but only [if Truly Bright is installed](../README.md#optional-dependency).

The JSON files need no code. Put them in your mod or a resource pack:

```
assets/examplemod/dynamiclights/item/copper_torch.json
assets/examplemod/dynamiclights/entity/burning_creeper.json
```
