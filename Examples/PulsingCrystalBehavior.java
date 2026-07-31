/*
 * PulsingCrystalBehavior.java
 *
 * A stationary, time-varying light source: a crystal whose glow breathes
 * between luminance 4 and 14 on a ~3 second cycle.
 *
 * Demonstrates:
 *   - implementing LightBehavior (the sink-based custom-source API)
 *   - a stable sourceId so the engine can dirty only what changed
 *   - luminance QUANTIZATION: the emitted value only changes in quarter-level
 *     steps, so the scene fingerprint - and therefore the chunk rebuilds -
 *     only change when the visible output does. Emitting the raw sine value
 *     would force a full re-index on every single rebuild.
 *
 * Usage:
 *   LightingEngine engine = TrulyBrightNeoForge.get().engine(); // or TrulyBrightFabric
 *   engine.addSource(new PulsingCrystalBehavior(128.5, 71.0, -204.5));
 */
package com.examplemod.light;

import dev.trulybright.core.api.behavior.LightBehavior;
import dev.trulybright.core.engine.source.PointLightEntry;
import dev.trulybright.core.light.Falloff;

public final class PulsingCrystalBehavior implements LightBehavior {
	/** Stable per-instance identity; any scheme that never collides will do. */
	private static long nextSourceId = 0x43525953_00000000L; // "CRYS" prefix

	private final long sourceId;
	private final double x, y, z;
	private volatile boolean removed;

	public PulsingCrystalBehavior(double x, double y, double z) {
		this.sourceId = nextSourceId++;
		this.x = x;
		this.y = y;
		this.z = z;
	}

	@Override
	public void emit(SpatialEntrySink sink) {
		// Breathe: 4..14 over ~3 seconds.
		double seconds = System.nanoTime() / 1_000_000_000.0;
		double raw = 9.0 + 5.0 * Math.sin(seconds * (2.0 * Math.PI / 3.0));

		// Quantize to quarter-levels. PointLightEntry is certified for the
		// static-scene skip, so between quarter-steps the whole scene can be
		// retained with zero allocation and zero chunk dirtying.
		double luminance = Math.round(raw * 4.0) / 4.0;

		sink.accept(new PointLightEntry(
				sourceId,
				x, y, z,
				luminance,
				9.0,                    // max radius in blocks
				Falloff.SMOOTHSTEP,     // soft edge hides cell-boundary pops
				0.55f, 0.85f, 1.0f));   // icy blue - monochrome today, shader-ready tomorrow
	}

	/** Call when the crystal is broken; the engine drops the source next rebuild. */
	public void discard() {
		removed = true;
	}

	@Override
	public boolean isRemoved() {
		return removed;
	}
}
