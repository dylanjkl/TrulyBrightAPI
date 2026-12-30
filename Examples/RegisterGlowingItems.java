/*
 * RegisterGlowingItems.java
 *
 * Which of your items and entities give off light. Truly Bright does the rest:
 * held, dropped and framed items, and entities.
 *
 * Usage: call RegisterGlowingItems.register() once from your client
 * initialization, and only if the mod "trulybright" is loaded. All API calls are
 * in this class, so without Truly Bright nothing tries to load the API. It does
 * not matter which of the two mods is initialized first.
 */
package com.examplemod.light;

import dev.trulybright.api.EntityContext;
import dev.trulybright.api.TrulyBrightAPI;

public final class RegisterGlowingItems {
	private RegisterGlowingItems() {}

	public static void register() {
		// --- items ---

		// Goes out while its holder is under water, like a torch.
		TrulyBrightAPI.item("examplemod:copper_torch")
				.luminance(13)
				.waterSensitive(true)
				.register();

		// Burns under water too. The color is kept, but not visible yet.
		TrulyBrightAPI.item("examplemod:ember_staff")
				.luminance(14)
				.color(1.0f, 0.55f, 0.2f)
				.register();

		// Depends on the stack: its charge, from 0 to 100, while it is switched on.
		// Reads the stack's NBT on 1.20.1, and its custom_data component since.
		TrulyBrightAPI.item("examplemod:battery_lamp")
				.dynamicLuminance(stack -> stack.boolTag("Lit", false)
						? stack.intTag("Charge", 0) * 15 / 100
						: 0)
				.register();

		// Replaces a value Truly Bright has built in.
		TrulyBrightAPI.item("minecraft:torch")
				.luminance(12)
				.waterSensitive(true)
				.register();

		// --- entities ---

		TrulyBrightAPI.entity("examplemod:will_o_wisp")
				.luminance(12)
				.register();

		// Two rules for one entity: the latest registration is asked first, so the
		// special case comes after the general one.
		TrulyBrightAPI.entity("examplemod:lava_golem")
				.luminance(6)
				.register();
		TrulyBrightAPI.entity("examplemod:lava_golem")
				.luminance(0)
				.when(EntityContext::isInWater)
				.register();
	}
}
