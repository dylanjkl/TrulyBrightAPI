/*
 * PulsingCrystalBehavior.java
 *
 * A crystal whose light swells and fades between level 4 and 14, about every
 * three seconds.
 *
 * The level is rounded to quarters. Each change redraws every chunk section the
 * light touches, and steps that small cannot be seen anyway.
 *
 * Usage:
 *   PulsingCrystalBehavior crystal = new PulsingCrystalBehavior("altar", 128.5, 71.5, -204.5);
 *   TrulyBrightAPI.behavior(crystal).register();
 *   crystal.discard();   // when it is broken, and when the player leaves its world
 */
package com.examplemod.light;

import dev.trulybright.api.Falloff;
import dev.trulybright.api.LightBehavior;
import dev.trulybright.api.LightEntry;
import dev.trulybright.api.LightEntrySink;

public final class PulsingCrystalBehavior implements LightBehavior {
	private final String sourceId;
	private final double x, y, z;
	private volatile boolean removed;

	/** @param name different for each crystal */
	public PulsingCrystalBehavior(String name, double x, double y, double z) {
		this.sourceId = "examplemod:crystal/" + name;
		this.x = x;
		this.y = y;
		this.z = z;
	}

	@Override
	public void emit(LightEntrySink sink) {
		double seconds = System.nanoTime() / 1_000_000_000.0;
		double level = 9.0 + 5.0 * Math.sin(seconds * (2.0 * Math.PI / 3.0));

		sink.accept(new LightEntry(
				sourceId,
				x, y, z,
				Math.round(level * 4.0) / 4.0,
				8.0,                    // radius in blocks
				Falloff.SMOOTHSTEP,
				0.55f, 0.85f, 1.0f));   // icy blue; drawn white for now
	}

	/** Ends the light for good. */
	public void discard() {
		removed = true;
	}

	@Override
	public boolean isRemoved() {
		return removed;
	}
}
