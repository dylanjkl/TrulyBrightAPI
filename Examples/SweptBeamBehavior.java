/*
 * SweptBeamBehavior.java
 *
 * A projectile tracer: lights the full path a projectile traveled this tick
 * as a beam of point entries, then removes itself when the projectile dies.
 *
 * Demonstrates:
 *   - one behavior emitting MANY entries per rebuild (the sink-based API)
 *   - all entries sharing ONE stable sourceId, so the engine treats the whole
 *     beam as a single logical source when diffing and dirtying sections
 *   - self-removal via isRemoved() - no need to hold an engine reference
 *
 * Usage (from your projectile's tick logic):
 *   SweptBeamBehavior beam = new SweptBeamBehavior(projectileEntityId);
 *   TrulyBrightNeoForge.get().engine().addSource(beam);   // once, on spawn
 *   beam.update(oldX, oldY, oldZ, newX, newY, newZ);       // every tick
 *   beam.discard();                                        // on impact/despawn
 */
package com.examplemod.light;

import dev.trulybright.core.api.behavior.LightBehavior;
import dev.trulybright.core.engine.source.PointLightEntry;
import dev.trulybright.core.light.Falloff;

public final class SweptBeamBehavior implements LightBehavior {
	/** Blocks between tracer points. Smaller = smoother beam, more entries. */
	private static final double STEP = 2.0;

	private final long sourceId;
	private volatile double fromX, fromY, fromZ;
	private volatile double toX, toY, toZ;
	private volatile boolean hasSegment;
	private volatile boolean removed;

	public SweptBeamBehavior(int projectileEntityId) {
		// The entity's network id is the conventional stable identity for
		// entity-derived lights; offset it into a namespace of our own so it
		// cannot collide with Truly Bright's built-in entity scan.
		this.sourceId = 0x4245414D_00000000L | (projectileEntityId & 0xFFFFFFFFL);
	}

	/** Feed the segment the projectile covered this tick (client main thread). */
	public void update(double fromX, double fromY, double fromZ,
					   double toX, double toY, double toZ) {
		this.fromX = fromX; this.fromY = fromY; this.fromZ = fromZ;
		this.toX = toX;     this.toY = toY;     this.toZ = toZ;
		this.hasSegment = true;
	}

	@Override
	public void emit(SpatialEntrySink sink) {
		if (!hasSegment) return;

		double dx = toX - fromX, dy = toY - fromY, dz = toZ - fromZ;
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		int points = Math.max(1, (int) Math.ceil(length / STEP));

		for (int i = 0; i <= points; i++) {
			double t = (double) i / points;
			// Every point shares the beam's sourceId: the engine aggregates
			// them into one logical source before section dirtying.
			sink.accept(new PointLightEntry(
					sourceId,
					fromX + dx * t, fromY + dy * t, fromZ + dz * t,
					10.0,               // luminance
					4.0,                // tight radius per tracer point
					Falloff.LINEAR,
					1.0f, 0.6f, 0.25f)); // hot orange
		}
	}

	/** Call on impact/despawn; the engine drops the source next rebuild. */
	public void discard() {
		removed = true;
	}

	@Override
	public boolean isRemoved() {
		return removed;
	}
}
