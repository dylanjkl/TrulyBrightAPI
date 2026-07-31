/*
 * RegisterGlowingItems.java
 *
 * The one-liner Truly Bright integration: declare which of your items and
 * entity types emit light. Truly Bright then handles held items, dropped item
 * entities, and entity glow automatically on every render path it supports
 * (vanilla, Embeddium, Flywheel).
 *
 * Usage: call RegisterGlowingItems.register() once from your client
 * initializer. Ordering against Truly Bright's own init does not matter for
 * these calls - the table is consulted live during the per-tick scan.
 */
package com.examplemod.light;

import dev.trulybright.core.light.BuiltinLuminance;

public final class RegisterGlowingItems {
	private RegisterGlowingItems() {}

	public static void register() {
		// --- items: (registryId, luminance 0-15, waterSensitive) ---

		// A handheld lantern. Water-sensitive: goes dark while the holder
		// is submerged, exactly like a vanilla torch.
		BuiltinLuminance.registerItem("examplemod:copper_lantern", 13, true);

		// A magical staff that burns underwater too.
		BuiltinLuminance.registerItem("examplemod:ember_staff", 14, false);

		// A dim curio. Fractional feel comes free: dynamic light interpolates
		// smoothly on the lightmap even at low integer levels.
		BuiltinLuminance.registerItem("examplemod:void_pearl", 6, false);

		// --- entity types: (registryId, luminance) ---

		// A mob that glows by its nature, like a blaze or glow squid.
		BuiltinLuminance.registerEntityType("examplemod:will_o_wisp", 12);

		// Your thrown-projectile entity, lit like a small fireball.
		BuiltinLuminance.registerEntityType("examplemod:flare_bolt", 10);

		// --- overriding a vanilla default ---

		// Registration is idempotent: re-registering an id replaces the entry.
		// Here we dim the vanilla torch from 14 to 12 for a moodier pack.
		BuiltinLuminance.registerItem("minecraft:torch", 12, true);
	}
}
