/*
 * LightLevelQuery.java
 *
 * Reading dynamic light back OUT of the engine. All query methods are
 * lock-free reads of an immutable snapshot - safe from any thread, including
 * chunk-bake workers and render threads.
 *
 * Demonstrates:
 *   - the three point-query flavors and when to use each
 *   - snapshot pinning for multi-query consistency
 *   - the bulk AABB visitor
 *   - the diagnostics counters for a debug HUD line
 */
package com.examplemod.light;

import dev.trulybright.core.engine.LightingEngine;
import dev.trulybright.core.engine.spatial.SpatialIndex;
import dev.trulybright.core.light.LightContribution;
import dev.trulybright.neoforge.TrulyBrightNeoForge; // Fabric: dev.trulybright.fabric.TrulyBrightFabric

public final class LightLevelQuery {
	private LightLevelQuery() {}

	/** Cheapest query: allocation-free monochrome luminance at a block. */
	public static double dynamicLightAt(int x, int y, int z) {
		return TrulyBrightNeoForge.get().engine().queryLuminanceAt(x, y, z);
	}

	/**
	 * Floor-aware query - the pattern Truly Bright's own render mixins use.
	 * Returns 0 unless dynamic light strictly improves the vanilla value,
	 * and early-exits internally when it provably can't.
	 */
	public static int effectiveBlockLight(int x, int y, int z, int vanillaBlockLight) {
		double dyn = TrulyBrightNeoForge.get().engine()
				.queryLuminanceAbove(x, y, z, vanillaBlockLight);
		return dyn > 0 ? (int) dyn : vanillaBlockLight;
	}

	/** Colored query - one LightContribution record when lit, ZERO otherwise. */
	public static LightContribution coloredLightAt(int x, int y, int z) {
		return TrulyBrightNeoForge.get().engine().queryAt(x, y, z);
	}

	/**
	 * Multi-query pass over one CONSISTENT scene. Two engine calls may observe
	 * different snapshots if a rebuild publishes in between; pinning
	 * currentSnapshot() guarantees every read sees the same one.
	 */
	public static double brightestInColumn(int x, int z, int minY, int maxY) {
		SpatialIndex snapshot = TrulyBrightNeoForge.get().engine().currentSnapshot();
		if (!snapshot.mayAffect(x, minY, z) && !snapshot.mayAffect(x, maxY, z)) return 0;

		double best = 0;
		for (int y = minY; y <= maxY; y++) {
			best = Math.max(best, snapshot.queryLuminanceAt(x, y, z));
		}
		return best;
	}

	/**
	 * Bulk visitation - every lit block in an inclusive AABB in one walk.
	 * This is the same path Flywheel uses to fill section light buffers;
	 * far cheaper than per-block point queries over a volume.
	 */
	public static int countLitBlocks(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
		int[] count = {0};
		TrulyBrightNeoForge.get().engine().forEachActiveContribution(
				minX, maxX, minY, maxY, minZ, maxZ,
				(x, y, z, luminance, r, g, b) -> count[0]++);
		return count[0];
	}

	/** One debug-HUD line from the engine's diagnostics counters. */
	public static String debugLine() {
		LightingEngine engine = TrulyBrightNeoForge.get().engine();
		return String.format("TB entries=%d rebuilds=%d/%d skipped dirty=%d uncertified=%d avg=%.0fµs",
				engine.lastEntryCount(),
				engine.performedRebuilds(),
				engine.skippedRebuilds(),
				engine.lastDirtiedSectionCount(),
				engine.lastUncertifiedEntryCount(),
				engine.averageRebuildNanos() / 1_000.0);
	}
}
