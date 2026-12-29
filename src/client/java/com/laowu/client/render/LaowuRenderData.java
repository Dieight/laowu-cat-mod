package com.laowu.client.render;

import com.laowu.cat.LaowuActionState;
import com.laowu.cat.LaowuTemperament;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/**
 * Snapshot of Laowu behavior & animation state attached to {@link net.minecraft.client.renderer.entity.state.CatRenderState}
 * via Fabric's {@link RenderStateDataKey}.
 */
public record LaowuRenderData(
	int laowuValue,
	LaowuActionState actionState,
	int actionTicksRemaining,
	int actionDuration,
	boolean wearingPack,
	boolean carried,
	boolean wildFeral,
	int entityIdSalt,
	float partialTick
) {
	public static final RenderStateDataKey<LaowuRenderData> KEY =
		RenderStateDataKey.create(() -> "laowu:cat_render_data");

	public static final LaowuRenderData DEFAULT =
		new LaowuRenderData(40, LaowuActionState.IDLE, 0, 0, false, false, false, 0, 0.0F);

	/** Normalized 0..1 progress through the current action. */
	public float actionProgress() {
		if (actionDuration <= 0 || actionState == LaowuActionState.IDLE) {
			return 0.0F;
		}
		float elapsed = (actionDuration - actionTicksRemaining) + partialTick;
		return Math.max(0.0F, Math.min(1.0F, elapsed / actionDuration));
	}

	/** 0..1 ear flatten intensity for authentic feline airplane ears ("飞机耳"). */
	public float earFlatten() {
		float base = LaowuTemperament.baselineEarFlatten(laowuValue);
		if (wildFeral && laowuValue >= 45) {
			base = Math.max(base, 0.35F);
		}
		return switch (actionState) {
			case HISS -> {
				float env = envelope(actionProgress(), 0.14F, 0.78F);
				yield Math.max(base, Math.min(1.0F, 0.40F + 0.60F * env));
			}
			case STANDOFF -> Math.max(base, 0.92F);
			case CHEW_GUM -> Math.max(base, 0.90F);
			case FLEE -> 1.0F;
			case CARRIED -> wildFeral || laowuValue >= 55 ? 0.96F : 0.45F;
			case CONFUSED -> 0.0F; // handled asymmetrically
			case NEST_REST -> 0.14F;
			default -> actionState.isCombatAction() ? Math.max(base, 0.92F) : base;
		};
	}

	/** Smooth attack-hold-release envelope in [0, 1]. */
	public static float envelope(float progress, float riseEnd, float fallStart) {
		if (progress <= 0.0F || progress >= 1.0F) {
			return 0.0F;
		}
		if (progress < riseEnd) {
			float t = progress / riseEnd;
			return t * t * (3.0F - 2.0F * t);
		}
		if (progress > fallStart) {
			float t = (1.0F - progress) / Math.max(0.001F, 1.0F - fallStart);
			return t * t * (3.0F - 2.0F * t);
		}
		return 1.0F;
	}
}
