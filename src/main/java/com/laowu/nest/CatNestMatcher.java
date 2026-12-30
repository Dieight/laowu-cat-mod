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
 * Pure deterministic 1-to-1 matcher assigning nearby unbound dispatchable adult cats to
 * unbound idle Cat Nests so that when Cat Nests outnumber cats (e.g. a 2x2 Large Cat Nest with 1 cat),
 * a single cat is NEVER duplicated across multiple empty nests on either the Dispatch Board
 * or individual Cat Nest screens!
 *
 * Priority order:
 * 1) Unbound nests that already have valid expedition food loaded take precedence over empty un-fed nests
 * 2) Shorter squared distance between nest center and cat
 * 3) Deterministic BlockPos & UUID tie-breakers
 */
public final class CatNestMatcher {
	public static final double RANGE_XZ = 10.5;
	public static final double RANGE_Y = 5.5;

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
				double dx = cat.x() - nx;
				double dy = cat.y() - ny;
				double dz = cat.z() - nz;
				if (Math.abs(dx) <= RANGE_XZ && Math.abs(dy) <= RANGE_Y && Math.abs(dz) <= RANGE_XZ) {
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
