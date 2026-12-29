package com.laowu.cat;

/**
 * Pure domain evaluator computing a cat's tactical advantage and behavior decision against
 * monsters or rival cats (基米斗), weighing:
 * 1) Vertical height advantage (selfY - targetY): high ground boosts boldness & attack priority
 * 2) Self & target health ratios: injured cats retreat safely rather than fighting to the death
 * 3) Hidden Laowu value (0..100): higher XM shifts courage, standoff provocation & aggression upward
 * 4) Domestication / home-turf factor: tamed cats near owner/nest fight more boldly; wild cats are warier
 */
public final class LaowuCombatEvaluator {
	public enum TacticalDecision {
		ATTACK,
		CHEW_STANCE,
		INTIMIDATE_HISS,
		RETREAT
	}

	public record Context(
		double selfY,
		double targetY,
		float selfHealth,
		float selfMaxHealth,
		float targetHealth,
		float targetMaxHealth,
		int selfLaowuValue,
		int opponentLaowuValue,
		boolean selfTamed,
		boolean nearHomeOrOwner,
		boolean catDuel
	) {
	}

	public record Assessment(
		float advantageScore,
		float heightFactor,
		float healthFactor,
		float laowuFactor,
		float tameFactor,
		TacticalDecision decision,
		boolean mustYieldDuel
	) {
	}

	private LaowuCombatEvaluator() {
	}

	public static Assessment evaluate(Context ctx) {
		int laowu = LaowuTemperament.clamp(ctx.selfLaowuValue());
		float selfMax = Math.max(1.0F, ctx.selfMaxHealth());
		float targetMax = Math.max(1.0F, ctx.targetMaxHealth());
		float selfHpRatio = clamp01(ctx.selfHealth() / selfMax);
		float targetHpRatio = clamp01(ctx.targetHealth() / targetMax);

		// 1) High-ground advantage: being above the opponent gives significant feline confidence; looking up induces caution
		float heightDelta = (float) (ctx.selfY() - ctx.targetY());
		float heightFactor = clamp(heightDelta * 0.14F, -0.28F, 0.32F);

		// 2) Health & attrition weighting: low HP strongly triggers safe retreat
		float healthFactor;
		if (selfHpRatio <= 0.32F) {
			healthFactor = -0.38F - (0.32F - selfHpRatio) * 1.40F;
		} else {
			healthFactor = (selfHpRatio - 0.55F) * 0.42F + (0.60F - targetHpRatio) * 0.18F;
		}

		// 3) Hidden Laowu fierceness (plus relative fierceness in cat-vs-cat duels)
		float laowuFactor = ((laowu - 45.0F) / 55.0F) * 0.34F;
		if (ctx.catDuel()) {
			int oppLaowu = LaowuTemperament.clamp(ctx.opponentLaowuValue());
			laowuFactor += clamp((laowu - oppLaowu) / 220.0F, -0.18F, 0.18F);
		}

		// 4) Tamed / home-turf factor
		float tameFactor;
		if (ctx.selfTamed()) {
			tameFactor = 0.08F + (ctx.nearHomeOrOwner() ? 0.12F : 0.0F);
		} else {
			// Feral cats are territorial when high-XM and healthy, but quick to bolt when low-XM or hurt
			tameFactor = laowu >= 65 && selfHpRatio > 0.55F ? 0.04F : -0.12F;
		}

		float total = clamp(heightFactor + healthFactor + laowuFactor + tameFactor, -1.0F, 1.0F);

		// Non-lethal duel yield line: tamed & wild cats never kill each other in cat duels!
		float yieldHp = ctx.selfTamed() ? Math.max(3.5F, selfMax * 0.28F) : Math.max(3.0F, selfMax * 0.25F);
		boolean mustYield = ctx.catDuel() && ctx.selfHealth() <= yieldHp;

		TacticalDecision decision;
		if (mustYield || total <= -0.30F) {
			decision = TacticalDecision.RETREAT;
		} else if (total >= 0.15F) {
			decision = TacticalDecision.ATTACK;
		} else if (total >= -0.06F) {
			decision = (ctx.catDuel() || laowu >= 55) ? TacticalDecision.CHEW_STANCE : TacticalDecision.INTIMIDATE_HISS;
		} else {
			decision = TacticalDecision.INTIMIDATE_HISS;
		}

		return new Assessment(total, heightFactor, healthFactor, laowuFactor, tameFactor, decision, mustYield);
	}

	/** Safe non-lethal damage cap for cat-vs-cat duels so cats submit & flee instead of dying. */
	public static float clampNonLethalDuelDamage(float targetHealth, float targetMaxHealth, boolean targetTamed, float rawDamage) {
		float floor = targetTamed ? Math.max(2.5F, targetMaxHealth * 0.20F) : Math.max(2.0F, targetMaxHealth * 0.18F);
		if (targetHealth <= floor + 0.001F) {
			return 0.0F;
		}
		return Math.max(0.0F, Math.min(rawDamage, targetHealth - floor));
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}

	private static float clamp01(float value) {
		return clamp(value, 0.0F, 1.0F);
	}
}
