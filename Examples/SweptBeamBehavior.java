/*
 * SweptBeamBehavior.java
 *
 * Lights the whole way a projectile covered in a tick, as a row of lights, and
 * ends when the projectile is gone.
 *
 * Each light of the row has an ID of its own that stays the same from tick to
 * tick, so Truly Bright can tell which of them moved.
 *
 * Usage, on the client:
 *   SweptBeamBehavior beam = new SweptBeamBehavior(projectile.getId());
 *   TrulyBrightAPI.behavior(beam).register();          // once, when it appears
 *   beam.update(oldX, oldY, oldZ, newX, newY, newZ);   // every tick
 *   beam.discard();                                    // when it is removed
 */
package com.examplemod.light;

import dev.trulybright.api.Falloff;
import dev.trulybright.api.LightBehavior;
import dev.trulybright.api.LightEntry;
import dev.trulybright.api.LightEntrySink;

public final class SweptBeamBehavior implements LightBehavior {
	/** Blocks between two lights. */
	private static final double STEP = 2.0;
	/** So that a projectile that is teleported does not light half the world. */
	private static final int MAX_LIGHTS = 16;

	private final String idPrefix;
	private double fromX, fromY, fromZ;
	private double toX, toY, toZ;
	private boolean started;
	private boolean removed;

	public SweptBeamBehavior(int entityId) {
		this.idPrefix = "examplemod:beam/" + entityId + "/";
	}

	/** Call on the client thread, which is also the one that calls {@link #emit}. */
	public void update(double fromX, double fromY, double fromZ,
					   double toX, double toY, double toZ) {
		this.fromX = fromX; this.fromY = fromY; this.fromZ = fromZ;
		this.toX = toX;     this.toY = toY;     this.toZ = toZ;
		this.started = true;
	}

	@Override
	public void emit(LightEntrySink sink) {
		if (!started) return;

		double dx = toX - fromX, dy = toY - fromY, dz = toZ - fromZ;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		int lights = Math.min(MAX_LIGHTS, (int) (length / STEP) + 1);

		// From the front back, so that light 0 is always the one at the projectile.
		for (int i = 0; i < lights; i++) {
			double t = length == 0 ? 0 : i * STEP / length;
			sink.accept(new LightEntry(
					idPrefix + i,
					toX - dx * t, toY - dy * t, toZ - dz * t,
					10.0,                 // level
					4.0,                  // radius in blocks
					Falloff.SMOOTHSTEP,
					1.0f, 0.6f, 0.25f));  // orange; drawn white for now
		}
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
