/*
 * CustomPredicateType.java
 *
 * Adds a predicate type that JSON definitions, also those in resource packs, can
 * then use:
 *
 *   { "type": "examplemod:health_below", "threshold": 6.0 }
 *
 * and combines predicates in code.
 *
 * Usage: call CustomPredicateType.register() from your client initialization, so
 * that the type is there when the game first loads its resources.
 */
package com.examplemod.light;

import dev.trulybright.api.EntityContext;
import dev.trulybright.api.EntityPredicate;
import dev.trulybright.api.TrulyBrightAPI;

public final class CustomPredicateType {
	private CustomPredicateType() {}

	public static void register() {
		// Runs once for each JSON file that uses the type; the predicate it returns
		// runs for each entity. If it throws, the file is skipped and the log says so.
		TrulyBrightAPI.predicateType("examplemod:health_below", json -> {
			float threshold = json.has("threshold")
					? json.get("threshold").getAsFloat()
					: 5.0f;
			return ctx -> ctx.health() < threshold;
		});

		// Creepers that burn, are badly hurt and are not in water. Because the
		// predicate asks about fire, this also replaces the light of level 15 that
		// burning entities have otherwise.
		EntityPredicate burning = EntityContext::isOnFire;
		EntityPredicate hurt = ctx -> ctx.health() < 6.0f;
		EntityPredicate inWater = EntityContext::isInWater;

		TrulyBrightAPI.entity("minecraft:creeper")
				.luminance(10)
				.color(1.0f, 0.4f, 0.1f)
				.when(burning.and(hurt).and(inWater.negate()))
				.register();
	}
}
