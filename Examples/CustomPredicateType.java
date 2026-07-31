/*
 * CustomPredicateType.java
 *
 * Registers two custom entity-predicate types with Truly Bright's open
 * predicate registry, then shows the same predicates composed in code.
 *
 * Once registered, resource packs and (from v0.2) data-driven definitions can
 * reference the types by string id - no changes to Truly Bright required:
 *
 *   { "type": "examplemod:health_below", "threshold": 6.0 }
 *   { "type": "examplemod:charged" }
 *
 * Usage: call CustomPredicateType.register() from your client initializer,
 * BEFORE anything parses JSON that references these types.
 */
package com.examplemod.light;

import dev.trulybright.core.api.predicate.EntityContext;
import dev.trulybright.core.api.predicate.EntityPredicate;

public final class CustomPredicateType {
	private CustomPredicateType() {}

	public static void register() {
		// Matches entities below a configurable health threshold.
		EntityPredicate.register("examplemod:health_below", json -> {
			float threshold = json.has("threshold")
					? json.get("threshold").getAsFloat()
					: 5.0f;
			return ctx -> ctx.health() < threshold;
		});

		// Matches a loader-adapter flag. flag()/attribute() are the escape
		// hatch for modded state the core API doesn't model - your adapter
		// (or a Truly Bright loader module) sets "examplemod:charged" on the
		// EntityContext and this predicate reads it back.
		EntityPredicate.register("examplemod:charged",
				json -> ctx -> ctx.flag("examplemod:charged"));
	}

	/**
	 * The same logic composed in code with the combinators - useful when you
	 * drive definitions from your own LightBehavior instead of JSON.
	 */
	public static EntityPredicate desperateBurningCreeper() {
		EntityPredicate isCreeper = ctx -> "minecraft:creeper".equals(ctx.typeId());
		EntityPredicate lowHealth = ctx -> ctx.health() < 6.0f;
		EntityPredicate notUnderwater = EntityContext::isInWater;

		return isCreeper
				.and(EntityContext::isOnFire)
				.and(lowHealth)
				.and(notUnderwater.negate());
	}
}
