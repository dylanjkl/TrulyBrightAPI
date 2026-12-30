/*
 * HelmetScanner.java
 *
 * Lets items shine that are worn on the head, a slot Truly Bright does not look
 * at by itself. A carved pumpkin with a definition would then light its wearer.
 * For a slot of your own mod, get the stack from your inventory instead.
 *
 * The scanner only reports items. Whether and how brightly they glow comes from
 * their definitions.
 *
 * Usage: TrulyBrightAPI.scanner(new HelmetScanner()).register();
 *
 * Uses the official (Mojang) names of Minecraft's classes.
 */
package com.examplemod.light;

import dev.trulybright.api.InventoryScanContext;
import dev.trulybright.api.InventoryScanner;
import dev.trulybright.api.ItemStackContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class HelmetScanner implements InventoryScanner {
	@Override
	public String id() {
		return "examplemod:helmet";
	}

	/** Called for every entity nearby, up to 20 times a second. */
	@Override
	public void scan(InventoryScanContext ctx) {
		if (!(ctx.rawEntity() instanceof LivingEntity living)) return;
		ItemStack stack = living.getItemBySlot(EquipmentSlot.HEAD);
		if (stack.isEmpty()) return;

		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		ctx.visitItem(itemId, new Stack(itemId, stack.getCount()));
	}

	/**
	 * What a definition with a dynamicLuminance gets to see. This one has no tags,
	 * so such a function gets its fallbacks. To support them, read the stack's NBT
	 * on 1.20.1, or its custom_data component on later versions.
	 */
	private record Stack(String itemId, int count) implements ItemStackContext {
		@Override public boolean isEmpty() { return false; }
		@Override public boolean hasTag(String key) { return false; }
		@Override public int intTag(String key, int fallback) { return fallback; }
		@Override public String stringTag(String key, String fallback) { return fallback; }
		@Override public boolean boolTag(String key, boolean fallback) { return fallback; }
	}
}
