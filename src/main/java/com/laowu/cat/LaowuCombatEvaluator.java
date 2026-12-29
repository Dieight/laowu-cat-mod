package com.laowu.cat;

/**
 * Pure domain evaluator computing a cat's tactical advantage, spontaneous duel probability,
 * feral grab bite-back chance, and safe non-lethal duel floor, weighing:
 * 1) Vertical height advantage (selfY - targetY): high ground boosts boldness & attack priority
 * 2) Self & target health ratios: injured cats retreat safely rather than fighting to the death
 * 3) Hidden Laowu value (0..100): higher XM shifts courage, standoff provocation & aggression upward
 * 4) Feral vs Tamed & Owner relationship: untamed strays are fiercer; tamed cats are mellower
 *    (with protective home-turf grit against monsters); same-owner cats rarely brawl spontaneously
 *    while different-owner or wild cats duel much more readily!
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

		// 1) High-ground advantage: standing higher grants strong feline tactical dominance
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

		// 4) Feral vs Tamed factor:
		//    - Wild/untamed cats are naturally spicier & more territorial when healthy and fierce
		//    - Tamed cats are gentler by baseline, but still brave when defending owner/home turf!
		float tameFactor;
		if (ctx.selfTamed()) {
			tameFactor = ctx.nearHomeOrOwner() ? 0.10F : -0.04F;
		} else {
			tameFactor = (laowu >= 45 && selfHpRatio > 0.45F) ? 0.14F : -0.14F;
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

	/**
	 * Spontaneous Cat Duel trigger probability based on owner relationship & temperament:
	 * - Same-owner housemates: very rare (peaceful coexistence unless provoked by Elder Whisper / throw)
	 * - Different-owner tamed cats: noticeably elevated turf standoff chance
	 * - Untamed feral strays: highest spontaneous alley-duel probability!
	 */
	public static float spontaneousDuelChance(
		boolean selfTamed, boolean oppTamed, boolean sameOwner, int selfLaowu, int oppLaowu
	) {
		int s = LaowuTemperament.clamp(selfLaowu);
		int o = LaowuTemperament.clamp(oppLaowu);
		float xmScale = ((s + o) / 200.0F);
		if (selfTamed && oppTamed && sameOwner) {
			// Housemates belonging to the same owner rarely fight spontaneously
			return s >= 78 ? 0.05F : 0.015F;
		}
		if (!selfTamed || !oppTamed) {
			// Feral/wild stray involved -> spicy turf wars!
			return clamp(0.48F + xmScale * 0.26F, 0.35F, 0.78F);
		}
		// Two tamed cats from DIFFERENT owners -> lively rival-household duels
		return clamp(0.36F + xmScale * 0.24F, 0.28F, 0.65F);
	}

	/**
	 * Chance that grabbing an untamed high-XM healthy wild cat causes it to bite the grabber's hand!
	 * Tamed cats or low-XM/weakened wild cats do not bite aggressively on grab.
	 */
	public static float feralGrabBiteChance(boolean tamed, int laowuValue, float healthRatio) {
		if (tamed) {
			return 0.0F;
		}
		int v = LaowuTemperament.clamp(laowuValue);
		if (v < 55 || healthRatio < 0.50F) {
			return 0.0F;
		}
		return clamp(0.35F + ((v - 55.0F) / 45.0F) * 0.50F, 0.35F, 0.85F);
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
