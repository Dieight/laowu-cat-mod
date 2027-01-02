package com.laowu.client.render;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/**
 * Render state attachment indicating whether a rendered player/avatar is currently cradling a cat
 * in both arms OR executing the brief two-handed forward cat-toss follow-through swing, so both
 * player arms/sleeves, chestplate armor sleeves, and first-person forearms animate smoothly.
 */
public record PlayerCarryRenderData(
	boolean carryingCat,
	boolean carryingBaby,
	boolean wildStruggling,
	float throwSwingProgress
) {
	public static final int THROW_SWING_DURATION_TICKS = 10;

	public static final RenderStateDataKey<PlayerCarryRenderData> KEY =
		RenderStateDataKey.create(() -> "laowu:player_carry_data");

	public static final PlayerCarryRenderData NONE = new PlayerCarryRenderData(false, false, false, 0.0F);

	private static final Map<Integer, Integer> ACTIVE_THROW_SWINGS = new ConcurrentHashMap<>();

	/** Starts the 10-tick two-handed throw follow-through push for {@code playerEntityId}. */
	public static void triggerThrowSwing(int playerEntityId) {
		ACTIVE_THROW_SWINGS.put(playerEntityId, THROW_SWING_DURATION_TICKS);
	}

	/** Decrements active client-side throw swing timers once per client tick. */
	public static void tickThrowSwings() {
		if (ACTIVE_THROW_SWINGS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<Integer, Integer>> it = ACTIVE_THROW_SWINGS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Integer> entry = it.next();
			int next = entry.getValue() - 1;
			if (next <= 0) {
				it.remove();
			} else {
				entry.setValue(next);
			}
		}
	}

	/** Returns normalized progress in (0..1] during active throw swing, or 0.0 when idle. */
	public static float throwSwingProgressFor(int playerEntityId, float partialTick) {
		Integer rem = ACTIVE_THROW_SWINGS.get(playerEntityId);
		if (rem == null || rem <= 0) {
			return 0.0F;
		}
		float elapsed = (THROW_SWING_DURATION_TICKS - rem) + partialTick;
		return Math.max(0.01F, Math.min(1.0F, elapsed / (float) THROW_SWING_DURATION_TICKS));
	}
}
