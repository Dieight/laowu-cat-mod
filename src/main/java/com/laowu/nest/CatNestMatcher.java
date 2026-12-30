package com.laowu.nest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;

/**
 * Pure deterministic 1-to-1 matcher & canonical range geometry shared across Cat Nest GUI,
 * Unified Dispatch Board, candidate cache validation, and expedition dispatch execution:
 * - Unbound adult cats use ONE exact range predicate ({@link #isUnboundInRange}):
 *   Euclidean radius <= 10.5 blocks ({@code distSqr <= 110.25}) and vertical delta <= 5.5 blocks.
 * - Bound adult cats use ONE exact range predicate ({@link #isBoundInRange}):
 *   Euclidean radius <= 16.0 blocks ({@code distSqr <= 256.0}).
 * - When Cat Nests outnumber cats, each unbound cat matches AT MOST ONE unbound idle nest:
 *   1) Fed unbound nests take precedence over un-fed unbound nests
 *   2) Shorter squared distance between nest center and cat
 *   3) Deterministic BlockPos & UUID tie-breakers
 */
public final class CatNestMatcher {
	public static final double UNBOUND_RANGE_XZ = 10.5;
	public static final double UNBOUND_RANGE_Y = 5.5;
	public static final double UNBOUND_MAX_DIST_SQR = UNBOUND_RANGE_XZ * UNBOUND_RANGE_XZ; // 110.25
	public static final double BOUND_MAX_DIST_SQR = 256.0; // 16.0 blocks

	public record UnboundNestSlot(BlockPos pos, boolean hasValidFood) {
	}

	public record UnboundCatCandidate(UUID uuid, double x, double y, double z) {
	}

	private record Pair(BlockPos nestPos, UUID catUuid, boolean hasValidFood, double distSqr) {
	}

	private static final Comparator<Pair> PAIR_ORDER = Comparator
		.comparing(Pair::hasValidFood).reversed()
		.thenComparingDouble(Pair::distSqr)
		.thenComparing(Pair::nestPos)
		.thenComparing(Pair::catUuid);

	private CatNestMatcher() {
	}

	/** Canonical distance check for unbound adult cat matching, cache validation, GUI & dispatch. */
	public static boolean isUnboundInRange(BlockPos nestPos, double x, double y, double z) {
		double dx = x - (nestPos.getX() + 0.5);
		double dy = y - (nestPos.getY() + 0.5);
		double dz = z - (nestPos.getZ() + 0.5);
		return Math.abs(dy) <= UNBOUND_RANGE_Y && (dx * dx + dy * dy + dz * dz) <= UNBOUND_MAX_DIST_SQR;
	}

	/** Canonical distance check for a 1-to-1 bound adult cat relative to its own bound nest. */
	public static boolean isBoundInRange(BlockPos nestPos, double x, double y, double z) {
		double dx = x - (nestPos.getX() + 0.5);
		double dy = y - (nestPos.getY() + 0.5);
		double dz = z - (nestPos.getZ() + 0.5);
		return (dx * dx + dy * dy + dz * dz) <= BOUND_MAX_DIST_SQR;
	}

	public static Map<BlockPos, UUID> matchOneToOne(
		List<UnboundNestSlot> nests,
		List<UnboundCatCandidate> cats
	) {
		if (nests.isEmpty() || cats.isEmpty()) {
			return Map.of();
		}
		List<Pair> pairs = new ArrayList<>();
		for (UnboundNestSlot nest : nests) {
			double nx = nest.pos().getX() + 0.5;
			double ny = nest.pos().getY() + 0.5;
			double nz = nest.pos().getZ() + 0.5;
			for (UnboundCatCandidate cat : cats) {
				if (isUnboundInRange(nest.pos(), cat.x(), cat.y(), cat.z())) {
					double dx = cat.x() - nx;
					double dy = cat.y() - ny;
					double dz = cat.z() - nz;
					double distSqr = dx * dx + dy * dy + dz * dz;
					pairs.add(new Pair(nest.pos(), cat.uuid(), nest.hasValidFood(), distSqr));
				}
			}
		}
		if (pairs.isEmpty()) {
			return Map.of();
		}
		pairs.sort(PAIR_ORDER);

		Map<BlockPos, UUID> result = new LinkedHashMap<>();
		Set<UUID> usedCats = new HashSet<>();
		for (Pair pair : pairs) {
			if (!result.containsKey(pair.nestPos()) && !usedCats.contains(pair.catUuid())) {
				result.put(pair.nestPos(), pair.catUuid());
				usedCats.add(pair.catUuid());
			}
		}
		return result;
	}
}
